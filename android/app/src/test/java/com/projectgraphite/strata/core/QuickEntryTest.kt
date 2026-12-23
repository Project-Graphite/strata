package com.projectgraphite.strata.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickEntryTest {
    private val now = LocalDateTime.of(2026, 12, 23, 14, 0)
    private val today = now.toLocalDate()

    private fun read(text: String, tags: List<String> = emptyList()) = readQuickEntry(text, now, "EGP", setOf("EGP", "USD"), tags)

    @Test
    fun `a sentence with a day and a time is a task`() = assertEquals(QuickEntry(EntryKind.Task, "Call the bank", today.plusDays(1), LocalTime.of(17, 0)), read("Call the bank tomorrow 5pm"))

    @Test
    fun `a time alone means the next time it comes`() {
        assertEquals(today, read("Gym 18:30").day)
        assertEquals(today.plusDays(1), read("Gym 9am").day)
    }

    @Test
    fun `a time range is an event`() = assertEquals(QuickEntry(EntryKind.Event, "Dinner with Sara", LocalDate.of(2026, 12, 25), LocalTime.of(20, 0), LocalTime.of(22, 0)), read("Dinner with Sara Friday 8pm-10pm"))

    @Test
    fun `a name with an amount is spending`() = assertEquals(QuickEntry(EntryKind.Expense, "Lunch", amountMinor = 12_000, currency = "EGP"), read("Lunch 120"))

    @Test
    fun `an amount can carry a currency, thousands and cents`() {
        assertEquals(1_250_050L to "USD", read("Laptop $12,500.50").run { amountMinor to currency })
        assertEquals(4_500L to "USD", read("45usd domain").run { amountMinor to currency })
    }

    @Test
    fun `money that comes in is received`() {
        assertEquals(true, read("Salary 45,000").received)
        assertEquals(true, read("Sara +300").received)
    }

    @Test
    fun `yesterday works for spending`() = assertEquals(today.minusDays(1), read("Uber 85 yesterday").day)

    @Test
    fun `priority and known labels are taken out of the title`() {
        val entry = read("Send the invoice !3 #work", listOf("work"))
        assertEquals("Send the invoice", entry.title)
        assertEquals(3, entry.priority)
        assertEquals(listOf("work"), entry.tags)
    }

    @Test
    fun `a link is a bookmark and keeps its title`() {
        val entry = read("Compose docs https://developer.android.com/compose")
        assertEquals(EntryKind.Bookmark, entry.kind)
        assertEquals("Compose docs", entry.title)
        assertEquals("https://developer.android.com/compose", entry.url)
    }

    @Test
    fun `several lines are a note`() = assertEquals(EntryKind.Note, read("Ideas\n- one\n- two").kind)

    @Test
    fun `ordinary text stays a task without a date`() {
        val entry = read("Buy milk")
        assertEquals(EntryKind.Task, entry.kind)
        assertNull(entry.day)
    }
}
