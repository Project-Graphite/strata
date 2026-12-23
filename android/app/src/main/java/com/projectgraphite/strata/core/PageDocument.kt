package com.projectgraphite.strata.core

import androidx.compose.runtime.Immutable
import java.util.UUID
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

typealias Blocks = List<Node>

val itemOf = mapOf("bulletList" to "listItem", "orderedList" to "listItem", "taskList" to "taskItem")
private val items = itemOf.values.toSet()
private val frames = setOf("blockquote", "callout")
private val pruned = itemOf.keys + items + frames
private val filled = setOf("detailsContent", "column", "tableCell", "tableHeader")
private val lines = setOf("paragraph", "heading", "codeBlock")

const val SUMMARY = "/summary"

fun blockId(): String = UUID.randomUUID().toString()

fun paragraph(content: List<Node> = emptyList(), id: String = blockId()) = Node("paragraph", given("id" to id), content)

fun Node.flag(name: String): Boolean = (attrs[name] as? JsonPrimitive)?.booleanOrNull == true

fun Node.number(name: String): Int? = (attrs[name] as? JsonPrimitive)?.intOrNull

fun Node.with(vararg attrs: Pair<String, Any?>): Node = copy(attrs = JsonObject(this.attrs + fields(*attrs)))

sealed interface Marker {
    data object Bullet : Marker
    data class Number(val value: Int) : Marker
    data class Check(val itemId: String, val checked: Boolean) : Marker
    data class Toggle(val detailsId: String, val open: Boolean) : Marker
}

@Immutable
data class PageRow(val id: String, val node: Node, val depth: Int, val marker: Marker?, val quoted: Boolean, val tint: String?) {
    val editable get() = node.type in lines || node.type == "detailsSummary"
}

class Step(val blocks: Blocks, val focus: String? = null, val at: Int = 0)

fun Blocks.rows(isOpen: (Node) -> Boolean = { it.flag("open") }): List<PageRow> = buildList { addRows(this@rows, 0, null, false, null, isOpen) }

private fun MutableList<PageRow>.addRows(blocks: Blocks, depth: Int, first: Marker?, quoted: Boolean, tint: String?, isOpen: (Node) -> Boolean) {
    blocks.forEachIndexed { index, node ->
        val marker = first.takeIf { index == 0 }
        val inner = if (first != null && index > 0) depth + 1 else depth
        when (node.type) {
            in itemOf -> node.content.forEachIndexed { place, item ->
                val mark = when (node.type) {
                    "bulletList" -> Marker.Bullet
                    "orderedList" -> Marker.Number((node.number("start") ?: 1) + place)
                    else -> Marker.Check(item.id.orEmpty(), item.flag("checked"))
                }
                addRows(item.content, inner, mark, quoted, tint, isOpen)
            }
            "blockquote" -> addRows(node.content, inner, null, true, tint, isOpen)
            "callout" -> addRows(node.content, inner, null, quoted, node.attrs.text("tint") ?: "default", isOpen)
            "columns", "column" -> addRows(node.content, inner, null, quoted, tint, isOpen)
            "details" -> {
                val shown = isOpen(node)
                add(PageRow(node.id + SUMMARY, node.content.firstOrNull { it.type == "detailsSummary" } ?: Node("detailsSummary"), inner, Marker.Toggle(node.id.orEmpty(), shown), quoted, tint))
                if (shown) addRows(node.content.filter { it.type == "detailsContent" }.flatMap(Node::content), inner + 1, null, quoted, tint, isOpen)
            }
            else -> add(PageRow(node.id ?: "$depth/$index/${node.type}", node, inner, marker, quoted, tint))
        }
    }
}

fun Blocks.find(id: String): Node? = firstNotNullOfOrNull { if (it.id == id) it else if (it.type in lines) null else it.content.find(id) }

private fun Blocks.chain(id: String): List<Node> {
    forEach { node ->
        if (node.id == id) return listOf(node)
        if (node.type !in lines) node.content.chain(id).takeIf { it.isNotEmpty() }?.let { return listOf(node) + it }
    }
    return emptyList()
}

fun Blocks.replaced(id: String, with: (Node) -> List<Node>): Blocks = flatMap { node ->
    when {
        node.id == id -> with(node)
        node.content.isEmpty() || node.type in lines -> listOf(node)
        else -> node.content.replaced(id, with).let { content ->
            when {
                content == node.content -> listOf(node)
                content.isEmpty() && node.type in pruned -> emptyList()
                content.isEmpty() && node.type in filled -> listOf(node.copy(content = listOf(paragraph())))
                else -> listOf(node.copy(content = content))
            }
        }
    }
}

