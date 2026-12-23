package com.projectgraphite.strata.ui.library

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Blocks
import com.projectgraphite.strata.core.Edited
import com.projectgraphite.strata.core.Node
import com.projectgraphite.strata.core.PageRow
import com.projectgraphite.strata.core.SUMMARY
import com.projectgraphite.strata.core.Span
import com.projectgraphite.strata.core.Step
import com.projectgraphite.strata.core.Styled
import com.projectgraphite.strata.core.applied
import com.projectgraphite.strata.core.changes
import com.projectgraphite.strata.core.checked
import com.projectgraphite.strata.core.find
import com.projectgraphite.strata.core.flag
import com.projectgraphite.strata.core.indent
import com.projectgraphite.strata.core.joinBack
import com.projectgraphite.strata.core.kindOf
import com.projectgraphite.strata.core.outdent
import com.projectgraphite.strata.core.paragraph
import com.projectgraphite.strata.core.rebase
import com.projectgraphite.strata.core.rows
import com.projectgraphite.strata.core.shifted
import com.projectgraphite.strata.core.split
import com.projectgraphite.strata.core.styled
import com.projectgraphite.strata.core.turnInto
import com.projectgraphite.strata.core.type
import com.projectgraphite.strata.core.without
import com.projectgraphite.strata.core.write
import com.projectgraphite.strata.model.saveDocument

private const val UNDO_STEPS = 60
private const val TYPING_PAUSE = 1_200L
private val shortcuts = mapOf("- " to "bulletList", "* " to "bulletList", "1. " to "orderedList", "[] " to "taskList", "[ ] " to "taskList", "# " to "heading1", "## " to "heading2", "### " to "heading3", "> " to "blockquote", "``` " to "codeBlock", "--- " to "horizontalRule")
private val address = Regex("""(?:^|\s)(https?://\S+)\s$""")

class Focus(val id: String, val at: Int)

class PageEditor(private val noteId: String, start: Blocks) {
    private var saved = start
    private var settled = start.ifEmpty { listOf(paragraph()) }
    private val past = ArrayDeque<Blocks>()
    private val ahead = ArrayDeque<Blocks>()
    private var typedAt = 0L
    private var typedIn: String? = null

    var blocks by mutableStateOf(settled)
        private set
    var focus by mutableStateOf<Focus?>(null)
    var active by mutableStateOf<String?>(null)
        private set
    var selection by mutableStateOf(TextRange.Zero)
        private set
    var typing by mutableStateOf<Set<String>?>(null)
        private set
    var turned by mutableStateOf(emptySet<String>())
        private set
    var steps by mutableStateOf(0 to 0)
        private set

    val changed get() = blocks != settled
    val rows: List<PageRow> by derivedStateOf { blocks.rows(::isOpen) }
    val activeText: Styled? by derivedStateOf { rows.find { it.id == active }?.let { styled(it.node.content, ::inlineLabel) } }

    fun isOpen(details: Node) = details.flag("open") != (details.id in turned)

    fun turn(detailsId: String) {
        turned = if (detailsId in turned) turned - detailsId else turned + detailsId
    }

    fun receive(server: Blocks) {
        if (server == saved) return
        val untouched = !changed
        blocks = if (untouched) server.ifEmpty { listOf(paragraph()) } else server.applied(rebase(changes(saved, blocks), server))
        saved = server
        settled = if (untouched) blocks else server
    }

    fun save() {
        if (!changed) return
        val ops = changes(saved, blocks)
        saved = blocks
        settled = blocks
        if (ops.isNotEmpty()) core.act.saveDocument(noteId, ops, blocks)
    }

    private fun change(next: Blocks, typedInto: String? = null) {
        if (next == blocks) return
        val now = System.currentTimeMillis()
        if (typedInto == null || typedInto != typedIn || now - typedAt > TYPING_PAUSE) {
            past.addLast(blocks)
            if (past.size > UNDO_STEPS) past.removeFirst()
        }
        ahead.clear()
        typedIn = typedInto
        typedAt = now
        blocks = next
        steps = past.size to 0
    }

    private fun take(step: Step) {
        change(step.blocks)
        typing = null
        step.focus?.let { focus = Focus(it, step.at) }
    }

    fun undo() = travel(past, ahead)

    fun redo() = travel(ahead, past)

    private fun travel(from: ArrayDeque<Blocks>, to: ArrayDeque<Blocks>) {
        to.addLast(blocks)
        blocks = from.removeLast()
        typedIn = null
        steps = past.size to ahead.size
    }

