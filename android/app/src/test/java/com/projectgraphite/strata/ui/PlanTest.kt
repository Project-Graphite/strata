package com.projectgraphite.strata.ui

import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.ui.plan.plannedDays
import com.projectgraphite.strata.ui.plan.taskGroups
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class PlanTest {
    private val today = LocalDate.of(2026, 12, 23)

    @Before
    fun zone() {
        Days.zone = ZoneOffset.UTC
    }

    @Test
    fun `tasks fall into the group of their date`() {
        val tasks = listOf("2026-12-22", "2026-12-23", "2026-12-24", "2026-12-30", "2026-12-31", null).mapIndexed { index, day -> Task("$index", title = "Task $index", dueDate = day) }
        assertEquals(listOf("Overdue" to listOf("0"), "Today" to listOf("1"), "Tomorrow" to listOf("2"), "Next seven days" to listOf("3"), "Later" to listOf("4"), "No date" to listOf("5")), taskGroups(tasks, today).map { (name, group) -> name to group.map(Task::id) })
    }

    @Test
    fun `a subtask without a date stays under its parent`() = assertEquals(emptyList<Any>(), taskGroups(listOf(Task("1", title = "Child", parentId = "0")), today))

    @Test
    fun `an event over several days shows on each of them`() {
        val days = plannedDays(listOf(AgendaEntry("event", "trip", title = "Trip", allDay = true, start = "2026-12-24", end = "2026-12-26")), setOf(today))
        assertEquals(listOf(23, 24, 25, 26), days.map { it.day.dayOfMonth })
        assertEquals(emptyList<AgendaEntry>(), days.first().entries)
    }

    @Test
    fun `an event that ends at midnight stays on its own day`() {
        val days = plannedDays(listOf(AgendaEntry("event", "party", title = "Party", start = "2026-12-23T20:00:00Z", end = "2026-12-24T00:00:00Z")), setOf(today))
        assertEquals(listOf(today), days.map { it.day })
    }

    @Test
    fun `whole day entries come first`() {
        val days = plannedDays(listOf(AgendaEntry("event", "early", title = "Early", start = "2026-12-23T06:00:00Z"), AgendaEntry("birthday", "sara", title = "Sara", allDay = true, start = "2026-12-23")), setOf(today))
        assertEquals(listOf("sara", "early"), days.single().entries.map { it.itemId })
    }
}
