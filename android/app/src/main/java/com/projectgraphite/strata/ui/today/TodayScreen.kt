package com.projectgraphite.strata.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.Invitation
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.SpendingMonth
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.ui.AgendaRow
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.RootHeader
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.Scrolling
import com.projectgraphite.strata.ui.Tab
import com.projectgraphite.strata.ui.TaskRow
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Gap
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Meter
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Skeleton
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.library.HabitStrip
import com.projectgraphite.strata.ui.library.MoodPicker
import com.projectgraphite.strata.ui.money.CaptureCard
import com.projectgraphite.strata.ui.open
import com.projectgraphite.strata.ui.settings.CaptureNotice
import com.projectgraphite.strata.ui.settings.UpdateNotice
import com.projectgraphite.strata.ui.watch
import java.time.LocalDateTime
import kotlinx.coroutines.delay

private const val CAPTURES_SHOWN = 2
private const val OVERDUE_SHOWN = 4

@Composable
fun TodayScreen() {
    val navigator = LocalNavigator.current
    val now by ticking()
    val today = now.toLocalDate()
    var allOverdue by rememberSaveable { mutableStateOf(false) }
    val tasks by watch(Resources.today)
    val agenda = data(core.act.nextWeek())
    val home = data(Resources.home)
    val captures = data(Resources.captures).orEmpty()
    val habits = data(Resources.habits).orEmpty()
    val month = data(Resources.month())
    val invitations = if ((home?.invitations ?: 0) > 0) data(Resources.invitations).orEmpty() else emptyList()
    val plans = agenda.orEmpty().filter { it.kind != "task" }
    val dayPlans = plans.filter { Days.local(it.start).toLocalDate() <= today && it.ends() >= today && (it.allDay || (it.end?.let(Days::local) ?: Days.local(it.start).plusHours(1)) > now) }
    val next = dayPlans.firstOrNull { it.kind == "event" && !it.allDay } ?: plans.firstOrNull { it.kind == "event" && !it.allDay && Days.local(it.start) > now }
    val (overdue, due) = tasks.data.orEmpty().partition { it.dueDate != null && Days.day(it.dueDate) < today }

    Column {
        RootHeader("Today", Days.full(today))
        Scrolling(root = true) {
            item("notice") {
                UpdateNotice()
                CaptureNotice()
            }
            if (next != null) item("next") { NextEvent(next, now) }
            val rest = dayPlans.filter { it != next }
            if (rest.isNotEmpty()) {
                item("plans-gap") { Gap(8.dp) }
                panelItems(rest, { "plan:${it.kind}:${it.itemId}:${it.start}" }) { entry -> AgendaRow(entry) { navigator.open(entry) } }
            }
            invitations.forEach { invitation -> item("invitation:${invitation.id}") { InvitationCard(invitation) } }
            if (captures.isNotEmpty()) {
                item("captures") { Heading("To confirm", action = if (captures.size > CAPTURES_SHOWN) "All ${captures.size}" else null) { navigator.open(Route.Captures) } }
                captures.take(CAPTURES_SHOWN).forEach { capture ->
                    item("capture:${capture.id}") {
                        CaptureCard(capture, Modifier.animateItem())
                        Gap(8.dp)
                    }
                }
            }
            if (overdue.any { !it.done }) {
                item("overdue") { Heading("Overdue", action = "Move to today") { overdue.filter { !it.done }.forEach { core.act.updateTask(it, fields("dueDate" to today.toString())) { task -> task.copy(dueDate = today.toString()) } } } }
                panelItems(if (allOverdue) overdue else overdue.take(OVERDUE_SHOWN), Task::id) { TaskRow(it) }
                if (!allOverdue && overdue.size > OVERDUE_SHOWN) item("overdue-more") { TextAction("Show ${overdue.size - OVERDUE_SHOWN} more", { allOverdue = true }, Modifier.padding(start = Gutter - 4.dp, top = 4.dp), color = Tone.muted) }
            }
            item("due") { Heading("Tasks", action = "All tasks") { navigator.show(Tab.Plan) } }
            when {
                due.isNotEmpty() -> panelItems(due, Task::id) { TaskRow(it, showDate = false) }
                tasks.data == null && tasks.error == null -> item("tasks-loading") { Skeleton(4) }
                else -> item("tasks-empty") {
                    Panel(padding = PaddingValues(horizontal = 16.dp, vertical = 18.dp), onClick = { navigator.capture("", kind = "Task") }) { Words(tasks.error ?: if (overdue.isEmpty()) "Nothing due today. Tap to add a task." else "Nothing else due today.", Type.body, color = Tone.muted) }
                }
            }
            if (month != null) item("money") {
                Heading("Money")
                MonthCard(month) { navigator.show(Tab.Money) }
            }
            if (habits.isNotEmpty()) item("habits") {
                Heading("Habits", action = "All") { navigator.open(Route.Habits) }
                HabitStrip(habits)
            }
            item("mood") {
                Heading("How is today going?", action = "Journal") { navigator.open(Route.Journal()) }
                Box(Modifier.padding(horizontal = Gutter)) { MoodPicker(data(Resources.journal)?.days?.find { it.day == today.toString() }?.mood) { core.act.mood(today, it) } }
            }
        }
    }
}

