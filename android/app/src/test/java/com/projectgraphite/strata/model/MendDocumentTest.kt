package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.Blocks
import com.projectgraphite.strata.core.Node
import com.projectgraphite.strata.core.Reply
import com.projectgraphite.strata.core.Transport
import com.projectgraphite.strata.core.applied
import com.projectgraphite.strata.core.changes
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.core.paragraph
import com.projectgraphite.strata.core.plain
import com.projectgraphite.strata.core.readNode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class PageServer(var blocks: Blocks) : Transport {
    val methods = mutableListOf<String>()

    override suspend fun send(method: String, path: String, body: String?, etag: String?, key: String?): Reply {
        methods += method
        if (method == "PATCH") blocks = blocks.applied(json.parseToJsonElement(body!!).jsonObject.getValue("ops").jsonArray.map { it.jsonObject })
        return Reply(200, json.encodeToString(Document.serializer(), Document("r", blocks.map(Node::json))), null)
    }
}

class MendDocumentTest {
    private fun line(id: String, text: String) = paragraph(listOf(Node("text", text = text)), id)
    private fun body(before: Blocks, after: Blocks) = fields("ops" to changes(before, after)).toString()
    private fun Blocks.told() = map { it.content.plain() }

    private val page = listOf(line("a", "One"), line("b", "Two"))

    @Test
    fun `a change that arrived before the connection dropped is not sent twice`() = runTest {
        val after = page + line("c", "Three")
        val server = PageServer(after)
        assertTrue(mendDocument(server, "/notes/x/document", body(page, after)))
        assertEquals(listOf("GET"), server.methods)
        assertEquals(after, server.blocks.map { readNode(it.json()) })
    }

    @Test
    fun `offline writing joins a page that others changed`() = runTest {
        val server = PageServer(listOf(line("new", "Theirs"), line("b", "Two")))
        assertTrue(mendDocument(server, "/notes/x/document", body(page, listOf(line("a", "One"), line("mine", "Mine"), line("b", "Two, edited")))))
        assertEquals(setOf("Theirs", "Mine", "Two, edited"), server.blocks.told().toSet())
        assertEquals(3, server.blocks.size)
    }

    @Test
    fun `other conflicts are left alone`() = runTest {
        val server = PageServer(page)
        assertFalse(mendDocument(server, "/tasks/x", "{}"))
        assertTrue(server.methods.isEmpty())
    }
}
