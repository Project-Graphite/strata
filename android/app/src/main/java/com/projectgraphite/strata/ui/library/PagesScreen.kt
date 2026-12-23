package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.model.Note
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.createPage
import com.projectgraphite.strata.model.pin
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.model.updateNote
import com.projectgraphite.strata.ui.Bar
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Skeleton
import com.projectgraphite.strata.ui.design.SearchBox
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch

private const val WORTH_FILTERING = 8

class PageLine(val note: Note, val depth: Int, val branches: Boolean)

fun pageTree(pages: List<Note>, open: Set<String>, parentId: String?, depth: Int = 0): List<PageLine> {
    val inside = pages.groupBy(Note::parentId)
    val known = pages.mapTo(HashSet(), Note::id)
    fun lines(notes: List<Note>, depth: Int): List<PageLine> = notes.sortedBy(Note::position).flatMap { note ->
        val children = inside[note.id].orEmpty()
        listOf(PageLine(note, depth, children.isNotEmpty())) + if (note.id in open) lines(children, depth + 1) else emptyList()
    }
    return lines(if (parentId == null) pages.filter { it.parentId == null || it.parentId !in known } else inside[parentId].orEmpty(), depth)
}

@Composable
fun PagesScreen(parentId: String?, title: String) {
    val navigator = LocalNavigator.current
    val view by watch(Resources.pages)
    val spaces = data(Resources.spaces).orEmpty()
    var filter by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var chosen by remember { mutableStateOf<Note?>(null) }
    val pages = view.data.orEmpty().filter { !it.template }
    fun turn(id: String) { open = if (id in open) open - id else open + id }
    Detail(title, { IconAction(Icons.plus, "New page", { navigator.open(Route.Note(core.act.createPage(parent = pages.find { it.id == parentId }))) }) }) {
        loaded(view) {
            if (pages.size > WORTH_FILTERING) item("filter") { SearchBox(filter, { filter = it }, "Find a page", Modifier.padding(horizontal = Gutter).padding(bottom = 12.dp)) }
            val found = if (filter.isBlank()) null else pages.filter { it.name.contains(filter.trim(), ignoreCase = true) }
            when {
                pages.isEmpty() -> item("empty") { Empty(Icons.page, "No pages yet", "Write notes, plans and lists, and put pages inside pages.", action = "New page") { navigator.open(Route.Note(core.act.createPage())) } }
                found != null && found.isEmpty() -> item("none") { Words("No page has that in its title", Type.small, Modifier.padding(horizontal = Gutter + 4.dp)) }
                found != null -> panelItems(found, Note::id) { note ->
                    Line(note.name, subtitle = pages.find { it.id == note.parentId }?.name ?: spaces.find { it.id == note.spaceId }?.name, leading = { PageMark(note) }, onLongClick = { chosen = note }) { navigator.open(Route.Note(note.id)) }
                }
                parentId != null -> pageRows(pageTree(pages, open.toSet(), parentId), open, { turn(it) }) { chosen = it }
                else -> {
                    pageRows(pageTree(pages.filter { it.spaceId == null }, open.toSet(), null), open, { turn(it) }) { chosen = it }
                    spaces.forEach { space ->
                        val lines = pageTree(pages.filter { it.spaceId == space.id }, open.toSet(), null)
                        if (lines.isNotEmpty()) {
                            item("space-${space.id}") { Heading(space.name, action = "Open") { navigator.open(Route.Space(space.id)) } }
                            pageRows(lines, open, { turn(it) }) { chosen = it }
                        }
                    }
                }
            }
        }
    }
    chosen?.let { PageMenu(it) { chosen = null } }
}

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.pageRows(lines: List<PageLine>, open: List<String>, onTurn: (String) -> Unit, onMenu: (Note) -> Unit) = panelItems(lines, { it.note.id }) { line ->
    val navigator = LocalNavigator.current
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { onMenu(line.note) }) { navigator.open(Route.Note(line.note.id)) }.heightIn(min = 50.dp).padding(start = 4.dp + 20.dp * line.depth.coerceAtMost(6), end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (line.branches) IconAction(Icons.chevron, if (line.note.id in open) "Fold ${line.note.name}" else "Unfold ${line.note.name}", { onTurn(line.note.id) }, Modifier.rotate(if (line.note.id in open) 90f else 0f), tint = Tone.muted)
        else Box(Modifier.size(44.dp))
        Row(Modifier.weight(1f).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PageMark(line.note)
            Words(line.note.name, Type.body, Modifier.weight(1f), lines = 2)
            if (line.note.pinnedAt != null) Glyph(Icons.pin, "Pinned", tint = Tone.muted, size = 15.dp)
        }
    }
}

