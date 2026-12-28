package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectgraphite.strata.core.Marker
import com.projectgraphite.strata.core.Node
import com.projectgraphite.strata.core.PageRow
import com.projectgraphite.strata.core.Styled
import com.projectgraphite.strata.core.number
import com.projectgraphite.strata.core.plain
import com.projectgraphite.strata.core.styled
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.core.type
import com.projectgraphite.strata.model.Note
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.CheckCircle
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private const val PREFIX = " "
private val blue = Tone.of("blue")
private val calloutColors = mapOf("info" to "blue", "success" to "green", "warning" to "yellow", "danger" to "red")
private val reading = Type.body.copy(lineHeight = 25.sp)
private val coding = Type.body.copy(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, lineHeight = 20.sp)

fun calloutColor(tint: String): Color = Tone.of(calloutColors[tint])

private fun styleOf(node: Node): TextStyle = when (node.type) {
    "heading" -> when (node.number("level")) {
        1 -> Type.title.copy(fontSize = 24.sp, lineHeight = 31.sp)
        2 -> Type.heading.copy(fontSize = 20.sp, lineHeight = 27.sp)
        else -> Type.heading.copy(fontSize = 17.sp, lineHeight = 24.sp)
    }
    "codeBlock" -> coding
    "detailsSummary" -> reading.copy(fontWeight = FontWeight.Medium)
    else -> reading
}.let { style ->
    when (node.attrs.text("textAlign")) {
        "center" -> style.copy(textAlign = TextAlign.Center)
        "right" -> style.copy(textAlign = TextAlign.End)
        else -> style
    }
}

private fun hex(value: String?): Color? = value?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }

private fun look(mark: JsonObject): SpanStyle {
    val color = hex((mark["attrs"] as? JsonObject)?.text("color"))
    return when (mark.type) {
        "bold" -> SpanStyle(fontWeight = FontWeight.Bold)
        "italic" -> SpanStyle(fontStyle = FontStyle.Italic)
        "strike" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        "underline" -> SpanStyle(textDecoration = TextDecoration.Underline)
        "code" -> SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, background = Tone.line)
        "link" -> SpanStyle(color = blue, textDecoration = TextDecoration.Underline)
        "highlight" -> SpanStyle(background = (color ?: Tone.of("yellow")).copy(alpha = .35f))
        "textStyle" -> if (color == null) SpanStyle() else SpanStyle(color = color)
        "comment" -> SpanStyle(background = Tone.warn.copy(alpha = .2f))
        else -> SpanStyle()
    }
}

private fun Styled.painted(links: Boolean = false): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { span ->
        addStyle(look(span.mark), span.start, span.end)
        if (links && span.mark.type == "link") (span.mark["attrs"] as? JsonObject)?.text("href")?.let { addLink(LinkAnnotation.Url(it), span.start, span.end) }
    }
    atoms.forEach { addStyle(SpanStyle(color = blue, fontWeight = FontWeight.Medium), it.start, it.end) }
}

private object HiddenPrefix : OffsetMapping {
    override fun originalToTransformed(offset: Int) = (offset - PREFIX.length).coerceAtLeast(0)
    override fun transformedToOriginal(offset: Int) = offset + PREFIX.length
}

@Composable
private fun EditableText(editor: PageEditor, row: PageRow, placeholder: String, modifier: Modifier) {
    val text = remember(row.node.content) { styled(row.node.content, ::inlineLabel) }
    val painted = remember(text) { text.painted() }
    val requester = remember { FocusRequester() }
    var typed by remember { mutableStateOf(TextFieldValue(PREFIX + text.text, TextRange(PREFIX.length))) }
    val value = if (typed.text == PREFIX + text.text) typed else TextFieldValue(PREFIX + text.text, TextRange(typed.selection.start.coerceIn(PREFIX.length, text.text.length + PREFIX.length)))
    val asked = editor.focus?.takeIf { it.id == row.id }
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        typed = TextFieldValue(PREFIX + text.text, TextRange(asked.at.coerceAtMost(text.text.length) + PREFIX.length))
        requester.requestFocus()
        editor.select(row.id, TextRange(asked.at))
        editor.focus = null
    }
    BasicTextField(
        value,
        { next ->
            if (next.text == text.text && value.selection.collapsed && !next.text.startsWith(PREFIX)) {
                editor.back(row.id)
                return@BasicTextField
            }
            val kept = next.text.startsWith(PREFIX)
            val plain = next.text.removePrefix(PREFIX)
            fun at(offset: Int) = (if (kept) offset - PREFIX.length else offset).coerceIn(0, plain.length)
            if (plain == text.text) {
                typed = next.copy(PREFIX + plain, TextRange(at(next.selection.start) + PREFIX.length, at(next.selection.end) + PREFIX.length))
                editor.select(row.id, TextRange(at(next.selection.start), at(next.selection.end)))
            } else {
                val edited = text.edited(plain, at(next.selection.end), editor.typing)
                typed = if (kept && edited.text.text == plain) next else TextFieldValue(PREFIX + edited.text.text, TextRange(edited.cursor + PREFIX.length))
                editor.type(row, edited)
            }
        },
        modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) editor.select(row.id, TextRange((typed.selection.start - PREFIX.length).coerceAtLeast(0), (typed.selection.end - PREFIX.length).coerceAtLeast(0))) else editor.leave(row.id) },
        textStyle = styleOf(row.node),
        keyboardOptions = if (row.node.type == "codeBlock") KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false) else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        visualTransformation = { TransformedText(painted, HiddenPrefix) },
        cursorBrush = SolidColor(Tone.ink),
    ) { field ->
        Box {
            if (text.text.isEmpty() && (placeholder.isNotEmpty() || editor.active == row.id)) Words(placeholder.ifEmpty { "Write something" }, styleOf(row.node), color = Tone.faint, lines = 1)
            field()
        }
    }
}

