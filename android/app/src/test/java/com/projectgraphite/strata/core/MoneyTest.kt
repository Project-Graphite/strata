package com.projectgraphite.strata.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun `formats with the digits of the currency`() {
        assertEquals("EGP 1,234.50", Money.format(123_450, "EGP"))
        assertEquals("−JPY 1,234", Money.format(-1_234, "JPY"))
        assertEquals("KWD 1.234", Money.format(1_234, "KWD"))
        assertEquals("EGP 1,235", Money.rounded(123_450, "EGP"))
    }

    @Test
    fun `shortens large amounts`() {
        assertEquals("57.8K", Money.short(5_780_400, "EGP"))
        assertEquals("−1.2M", Money.short(-120_000_000, "EGP"))
        assertEquals("950", Money.short(95_000, "EGP"))
    }

    @Test
    fun `reads what was typed`() {
        assertEquals(125_050L, Money.typed("1,250.50", "EGP"))
        assertEquals(120L, Money.typed("120", "JPY"))
        assertEquals(-5_000L, Money.typed("-50", "EGP"))
        assertNull(Money.typed("", "EGP"))
        assertNull(Money.typed("abc", "EGP"))
        assertEquals("1250.5", Money.editable(125_050, "EGP"))
    }
}
