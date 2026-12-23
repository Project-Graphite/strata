package com.projectgraphite.strata.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTextTest {
    private fun words(text: String, vararg marks: String) = Node("text", text = text, marks = marks.map { mark(it) })
    private val mention = Node("mention", given("id" to "x", "label" to "Sara"))
    private val content = listOf(words("Buy "), words("oat", "bold"), words(" milk "), mention, Node("hardBreak"), words("now"))

    @Test
    fun `marks, mentions and line breaks survive a round trip`() {
        assertEquals("Buy oat milk @Sara\nnow", styled(content).text)
        assertEquals(content, styled(content).nodes())
    }

    @Test
    fun `typing inside and at the end of bold text stays bold, before it does not`() {
        val text = styled(listOf(words("a "), words("bc", "bold"), words(" d")))
        assertEquals(listOf(words("a "), words("bxc", "bold"), words(" d")), text.edited("a bxc d", 4).text.nodes())
        assertEquals(listOf(words("a "), words("bcx", "bold"), words(" d")), text.edited("a bcx d", 5).text.nodes())
        assertEquals(listOf(words("a x"), words("bc", "bold"), words(" d")), text.edited("a xbc d", 3).text.nodes())
    }

    @Test
    fun `links do not grow and chosen formatting wins`() {
        val link = mark("link", "href" to "https://example.com")
        val text = Styled("site", listOf(Span(0, 4, link)))
        assertEquals(listOf(Node("text", text = "site", marks = listOf(link)), words("s")), text.edited("sites", 5).text.nodes())
        assertEquals(listOf(words("a"), words("b", "italic")), Styled("a").edited("ab", 2, setOf("italic")).text.nodes())
        assertEquals(listOf(words("a", "bold"), words("b")), styled(listOf(words("a", "bold"))).edited("ab", 2, emptySet()).text.nodes())
    }

    @Test
    fun `deleting into a mention removes all of it`() {
        val edited = styled(content).edited("Buy oat milk @Sar\nnow", 17)
        assertEquals("Buy oat milk \nnow", edited.text.text)
        assertEquals(13, edited.cursor)
        assertTrue(edited.text.atoms.isEmpty())
    }

    @Test
    fun `repeated letters are placed where the cursor was`() {
        val text = styled(listOf(words("a", "bold"), words("aa")))
        assertEquals(listOf(words("a", "bold"), words("aaa")), text.edited("aaaa", 3).text.nodes())
    }

    @Test
    fun `formatting toggles over a selection and splits with the text`() {
        val bold = Styled("one two").toggled("bold", 0, 3)
        assertEquals(listOf(words("one", "bold"), words(" two")), bold.nodes())
        assertEquals(Styled("one two"), bold.toggled("bold", 0, 3))
        assertEquals(listOf(words("e", "bold"), words(" t")), bold.slice(2, 5).nodes())
        assertEquals(bold, bold.slice(0, 2) + bold.slice(2))
    }
}
