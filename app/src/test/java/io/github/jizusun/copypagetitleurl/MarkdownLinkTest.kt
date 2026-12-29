package io.github.jizusun.copypagetitleurl

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownLinkTest {
    @Test
    fun `formats a title and url as a markdown link`() {
        assertEquals(
            "[Example](https://example.com/)",
            MarkdownLink.format("Example", "https://example.com/"),
        )
    }

    @Test
    fun `keeps special characters and whitespace valid on one line`() {
        assertEquals(
            "[A \\[page\\] \\\\ title](https://example.com/a\\(b\\))",
            MarkdownLink.format(" A [page]\n\\ title ", "https://example.com/a(b)"),
        )
    }

    @Test
    fun `preserves markdown syntax and entity references literally`() {
        assertEquals(
            "[\\*Intro\\* \\`code\\` \\<tag\\> \\&copy;](https://example.com/?q=\\&copy;)",
            MarkdownLink.format("*Intro* `code` <tag> &copy;", "https://example.com/?q=&copy;"),
        )
    }
}