private fun AgendaEntry.ends() = (end ?: start).let { Days.local(it).toLocalDate() }

@Composable
private fun ticking() = remember { mutableStateOf(Days.now().toLocalDateTime()) }.also { state ->
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            state.value = Days.now().toLocalDateTime()
        }
    }
}

@Composable
private fun NextEvent(event: AgendaEntry, now: LocalDateTime) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val start = Days.local(event.start)
    val running = start <= now
    val details = if (event.calendar == null) data(Resources.event(event.itemId)) else null
    Panel(onClick = { navigator.open(event) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Words(
                when {
                    running -> "Now, until ${Days.clock((event.end?.let(Days::local) ?: start.plusHours(1)).toLocalTime())}"
                    start < now.plusHours(12) -> "${Days.clock(start.toLocalTime())} · ${Days.until(start, now)}"
                    else -> "${Days.label(start.toLocalDate())} ${Days.clock(start.toLocalTime())}"
                },
                Type.label,
                Modifier.weight(1f),
                color = if (running) Tone.live else Tone.kind("event"),
            )
            Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp)
        }
        Words(event.title, Type.heading, Modifier.padding(top = 4.dp), lines = 2)
        if (!event.location.isNullOrBlank()) Words(event.location, Type.small, Modifier.padding(top = 4.dp), lines = 1)
        details?.meetingUrl?.takeIf { start.minusMinutes(15) <= now }?.let { PrimaryButton("Join", { context.browse(it) }, Modifier.fillMaxWidth().padding(top = 12.dp), icon = Icons.video) }
    }
}

@Composable
fun MonthCard(month: SpendingMonth, onClick: () -> Unit) = Panel(onClick = onClick) {
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Words(if (month.safeDailyMinor != null) "Safe to spend a day" else "Spent this month", Type.small)
            MoneyText(month.safeDailyMinor ?: month.spentMinor, month.currency, Type.title, Modifier.padding(top = 2.dp), color = if ((month.safeDailyMinor ?: 0) < 0) Tone.danger else Tone.ink)
        }
        if (month.budgetMinor != null) Words("${Money.short(month.spentMinor, month.currency)} of ${Money.short(month.budgetMinor + month.carriedMinor, month.currency)}", Type.small)
    }
    if (month.budgetMinor != null && month.budgetMinor > 0) {
        val spent = month.spentMinor.toFloat() / (month.budgetMinor + month.carriedMinor).coerceAtLeast(1)
        Meter(spent, if (spent > 1f) Tone.danger else if ((month.pace?.projectedMinor ?: 0) > month.budgetMinor + month.carriedMinor) Tone.warn else Tone.live, Modifier.padding(top = 12.dp), mark = month.passed())
    }
}

fun SpendingMonth.passed(): Float? {
    val first = Days.day(from).toEpochDay()
    val length = Days.day(until).toEpochDay() - first + 1
    return ((Days.today().toEpochDay() - first + 1).toFloat() / length).takeIf { it in 0f..1f }
}

@Composable
fun InvitationCard(invitation: Invitation) {
    var answered by remember { mutableStateOf(false) }
    if (answered) return
    fun answer(accept: Boolean) {
        answered = true
        core.store.send("The invitation", "POST", "/invitations/${invitation.id}/${if (accept) "accept" else "decline"}") {
            change(Resources.invitations) { list -> list.filter { it.id != invitation.id } }
            change(Resources.home) { it.copy(invitations = (it.invitations - 1).coerceAtLeast(0)) }
        }
    }
    Panel(Modifier.padding(top = 8.dp)) {
        Words("${invitation.inviter?.displayName ?: "Someone"} invited you to ${invitation.space?.name ?: "Strata"}", Type.strong)
        if (!invitation.note.isNullOrBlank()) Words(invitation.note, Type.small, Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton("Decline", { answer(false) }, Modifier.weight(1f))
            PrimaryButton("Join", { answer(true) }, Modifier.weight(1f))
        }
    }
}
