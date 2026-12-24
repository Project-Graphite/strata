package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.json
import org.junit.Assert.assertEquals
import org.junit.Test

private const val FOLLOWED = """{"kind":"external","itemId":"e1","spaceId":null,"title":"Stand-up","allDay":false,"start":"2026-12-24T08:00:00.000Z","end":"2026-12-24T08:15:00.000Z","location":null,"calendar":"Work","calendarId":"c1","uid":"u1"}"""

class AgendaReplyTest {
    @Test
    fun `an event from a followed calendar is read from the agenda and from home`() {
        val agenda = json.decodeFromString(Resources.agenda("2026-12-24", "2026-12-31").serializer, "[$FOLLOWED]").single()
        val next = json.decodeFromString(Resources.home.serializer, """{"nextEvent":$FOLLOWED,"dueToday":0,"safeToSpend":null,"toReview":0,"payments":{"missed":0,"upcoming":0},"invitations":0,"unread":0}""").nextEvent
        assertEquals(agenda, next)
        assertEquals("Work", agenda.calendar)
    }
}