fun Blocks.write(rowId: String, text: Styled): Blocks =
    if (rowId.endsWith(SUMMARY)) {
        replaced(rowId.removeSuffix(SUMMARY)) { node -> listOf(node.copy(content = listOf(Node("detailsSummary", content = text.nodes())) + node.content.filter { it.type != "detailsSummary" })) }
    } else {
        replaced(rowId) { listOf(it.copy(content = if (it.type == "codeBlock") Styled(text.text).nodes(code = true) else text.nodes())) }
    }

fun Blocks.split(id: String, before: Styled, after: Styled): Step {
    if (id.endsWith(SUMMARY)) {
        val next = paragraph(after.nodes())
        return Step(
            write(id, before).replaced(id.removeSuffix(SUMMARY)) { node -> listOf(node.with("open" to true).let { details -> details.copy(content = details.content.filter { it.type == "detailsSummary" } + Node("detailsContent", content = listOf(next) + details.content.filter { it.type == "detailsContent" }.flatMap(Node::content))) }) },
            next.id,
        )
    }
    val chain = chain(id)
    val leaf = chain.last()
    val parent = chain.getOrNull(chain.lastIndex - 1)
    val empty = before.text.isEmpty() && after.text.isEmpty()
    if (parent != null && parent.type in items && parent.content.first().id == id) {
        if (empty) return outdent(id)
        val fresh = if (parent.type == "taskItem") given("id" to blockId(), "checked" to false) else given("id" to blockId())
        if (before.text.isEmpty()) return Step(replaced(parent.id!!) { listOf(Node(parent.type, fresh, listOf(paragraph())), it) }, id)
        val next = paragraph(after.nodes())
        return Step(replaced(parent.id!!) { listOf(it.copy(content = listOf(leaf.copy(content = before.nodes()))), Node(parent.type, fresh, listOf(next) + it.content.drop(1))) }, next.id)
    }
    if (empty && parent != null && parent.type in frames && parent.content.last().id == id) {
        return Step(replaced(parent.id!!) { frame -> listOfNotNull(frame.copy(content = frame.content.dropLast(1)).takeIf { it.content.isNotEmpty() }, leaf) }, id)
    }
    if (before.text.isEmpty() && after.text.isNotEmpty()) return Step(replaced(id) { listOf(paragraph(), it) }, id)
    val next = paragraph(after.nodes())
    return Step(replaced(id) { listOf(it.copy(content = before.nodes()), next) }, next.id)
}

fun Blocks.joinBack(id: String, isOpen: (Node) -> Boolean = { it.flag("open") }): Step {
    if (id.endsWith(SUMMARY)) {
        val details = find(id.removeSuffix(SUMMARY)) ?: return Step(this, id)
        val line = paragraph(details.content.filter { it.type == "detailsSummary" }.flatMap(Node::content))
        return Step(replaced(details.id!!) { listOf(line) + it.content.filter { part -> part.type == "detailsContent" }.flatMap(Node::content).filter { block -> block.type != "paragraph" || block.content.isNotEmpty() } }, line.id)
    }
    val chain = chain(id)
    val leaf = chain.last()
    val parent = chain.getOrNull(chain.lastIndex - 1)
    if (leaf.type != "paragraph") return turnInto(id, "paragraph")
    if (parent != null && parent.content.first().id == id) {
        if (parent.type in items) return outdent(id)
        if (parent.type in frames) return Step(replaced(parent.id!!) { frame -> listOfNotNull(leaf, frame.copy(content = frame.content.drop(1)).takeIf { it.content.isNotEmpty() }) }, id)
        if (parent.type == "column") return Step(this, id)
    }
    val rows = rows(isOpen)
    val previous = rows.getOrNull(rows.indexOfFirst { it.id == id } - 1)
    val empty = leaf.content.isEmpty()
    return when {
        previous == null -> if (empty && rows.size > 1) Step(replaced(id) { emptyList() }, rows[1].id) else Step(this, id)
        previous.node.type == "horizontalRule" -> Step(replaced(previous.id) { emptyList() }, id)
        !previous.editable -> if (empty) Step(replaced(id) { emptyList() }) else Step(this, id)
        previous.node.type == "detailsSummary" && !empty -> Step(this, id)
        else -> styled(previous.node.content).let { text -> Step(replaced(id) { emptyList() }.write(previous.id, text + styled(leaf.content)), previous.id, text.text.length) }
    }
}

