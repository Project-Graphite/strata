package com.projectgraphite.strata.capture

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings.Secure
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import com.projectgraphite.strata.TransactionNotificationService
import com.projectgraphite.strata.core.Api
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Settings
import com.projectgraphite.strata.core.Vault
import com.projectgraphite.strata.core.given
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.core.reply
import com.projectgraphite.strata.system.Jobs
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val BOOK = "book"
private const val HISTORY_DAYS = 90L
private const val RENEW_DAYS = 14L

@Serializable
private class Connection(val token: String, val expiresAt: String? = null)

enum class CaptureAttention(val title: String) { Reconnect("Reconnect this phone"), Renew("Renew the bank message connection"), Access("Allow notification access"), Paused("Choose which bank messages to read") }

data class CaptureState(
    val connected: Boolean = false,
    val needsReconnect: Boolean = false,
    val expiresAt: String? = null,
    val senders: List<String> = emptyList(),
    val packages: Set<String> = emptySet(),
    val waiting: Int = 0,
    val rejected: Int = 0,
    val evicted: Int = 0,
    val lastError: String? = null,
    val accessGranted: Boolean = false,
    val textsGranted: Boolean = false,
) {
    val attention: CaptureAttention?
        get() = when {
            !connected -> null
            needsReconnect -> CaptureAttention.Reconnect
            expiresAt != null && Duration.between(Instant.now(), Instant.parse(expiresAt)).toDays() < RENEW_DAYS -> CaptureAttention.Renew
            !accessGranted -> CaptureAttention.Access
            senders.isEmpty() && packages.isEmpty() -> CaptureAttention.Paused
            else -> null
        }
}

class PhoneCapture(private val context: Context, private val api: Api, private val settings: Settings, private val scope: CoroutineScope) {
    private val vault = Vault(context, "captures")
    private val listener = ComponentName(context, TransactionNotificationService::class.java)
    private val sending = Mutex()
    private val current = MutableStateFlow(CaptureState())
    private val book: MutableStateFlow<CaptureBook> by lazy { MutableStateFlow(if (hasOldCapture(context)) moved() else vault[BOOK]?.let { json.decodeFromString(CaptureBook.serializer(), it) } ?: CaptureBook()) }

    val state: StateFlow<CaptureState> = current.asStateFlow()

    val page: CaptureBook get() = book.value

    fun begin() {
        scope.launch(Dispatchers.IO) {
            check()
            if (page.next() != null) Jobs.sendCaptures(context)
            if (page.connected && current.value.accessGranted) NotificationListenerService.requestRebind(listener)
        }
    }

    fun check() = current.tryEmit(
        page.run {
            val turnedAway = messages.count { it.rejected != null }
            CaptureState(
                connected,
                needsReconnect || connected && endpoint != address(),
                expiresAt,
                senders,
                packages,
                messages.size - turnedAway,
                turnedAway,
                evicted,
                lastError,
                Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it) == listener },
                context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED,
            )
        },
    )

    suspend fun connect(owner: String, password: String, code: String?) {
        val connection = api.send("POST", "/me/captures/device", given("password" to password, "code" to code).toString()).read(Connection.serializer())
        change { it.copy(endpoint = address(), token = connection.token, expiresAt = connection.expiresAt, owner = owner, needsReconnect = false).retried() }
        Jobs.sendCaptures(context)
    }

    fun disconnect() = change { CaptureBook(senders = it.senders, packages = it.packages) }

    fun belongsTo(userId: String) {
        if (page.connected && page.owner != userId) if (page.owner == null) change { it.copy(owner = userId) } else change { CaptureBook() }
    }

    fun listenTo(senders: List<String>, packages: Set<String>) = change { it.copy(senders = senders, packages = packages) }

    fun retry() {
        change(CaptureBook::retried)
        Jobs.sendCaptures(context)
    }

    fun queue(payloads: List<JsonObject>, seenUntil: Long = page.seenUntil) {
        change { it.queued(payloads).copy(seenUntil = maxOf(it.seenUntil, seenUntil)) }
        Jobs.sendCaptures(context)
    }

    suspend fun readHistory(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var read = 0
        val found = mutableListOf<JsonObject>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(Instant.now().minus(Duration.ofDays(HISTORY_DAYS)).toEpochMilli().toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { texts ->
            while (texts.moveToNext()) {
                read++
                val sender = texts.getString(0)
                val body = texts.getString(1)
                if (sender != null && !body.isNullOrBlank() && page.allows(sender)) found += capturePayload(sender, body, "sms", sender, texts.getLong(2), texts.getLong(3))
            }
        }
        if (found.isNotEmpty()) queue(found)
        read to found.size
    }

    suspend fun send(): Boolean = sending.withLock {
        while (true) {
            val message = page.next() ?: return true
            val (status, error) = try {
                api.client.newCall(
                    Request.Builder()
                        .url(page.endpoint)
                        .header("Authorization", "Bearer ${page.token}")
                        .post(message.payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build(),
                ).reply().status to ""
            } catch (_: IOException) {
                return false
            } catch (refused: ApiException) {
                if (sendAgainLater(refused.status)) return false
                refused.status to refused.message.orEmpty()
            }
            change { it.answered(message, status, error) }
        }
        true
    }

    private fun moved(): CaptureBook = oldCaptureBook(takeOldCapture(context)).also {
        keep(it)
        forgetOldCapture(context)
    }

    private fun address() = "${settings.server}/api/v1/me/captures"

    @Synchronized
    private fun change(edit: (CaptureBook) -> CaptureBook) {
        book.value = edit(book.value)
        keep(book.value)
        check()
    }

    private fun keep(value: CaptureBook) {
        vault[BOOK] = json.encodeToString(CaptureBook.serializer(), value)
    }
}
