package com.projectgraphite.strata.ui.plan

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.CalendarEvent
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.linked
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.map
import com.projectgraphite.strata.ui.watch
import java.time.LocalDate

@Composable
fun CalendarEventScreen(entry: AgendaEntry) {
    val context = LocalContext.current
    val view by watch(Resources.calendarEvent(entry))
    Detail("Event") {
        item("title") { Words(entry.title, Type.title, Modifier.padding(horizontal = Gutter + 4.dp, vertical = 10.dp)) }
        loaded(if (view.error == null) view else view.copy(data = CalendarEvent())) { event ->
            event.meetingUrl?.let { url -> item("join") { PrimaryButton("Join the call", { context.browse(url) }, Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp), icon = Icons.video) } }
            item("facts") {
                Panel(padding = PaddingValues(0.dp)) {
                    Divided(
                        listOfNotNull(
                            { Setting("When", entry.period(), Icons.clock) },
                            repeatLabel(event.repeatRule)?.let { { Setting("Repeat", it, Icons.repeat) } },
                            event.organizer?.let { { Setting("Organiser", it, Icons.person) } },
                            { Setting("Calendar", entry.calendar, Icons.calendar) },
                        ),
                    )
                }
            }
            if (!entry.location.isNullOrBlank()) item("where") {
                Heading("Place", action = "Map".takeIf { "://" !in entry.location }) { context.map(entry.location) }
                Panel { Text(entry.location.linked(), style = Type.body) }
            }
            if (event.description.isNotBlank()) item("about") {
                Heading("Notes")
                Panel { Text(event.description.linked(), style = Type.body) }
            }
            view.error?.let { error -> item("error") { Words(error, Type.small, Modifier.padding(horizontal = Gutter + 4.dp, vertical = 14.dp)) } }
        }
    }
}

fun AgendaEntry.period(today: LocalDate = Days.today()): String {
    val from = Days.local(start)
    val until = end?.let(Days::local) ?: from
    val first = Days.label(from.toLocalDate(), today)
    val last = Days.label(until.toLocalDate(), today)
    return when {
        allDay -> if (first == last) "$first, all day" else "$first to $last"
        until == from -> "$first, ${Days.clock(from.toLocalTime())}"
        first == last -> "$first, ${Days.clock(from.toLocalTime())} to ${Days.clock(until.toLocalTime())}"
        else -> "$first ${Days.clock(from.toLocalTime())} to $last ${Days.clock(until.toLocalTime())}"
    }
}
