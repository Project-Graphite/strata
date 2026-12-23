package com.projectgraphite.strata.core

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextTest {
    @Test
    fun `plain text survives the round trip`() {
        val written = RichText.of("First line\n\nThird line")
        assertTrue(RichText.isPlain(written))
        assertEquals("First line\n\nThird line", RichText.plain(written))
        assertNull(RichText.of("  "))
    }

    @Test
    fun `formatted text is read but not called plain`() {
        val document = json.parseToJsonElement("""{"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"Bold","marks":[{"type":"bold"}]}]},{"type":"bulletList","content":[{"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"One"}]}]}]}]}""") as JsonObject
        assertFalse(RichText.isPlain(document))
        assertEquals("Bold\n• One", RichText.plain(document))
    }
}