private fun Node.asItem(type: String): Node = if (this.type == type) this else Node(type, if (type == "taskItem") given("id" to id, "checked" to false) else given("id" to id), content)

fun Blocks.canIndent(id: String): Boolean = chain(id).let { chain ->
    val at = chain.indexOfLast { it.type in items }
    at > 0 && chain[at - 1].content.first().id != chain[at].id
}

fun Blocks.canOutdent(id: String): Boolean = chain(id).any { it.type in items }

fun Blocks.indent(id: String): Step {
    if (!canIndent(id)) return Step(this, id)
    val chain = chain(id)
    val at = chain.indexOfLast { it.type in items }
    val item = chain[at]
    val list = chain[at - 1]
    val above = list.content[list.content.indexOfFirst { it.id == item.id } - 1]
    val nested = above.content.last()
    val inside = if (nested.type in itemOf) above.content.dropLast(1) + nested.copy(content = nested.content + item.asItem(itemOf.getValue(nested.type))) else above.content + Node(list.type, given("id" to blockId()), listOf(item))
    return Step(replaced(list.id!!) { listOf(it.copy(content = it.content.filter { child -> child.id != item.id }.map { child -> if (child.id == above.id) child.copy(content = inside) else child })) }, id)
}

fun Blocks.outdent(id: String): Step {
    val chain = chain(id)
    val at = chain.indexOfLast { it.type in items }
    if (at < 1) return Step(this, id)
    val item = chain[at]
    val list = chain[at - 1]
    val place = list.content.indexOfFirst { it.id == item.id }
    val before = list.content.take(place)
    val after = list.content.drop(place + 1)
    val outer = chain.getOrNull(at - 2)
    if (outer == null || outer.type !in items) {
        return Step(
            replaced(list.id!!) {
                listOfNotNull(list.copy(content = before).takeIf { before.isNotEmpty() }) + item.content + listOfNotNull((if (before.isEmpty()) list else list.with("id" to blockId(), *(if (list.type == "orderedList") arrayOf("start" to (list.number("start") ?: 1) + place) else emptyArray()))).copy(content = after).takeIf { after.isNotEmpty() })
            },
            id,
        )
    }
    val nested = item.content.last()
    val lifted = item.asItem(itemOf.getValue(chain[at - 3].type)).let {
        when {
            after.isEmpty() -> it
            nested.type == list.type -> it.copy(content = it.content.dropLast(1) + nested.copy(content = nested.content + after))
            else -> it.copy(content = it.content + list.copy(attrs = given("id" to blockId()), content = after))
        }
    }
    return Step(replaced(outer.id!!) { parent -> listOf(parent.copy(content = parent.content.mapNotNull { if (it.id == list.id) it.copy(content = before).takeIf { before.isNotEmpty() } else it }), lifted) }, id)
}

private fun Blocks.lifted(id: String): Blocks = generateSequence(this) { blocks -> if (blocks.canOutdent(id)) blocks.outdent(id).blocks else null }.last()

fun Blocks.kindOf(id: String): String {
    val chain = chain(id)
    val leaf = chain.lastOrNull() ?: return if (id.endsWith(SUMMARY)) "details" else "paragraph"
    val parent = chain.getOrNull(chain.lastIndex - 1)
    return when {
        parent != null && parent.type in items && parent.content.first().id == id -> chain[chain.lastIndex - 2].type
        leaf.type == "heading" -> "heading${leaf.number("level") ?: 1}"
        leaf.type == "paragraph" && parent != null && parent.type in frames -> parent.type
        else -> leaf.type
    }
}

