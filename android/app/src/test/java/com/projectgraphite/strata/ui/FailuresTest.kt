package com.projectgraphite.strata.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FailuresTest {
    private val failures = Failures()
    private val navigator = Navigator(Place(Tab.Plan)).also { failures.navigator = it }

    @Test
    fun `a failure closes off only the screen it happened on`() {
        assertTrue(failures.isolate(IllegalStateException("Broken date")))
        assertEquals("Broken date", failures.reason(Place(Tab.Plan)))
        assertNull(failures.reason(Place(Tab.Today)))
        assertNull(failures.reason(Place(Tab.Plan, listOf(Route.Goals))))
    }

    @Test
    fun `trying again opens the screen`() {
        failures.isolate(IllegalStateException())
        failures.forget(navigator.place)
        assertNull(failures.reason(navigator.place))
        assertTrue(failures.isolate(IllegalStateException()))
    }

    @Test
    fun `a failure outside the closed off screen ends the app instead of looping`() {
        failures.isolate(IllegalStateException())
        assertFalse(failures.isolate(IllegalStateException()))
    }

    @Test
    fun `the add sheet can fail over a closed off screen`() {
        failures.isolate(IllegalStateException())
        navigator.capture()
        assertTrue(failures.isolate(IllegalStateException()))
    }

    @Test
    fun `nothing is closed off before a screen was shown`() {
        assertFalse(Failures().isolate(IllegalStateException()))
    }
}
