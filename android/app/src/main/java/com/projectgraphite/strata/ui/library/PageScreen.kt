package com.projectgraphite.strata.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.LOCAL_ID
import com.projectgraphite.strata.core.Node
import com.projectgraphite.strata.core.blockId
import com.projectgraphite.strata.core.canIndent
import com.projectgraphite.strata.core.canOutdent
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.given
import com.projectgraphite.strata.core.paragraph
import com.projectgraphite.strata.core.readNode
import com.projectgraphite.strata.core.replaced
import com.projectgraphite.strata.core.styled
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.core.type
import com.projectgraphite.strata.core.write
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
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.BareField
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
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
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private const val UUID_LENGTH = 36
private const val SAVE_AFTER = 900L
private const val SAVE_AFTER_OFFLINE = 3_000L

private val kinds = listOf(
    Choice("paragraph", "Text", icon = Icons.text),
    Choice("heading1", "Heading 1", icon = Icons.heading),
    Choice("heading2", "Heading 2", icon = Icons.heading),
    Choice("heading3", "Heading 3", icon = Icons.heading),
    Choice("bulletList", "Bulleted list", icon = Icons.list),
    Choice("orderedList", "Numbered list", icon = Icons.numbers),
    Choice("taskList", "Checklist", icon = Icons.checklist),
    Choice("details", "Toggle", "A line that folds what is under it", Icons.chevron),
    Choice("blockquote", "Quote", icon = Icons.quote),
    Choice("callout", "Callout", "A box that stands out", Icons.flag),
    Choice("codeBlock", "Code", icon = Icons.code),
    Choice("table", "Table", icon = Icons.table),
    Choice("horizontalRule", "Divider", icon = Icons.more),
)

@Composable
fun PageScreen(id: String) {
    val view by watch(Resources.note(id))
    val note = view.data
    when {
        note == null -> Detail("Page") { loaded(view) {} }
        note.kind == "board" -> BoardScreen(note.id)
        else -> OpenPage(note, if (id.startsWith(LOCAL_ID) || id.length == UUID_LENGTH) id else note.id)
    }
}

