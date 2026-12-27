package com.projectgraphite.strata.ui

import androidx.compose.ui.text.LinkAnnotation
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.CalendarEvent
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.plan.period
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class OpenEntryTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val meeting = AgendaEntry("external", "e1", title = "Stand-up", start = "2026-12-24T08:00:00.000Z", end = "2026-12-24T08:15:00.000Z", calendar = "Work", calendarId = "c1", uid = "u1@google.com")

    @Before
    fun zone() {
        Days.zone = ZoneOffset.UTC
        Days.twelveHour = false
    }

    @Test
    fun `a meeting from a followed calendar opens its own details, also after the app was closed`() {
        val navigator = Navigator()
        navigator.open(meeting)
        assertEquals(listOf(Route.CalendarEvent(meeting)), navigator.place.stack)
        assertEquals(navigator.place, json.decodeFromString(Place.serializer(), json.encodeToString(Place.serializer(), navigator.place)))
    }

    @Test
    fun `the link of the call is read from the followed calendar`() {
        val reply = """{"uid":"u1@google.com","title":"Stand-up","startsOn":"2026-12-01","startTime":"08:00","endsOn":"2026-12-01","endTime":"08:15","timeZone":"Etc/UTC","repeatRule":"FREQ=DAILY","location":null,"description":"Bring notes","meetingUrl":"https://meet.google.com/abc-defg-hij","organizer":"Sam Lee (sam@example.com)","calendar":{"id":"c1","name":"Work","host":"calendar.google.com"}}"""
        assertEquals(CalendarEvent("FREQ=DAILY", "https://meet.google.com/abc-defg-hij", "Bring notes", "Sam Lee (sam@example.com)"), json.decodeFromString(Resources.calendarEvent(meeting).serializer, reply))
    }

    @Test
    fun `a renewal opens that subscription and a due payment opens the recurring list`() {
        val navigator = Navigator()
        navigator.open(AgendaEntry("renewal", "s1", title = "Netflix", allDay = true, start = "2026-12-24"))
        navigator.open(AgendaEntry("payment", "p1", title = "Phone", allDay = true, start = "2026-12-24"))
        assertEquals(listOf(Route.Subscription("s1"), Route.Recurring), navigator.place.stack)
    }

    @Test
    fun `the time of a meeting names the day that was opened`() {
        assertEquals("Tomorrow, 8:00 to 8:15", meeting.period(today))
        assertEquals("Tomorrow, 8:00", meeting.copy(end = meeting.start).period(today))
        assertEquals("Tomorrow 8:00 to Fri 1:00", meeting.copy(end = "2026-12-25T01:00:00.000Z").period(today))
        assertEquals("Today, all day", meeting.copy(allDay = true, start = "2026-12-23", end = "2026-12-23").period(today))
        assertEquals("Today to Fri", meeting.copy(allDay = true, start = "2026-12-23", end = "2026-12-25").period(today))
    }

    @Test
    fun `an address in the notes can be opened`() {
        val notes = "Join<https://example.webex.com/meet/sam>, or see (https://example.com/notes).".linked()
        val links = notes.getLinkAnnotations(0, notes.length)
        assertEquals(listOf("https://example.webex.com/meet/sam", "https://example.com/notes"), links.map { (it.item as LinkAnnotation.Url).url })
        assertEquals(links.map { (it.item as LinkAnnotation.Url).url }, links.map { notes.text.substring(it.start, it.end) })
    }
}