fun Blocks.turnInto(id: String, kind: String): Step {
    if (id.endsWith(SUMMARY)) return if (kind == "details") Step(this, id) else joinBack(id).let { step -> if (kind == "paragraph") step else step.blocks.turnInto(step.focus!!, kind) }
    val current = kindOf(id)
    if (current == kind) return if (kind == "paragraph") Step(this, id) else turnInto(id, "paragraph")
    if (kind in itemOf && current in itemOf) {
        return chain(id).let { chain -> chain[chain.lastIndex - 2] }.let { list -> Step(replaced(list.id!!) { listOf(Node(kind, given("id" to list.id), list.content.map { it.asItem(itemOf.getValue(kind)) })) }, id) }
    }
    val free = lifted(id).let { blocks -> if (current in frames) blocks.chain(id).let { chain -> blocks.replaced(chain[chain.lastIndex - 1].id!!) { it.content } } else blocks }
    val leaf = free.find(id)!!
    val text = styled(leaf.content)
    val line = paragraph(text.nodes(), id)
    return when (kind) {
        in itemOf -> Step(free.replaced(id) { listOf(Node(kind, given("id" to blockId()), listOf(Node(itemOf.getValue(kind), if (kind == "taskList") given("id" to blockId(), "checked" to false) else given("id" to blockId()), listOf(line))))) }.joinedLists(id), id)
        "blockquote" -> Step(free.replaced(id) { listOf(Node(kind, given("id" to blockId()), listOf(line))) }, id)
        "callout" -> Step(free.replaced(id) { listOf(Node(kind, given("id" to blockId(), "tint" to "default"), listOf(line))) }, id)
        "codeBlock" -> Step(free.replaced(id) { listOf(Node(kind, given("id" to id), Styled(text.text).nodes(code = true))) }, id)
        "details" -> blockId().let { details -> Step(free.replaced(id) { listOf(Node(kind, given("id" to details, "open" to true), listOf(Node("detailsSummary", content = text.nodes()), Node("detailsContent", content = listOf(paragraph()))))) }, details + SUMMARY) }
        "horizontalRule" -> paragraph().let { next -> Step(free.replaced(id) { listOfNotNull(it.takeIf { text.text.isNotEmpty() }, Node(kind, given("id" to blockId())), next) }, next.id) }
        "table" -> {
            val rows = List(3) { row -> Node("tableRow", content = List(3) { Node(if (row == 0) "tableHeader" else "tableCell", given("colspan" to 1, "rowspan" to 1), listOf(paragraph())) }) }
            Step(free.replaced(id) { listOfNotNull(it.takeIf { text.text.isNotEmpty() }, Node(kind, given("id" to blockId()), rows), paragraph()) })
        }
        "paragraph" -> Step(free.replaced(id) { listOf(line) }, id)
        else -> Step(free.replaced(id) { listOf(Node("heading", given("id" to id, "level" to kind.removePrefix("heading").toInt()), text.nodes())) }, id)
    }
}

private fun Blocks.joinedLists(id: String): Blocks {
    val chain = chain(id)
    val list = chain[chain.lastIndex - 2]
    fun join(siblings: Blocks): Blocks = siblings.fold(emptyList()) { kept, node ->
        val last = kept.lastOrNull()
        if (last != null && last.type == list.type && node.type == list.type && (last.id == list.id || node.id == list.id)) kept.dropLast(1) + (if (node.id == list.id) last else node).copy(content = last.content + node.content) else kept + node
    }
    val parent = chain.getOrNull(chain.lastIndex - 3) ?: return join(this)
    return parent.id?.let { parentId -> replaced(parentId) { listOf(it.copy(content = join(it.content))) } } ?: this
}

private fun Blocks.unit(id: String): String {
    if (id.endsWith(SUMMARY)) return id.removeSuffix(SUMMARY)
    val chain = chain(id)
    return chain.getOrNull(chain.lastIndex - 1)?.takeIf { it.type in items && it.content.first().id == id }?.id ?: id
}

fun Blocks.without(id: String): Blocks = replaced(unit(id)) { emptyList() }

fun Blocks.shifted(id: String, by: Int): Blocks {
    val unit = unit(id)
    fun swap(siblings: Blocks): Blocks {
        val from = siblings.indexOfFirst { it.id == unit }
        if (from < 0) return siblings.map { if (it.text != null || it.type in lines) it else it.copy(content = swap(it.content)) }
        val to = from + by
        return if (to in siblings.indices) siblings.toMutableList().apply { add(to, removeAt(from)) } else siblings
    }
    return swap(this)
}

fun Blocks.checked(itemId: String, checked: Boolean): Blocks = replaced(itemId) { listOf(it.with("checked" to checked)) }

private class Changes {
    val deletes = mutableListOf<JsonObject>()
    val rebuilt = mutableListOf<JsonObject>()
    val rest = mutableListOf<JsonObject>()

    fun add(other: Changes) {
        deletes += other.deletes
        rebuilt += other.rebuilt
        rest += other.rest
    }
}

private fun setOp(node: Node) = fields("op" to "set", "id" to node.id, "node" to node.json())

fun changes(before: Blocks, after: Blocks): List<JsonObject> = Changes().also { compareChildren(null, before, after, it) }.run { deletes + rebuilt + rest }

