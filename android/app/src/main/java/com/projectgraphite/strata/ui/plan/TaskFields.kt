package com.projectgraphite.strata.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Tag
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.priorities
import com.projectgraphite.strata.ui.priorityColor

data class TaskPlace(val spaceId: String? = null, val listId: String? = null)

@Composable
fun TaskPlace.label(): String? = when {
    listId != null -> data(Resources.lists)?.find { it.id == listId }?.title
    spaceId != null -> data(Resources.spaces)?.find { it.id == spaceId }?.name
    else -> null
}

@Composable
fun PrioritySheet(selected: Int, onClose: () -> Unit, onPick: (Int) -> Unit) =
    ChoiceSheet("Priority", listOf(3, 2, 1, 0).map { Choice(it, priorities[it], dot = priorityColor(it)) }, selected, onClose, onPick)

private val repeats = listOf(
    "" to "Does not repeat",
    "FREQ=DAILY" to "Every day",
    "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR" to "Every weekday",
    "FREQ=WEEKLY" to "Every week",
    "FREQ=WEEKLY;INTERVAL=2" to "Every two weeks",
    "FREQ=MONTHLY" to "Every month",
    "FREQ=YEARLY" to "Every year",
)

fun repeatLabel(rule: String?): String? = if (rule.isNullOrEmpty()) null else repeats.find { it.first == rule }?.second ?: "Custom"

@Composable
fun RepeatSheet(selected: String?, onClose: () -> Unit, onPick: (String?) -> Unit) =
    ChoiceSheet("Repeat", repeats.map { (rule, label) -> Choice(rule, label) }, selected.orEmpty(), onClose) { onPick(it.takeIf(String::isNotEmpty)) }

@Composable
fun PlaceSheet(selected: TaskPlace, onClose: () -> Unit, spaces: Boolean = true, onPick: (TaskPlace) -> Unit) = ChoiceSheet(
    if (spaces) "Where it goes" else "List",
    listOf(Choice(TaskPlace(selected.spaceId.takeIf { !spaces }), if (spaces) "Your tasks" else "No list", icon = Icons.person)) +
        data(Resources.lists).orEmpty().filter { spaces && it.spaceId == null || !spaces && it.spaceId == selected.spaceId }.map { Choice(TaskPlace(it.spaceId, it.id), it.title, icon = Icons.list) } +
        if (spaces) data(Resources.spaces).orEmpty().filter { it.editable }.map { Choice(TaskPlace(it.id), it.name, "Space", dot = Tone.of(it.color)) } else emptyList(),
    selected,
    onClose,
    onPick,
)

@Composable
fun LabelSheet(spaceId: String?, selected: List<Tag>, onClose: () -> Unit, onChange: (List<Tag>) -> Unit) = Sheet(onClose, "Labels") {
    val resource = if (spaceId == null) Resources.tags else Resources.spaceTags(spaceId)
    val tags = data(resource).orEmpty()
    var chosen by remember { mutableStateOf(selected) }
    var typed by remember { mutableStateOf("") }
    fun toggle(tag: Tag) {
        chosen = if (chosen.any { it.id == tag.id }) chosen.filter { it.id != tag.id } else chosen + tag
        onChange(chosen)
    }
    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        Field(typed, { typed = it }, "Find or create", Modifier.weight(1f))
        if (typed.isNotBlank() && tags.none { it.name.equals(typed.trim(), true) }) QuietButton("Create", {
            val tag = Tag(localId(), typed.trim(), listOf("blue", "green", "orange", "purple", "pink", "teal", "yellow", "red")[tags.size % 8], spaceId)
            core.store.send("The label ${tag.name}", "POST", if (spaceId == null) "/me/tags" else "/spaces/$spaceId/tags", fields("name" to tag.name, "color" to tag.color), localId = tag.id) { change(resource) { it + tag } }
            toggle(tag)
            typed = ""
        })
    }
    tags.filter { typed.isBlank() || it.name.contains(typed.trim(), true) }.forEach { tag ->
        Line(tag.name, Modifier.fillMaxWidth(), leading = { Dot(Tone.of(tag.color), 10.dp) }, trailing = { if (chosen.any { it.id == tag.id }) Glyph(Icons.check, "Chosen") }) { toggle(tag) }
    }
}
