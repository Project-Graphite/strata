package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Habit
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.checkYesterday
import com.projectgraphite.strata.model.deleteHabit
import com.projectgraphite.strata.model.saveHabit
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.design.ConfirmSheet
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch

@Composable
fun HabitsScreen() {
    val view by watch(Resources.habits)
    var editing by remember { mutableStateOf<Habit?>(null) }
    var deleting by remember { mutableStateOf<Habit?>(null) }
    fun begin() { editing = Habit(localId(), "") }
    Detail("Habits", { IconAction(Icons.plus, "New habit", { begin() }) }) {
        loaded(view, 4) { habits ->
            if (habits.isEmpty()) item("empty") { Empty(Icons.habit, "No habits yet", "Choose something small you want to keep doing, and how often.", action = "New habit", onAction = { begin() }) }
            items(habits, Habit::id) { habit -> HabitCard(habit, Modifier.animateItem()) { editing = habit } }
        }
    }
    editing?.let { habit -> HabitForm(habit, { deleting = habit }) { editing = null } }
    deleting?.let { habit -> ConfirmSheet("Delete ${habit.name}?", "This deletes all check-ins for this habit. You can’t undo this.", "Delete", { deleting = null }) { core.act.deleteHabit(habit) } }
}

@Composable
private fun HabitCard(habit: Habit, modifier: Modifier, onEdit: () -> Unit) = Panel(modifier.padding(bottom = 8.dp), PaddingValues(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
    val today = Days.today()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Words(habit.name, Type.strong, lines = 2)
            val unit = if (habit.perWeek >= 7) "day" else "week"
            Words(listOfNotNull("${habit.thisWeek} of ${habit.perWeek} this week", habit.streak.takeIf { it > 1 }?.let { "$it ${unit}s in a row" }).joinToString(" · "), Type.small, lines = 1)
        }
        IconAction(Icons.more, "Change ${habit.name}", onEdit, tint = Tone.muted)
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp)) {
        (6 downTo 0).forEach { ago ->
            val day = today.minusDays(ago.toLong())
            val done = if (ago == 0) habit.checkedToday else day.toString() in habit.recent
            Column(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .then(if (ago > 1) Modifier else Modifier.clickable(role = Role.Checkbox) { if (ago == 0) core.act.check(habit, !done) else core.act.checkYesterday(habit) })
                    .heightIn(min = 60.dp)
                    .padding(vertical = 5.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${habit.name}, ${Days.label(day)}, ${if (done) "done" else "not done"}" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Words(if (ago == 0) "Today" else Days.weekday(day), Type.tiny, color = if (ago == 0) Tone.ink else Tone.muted, lines = 1)
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(if (done) Tone.live.copy(alpha = .2f) else Color.Transparent).then(if (done) Modifier else Modifier.border(1.5.dp, if (ago > 1) Tone.line else Tone.faint, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) { if (done) Glyph(Icons.check, tint = Tone.live, size = 16.dp) }
            }
        }
    }
}

@Composable
private fun HabitForm(habit: Habit, onDelete: () -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(habit.name) }
    var perWeek by rememberSaveable { mutableStateOf(habit.perWeek) }
    val isNew = habit.name.isEmpty()
    FormSheet(if (isNew) "New habit" else "Edit habit", "Save", onClose, name.isNotBlank(), onSubmit = {
        core.act.saveHabit(habit.copy(name = name.trim(), perWeek = perWeek), isNew)
        onClose()
    }) {
        Field(name, { name = it.take(80) }, "Habit", placeholder = "Walk for 30 minutes", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Words(if (perWeek == 7) "Every day" else "$perWeek time${if (perWeek == 1) "" else "s"} a week", Type.label)
            Segments((1..7).map { it to it.toString() }, perWeek, { perWeek = it })
        }
        if (!isNew) TextAction("Delete this habit", {
            onClose()
            onDelete()
        }, color = Tone.danger)
    }
}
