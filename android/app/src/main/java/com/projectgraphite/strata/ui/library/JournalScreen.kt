package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.LibraryResources
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.createJournalPage
import com.projectgraphite.strata.ui.AgendaRow
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.TaskRow
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MonthBar
import com.projectgraphite.strata.ui.design.MonthGrid
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.open
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun JournalScreen(day: String?) {
    val navigator = LocalNavigator.current
    val today = Days.today()
    var picked by rememberSaveable { mutableStateOf(day ?: today.toString()) }
    var shown by rememberSaveable { mutableStateOf(picked.take(7)) }
    val month = YearMonth.parse(shown)
    val chosen = LocalDate.parse(picked)
    val days = data(if (month.year == today.year) Resources.journal else LibraryResources.journal(month.year))?.days.orEmpty().associateBy { it.day }
    val summary = data(Resources.day(picked))
    val mood = if (chosen.year == month.year) days[picked]?.mood else summary?.mood
    val pageId = summary?.page?.id ?: days[picked]?.noteId
    fun pick(date: LocalDate) {
        picked = date.toString()
        shown = picked.take(7)
    }
    Detail("Journal", { if (chosen != today || month != YearMonth.from(today)) TextAction("Today", { pick(today) }) }) {
        item("month") {
            Column(Modifier.padding(horizontal = Gutter)) {
                MonthBar(month, { if (it <= YearMonth.from(today)) shown = it.toString() })
                MonthGrid(month, chosen, mark = { date -> days[date.toString()]?.let { entry -> listOfNotNull(entry.mood?.let(::moodColor), Tone.soft.takeIf { entry.noteId != null }) }.orEmpty() }) { if (it <= today) pick(it) }
            }
        }
        item("day") {
            Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Words(if (chosen == today) "Today, ${Days.full(chosen).substringAfter(", ")}" else Days.full(chosen), Type.heading, Modifier.padding(horizontal = Gutter + 4.dp))
                Box(Modifier.padding(horizontal = Gutter)) { MoodPicker(mood) { core.act.mood(chosen, it) } }
                Panel(onClick = { navigator.open(Route.Note(pageId ?: core.act.createJournalPage(chosen))) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Icons.journal, tint = Tone.of("purple"), size = 20.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Words(if (pageId == null) "Write about this day" else "Open this day's page", Type.strong, lines = 1)
                            summary?.page?.preview?.takeIf(String::isNotBlank)?.let { Words(it.trim(), Type.small, lines = 4) }
                        }
                        Glyph(if (pageId == null) Icons.plus else Icons.chevron, tint = Tone.faint, size = 18.dp)
                    }
                }
            }
        }
        if (summary != null) {
            val agenda = summary.agenda.filter { it.kind != "task" }
            if (agenda.isNotEmpty()) {
                item("agenda-heading") { Heading("On the agenda") }
                panelItems(agenda, { "agenda-${it.kind}-${it.itemId}-${it.start}" }) { entry -> AgendaRow(entry) { navigator.open(entry) } }
            }
            if (summary.tasks.isNotEmpty()) {
                item("tasks-heading") { Heading("Done") }
                panelItems(summary.tasks, { it.id }) { TaskRow(it.copy(status = "done"), showDate = false) }
            }
            if (summary.habits.isNotEmpty()) {
                item("habits-heading") { Heading("Habits") }
                panelItems(summary.habits, { it.id }) { habit -> Line(habit.name, leading = { Glyph(Icons.check, "Done", tint = Tone.live, size = 20.dp) }) }
            }
            if (summary.transactions.isNotEmpty()) {
                item("money-heading") { Heading("Spending") }
                panelItems(summary.transactions, { it.id }) { spent ->
                    val received = spent.direction == "received" || spent.direction == "refund"
                    Line(spent.title, trailing = { Words("${if (received) "+" else ""}${Money.plain(spent.amountMinor, spent.currency)} ${spent.currency}", Type.number, color = if (received) Tone.live else Tone.ink, lines = 1) }) { navigator.open(Route.Transaction(spent.id)) }
                }
            }
        }
    }
}
