package com.projectgraphite.strata.capture

import android.app.job.JobScheduler
import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.projectgraphite.strata.core.json
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val PLAIN = "strata_capture"
private const val SEALED = "strata_capture_secure"

fun oldCaptureBook(stored: Map<String, *>): CaptureBook {
    fun text(key: String) = (stored[key] as? String)?.trim().orEmpty()
    fun list(key: String) = text(key).takeIf(String::isNotEmpty)?.let { json.parseToJsonElement(it) as JsonArray }.orEmpty()
    fun words(key: String) = list(key).mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.ifEmpty { null } }
    return CaptureBook(
        endpoint = text("endpoint_url"),
        token = text("token"),
        expiresAt = text("token_expires_at").ifEmpty { null },
        senders = words("allowed_chats"),
        packages = words("enabled_packages").toSet(),
        messages = list("outbox").filterIsInstance<JsonObject>().map { item ->
            QueuedMessage(item["payload"] as? JsonObject ?: item, (item["rejected"] as? JsonPrimitive)?.intOrNull)
        },
        evicted = stored["evicted_count"] as? Int ?: 0,
        needsReconnect = stored["needs_reconnect"] as? Boolean ?: false,
        lastError = text("last_error").ifEmpty { null },
    )
}

fun hasOldCapture(context: Context): Boolean = listOf(SEALED, PLAIN).any { File(context.dataDir, "shared_prefs/$it.xml").exists() }

@Suppress("DEPRECATION")
fun takeOldCapture(context: Context): Map<String, *> {
    val plain = context.getSharedPreferences(PLAIN, Context.MODE_PRIVATE).all
    val sealed = try {
        EncryptedSharedPreferences.create(
            context,
            SEALED,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        ).all
    } catch (_: GeneralSecurityException) {
        emptyMap<String, Any>()
    } catch (_: IOException) {
        emptyMap<String, Any>()
    } catch (_: SecurityException) {
        emptyMap<String, Any>()
    }
    return plain + sealed
}

fun forgetOldCapture(context: Context) {
    context.deleteSharedPreferences(SEALED)
    context.deleteSharedPreferences(PLAIN)
    KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
    context.getSystemService(JobScheduler::class.java).run { allPendingJobs.filter { it.service.className.startsWith("androidx.work") }.forEach { cancel(it.id) } }
    context.noBackupFilesDir.listFiles { file -> file.name.startsWith("androidx.work") }?.forEach(File::delete)
}
