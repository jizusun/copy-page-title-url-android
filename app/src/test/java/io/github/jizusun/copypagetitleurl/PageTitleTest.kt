package io.github.jizusun.copypagetitleurl

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class PageTitleTest {
    @Test
    fun `fetches and decodes the page title`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("<html><head><title>Fish &amp; Chips</title></head></html>"))
            assertEquals("Fish & Chips", PageTitle.fetch(server.url("/").toString()))
        }
    }

    @Test
    fun `uses open graph title when available`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(
                """<html><head><title>Fallback</title><meta property="og:title" content="Better &amp; clearer"></head></html>""",
            ))
            assertEquals("Better & clearer", PageTitle.fetch(server.url("/").toString()))
        }
    }
}
