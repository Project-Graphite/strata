package com.projectgraphite.strata.capture

import com.projectgraphite.strata.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OldCaptureTest {
    @Test
    fun `everything the old app kept is carried over`() {
        val book = oldCaptureBook(
            mapOf(
                "endpoint_url" to "https://strata.project-graphite.com/api/v1/me/captures",
                "token" to "strata_abc",
                "token_expires_at" to "2027-02-01T10:00:00.000Z",
                "allowed_chats" to """["CIB"," QNB ",""]""",
                "enabled_packages" to """["com.egyptianbanks.instapay"]""",
                "outbox" to """[{"payload":{"from":"CIB","text":"one"}},{"payload":{"from":"CIB","text":"two"},"rejected":400}]""",
                "queued_count" to 1,
                "rejected_count" to 1,
                "evicted_count" to 3,
                "needs_reconnect" to true,
                "last_error" to "Messages are 1 to 2,000 characters.",
            ),
        )
        assertTrue(book.connected)
        assertEquals("https://strata.project-graphite.com/api/v1/me/captures", book.endpoint)
        assertEquals("2027-02-01T10:00:00.000Z", book.expiresAt)
        assertEquals(listOf("CIB", "QNB"), book.senders)
        assertEquals(setOf("com.egyptianbanks.instapay"), book.packages)
        assertEquals(listOf("one", "two"), book.messages.map { it.payload.text("text") })
        assertEquals(listOf(null, 400), book.messages.map { it.rejected })
        assertEquals(3, book.evicted)
        assertTrue(book.needsReconnect)
        assertEquals("Messages are 1 to 2,000 characters.", book.lastError)
    }

    @Test
    fun `the first unencrypted format kept bare messages`() {
        val book = oldCaptureBook(mapOf("token" to "strata_abc", "outbox" to """[{"from":"CIB","text":"one"}]"""))
        assertEquals("one", book.messages.single().payload.text("text"))
    }

    @Test
    fun `an old app that never connected leaves an empty book`() {
        val book = oldCaptureBook(mapOf("outbox" to "[]", "queued_count" to 0, "rejected_count" to 0))
        assertFalse(book.connected)
        assertTrue(book.messages.isEmpty())
        assertNull(book.expiresAt)
        assertNull(book.lastError)
    }
}
