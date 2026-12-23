package com.projectgraphite.strata.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.RichText
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Comment
import com.projectgraphite.strata.model.Person
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.TaskRow
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.BareField
import com.projectgraphite.strata.ui.design.CheckCircle
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.DateSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.TimeSheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.priorities
import com.projectgraphite.strata.ui.priorityColor
import com.projectgraphite.strata.ui.profile
import com.projectgraphite.strata.ui.watch
import java.time.LocalTime

@Composable
fun TaskScreen(id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val view by watch(Resources.task(id))
    val comments = data(Resources.taskComments(id)).orEmpty()
    var picking by remember { mutableStateOf("") }
    val task = view.data

    Detail("Task", actions = { if (task != null) IconAction(Icons.more, "More", { picking = "menu" }) }) {
        loaded(view) { shown ->
            item("title") {
                Row(Modifier.padding(start = Gutter, end = Gutter + 4.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                    CheckCircle(shown.done, if (shown.done) "Reopen this task" else "Complete this task", { core.act.toggle(shown) }, priorityColor(shown.priority))
                    Edited(shown.title, "Title", Type.title.copy(textDecoration = if (shown.done) TextDecoration.LineThrough else null), Modifier.weight(1f).padding(top = 6.dp)) { title ->
                        if (title.isNotBlank()) core.act.updateTask(shown, fields("title" to title.trim())) { it.copy(title = title.trim()) }
                    }
                }
            }
            item("facts") {
                Panel(padding = PaddingValues(0.dp)) {
                    Divided(
                        listOfNotNull(
                            { Setting("Date", shown.dueDate?.let(Days::label), Icons.calendar, onClear = shown.dueDate?.let { { core.act.reschedule(shown, null) } }, valueColor = if (!shown.done && shown.dueDate != null && Days.day(shown.dueDate) < Days.today()) Tone.danger else Tone.ink) { picking = "day" } },
                            if (shown.dueDate == null) null else ({ Setting("Time", shown.dueTime?.let { Days.clock(LocalTime.parse(it)) }, Icons.clock, onClear = shown.dueTime?.let { { core.act.updateTask(shown, fields("dueTime" to null)) { it.copy(dueTime = null) } } }) { picking = "time" } }),
                            { Setting("Repeat", repeatLabel(shown.repeatRule), Icons.repeat) { picking = "repeat" } },
                            { Setting("Priority", priorities[shown.priority].takeIf { shown.priority > 0 }, Icons.flag, valueColor = priorityColor(shown.priority)) { picking = "priority" } },
                            { Setting("List", TaskPlace(listId = shown.listId).label(), Icons.list) { picking = "place" } },
                            { Setting("Labels", shown.labels.joinToString { it.name }.takeIf(String::isNotEmpty), Icons.bookmark) { picking = "labels" } },
                            if (shown.spaceId == null) null else ({ Setting("Assigned to", shown.assignee?.displayName, Icons.person, onClear = shown.assignee?.let { { assign(shown, null) } }) { picking = "assignee" } }),
                        ),
                    )
                }
            }
            item("notes") {
                Heading("Notes")
                Panel {
                    if (RichText.isPlain(shown.description)) Edited(RichText.plain(shown.description), "Add notes", Type.body) { text -> core.act.updateTask(shown, fields("description" to RichText.of(text))) { it.copy(description = RichText.of(text)) } }
                    else {
                        Words(RichText.plain(shown.description))
                        TextAction("Edit on the web", { context.browse("/tasks?task=${core.store.resolve(id)}") }, Modifier.padding(top = 4.dp), color = Tone.muted)
                    }
                }
            }
            if (shown.parentId == null) {
                item("subtasks") { Heading("Subtasks${if (shown.subtasks.isEmpty()) "" else " ${shown.subtasks.count(Task::done)}/${shown.subtasks.size}"}") }
                panelItems(shown.subtasks, Task::id) { TaskRow(it) }
                item("add-subtask") { AddLine("Add a subtask", Modifier.padding(top = if (shown.subtasks.isEmpty()) 0.dp else 8.dp)) { core.act.createTask(it, spaceId = shown.spaceId, listId = shown.listId, parent = shown) } }
            }
            item("comments") { Heading("Comments") }
            panelItems(comments, Comment::id) { CommentRow(it) }
            item("add-comment") {
                val me = profile()
                AddLine("Write a comment", Modifier.padding(top = if (comments.isEmpty()) 0.dp else 8.dp)) { text ->
                    val comment = Comment(localId(), text, author = me?.let { Person(it.id, it.handle, it.displayName) }, createdAt = Days.now().toInstant().toString())
                    core.store.send("Your comment", "POST", "/tasks/$id/comments", fields("body" to text), localId = comment.id) { change(Resources.taskComments(id)) { it + comment } }
                }
            }
        }
    }

    if (task == null) return
    when (picking) {
        "menu" -> MenuSheet(
            listOf(
                MenuItem("Open on the web", Icons.open) { context.browse("/tasks?task=${core.store.resolve(id)}") },
                MenuItem("Move to trash", Icons.trash, danger = true) {
                    core.act.trash(task)
                    navigator.back()
                },
            ),
            { picking = "" },
        )
        "day" -> DateSheet("Date", task.dueDate?.let(Days::day), { picking = "" }) { core.act.reschedule(task, it) }
        "time" -> TimeSheet("Time", task.dueTime?.let(LocalTime::parse), { picking = "" }) { time -> time.toString().take(5).let { text -> core.act.updateTask(task, fields("dueTime" to text)) { it.copy(dueTime = text) } } }
        "repeat" -> RepeatSheet(task.repeatRule, { picking = "" }) { rule -> (task.dueDate ?: Days.today().toString()).let { day -> core.act.updateTask(task, fields("repeatRule" to rule, "dueDate" to day)) { it.copy(repeatRule = rule, dueDate = day) } } }
        "priority" -> PrioritySheet(task.priority, { picking = "" }) { priority -> core.act.updateTask(task, fields("priority" to priority)) { it.copy(priority = priority) } }
        "place" -> PlaceSheet(TaskPlace(task.spaceId, task.listId), { picking = "" }, spaces = false) { place -> core.act.updateTask(task, fields("listId" to place.listId)) { it.copy(listId = place.listId) } }
        "labels" -> LabelSheet(task.spaceId, task.labels, { picking = "" }) { labels ->
            core.store.send("The labels of ${task.title}", "PUT", "/items/$id/tags", fields("tagIds" to labels.map { it.id })) { change(Resources.task(id)) { it.copy(labels = labels) } }
        }
        "assignee" -> ChoiceSheet("Assigned to", data(Resources.members(task.spaceId!!)).orEmpty().map { Choice(Person(it.userId, it.handle, it.displayName), it.displayName, "@${it.handle}") }, task.assignee, { picking = "" }) { assign(task, it) }
    }
}

private fun assign(task: Task, person: Person?) = core.act.updateTask(task, fields("assigneeId" to person?.id)) { it.copy(assignee = person) }

@Composable
fun CommentRow(comment: Comment) = Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Avatar(comment.author?.displayName.orEmpty(), 30.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Words(comment.author?.displayName ?: "Someone", Type.label, color = Tone.ink, lines = 1)
            Words(Days.moment(comment.createdAt), Type.small, lines = 1)
        }
        Words(comment.body)
    }
}

@Composable
fun AddLine(label: String, modifier: Modifier = Modifier, onAdd: (String) -> Unit) = Panel(modifier, PaddingValues(start = 16.dp, end = 6.dp)) {
    var text by remember { mutableStateOf("") }
    fun add() {
        if (text.isBlank()) return
        onAdd(text.trim())
        text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BareField(text, { text = it }, label, Modifier.weight(1f).padding(vertical = 14.dp), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }), single = true)
        if (text.isNotBlank()) IconAction(Icons.up, label, { add() }, tint = Tone.ink)
    }
}

@Composable
fun Edited(value: String, label: String, style: TextStyle, modifier: Modifier = Modifier, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val save by rememberUpdatedState { if (text != value) onSave(text) }
    LaunchedEffect(value) { if (!focused) text = value }
    DisposableEffect(Unit) { onDispose { save() } }
    BareField(text, { text = it }, label, modifier.onFocusChanged {
        if (focused && !it.isFocused) save()
        focused = it.isFocused
    }, style = style, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
}
