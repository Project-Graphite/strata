package com.projectgraphite.strata.core

import kotlin.random.Random
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageDocumentTest {
    private fun words(text: String, vararg marks: String) = Node("text", text = text, marks = marks.map { mark(it) })
    private fun line(id: String, text: String = "") = paragraph(if (text.isEmpty()) emptyList() else listOf(words(text)), id)
    private fun item(id: String, vararg content: Node) = Node("listItem", given("id" to id), content.toList())
    private fun list(id: String, vararg content: Node) = Node("bulletList", given("id" to id), content.toList())
    private fun quote(id: String, vararg content: Node) = Node("blockquote", given("id" to id), content.toList())
    private fun toggle(id: String, title: String, vararg content: Node) = Node("details", given("id" to id, "open" to true), listOf(Node("detailsSummary", content = listOf(words(title))), Node("detailsContent", content = content.toList())))
    private fun table(id: String, vararg cells: Node) = Node("table", given("id" to id), listOf(Node("tableRow", content = cells.map { Node("tableCell", given("colspan" to 1), listOf(it)) })))
    private fun Blocks.text(id: String) = styled(find(id)!!.content)
    private fun Blocks.splitAt(id: String, at: Int) = split(id, text(id).slice(0, at), text(id).slice(at))
    private fun Blocks.outline(): String = rows().joinToString("\n") { "${"  ".repeat(it.depth)}${when (val marker = it.marker) { Marker.Bullet -> "- "; is Marker.Number -> "${marker.value}. "; is Marker.Check -> if (marker.checked) "[x] " else "[ ] "; is Marker.Toggle -> "> "; null -> "" }}${it.node.content.plain()}" }

    private val page = listOf(
        line("a", "Alpha"),
        list("l", item("i1", line("p1", "One")), item("i2", line("p2", "Two"), list("n", item("i3", line("p3", "Three")), item("i4", line("p4", "Four")))), item("i5", line("p5", "Five"))),
        quote("q", line("q1", "Said"), line("q2", "More")),
        toggle("d", "Fold", line("d1", "Inside")),
        table("t", line("c1", "1"), line("c2", "2")),
        Node("somethingNewer", given("id" to "new", "sides" to 3), listOf(Node("inner", content = listOf(words("kept", "newerMark"))))),
        line("z", "Omega"),
    )

    @Test
    fun `a page keeps every node, attribute and mark through JSON`() {
        val source = """{"type":"paragraph","attrs":{"id":"p","textAlign":"center"},"content":[{"type":"text","text":"bold","marks":[{"type":"bold"},{"type":"link","attrs":{"href":"https://example.com"}}]},{"type":"mention","attrs":{"id":"x","label":"Plan"}},{"type":"hardBreak"},{"type":"text","text":"tail"}]}"""
        assertEquals(json.parseToJsonElement(source).jsonObject, readNode(json.parseToJsonElement(source).jsonObject).json())
    }

    @Test
    fun `enter splits a paragraph and keeps the id on the first half`() {
        val step = page.splitAt("a", 2)
        assertEquals("Al", step.blocks.text("a").text)
        assertEquals("pha", step.blocks.text(step.focus!!).text)
        assertEquals(1, step.blocks.indexOfFirst { it.id == step.focus })
        assertEquals(listOf("set", "insert"), changes(page, step.blocks).mapNotNull { it.text("op") }.sortedDescending())
    }

    @Test
    fun `enter at the start of a line leaves that line and its comments alone`() {
        val step = page.splitAt("z", 0)
        assertEquals("z", step.focus)
        assertEquals("Omega", step.blocks.last().content.plain())
        assertEquals(listOf("insert"), changes(page, step.blocks).map { it.text("op") })
    }

    @Test
    fun `enter in a list makes the next item and hands it the nested list`() {
        assertEquals("Alpha\n- One\n- T\n- wo\n  - Three\n  - Four\n- Five", page.splitAt("p2", 1).blocks.take(2).outline())
    }

    @Test
    fun `enter on an empty item leaves the list`() {
        val blocks = listOf(list("l", item("i1", line("p1", "One")), item("i2", line("p2")), item("i3", line("p3", "Three"))))
        val step = blocks.splitAt("p2", 0)
        assertEquals(listOf("bulletList", "paragraph", "bulletList"), step.blocks.map(Node::type))
        assertEquals(step.blocks, blocks.applied(changes(blocks, step.blocks)))
    }

    @Test
    fun `enter on an empty last line leaves a quote`() {
        val blocks = listOf(quote("q", line("q1", "Said"), line("q2")))
        assertEquals(listOf("blockquote", "paragraph"), blocks.splitAt("q2", 0).blocks.map(Node::type))
    }

    @Test
    fun `backspace at the start joins the line to the one before`() {
        val blocks = listOf(paragraph(listOf(words("Buy ", "bold")), "a"), line("b", "milk"))
        val step = blocks.joinBack("b")
        assertEquals(listOf(paragraph(listOf(words("Buy ", "bold"), words("milk")), "a")), step.blocks)
        assertEquals("a", step.focus)
        assertEquals(4, step.at)
    }

    @Test
    fun `backspace steps a heading and an item down before joining`() {
        val heading = listOf(Node("heading", given("id" to "h", "level" to 2), listOf(words("Plan"))))
        assertEquals("paragraph", heading.joinBack("h").blocks.single().type)
        assertEquals("Alpha\n- One\nTwo\n- Three\n- Four\n- Five", page.joinBack("p2").blocks.take(5).outline())
    }

    @Test
    fun `backspace never removes an image or table that is followed by text`() {
        val blocks = listOf(Node("image", given("id" to "i", "fileId" to "f")), line("p", "Caption"))
        assertEquals(blocks, blocks.joinBack("p").blocks)
    }

    @Test
    fun `an item goes in under the item above and back out again`() {
        val inside = page.indent("p5").blocks
        assertEquals("Alpha\n- One\n- Two\n  - Three\n  - Four\n  - Five", inside.take(2).outline())
        assertEquals("Alpha\n- One\n- Two\n  - Three\n  - Four\n- Five", inside.outdent("p5").blocks.take(2).outline())
        assertFalse(page.canIndent("p1"))
        assertFalse(page.canIndent("a"))
        assertEquals("Alpha\n- One\n- Two\n- Three\n  - Four\n- Five", page.outdent("p3").blocks.take(2).outline())
    }

    @Test
    fun `a line turns into other kinds and joins the list above it`() {
        val listed = page.take(2).plus(line("b", "Six")).turnInto("b", "bulletList").blocks
        assertEquals("Alpha\n- One\n- Two\n  - Three\n  - Four\n- Five\n- Six", listed.outline())
        assertEquals("[ ] One", page.turnInto("p1", "taskList").blocks.outline().lines()[1])
        assertEquals("heading2", page.turnInto("p4", "heading2").blocks.kindOf("p4"))
        assertEquals("paragraph", page.turnInto("q1", "blockquote").blocks.kindOf("q1"))
        val code = listOf(paragraph(listOf(words("let", "bold"), Node("hardBreak"), words("go")), "c")).turnInto("c", "codeBlock").blocks.single()
        assertEquals(listOf(words("let\ngo")), code.content)
    }

    @Test
    fun `changes are small and reach the block that changed`() {
        val cell = page.write("c2", Styled("22"))
        assertEquals(listOf("set" to "c2"), changes(page, cell).map { it.text("op") to it.text("id") })
        val checked = listOf(Node("taskList", given("id" to "l"), listOf(Node("taskItem", given("id" to "i", "checked" to false), listOf(line("p", "Milk"))))))
        assertEquals(listOf("set" to "i"), changes(checked, checked.checked("i", true)).map { it.text("op") to it.text("id") })
        assertEquals(listOf("move"), changes(page, page.shifted("z", -1)).map { it.text("op") })
        assertEquals(emptyList<JsonObject>(), changes(page, page))
    }

    @Test
    fun `blocks this app does not know are never touched`() {
        var blocks: Blocks = page
        listOf("a", "p2", "q1", "z").forEach { blocks = blocks.splitAt(it, 1).blocks }
        assertEquals(page.find("new"), blocks.find("new"))
        assertTrue(changes(page, blocks).none { "somethingNewer" in it.toString() })
    }

    @Test
    fun `random editing always turns into changes that rebuild the page`() {
        val random = Random(7)
        val kinds = listOf("paragraph", "heading2", "bulletList", "orderedList", "taskList", "blockquote", "callout", "codeBlock", "details", "horizontalRule", "table")
        repeat(400) {
            var blocks: Blocks = page
            repeat(random.nextInt(1, 7)) {
                val row = blocks.rows().filter(PageRow::editable).ifEmpty { return@repeat }.random(random)
                val text = styled(row.node.content)
                val at = random.nextInt(text.text.length + 1)
                blocks = when (random.nextInt(9)) {
                    0 -> if (row.node.type == "codeBlock") blocks else blocks.split(row.id, text.slice(0, at), text.slice(at)).blocks
                    1 -> blocks.joinBack(row.id).blocks
                    2 -> blocks.indent(row.id).blocks
                    3 -> blocks.outdent(row.id).blocks
                    4, 5 -> blocks.turnInto(row.id, kinds.random(random)).blocks
                    6 -> blocks.without(row.id)
                    7 -> blocks.shifted(row.id, if (random.nextBoolean()) 1 else -1)
                    else -> blocks.write(row.id, text.edited(text.text.substring(0, at) + "x" + text.text.substring(at), at + 1).text)
                }
            }
            val ops = changes(page, blocks)
            assertEquals(blocks, page.applied(ops))
            assertEquals(emptyList<JsonObject>(), rebase(ops, page).filterNot(ops::contains))
        }
    }

    @Test
    fun `a change that already arrived is not repeated`() {
        val step = page.splitAt("a", 2)
        val ops = changes(page, step.blocks)
        assertEquals(emptyList<JsonObject>(), rebase(ops, step.blocks))
    }

    @Test
    fun `edits survive a page that changed underneath`() {
        val mine = page.splitAt("a", 5).let { it.blocks.write(it.focus!!, Styled("Mine")) }.write("z", Styled("Omega!"))
        val theirs = page.filter { it.id != "a" && it.id != "z" } + line("new-line", "Theirs")
        val merged = theirs.applied(rebase(changes(page, mine), theirs)).map { it.content.plain() }
        assertTrue("Mine" in merged && "Theirs" in merged && "Omega!" in merged)
        assertNull(theirs.applied(rebase(changes(page, page.without("p1")), theirs)).find("p1"))
    }
}