@Composable
fun BlockRow(editor: PageEditor, row: PageRow, note: Note, editable: Boolean, placeholder: String, comments: Int, onComments: () -> Unit, onMenu: () -> Unit, onJump: (String) -> Unit, onCell: (Node) -> Unit) {
    val marker = row.marker
    val framed = row.tint != null || row.quoted
    val tint = row.tint?.let(::calloutColor)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter + 4.dp)
            .padding(top = if (row.node.type == "heading" && !framed) 12.dp else 0.dp)
            .then(if (tint == null) Modifier else Modifier.background(tint.copy(alpha = .12f)))
            .drawBehind { if (row.quoted) drawRect(Tone.faint, size = Size(3.dp.toPx(), size.height)) else if (tint != null) drawRect(tint, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = (if (framed) 14.dp else 0.dp) + 22.dp * row.depth, end = if (tint != null) 10.dp else 0.dp)
            .heightIn(min = 34.dp),
    ) {
        when (marker) {
            null -> Unit
            Marker.Bullet -> Words("•", reading, Modifier.width(20.dp).padding(top = 5.dp), color = Tone.muted)
            is Marker.Number -> Words("${marker.value}.", reading.copy(fontFeatureSettings = "tnum"), Modifier.width(26.dp).padding(top = 5.dp), color = Tone.muted, lines = 1)
            is Marker.Check -> Box(Modifier.offset(x = (-3).dp, y = (-5).dp).width(33.dp)) {
                CheckCircle(marker.checked, "Mark ${row.node.content.plain().ifEmpty { "this line" }} as ${if (marker.checked) "not done" else "done"}", { if (editable) editor.check(marker.itemId, !marker.checked) })
            }
            is Marker.Toggle -> IconAction(Icons.chevron, if (marker.open) "Collapse" else "Expand", { editor.turn(marker.detailsId) }, Modifier.offset(x = (-12).dp, y = (-5).dp).width(32.dp).rotate(if (marker.open) 90f else 0f), tint = Tone.muted)
        }
        val space = Modifier.weight(1f).padding(vertical = 5.dp)
        when {
            !row.editable -> Box(space) { OtherBlock(editor, row.node, note, editable, onMenu, onJump, onCell) }
            row.node.type == "codeBlock" -> Box(space.clip(Corner.field).background(Tone.surface).padding(horizontal = 14.dp, vertical = 12.dp)) { RowText(editor, row, editable, "Code") }
            else -> Box(space) { RowText(editor, row, editable, placeholder) }
        }
        if (comments > 0) IconAction(Icons.message, "$comments comments on this block", onComments, Modifier.offset(x = 10.dp, y = (-5).dp), tint = Tone.warn)
    }
}