    fun select(id: String, range: TextRange) {
        if (id == active && range == selection) return
        active = id
        selection = range
        typing = null
    }

    fun leave(id: String) {
        if (active == id) active = null
    }

    fun type(row: PageRow, edited: Edited) {
        val code = row.node.type == "codeBlock"
        if (!code && '\n' in edited.text.text.substring(edited.from, edited.cursor)) return breakLines(row, edited)
        shortcuts[edited.text.text.take(edited.cursor)]?.takeIf { edited.from < edited.cursor && blocks.kindOf(row.id) == "paragraph" }?.let { kind ->
            return take(blocks.write(row.id, edited.text.slice(edited.cursor)).turnInto(row.id, kind))
        }
        val link = address.find(edited.text.text.substring(0, edited.cursor))?.groups?.get(1)?.takeIf { !code && edited.cursor - edited.from == 1 }
        change(blocks.write(row.id, if (link == null || edited.text.covers("link", link.range.first, link.range.last + 1)) edited.text else edited.text.marked(linkMark(link.value), link.range.first, link.range.last + 1)), row.id)
        active = row.id
        selection = TextRange(edited.cursor)
    }

    private fun breakLines(row: PageRow, edited: Edited) {
        var step = Step(blocks, row.id)
        var rest = edited.text
        var from = edited.from
        repeat(edited.text.text.substring(edited.from, edited.cursor).count { it == '\n' }) {
            val id = step.focus!!
            val at = rest.text.indexOf('\n', from)
            val before = rest.slice(0, at)
            rest = rest.slice(at + 1)
            from = 0
            step = step.blocks.write(id, before + rest).split(id, before, rest)
        }
        take(Step(step.blocks, step.focus, edited.cursor - edited.text.text.lastIndexOf('\n', edited.cursor - 1) - 1))
    }

    fun back(id: String) = take(blocks.joinBack(id, ::isOpen))

    fun indent() = onActive { it.first.indent(it.second) }

    fun outdent() = onActive { it.first.outdent(it.second) }

    fun turnInto(kind: String) = onActive { it.first.turnInto(it.second, kind) }

    fun shift(id: String, by: Int) = change(blocks.shifted(id, by))

    fun delete(id: String) = change(blocks.without(id))

    fun check(itemId: String, checked: Boolean) = change(blocks.checked(itemId, checked))

    fun put(next: Blocks) = change(next)

    fun kind(): String = active?.let(blocks::kindOf) ?: "paragraph"

    private fun onActive(run: (Pair<Blocks, String>) -> Step) {
        val id = active ?: return
        run(blocks to id).let { take(Step(it.blocks, it.focus, if (it.focus == id) selection.start else it.at)) }
    }

    fun format(type: String) {
        val id = active ?: return
        val text = activeText ?: return
        if (selection.collapsed) {
            val current = typing ?: Styled.toggles.filter { text.covers(it, selection.start, selection.start) }.toSet()
            typing = if (type in current) current - type else current + type
        } else {
            change(blocks.write(id, text.toggled(type, selection.min, selection.max)))
        }
    }

    fun has(type: String): Boolean = typing?.contains(type) ?: (activeText?.covers(type, selection.min, selection.max) == true)

    fun link(address: String?) {
        val id = active ?: return
        val text = activeText ?: return
        val span = text.spans.find { it.mark.type == "link" && it.start <= selection.min && it.end >= selection.max }
        val from = span?.start ?: selection.min
        val to = span?.end ?: selection.max
        if (address == null) change(blocks.write(id, text.without("link", from, to)))
        else if (from == to) change(blocks.write(id, text.slice(0, from) + Styled(address, listOf(Span(0, address.length, linkMark(address)))) + text.slice(from)))
        else change(blocks.write(id, text.marked(linkMark(address), from, to)))
    }

    fun insertAfter(rowId: String?, node: Node) {
        val next = paragraph()
        put(blocks.lineAfter(rowId?.removeSuffix(SUMMARY) ?: rows.last().id, listOf(node, next)))
        focus = Focus(next.id!!, 0)
    }

    private fun Blocks.lineAfter(id: String, added: List<Node>): Blocks {
        val top = firstOrNull { it.id == id || it.content.find(id) != null } ?: return this + added
        return flatMap { if (it === top) listOf(it) + added else listOf(it) }
    }
}
