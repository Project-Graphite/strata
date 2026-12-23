package com.projectgraphite.strata.capture

import com.projectgraphite.strata.core.given
import com.projectgraphite.strata.core.localId
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

const val MAX_WAITING = 2_000
private const val DEDUPE_MILLIS = 60_000L
private const val REMEMBERED = 100
private val separators = Regex("[\\s\\-_.]+")

@Serializable
data class QueuedMessage(val payload: JsonObject, val rejected: Int? = null, val id: String = localId())

@Serializable
data class CaptureBook(
    val endpoint: String = "",
    val token: String = "",
    val expiresAt: String? = null,
    val owner: String? = null,
    val senders: List<String> = emptyList(),
    val packages: Set<String> = emptySet(),
    val messages: List<QueuedMessage> = emptyList(),
    val evicted: Int = 0,
    val needsReconnect: Boolean = false,
    val lastError: String? = null,
    val seenUntil: Long = 0,
) {
    val connected get() = token.isNotEmpty()

    fun allows(sender: String): Boolean = squashed(sender).let { wanted -> wanted.isNotEmpty() && senders.any { squashed(it) == wanted } }

    fun next(): QueuedMessage? = messages.firstOrNull { it.rejected == null }.takeIf { connected && !needsReconnect }

    fun queued(payloads: List<JsonObject>): CaptureBook = (messages + payloads.map { QueuedMessage(it) }).let { all ->
        copy(messages = all.takeLast(MAX_WAITING), evicted = evicted + (all.size - MAX_WAITING).coerceAtLeast(0))
    }

    fun answered(message: QueuedMessage, status: Int, error: String): CaptureBook = when (status) {
        in 200..299 -> copy(messages = messages.filter { it.id != message.id })
        401, 403 -> copy(needsReconnect = true)
        else -> copy(messages = messages.map { if (it.id == message.id) it.copy(rejected = status) else it }, lastError = error)
    }

    fun retried(): CaptureBook = copy(messages = messages.map { it.copy(rejected = null) }, lastError = null)
}

fun squashed(sender: String): String = sender.trim().lowercase(Locale.ROOT).replace(separators, "")

fun sendAgainLater(status: Int): Boolean = status == 408 || status == 429 || status >= 500

fun capturePayload(from: String, text: String, app: String, chat: String, receivedAt: Long, sentAt: Long = 0): JsonObject = given(
    "from" to from.trim().take(60),
    "text" to text.trim().take(2_000),
    "receivedStamp" to (if (receivedAt > 0) receivedAt else System.currentTimeMillis()).toString(),
    "sentStamp" to sentAt.takeIf { it > 0 }?.toString(),
    "app" to app,
    "chat" to chat.take(60).ifEmpty { null },
)

class RecentMessages {
    private val seen = object : LinkedHashMap<String, Long>(64, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Long>) = size > REMEMBERED
    }

    @Synchronized
    fun isNew(signature: String, now: Long): Boolean {
        if (seen[signature]?.let { now - it < DEDUPE_MILLIS } == true) return false
        seen[signature] = now
        return true
    }
}
