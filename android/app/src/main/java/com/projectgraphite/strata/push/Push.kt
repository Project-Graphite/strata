package com.projectgraphite.strata.push

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Api
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Settings
import com.projectgraphite.strata.core.Vault
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.system.Jobs
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement

private const val GOOGLE = "com.google.android.gms"
private const val SUBTYPE = "wp:"
private const val KEYS = "push_keys"
private const val ENDPOINT = "push_endpoint"
private const val CHANNEL = "push_channel"
private const val SAVED_AT = "push_saved_at"
private const val KINDS = "push_kinds"
private const val SEEN = "push_seen"
private const val RENEW_DAYS = 7L

enum class PushRoute { Instant, Polling }

@Serializable
class PushMessage(val kind: String = "", val title: String, val link: String = "/inbox", val body: String? = null)

class Push(private val context: Context, private val api: Api, private val settings: Settings, private val vault: Vault) {
    private val current = MutableStateFlow(if (settings.text(ENDPOINT) == null) PushRoute.Polling else PushRoute.Instant)

    val route: StateFlow<PushRoute> = current.asStateFlow()
    val registered get() = settings.text(ENDPOINT) != null
    val kinds: Set<String> get() = settings.text(KINDS)?.split(',')?.filter(String::isNotEmpty)?.toSet() ?: allKinds

    suspend fun begin() {
        if (registered && settings.text(SAVED_AT)?.let { Duration.between(Instant.parse(it), Instant.now()).toDays() < RENEW_DAYS } == true) return
        try {
            context.packageManager.getPackageInfo(GOOGLE, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return
        }
        val key = api.send("GET", "/push/key").read(JsonElement.serializer()).text("publicKey") ?: return
        val channel = settings.text(CHANNEL) ?: UUID.randomUUID().toString().also { settings.keep(CHANNEL, it) }
        context.sendBroadcast(
            Intent("com.google.iid.TOKEN_REQUEST").setPackage(GOOGLE)
                .putExtra("scope", "GCM")
                .putExtra("sender", key)
                .putExtra("subscription", key)
                .putExtra("X-subscription", key)
                .putExtra("subtype", SUBTYPE + channel)
                .putExtra("X-subtype", SUBTYPE + channel)
                .putExtra("kid", "0:$channel")
                .putExtra("app", PendingIntent.getBroadcast(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)),
        )
    }

    suspend fun registered(registration: String) {
        val parts = registration.split(':', limit = 3)
        if (parts.size == 3 && parts[1] == settings.text(CHANNEL) && settings.signedIn) save("https://fcm.googleapis.com/fcm/send/${parts[2]}", kinds)
    }

    suspend fun choose(kinds: Set<String>) {
        settings.text(ENDPOINT)?.let { save(it, kinds) }
        settings.keep(KINDS, kinds.joinToString(","))
    }

    private suspend fun save(endpoint: String, kinds: Set<String>) {
        val keys = keys()
        api.send("PUT", "/me/push-subscriptions", fields("endpoint" to endpoint, "keys" to fields("p256dh" to keys.p256dh, "auth" to keys.auth), "kinds" to kinds).toString())
        settings.keep(ENDPOINT, endpoint)
        settings.keep(SAVED_AT, Instant.now().toString())
        current.value = PushRoute.Instant
        Jobs.keepRunning(context)
    }

    suspend fun end() {
        try {
            settings.text(ENDPOINT)?.let { api.send("DELETE", "/me/push-subscriptions", fields("endpoint" to it).toString()) }
        } catch (_: IOException) {
            return
        } catch (_: ApiException) {
            return
        } finally {
            forget()
        }
    }

    fun forget() {
        listOf(ENDPOINT, SAVED_AT, KINDS, SEEN).forEach { settings.keep(it, null) }
        vault[KEYS] = null
        current.value = PushRoute.Polling
        Alerts.clear(context)
    }

    fun receive(message: ByteArray) {
        if (!settings.signedIn) return
        val opened = try {
            keys().open(message)
        } catch (_: GeneralSecurityException) {
            settings.keep(ENDPOINT, null)
            current.value = PushRoute.Polling
            return Jobs.catchUp(context)
        }
        try {
            Alerts.show(context, json.decodeFromString(PushMessage.serializer(), opened.decodeToString()))
        } catch (_: SerializationException) {
            return Jobs.catchUp(context)
        }
        if (!core.visible.value) Jobs.catchUp(context)
    }

    suspend fun catchUp() {
        val inbox = core.store.cached(Resources.inbox)?.results.orEmpty()
        val newest = inbox.maxOfOrNull { it.createdAt } ?: return
        val seen = settings.text(SEEN)
        settings.keep(SEEN, newest)
        if (registered || seen == null) return
        inbox.filter { !it.read && it.createdAt > seen && it.kind in kinds }.sortedBy { it.createdAt }.forEach { Alerts.show(context, PushMessage(it.kind, it.title, it.link ?: "/inbox", it.body)) }
    }

    @Synchronized
    private fun keys(): PushKeys = vault[KEYS]?.let { json.decodeFromString(PushKeys.serializer(), it) } ?: PushKeys.create().also { vault[KEYS] = json.encodeToString(PushKeys.serializer(), it) }

    companion object {
        val allKinds: Set<String> = alertGroups.flatMap { group -> group.kinds.map { it.first } }.toSet()
    }
}

class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "com.google.android.c2dm.intent.REGISTRATION" -> intent.getStringExtra("registration_id")?.let { registration ->
                val waiting = goAsync()
                core.scope.launch {
                    try {
                        core.push.registered(registration)
                    } catch (_: IOException) {
                        Jobs.catchUp(context)
                    } catch (_: ApiException) {
                        Jobs.keepRunning(context)
                    } finally {
                        waiting.finish()
                    }
                }
            }
            "com.google.android.c2dm.intent.RECEIVE" -> if (intent.getStringExtra("subtype").orEmpty().startsWith(SUBTYPE)) intent.getByteArrayExtra("rawData")?.let(core.push::receive)
        }
    }
}