@Composable
fun PageMenu(note: Note, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    MenuSheet(
        listOfNotNull(
            MenuItem("Open", Icons.open) { navigator.open(if (note.kind == "board") Route.Board(note.id) else Route.Note(note.id)) },
            MenuItem(if (note.pinnedAt == null) "Pin" else "Unpin", Icons.pin) { core.act.pin(note) }.takeIf { note.editable },
            MenuItem("Turn into a page", Icons.page) { core.act.updateNote(note, fields("quick" to false)) { it.copy(quick = false) } }.takeIf { note.quick && note.editable },
            MenuItem("Add a page inside", Icons.plus) { navigator.open(Route.Note(core.act.createPage(parent = note))) }.takeIf { note.editable && note.kind == "note" && !note.quick },
            MenuItem("Move to the trash", Icons.trash, danger = true) { core.act.trash(note, note.name) }.takeIf { note.editable },
        ),
        onClose,
        note.name,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickNotesScreen() {
    val navigator = LocalNavigator.current
    val view by watch(Resources.quickNotes)
    var chosen by remember { mutableStateOf<Note?>(null) }
    val notes = view.data.orEmpty().filter(Note::quick).sortedWith(compareByDescending<Note> { it.pinnedAt != null }.thenByDescending(Note::updatedAt))
    Column(Modifier.fillMaxSize()) {
        Bar("Quick notes") { IconAction(Icons.plus, "New note", { navigator.capture(kind = "note") }) }
        when {
            view.data == null && view.error != null -> Empty(Icons.offline, "Nothing to show yet", view.error!!)
            view.data == null -> Skeleton(6)
            notes.isEmpty() -> Empty(Icons.note, "No quick notes", "Catch a thought before it is gone. You can turn it into a page later.", action = "New note") { navigator.capture(kind = "note") }
            else -> LazyVerticalStaggeredGrid(
                StaggeredGridCells.Fixed(2),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                verticalItemSpacing = 8.dp,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(notes, Note::id) { note ->
                    Column(
                        Modifier.animateItem().fillMaxWidth().clip(Corner.card).background(Tone.surface).combinedClickable(onLongClick = { chosen = note }) { navigator.open(Route.Note(note.id)) }.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (note.title.isNotEmpty()) Words(note.title, Type.strong, lines = 3)
                        if (note.preview.isNotBlank()) Words(note.preview.trim(), Type.small, color = Tone.soft, lines = 9)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (note.pinnedAt != null) Glyph(Icons.pin, "Pinned", tint = Tone.muted, size = 13.dp)
                            Words(Days.moment(note.updatedAt), Type.tiny, lines = 1)
                        }
                    }
                }
            }
        }
    }
    chosen?.let { PageMenu(it) { chosen = null } }
}

@Composable
fun BoardsScreen() {
    val navigator = LocalNavigator.current
    val view by watch(Resources.boards)
    val spaces = data(Resources.spaces).orEmpty()
    var naming by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Note?>(null) }
    Detail("Boards", { IconAction(Icons.plus, "New board", { naming = true }) }) {
        loaded(view) { boards ->
            if (boards.isEmpty()) item("empty") { Empty(Icons.board, "No boards yet", "Sketch on the web, then look at your drawings here.", action = "New board") { naming = true } }
            else panelItems(boards.filter { !it.template }.sortedWith(compareByDescending<Note> { it.pinnedAt != null }.thenByDescending(Note::updatedAt)), Note::id) { board ->
                Line(
                    board.name,
                    subtitle = listOfNotNull(spaces.find { it.id == board.spaceId }?.name, Days.moment(board.updatedAt)).joinToString(" · "),
                    leading = { PageMark(board) },
                    trailing = { if (board.pinnedAt != null) Glyph(Icons.pin, "Pinned", tint = Tone.muted, size = 15.dp) },
                    onLongClick = { chosen = board },
                ) { navigator.open(Route.Board(board.id)) }
            }
        }
    }
    chosen?.let { PageMenu(it) { chosen = null } }
    if (naming) NameSheet("New board", "Name", "Create", { naming = false }) { navigator.open(Route.Board(core.act.createPage(it, board = true))) }
}