@Composable
private fun RowText(editor: PageEditor, row: PageRow, editable: Boolean, placeholder: String) {
    val done = (row.marker as? Marker.Check)?.checked == true
    if (editable) {
        EditableText(editor, row, if (row.node.type == "heading") "Heading" else if (row.node.type == "detailsSummary") "Toggle title" else placeholder, Modifier)
    } else {
        val text = remember(row.node.content) { styled(row.node.content, ::inlineLabel).painted(links = true) }
        Text(text, color = if (done) Tone.muted else Tone.ink, style = styleOf(row.node))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OtherBlock(editor: PageEditor, node: Node, note: Note, editable: Boolean, onMenu: () -> Unit, onJump: (String) -> Unit, onCell: (Node) -> Unit) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val menu = onMenu.takeIf { editable }
    val card = Modifier.clip(Corner.field).background(Tone.surface)
    when (node.type) {
        "horizontalRule" -> Box(Modifier.fillMaxWidth().height(24.dp).then(if (menu == null) Modifier else Modifier.clickable(onClickLabel = "Divider options", onClick = menu)), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth().height(1.dp).background(Tone.line)) }
        "image" -> {
            val fileId = node.attrs.text("fileId")
            val alt = node.attrs.text("alt") ?: node.attrs.text("caption") ?: "Picture"
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (fileId == null) Words("This picture is no longer available", Type.small)
                else Picture("/notes/${note.id}/files/$fileId", alt, Modifier.fillMaxWidth(((node.number("width") ?: 100) / 100f).coerceIn(.3f, 1f)).combinedClickable(onLongClick = menu) { scope.launch { openFile(context, "/notes/${note.id}/files/$fileId", "$alt.jpg", "image/*") } })
                node.attrs.text("caption")?.takeIf(String::isNotBlank)?.let { Words(it, Type.small) }
            }
        }
        "table" -> TableBlock(node, editable, onCell, menu)
        "fileAttachment" -> {
            val name = node.attrs.text("name") ?: "File"
            Line(name, card, subtitle = node.number("size")?.let { fileSize(it.toLong()) }, leading = { Badge(Icons.file) }, onLongClick = menu) { scope.launch { openFile(context, "/notes/${note.id}/files/${node.attrs.text("fileId")}", name, node.attrs.text("mimeType")) } }
        }
        "linkCard", "youtube" -> {
            val url = node.attrs.text("url") ?: node.attrs.text("src").orEmpty()
            Line(node.attrs.text("title") ?: url, card, subtitle = node.attrs.text("siteName") ?: url.substringAfter("://").substringBefore('/'), leading = { Badge(if (node.type == "youtube") Icons.video else Icons.link, blue) }, onLongClick = menu) { context.browse(url) }
        }
        "childPage", "boardEmbed" -> {
            val id = node.attrs.text("pageId") ?: node.attrs.text("boardId")
            val target = (data(Resources.pages).orEmpty() + data(Resources.boards).orEmpty()).find { it.id == id }
            Line(target?.name ?: if (node.type == "childPage") "A page you cannot open" else "Board", card, leading = { if (target == null) Glyph(Icons.page, tint = Tone.muted) else PageMark(target) }, trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) }, onLongClick = menu) { if (id != null) navigator.open(if (node.type == "childPage") Route.Note(id) else Route.Board(id)) }
        }
        "tableOfContents" -> Column(card.fillMaxWidth().padding(vertical = 6.dp)) {
            editor.rows.filter { it.node.type == "heading" }.forEach { heading ->
                Words(heading.node.content.plain(), Type.body, Modifier.fillMaxWidth().clickable { onJump(heading.id) }.padding(start = 14.dp + 14.dp * ((heading.node.number("level") ?: 1) - 1), end = 14.dp, top = 9.dp, bottom = 9.dp), color = Tone.soft, lines = 1)
            }
        }
        else -> Column(card.fillMaxWidth().combinedClickable(onLongClick = menu) { context.browse("/pages/${note.id}") }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            node.content.plain().takeIf(String::isNotBlank)?.let { Words(it, Type.body, lines = 6) }
            Words("Open on the web to change this block", Type.small)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TableBlock(table: Node, editable: Boolean, onCell: (Node) -> Unit, onMenu: (() -> Unit)?) = Column(Modifier.horizontalScroll(rememberScrollState()).clip(Corner.small).border(1.dp, Tone.line, Corner.small)) {
    table.content.forEach { line ->
        Row(Modifier.height(IntrinsicSize.Min)) {
            line.content.forEach { cell ->
                Box(
                    Modifier
                        .width(132.dp * (cell.number("colspan") ?: 1))
                        .fillMaxHeight()
                        .heightIn(min = 44.dp)
                        .background(if (cell.type == "tableHeader") Tone.surface else Color.Transparent)
                        .drawBehind {
                            drawLine(Tone.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                            drawLine(Tone.line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
                        }
                        .combinedClickable(enabled = editable, onLongClick = onMenu) { onCell(cell) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                ) {
                    val text = remember(cell) { cell.content.map { styled(it.content, ::inlineLabel) }.reduceOrNull { all, next -> all + Styled("\n") + next } ?: Styled("") }
                    Text(text.painted(links = !editable), style = if (cell.type == "tableHeader") Type.label.copy(color = Tone.ink) else Type.small.copy(color = Tone.ink))
                }
            }
        }
    }
}
