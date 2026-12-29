package io.github.jizusun.copypagetitleurl

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedPageTest {
    @Test
    fun `extracts a single shared url and its title`() {
        assertEquals(
            SharedPage(listOf("https://example.com/article"), "Example article"),
            SharedPage.parse("Example article\nhttps://example.com/article", null),
        )
    }

    @Test
    fun `does not associate a title when multiple urls are shared`() {
        assertEquals(
            SharedPage(listOf("https://a.example", "https://b.example"), null),
            SharedPage.parse("Two pages https://a.example https://b.example", "Two pages"),
        )
    }

    @Test
    fun `does not treat a subject containing only the url as a title`() {
        assertEquals(
            SharedPage(listOf("https://example.com/"), null),
            SharedPage.parse("https://example.com/", "https://example.com/"),
        )
    }

    @Test
    fun `does not mistake surrounding commentary for a page title`() {
        assertEquals(
            SharedPage(listOf("https://example.com/"), null),
            SharedPage.parse("Check this out: https://example.com/", null),
        )
    }

    @Test
    fun `excludes surrounding punctuation while preserving balanced url parentheses`() {
        assertEquals(
            listOf("https://example.com/a(b)", "https://example.org/page"),
            SharedPage.parse("Read (https://example.com/a(b)), then https://example.org/page.", null).urls,
        )
    }

    @Test
    fun `preserves punctuation in a standalone shared url`() {
        assertEquals(
            listOf("https://example.com/path!"),
            SharedPage.parse("https://example.com/path!", null).urls,
        )
    }
}
