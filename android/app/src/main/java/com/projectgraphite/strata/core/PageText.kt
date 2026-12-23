package com.projectgraphite.strata.core

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val nothing = JsonObject(emptyMap())
private val sticky = setOf("bold", "italic", "strike", "underline", "highlight", "textStyle", "code")

@Immutable
data class Node(val type: String, val attrs: JsonObject = nothing, val content: List<Node> = emptyList(), val text: String? = null, val marks: List<JsonObject> = emptyList()) {
    val id: String? get() = attrs.text("id")

    fun json(): JsonObject = JsonObject(
        buildMap {
            put("type", JsonPrimitive(type))
            if (attrs.isNotEmpty()) put("attrs", attrs)
            if (content.isNotEmpty()) put("content", JsonArray(content.map(Node::json)))
            if (text != null) put("text", JsonPrimitive(text))
            if (marks.isNotEmpty()) put("marks", JsonArray(marks))
        },
    )
}

fun readNode(value: JsonObject): Node = Node(
    value.text("type").orEmpty(),
    value["attrs"] as? JsonObject ?: nothing,
    (value["content"] as? JsonArray).orEmpty().map { readNode(it as JsonObject) },
    value.text("text"),
    (value["marks"] as? JsonArray).orEmpty().map { it as JsonObject },
)

fun mark(type: String, vararg attrs: Pair<String, Any?>): JsonObject = if (attrs.isEmpty()) fields("type" to type) else fields("type" to type, "attrs" to fields(*attrs))

val JsonObject.type: String get() = text("type").orEmpty()

data class Span(val start: Int, val end: Int, val mark: JsonObject)

data class Atom(val start: Int, val end: Int, val node: Node)

class Edited(val text: Styled, val from: Int, val cursor: Int)

fun atomLabel(node: Node): String = when (node.type) {
    "mention", "personMention" -> "@${node.attrs.text("label") ?: "someone"}"
    "pageLink" -> "Linked page"
    else -> "[${node.type}]"
}

data class Styled(val text: String, val spans: List<Span> = emptyList(), val atoms: List<Atom> = emptyList()) {
    fun nodes(code: Boolean = false): List<Node> {
        val breaks = if (code) emptyList() else text.indices.filter { text[it] == '\n' }
        val cuts = (listOf(0, text.length) + spans.flatMap { listOf(it.start, it.end) } + atoms.flatMap { listOf(it.start, it.end) } + breaks.flatMap { listOf(it, it + 1) }).toSortedSet().toList()
        return cuts.zipWithNext().mapNotNull { (start, end) ->
            val atom = atoms.find { it.start <= start && it.end >= end }
            when {
                atom != null -> atom.node.takeIf { atom.start == start }
                start in breaks -> Node("hardBreak")
                else -> Node("text", text = text.substring(start, end), marks = spans.filter { it.start <= start && it.end >= end }.map(Span::mark))
            }
        }
    }

    fun slice(from: Int, to: Int = text.length): Styled = Styled(
        text.substring(from, to),
        spans.mapNotNull { span -> span.copy(start = maxOf(span.start, from) - from, end = minOf(span.end, to) - from).takeIf { it.start < it.end } },
        atoms.filter { it.start >= from && it.end <= to }.map { it.copy(start = it.start - from, end = it.end - from) },
    )

    operator fun plus(other: Styled): Styled = Styled(
        text + other.text,
        joined(spans + other.spans.map { it.copy(start = it.start + text.length, end = it.end + text.length) }),
        atoms + other.atoms.map { it.copy(start = it.start + text.length, end = it.end + text.length) },
    )

    fun covers(type: String, start: Int, end: Int): Boolean =
        if (start == end) spans.any { it.mark.type == type && (it.start < start || start == 0 && it.start == 0) && it.end >= start } else (start until end).all { at -> spans.any { it.mark.type == type && it.start <= at && it.end > at } }

    fun toggled(type: String, start: Int, end: Int): Styled = if (covers(type, start, end)) without(type, start, end) else marked(mark(type), start, end)

    fun marked(mark: JsonObject, start: Int, end: Int): Styled = without(mark.type, start, end).let { it.copy(spans = joined(it.spans + Span(start, end, mark))) }

    fun without(type: String, start: Int, end: Int): Styled = copy(
        spans = spans.flatMap { span ->
            if (span.mark.type != type || span.end <= start || span.start >= end) listOf(span)
            else listOf(span.copy(end = start), span.copy(start = end)).filter { it.start < it.end }
        },
    )

    fun edited(next: String, cursor: Int, typing: Set<String>? = null): Edited {
        val room = minOf(next.length - cursor, text.length)
        val tail = (0 until room).firstOrNull { text[text.length - 1 - it] != next[next.length - 1 - it] } ?: room
        var start = minOf(text.length, next.length) - tail
        start = (0 until start).firstOrNull { text[it] != next[it] } ?: start
        var end = text.length - tail
        val inserted = next.substring(start, next.length - tail)
        atoms.filter { if (start == end) it.start < start && it.end > start else it.start < end && it.end > start }.forEach {
            start = minOf(start, it.start)
            end = maxOf(end, it.end)
        }
        val grown = start + inserted.length
        fun moved(at: Int) = at + inserted.length - (end - start)
        val result = Styled(
            text.substring(0, start) + inserted + text.substring(end),
            joined(
                spans.map { span ->
                    val continues = start == end && span.end == start && span.start < start && span.mark.type in sticky
                    val from = if (span.start < start || span.start == start && (start == 0 && span.mark.type in sticky || end > start)) span.start else if (span.start >= end) moved(span.start) else grown
                    val to = if (continues) grown else if (span.end <= start) span.end else if (span.end >= end) moved(span.end) else start
                    span.copy(start = from, end = to)
                }.filter { it.start < it.end },
            ),
            atoms.mapNotNull { atom -> if (atom.end <= start) atom else if (atom.start >= end) atom.copy(start = moved(atom.start), end = moved(atom.end)) else null },
        )
        return Edited(if (typing == null || inserted.isEmpty()) result else sticky.fold(result) { text, type -> if (type in typing) text.marked(mark(type), start, grown) else if (type in toggles) text.without(type, start, grown) else text }, start, grown)
    }

    private fun joined(spans: List<Span>): List<Span> = spans.fold(emptyList()) { kept, span ->
        val touching = kept.find { it.mark == span.mark && it.end >= span.start && it.start <= span.end }
        if (touching == null) kept + span else kept - touching + Span(minOf(touching.start, span.start), maxOf(touching.end, span.end), span.mark)
    }

    companion object {
        val toggles = setOf("bold", "italic", "strike", "code")
    }
}

fun styled(content: List<Node>, label: (Node) -> String = ::atomLabel): Styled {
    val text = StringBuilder()
    val spans = mutableListOf<Span>()
    val atoms = mutableListOf<Atom>()
    content.forEach { node ->
        val start = text.length
        when {
            node.text != null -> {
                text.append(node.text)
                node.marks.forEach { mark ->
                    val before = spans.indexOfLast { it.mark == mark && it.end == start }
                    if (before < 0) spans += Span(start, text.length, mark) else spans[before] = spans[before].copy(end = text.length)
                }
            }
            node.type == "hardBreak" -> text.append('\n')
            else -> {
                text.append(label(node))
                atoms += Atom(start, text.length, node)
            }
        }
    }
    return Styled(text.toString(), spans, atoms)
}

fun List<Node>.plain(): String = joinToString("") { node -> node.text ?: if (node.type == "hardBreak") "\n" else if (node.content.isEmpty()) atomLabel(node) else node.content.plain() }