private fun compareChildren(parent: String?, before: Blocks, after: Blocks, out: Changes) {
    val place = if (parent == null) emptyArray() else arrayOf<Pair<String, Any?>>("parent" to parent)
    val wanted = after.map { it.id!! }
    before.filter { it.id !in wanted }.forEach { out.deletes += fields("op" to "delete", "id" to it.id) }
    val old = before.associateBy { it.id!! }
    val current = before.map { it.id!! }.filter { it in wanted }.toMutableList()
    after.forEachIndexed { index, node ->
        val id = node.id!!
        val previous = wanted.getOrNull(index - 1)
        val known = old[id]
        if (known == null) {
            out.rest += fields("op" to "insert", *place, "after" to previous, "node" to node.json())
            current.add(index, id)
        } else {
            if (current[index] != id) {
                out.rest += fields("op" to "move", "id" to id, *place, "after" to previous)
                current.remove(id)
                current.add(index, id)
            }
            compare(known, node, out)
        }
    }
}

private fun compare(before: Node, after: Node, out: Changes): Boolean {
    if (before == after) return true
    val attempt = Changes()
    val content = { node: Node -> if (node.type == "details") node.content.last().content else node.content }
    val fits = before.type == after.type && before.attrs == after.attrs && before.type !in lines && before.type != "detailsSummary" && when (before.type) {
        in pruned, "details" ->
            (before.type != "details" || before.content.size == 2 && after.content.size == 2 && before.content[0] == after.content[0]) &&
                (content(before) + content(after)).all { it.id != null } &&
                content(before).any { old -> content(after).any { it.id == old.id } } &&
                true.also { compareChildren(after.id, content(before), content(after), attempt) }
        else -> before.content.size == after.content.size && before.content.zip(after.content).all { (old, new) -> old.id == new.id && old.text == null && new.text == null && compare(old, new, attempt) }
    }
    if (fits) out.add(attempt) else if (after.id == null) return false else (if (before.type in lines) out.rest else out.rebuilt).add(setOp(after))
    return true
}

private fun Blocks.placed(op: JsonObject, node: Node): Blocks? {
    val after = op.text("after")
    val parent = op.text("parent")
    if (after != null) return if (find(after) == null) null else replaced(after) { listOf(it, node) }
    if (parent == null) return listOf(node) + this
    return if (find(parent) == null) null else replaced(parent) { holder ->
        listOf(if (holder.type == "details") holder.copy(content = holder.content.map { if (it.type == "detailsContent") it.copy(content = listOf(node) + it.content) else it }) else holder.copy(content = listOf(node) + holder.content))
    }
}

fun Blocks.changedBy(op: JsonObject): Blocks {
    val id = op.text("id")
    val node = (op["node"] as? JsonObject)?.let(::readNode)
    return when (op.text("op")) {
        "set" -> replaced(id!!) { listOf(node!!.with("id" to id)) }
        "delete" -> replaced(id!!) { emptyList() }
        "insert" -> placed(op, node!!) ?: this
        else -> find(id!!)?.let { moved -> replaced(id) { emptyList() }.placed(op, moved) } ?: this
    }
}

private fun Node.ids(): List<String> = listOfNotNull(id) + if (type in lines) emptyList() else content.flatMap(Node::ids)

fun rebase(ops: List<JsonObject>, onto: Blocks): List<JsonObject> {
    var blocks = onto
    return ops.mapNotNull { op ->
        val id = op.text("id")
        val node = (op["node"] as? JsonObject)?.let(::readNode)
        val end = fields("op" to "insert", "after" to blocks.lastOrNull()?.id)
        fun appended(node: Node) = JsonObject(end + ("node" to (if (node.type in items) Node(if (node.type == "taskItem") "taskList" else "bulletList", given("id" to blockId()), listOf(node)) else node).json()))
        val fitted = when (op.text("op")) {
            "set" -> blocks.find(id!!).let { found -> if (found == null) appended(node!!.with("id" to id)) else op.takeIf { found != node } }
            "insert" -> when {
                blocks.find(node!!.id!!) != null -> setOp(node).takeIf { blocks.find(node.id!!) != node }
                node.ids().any { blocks.find(it) != null } -> null
                blocks.placed(op, node) == null -> appended(node)
                else -> op
            }
            "move" -> op.takeIf { blocks.find(id!!) != null && blocks.replaced(id) { emptyList() }.placed(op, Node("paragraph")) != null }
            else -> op.takeIf { blocks.find(id!!) != null }
        }
        if (fitted != null) blocks = blocks.changedBy(fitted)
        fitted
    }
}

fun Blocks.applied(ops: List<JsonObject>): Blocks = ops.fold(this) { blocks, op -> blocks.changedBy(op) }
