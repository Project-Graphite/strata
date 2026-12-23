package com.projectgraphite.strata.capture

import com.projectgraphite.strata.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureBookTest {
    private val book = CaptureBook(endpoint = "https://example.test/api/v1/me/captures", token = "token", senders = listOf("CIB Egypt", "Q-N.B"))

    private fun message(text: String) = capturePayload("CIB", text, "sms", "CIB", 1_760_000_000_000)

    @Test
    fun `senders match whatever their case, spaces and punctuation`() {
        assertTrue(book.allows("cib-egypt"))
        assertTrue(book.allows(" CIB_EGYPT "))
        assertTrue(book.allows("qnb"))
        assertFalse(book.allows("CIB"))
        assertFalse(book.allows(" - "))
        assertFalse(book.copy(senders = listOf("--")).allows("-"))
    }

    @Test
    fun `a payload keeps the lengths the server accepts`() {
        val payload = capturePayload(" ${"s".repeat(80)} ", " ${"t".repeat(2_500)} ", "com.bank", "c".repeat(90), 1_760_000_000_000, 1_759_999_999_000)
        assertEquals(60, payload.text("from")!!.length)
        assertEquals(2_000, payload.text("text")!!.length)
        assertEquals(60, payload.text("chat")!!.length)
        assertEquals("1760000000000", payload.text("receivedStamp"))
        assertEquals("1759999999000", payload.text("sentStamp"))
        assertNull(capturePayload("CIB", "text", "sms", "", 1).text("chat"))
        assertNull(message("text").text("sentStamp"))
    }

    @Test
    fun `the oldest messages go first when too many wait, and they are counted`() {
        val full = book.queued((1..MAX_WAITING).map { message("$it") })
        assertEquals(0, full.evicted)
        val over = full.queued(listOf(message("new"), message("newer")))
        assertEquals(MAX_WAITING, over.messages.size)
        assertEquals(2, over.evicted)
        assertEquals("3", over.messages.first().payload.text("text"))
        assertEquals("newer", over.messages.last().payload.text("text"))
    }

    @Test
    fun `an accepted message leaves the queue`() {
        val waiting = book.queued(listOf(message("one"), message("two")))
        assertEquals(listOf("two"), waiting.answered(waiting.next()!!, 200, "").messages.map { it.payload.text("text") })
    }

    @Test
    fun `a revoked token keeps every message and stops sending`() {
        listOf(401, 403).forEach { status ->
            val waiting = book.queued(listOf(message("one")))
            val stopped = waiting.answered(waiting.next()!!, status, "No")
            assertTrue(stopped.needsReconnect)
            assertEquals(1, stopped.messages.size)
            assertNull(stopped.next())
        }
    }

    @Test
    fun `a refused message is set aside, the rest go on, and a retry brings it back`() {
        val waiting = book.queued(listOf(message("bad"), message("good")))
        val refused = waiting.answered(waiting.next()!!, 400, "Too long")
        assertEquals("good", refused.next()!!.payload.text("text"))
        assertEquals("Too long", refused.lastError)
        assertEquals("bad", refused.retried().next()!!.payload.text("text"))
        assertNull(refused.retried().lastError)
    }

    @Test
    fun `only answers that can change are tried again later`() {
        listOf(408, 429, 500, 503).forEach { assertTrue("$it", sendAgainLater(it)) }
        listOf(200, 400, 401, 403, 404, 422).forEach { assertFalse("$it", sendAgainLater(it)) }
    }

    @Test
    fun `nothing is sent before the phone is connected`() {
        assertNull(CaptureBook().queued(listOf(message("one"))).next())
    }

    @Test
    fun `the same message within a minute counts once`() {
        val recent = RecentMessages()
        assertTrue(recent.isNew("a", 0))
        assertFalse(recent.isNew("a", 59_999))
        assertTrue(recent.isNew("b", 59_999))
        assertTrue(recent.isNew("a", 60_000))
    }
}
