package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.model.Activity
import com.projectgraphite.strata.model.LibraryResources
import com.projectgraphite.strata.model.Note
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Space
import com.projectgraphite.strata.model.createPage
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.TaskRow
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch

private fun article(role: String?) = if (role == "viewer") "a viewer" else "an $role"

private fun Activity.told(): String {
    val who = actor?.displayName ?: "Someone"
    val title = "“${data.text("title")?.ifEmpty { null } ?: "Untitled"}”"
    return when (verb) {
        "space.updated" -> if (data.text("name") != null) "$who renamed the space to “${data.text("name")}”" else if (data.text("color") != null) "$who changed the space colour" else "$who changed the space settings"
        "member.joined" -> "${data.text("member")} joined as ${article(data.text("role"))}"
        "member.left" -> "${data.text("member")} left the space"
        "member.removed" -> "$who removed ${data.text("member")}"
        "member.role_changed" -> "$who made ${data.text("member")} ${article(data.text("role"))}"
        "item.created" -> "$who added $title"
        "item.updated" -> when {
            data.text("renamedFrom") != null -> "$who renamed “${data.text("renamedFrom")!!.ifEmpty { "Untitled" }}” to $title"
            data.text("status") == "open" -> "$who marked $title open"
            data.text("status") == "in_progress" -> "$who marked $title in progress"
            data.text("archived") != null -> "$who ${if (data.text("archived") == "true") "archived" else "unarchived"} $title"
            else -> "$who updated $title"
        }
        "item.trashed" -> "$who moved $title to the trash"
        "item.restored" -> "$who restored $title"
        "item.deleted" -> "$who deleted $title for good"
        "task.completed" -> "$who finished $title${data.text("nextDue")?.let { ", next due ${Days.label(it)}" }.orEmpty()}"
        "task.reopened" -> "$who reopened $title"
        "tag.created" -> "$who added the tag “${data.text("name")}”"
        "tag.updated" -> if (data.text("name") != null) "$who changed the tag “${data.text("name")}”" else "$who changed a tag colour"
        "tag.deleted" -> "$who deleted the tag “${data.text("name")}”"
        else -> "$who made a change"
    }
}

@Composable
fun SpaceScreen(id: String) {
    val view by watch(Resources.spaces)
    val space = view.data?.find { it.id == id || it.slug == id }
    if (space != null) OpenSpace(space)
    else Detail("Space") { if (view.data == null) loaded(view) {} else item("gone") { Empty(Icons.spaces, "You cannot open this space", "You may no longer be a member of it.") } }
}

@Composable
private fun OpenSpace(space: Space) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val pages by watch(Resources.spacePages(space.id))
    val tasks by watch(Resources.spaceTasks(space.id))
    val activity by watch(LibraryResources.activity(space.id))
    val members = data(Resources.members(space.id)).orEmpty()
    var part by rememberSaveable { mutableStateOf("pages") }
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var adding by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Note?>(null) }
    Detail(space.name, {
        IconAction(Icons.open, "Open on the web", { context.browse("/spaces/${space.slug}") })
        if (space.editable) IconAction(Icons.plus, "Add to ${space.name}", { adding = true })
    }) {
        item("head") {
            Column(Modifier.padding(horizontal = Gutter + 4.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(Tone.of(space.color), 10.dp)
                    Words(listOfNotNull(if (space.archived) "Archived" else null, "You are ${article(space.role)}", members.size.takeIf { it > 1 }?.let { "$it members" }).joinToString(" · "), Type.small, lines = 1)
                }
                if (space.description.isNotBlank()) Words(space.description, Type.body, color = Tone.soft)
            }
        }
        item("parts") { Segments(listOf("pages" to "Pages", "tasks" to "Tasks", "people" to "Members", "activity" to "Activity"), part, { part = it }, Modifier.fillMaxWidth().padding(bottom = 12.dp)) }
        when (part) {
            "pages" -> {
                loaded(pages) { all ->
                    val (boards, notes) = all.filter { !it.template }.partition { it.kind == "board" }
                    if (all.isEmpty()) item("empty") { Empty(Icons.page, "No pages here yet", if (space.editable) "Pages you add here can be read by every member." else "Pages that editors add show here.") }
                    pageRows(pageTree(notes, open.toSet(), null), open, { turned -> open = if (turned in open) open - turned else open + turned }) { chosen = it }
                    if (boards.isNotEmpty()) {
                        item("boards") { Heading("Boards") }
                        panelItems(boards, Note::id) { board -> Line(board.name, leading = { PageMark(board) }, onLongClick = { chosen = board }) { navigator.open(Route.Board(board.id)) } }
                    }
                }
                item("files-heading") { Heading("Files") }
                panelItems(listOf(space), { "files" }) { Line("Files in ${space.name}", leading = { Badge(Icons.folder, Tone.of("blue")) }, trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) }) { navigator.open(Route.Files("?spaceId=${space.id}", space.name)) } }
            }
            "tasks" -> loaded(tasks) { page ->
                if (page.results.isEmpty()) item("empty") { Empty(Icons.checklist, "Nothing to do here", if (space.editable) "Tasks you add here are shared with every member." else "Tasks that editors add show here.") }
                panelItems(page.results, { it.id }) { TaskRow(it, it.assignee?.displayName) }
                if (page.totalPages > 1) item("more") { Words("The first ${page.results.size} of ${page.totalResults} tasks. The rest are on the web.", Type.small, Modifier.padding(horizontal = Gutter + 4.dp, vertical = 12.dp)) }
            }
            "people" -> panelItems(members, { it.userId }) { member -> Line(member.displayName, subtitle = "@${member.handle}", leading = { Avatar(member.displayName, 38.dp) }, trailing = { Words(member.role.sentence(), Type.small, lines = 1) }) }
            else -> loaded(activity) { page ->
                panelItems(page.results, Activity::id) { event ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(event.actor?.displayName.orEmpty(), 28.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Words(event.told(), Type.body)
                            Words(Days.moment(event.createdAt), Type.small)
                        }
                    }
                }
            }
        }
    }
    if (adding) {
        MenuSheet(
            listOf(
                MenuItem("New page", Icons.page) { navigator.open(Route.Note(core.act.createPage(spaceId = space.id))) },
                MenuItem("New board", Icons.board) { naming = true },
                MenuItem("New task", Icons.checklist) { navigator.capture(kind = "task", spaceId = space.id) },
            ),
            { adding = false },
            "Add to ${space.name}",
        )
    }
    if (naming) NameSheet("New board", "Name", "Create", { naming = false }) { navigator.open(Route.Board(core.act.createPage(it, spaceId = space.id, board = true))) }
    chosen?.let { PageMenu(it) { chosen = null } }
}
