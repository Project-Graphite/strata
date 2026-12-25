package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Goal
import com.projectgraphite.strata.model.LibraryResources
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.saveGoal
import com.projectgraphite.strata.model.settle
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.TaskRow
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Meter
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch
import java.time.LocalDate
import java.time.YearMonth

private fun periodName(goal: Goal): String = Days.day(goal.startsOn).let { from ->
    when (goal.period) {
        "year" -> from.year.toString()
        "quarter" -> "Q${(from.monthValue + 2) / 3} ${from.year}"
        else -> Days.month(YearMonth.from(from))
    }
}

fun number(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

private fun Goal.measure(): String? = target?.let { "${number(current ?: 0.0)} of ${number(it)}${unit?.takeIf(String::isNotBlank)?.let { name -> " $name" }.orEmpty()}" }

@Composable
fun GoalsScreen() {
    var finished by rememberSaveable { mutableStateOf(false) }
    val view by watch(if (finished) LibraryResources.finishedGoals else Resources.goals)
    var editing by remember { mutableStateOf<Goal?>(null) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    fun begin() { editing = Goal(localId(), "", startsOn = Days.today().withDayOfYear(1).toString()) }
    Detail("Goals", { IconAction(Icons.plus, "New goal", { begin() }) }) {
        item("filter") { Segments(listOf(false to "Active", true to "Done or dropped"), finished, { finished = it }, Modifier.padding(bottom = 12.dp)) }
        loaded(view, 4) { goals ->
            if (goals.isEmpty()) item("empty") {
                if (finished) Empty(Icons.target, "Nothing finished yet", "Goals you mark as done or drop are kept here.")
                else Empty(Icons.target, "No goals yet", "Pick one thing you want done this month, this quarter or this year.", action = "New goal", onAction = { begin() })
            }
            items(goals, Goal::id) { goal ->
                Panel(Modifier.animateItem().padding(bottom = 8.dp), onClick = { openId = goal.id }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Words(goal.title, Type.strong, Modifier.weight(1f), lines = 3)
                        Words(if (finished) (if (goal.status == "done") "Done" else "Dropped") else periodName(goal), Type.label, color = if (goal.status == "done") Tone.live else Tone.muted, lines = 1)
                    }
                    goal.progress?.let { Meter(it.toFloat(), Tone.of("orange"), Modifier.padding(top = 12.dp)) }
                    listOfNotNull(goal.measure(), goal.tasks.takeIf { it.total > 0 }?.let { "${it.done} of ${it.total} tasks" }, goal.habitCount.takeIf { it > 0 }?.let { "$it habit${if (it == 1) "" else "s"}" }).joinToString(" · ").takeIf(String::isNotEmpty)?.let { Words(it, Type.small, Modifier.padding(top = 8.dp)) }
                }
            }
        }
    }
    view.data?.find { it.id == openId }?.let { goal -> GoalSheet(goal, { editing = goal }) { openId = null } }
    editing?.let { goal -> GoalForm(goal) { editing = null } }
}

@Composable
private fun GoalSheet(goal: Goal, onEdit: () -> Unit, onClose: () -> Unit) = Sheet(onClose, goal.title) {
    val detail = data(LibraryResources.goal(goal.id))
    var menu by remember { mutableStateOf(false) }
    var measured by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Words("${periodName(goal)}, until ${Days.label(goal.endsOn)}", Type.small)
        if (goal.why.isNotBlank()) Words(goal.why, Type.body, color = Tone.soft)
        goal.progress?.let { Meter(it.toFloat(), Tone.of("orange")) }
        goal.measure()?.let { text ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Words(text, Type.number, Modifier.weight(1f))
                QuietButton("Update", { measured = true })
            }
        }
    }
    detail?.taskList?.forEach { TaskRow(it) }
    detail?.habits?.takeIf { it.isNotEmpty() }?.let { Column(Modifier.padding(top = 8.dp)) { HabitStrip(it) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton(if (goal.status == "active") "Mark as done" else "Make active again", {
            core.act.settle(goal, if (goal.status == "active") "done" else "active")
            onClose()
        }, Modifier.weight(1f))
        QuietButton("More", { menu = true })
    }
    if (menu) {
        MenuSheet(
            listOfNotNull(
                MenuItem("Edit", Icons.text) {
                    onClose()
                    onEdit()
                },
                MenuItem("Drop", Icons.close) {
                    core.act.settle(goal, "dropped")
                    onClose()
                }.takeIf { goal.status == "active" },
                MenuItem("Move to trash", Icons.trash, danger = true) {
                    core.act.trash(goal)
                    onClose()
                },
            ),
            { menu = false },
        )
    }
    if (measured) NameSheet("Where are you now?", goal.unit?.takeIf(String::isNotBlank) ?: "Amount", "Save", { measured = false }, start = number(goal.current ?: 0.0), keyboard = KeyboardType.Decimal) { typed -> typed.replace(',', '.').toDoubleOrNull()?.let { core.act.saveGoal(goal.copy(current = it), isNew = false) } }
}

@Composable
private fun GoalForm(goal: Goal, onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(goal.title) }
    var period by rememberSaveable { mutableStateOf(goal.period) }
    var next by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf(goal.target?.let(::number).orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(goal.unit.orEmpty()) }
    var why by rememberSaveable { mutableStateOf(goal.why) }
    val isNew = goal.title.isEmpty()
    val months = when (period) { "year" -> 12L; "quarter" -> 3L; else -> 1L }
    val current = Days.today().withDayOfMonth(1).let { it.withMonth(((it.monthValue - 1) / months * months + 1).toInt()) }
    val starts: LocalDate = if (!isNew && period == goal.period) Days.day(goal.startsOn) else if (next) current.plusMonths(months) else current
    FormSheet(if (isNew) "New goal" else "Edit goal", "Save", onClose, title.isNotBlank() && (target.isBlank() || target.replace(',', '.').toDoubleOrNull() != null), onSubmit = {
        val most = target.replace(',', '.').toDoubleOrNull()
        core.act.saveGoal(goal.copy(title = title.trim(), period = period, startsOn = starts.toString(), target = most, current = if (most == null) null else goal.current ?: 0.0, unit = unit.trim().ifEmpty { null }, why = why.trim()), isNew)
        onClose()
    }) {
        Field(title, { title = it.take(200) }, "Goal", placeholder = "Read 20 books", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Segments(listOf("year" to "Year", "quarter" to "Quarter", "month" to "Month"), period, { period = it })
        if (isNew) Segments(listOf(false, true).map { later -> later to periodName(Goal("", "", period, (if (later) current.plusMonths(months) else current).toString())) }, next, { next = it })
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(target, { target = it }, "Target (optional)", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Field(unit, { unit = it.take(20) }, "Unit", Modifier.weight(1f), placeholder = "books")
        }
        Field(why, { why = it.take(2_000) }, "Why it matters (optional)", single = false, minLines = 2, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    }
}