@Composable
private fun OpenPage(note: Note, id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val document by watch(Resources.document(id))
    val server = remember(document.data) { document.data?.blocks?.map(::readNode) }
    val editor = remember(id, server != null) { server?.let { PageEditor(id, it) } }
    val comments = data(Resources.noteComments(id)).orEmpty()
    val inside = data(Resources.pages).orEmpty().filter { it.parentId == note.id }
    val list = rememberLazyListState()
    val titleFocus = remember { FocusRequester() }
    var title by remember(id) { mutableStateOf(note.title) }
    var sentTitle by remember(id) { mutableStateOf(note.title) }
    var sheet by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var commentsOn by remember { mutableStateOf<String?>(null) }
    var cell by remember { mutableStateOf<Node?>(null) }
    var pictureAfter by rememberSaveable { mutableStateOf<String?>(null) }

    fun saveTitle() {
        val next = title.trim()
        if (next == sentTitle) return
        sentTitle = next
        core.act.updateNote(note, fields("title" to next)) { it.copy(title = next) }
    }

    val saveAll by rememberUpdatedState {
        editor?.save()
        saveTitle()
    }
    LaunchedEffect(server) { if (server != null) editor?.receive(server) }
    LaunchedEffect(editor) {
        if (editor != null) snapshotFlow { editor.blocks }.collectLatest {
            if (!editor.changed) return@collectLatest
            delay(if (core.sync.online.value) SAVE_AFTER else SAVE_AFTER_OFFLINE)
            editor.save()
        }
    }
    LaunchedEffect(note.title) {
        if (note.title != sentTitle) {
            title = note.title
            sentTitle = note.title
        }
    }
    LaunchedEffect(title) {
        delay(SAVE_AFTER)
        saveTitle()
    }
    LaunchedEffect(id) { if (id.startsWith(LOCAL_ID) && note.title.isEmpty() && note.editable) titleFocus.requestFocus() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { saveAll() }
    DisposableEffect(id) { onDispose { saveAll() } }

    val lead = 2
    fun jump(rowId: String) {
        val index = editor!!.rows.indexOfFirst { it.id == rowId }
        if (index >= 0) scope.launch { list.animateScrollToItem(index + lead) }
    }
    val asked = editor?.focus
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        val index = editor.rows.indexOfFirst { it.id == asked.id } + lead
        if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.scrollToItem(index)
    }
    val addPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            uploadFile(context, uri, note.spaceId)?.let { file ->
                Pictures.keep(context, "/notes/${note.id}/files/${file.id}", file.content)
                editor?.insertAfter(pictureAfter, Node("image", given("id" to blockId(), "fileId" to file.id, "alt" to file.name.substringBeforeLast('.'), "align" to "center")))
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Bar("") {
            if (editor != null && editor.steps.first > 0) IconAction(Icons.undo, "Undo", editor::undo)
            if (editor != null && editor.steps.second > 0) IconAction(Icons.redo, "Redo", editor::redo)
            IconAction(Icons.message, if (comments.isEmpty()) "Comments" else "${comments.size} comments", { commentsOn = "" }, tint = if (comments.any { it.resolvedAt == null && it.parentId == null }) Tone.warn else Tone.soft)
            IconAction(Icons.more, "More", { sheet = "page" })
        }
        LazyColumn(Modifier.weight(1f), list, PaddingValues(bottom = 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item("path") {
                if (note.path.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter - 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        note.path.forEach { crumb ->
                            TextAction(crumb.title.ifEmpty { "Untitled" }, { navigator.open(Route.Note(crumb.id)) }, color = Tone.muted)
                            Words("/", Type.label, color = Tone.faint)
                        }
                    }
                }
            }
            item("title") {
                Column(Modifier.padding(start = Gutter + 4.dp, end = Gutter + 4.dp, top = 6.dp, bottom = 14.dp)) {
                    if (!note.icon.isNullOrEmpty()) Words(note.icon, Type.display, Modifier.padding(bottom = 8.dp))
                    if (note.editable) {
                        BareField(title, { next ->
                            title = next.replace("\n", "")
                            if ('\n' in next) editor?.rows?.firstOrNull { it.editable }?.let { editor.focus = Focus(it.id, 0) }
                        }, if (note.quick) "Title (optional)" else "Title", Modifier.focusRequester(titleFocus), Type.title, placeholder = if (note.quick) "Add a title" else "Untitled", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                    } else {
                        Words(note.name, Type.title)
                    }
                }
            }
            if (editor == null) {
                item("waiting") { if (document.error == null) Skeleton(5) else Empty(Icons.offline, "This page is not on this phone yet", document.error!!) }
            } else {
                val rows = editor.rows
                items(rows, { it.id }, { it.node.type }) { row ->
                    BlockRow(
                        editor,
                        row,
                        note,
                        note.editable,
                        if (rows.size == 1) "Start writing" else "",
                        comments.count { it.resolvedAt == null && it.parentId == null && it.blockId == row.id },
                        onComments = { commentsOn = row.id },
                        onMenu = { menuFor = row.id },
                        onJump = { jump(it) },
                        onCell = { cell = it },
                    )
                }
                if (note.editable) item("end") {
                    Box(
                        Modifier.fillMaxWidth().height(96.dp).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Write at the end") {
                            val last = rows.last()
                            if (last.editable && last.node.type == "paragraph" && last.marker == null && last.node.content.isEmpty()) {
                                editor.focus = Focus(last.id, 0)
                            } else {
                                paragraph().let { line ->
                                    editor.put(editor.blocks + line)
                                    editor.focus = Focus(line.id!!, 0)
                                }
                            }
                        },
                    )
                }
            }
            if (note.database) item("database") { Line("This page has a table of properties", subtitle = "Open it on the web to sort and filter", leading = { Glyph(Icons.table, tint = Tone.muted) }) { context.browse("/pages/${core.store.resolve(id)}") } }
            if (inside.isNotEmpty()) {
                item("inside") { Heading("Pages inside") }
                panelItems(inside.sortedBy(Note::position), Note::id) { child -> Line(child.name, leading = { PageMark(child) }) { navigator.open(Route.Note(child.id)) } }
            }
        }
        if (editor?.active != null) EditorBar(editor, note.editable, onKind = { sheet = "kind" }, onLink = { sheet = "link" }, onPicture = {
            pictureAfter = editor.active
            addPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, onMore = { menuFor = editor.active })
    }

    when (sheet) {
        "page" -> MenuSheet(
            listOfNotNull(
                MenuItem(if (note.pinnedAt == null) "Pin" else "Unpin", Icons.pin) { core.act.pin(note) }.takeIf { note.editable && !note.journal },
                MenuItem("Turn into a page", Icons.page) { core.act.updateNote(note, fields("quick" to false)) { it.copy(quick = false) } }.takeIf { note.quick && note.editable },
                MenuItem("Add a page inside", Icons.plus) { navigator.open(Route.Note(core.act.createPage(parent = note))) }.takeIf { note.editable && !note.quick && !note.journal },
                MenuItem("Share the link", Icons.link) { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${core.settings.server}/pages/${note.slug.ifEmpty { core.store.resolve(id) }}"), null)) },
                MenuItem("Open on the web", Icons.open) { context.browse("/pages/${core.store.resolve(id)}") },
                MenuItem("Move to the trash", Icons.trash, danger = true) {
                    core.act.trash(note, note.name)
                    navigator.back()
                }.takeIf { note.editable },
            ),
            { sheet = "" },
        )
        "kind" -> ChoiceSheet("Turn into", kinds, editor!!.kind(), { sheet = "" }) { editor.turnInto(it) }
        "link" -> NameSheet("Link", "Address", "Save", { sheet = "" }, start = linkAt(editor!!)?.attribute("href").orEmpty(), keyboard = KeyboardType.Uri) { typed -> editor.link(if ("://" in typed || typed.startsWith("mailto:")) typed else "https://$typed") }
    }
    menuFor?.let { rowId ->
        val table = editor!!.blocks.firstOrNull { it.id == rowId && it.type == "table" }
        MenuSheet(
            listOfNotNull(
                table?.let { MenuItem("Add a row", Icons.plus) { editor.put(editor.blocks.replaced(rowId) { listOf(it.copy(content = it.content + it.content.last().let { last -> last.copy(content = last.content.map { cell -> cell.copy(type = "tableCell", content = listOf(paragraph())) }) })) }) } },
                MenuItem("Move up", Icons.up) { editor.shift(rowId, -1) },
                MenuItem("Move down", Icons.downward) { editor.shift(rowId, 1) },
                MenuItem("Comment", Icons.message) { commentsOn = rowId },
                MenuItem("Delete block", Icons.trash, danger = true) { editor.delete(rowId) },
            ),
            { menuFor = null },
        )
    }
    commentsOn?.let { blockId -> CommentsSheet(id, blockId.takeIf(String::isNotEmpty), editor) { commentsOn = null } }
    cell?.let { editing ->
        val line = editing.content.first()
        NameSheet("Cell", "Text", "Save", { cell = null }, start = styled(line.content, ::inlineLabel).text, required = false, single = false) { typed ->
            val text = styled(line.content, ::inlineLabel)
            editor!!.put(editor.blocks.write(line.id!!, if (typed == text.text) text else text.edited(typed, typed.length).text))
        }
    }
}

private fun linkAt(editor: PageEditor): JsonObject? = editor.activeText?.spans?.find { it.mark.type == "link" && it.start <= editor.selection.min && it.end >= editor.selection.max }?.mark

private fun JsonObject.attribute(name: String): String? = (this["attrs"] as? JsonObject)?.text(name)

@Composable
private fun EditorBar(editor: PageEditor, editable: Boolean, onKind: () -> Unit, onLink: () -> Unit, onPicture: () -> Unit, onMore: () -> Unit) = Column(Modifier.fillMaxWidth().background(Tone.surface)) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val active = editor.active ?: return@Column
    val address = linkAt(editor)?.attribute("href")
    val atom = editor.activeText?.atoms?.find { it.start < editor.selection.min && it.end >= editor.selection.min }?.node
    if (address != null || atom != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(address?.substringAfter("://") ?: inlineLabel(atom!!), Type.small, Modifier.weight(1f).padding(horizontal = 8.dp), lines = 1)
            if (address != null) {
                TextAction("Open", { context.browse(address) })
                TextAction("Remove", { editor.link(null) }, color = Tone.muted)
            } else if (atom!!.type == "pageLink") {
                atom.attrs.text("pageId")?.let { TextAction("Open", { navigator.open(Route.Note(it)) }) }
            }
        }
    }
    if (editable) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            val kind = kinds.find { it.value == editor.kind() } ?: kinds.first()
            Row(Modifier.height(44.dp).clip(Corner.small).clickable(role = Role.Button, onClickLabel = "Change the kind of block", onClick = onKind).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(kind.icon!!, size = 20.dp, tint = Tone.ink)
                Words(kind.label, Type.label, color = Tone.ink, lines = 1)
                Glyph(Icons.down, size = 14.dp, tint = Tone.muted)
            }
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(22.dp).background(Tone.line))
            Tool(Icons.checklist, "Checklist", editor.kind() == "taskList") { editor.turnInto("taskList") }
            Tool(Icons.bold, "Bold", editor.has("bold")) { editor.format("bold") }
            Tool(Icons.italic, "Italic", editor.has("italic")) { editor.format("italic") }
            Tool(Icons.strike, "Strikethrough", editor.has("strike")) { editor.format("strike") }
            Tool(Icons.code, "Code", editor.has("code")) { editor.format("code") }
            Tool(Icons.link, "Link", address != null, onClick = onLink)
            if (editor.blocks.canOutdent(active)) Tool(Icons.outdent, "Move out", onClick = editor::outdent)
            if (editor.blocks.canIndent(active)) Tool(Icons.indent, "Move in", onClick = editor::indent)
            Tool(Icons.image, "Add a picture", onClick = onPicture)
            Tool(Icons.more, "Block options", onClick = onMore)
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).clip(Corner.small).background(if (on) Tone.line else Color.Transparent).clickable(role = Role.Button, onClick = onClick).semantics { selected = on },
    contentAlignment = Alignment.Center,
) { Glyph(icon, label, tint = if (on) Tone.ink else Tone.soft, size = 20.dp) }
