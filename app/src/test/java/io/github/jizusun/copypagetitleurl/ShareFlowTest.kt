package io.github.jizusun.copypagetitleurl

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareFlowTest {
    private fun newFlow(
        copy: (String) -> Boolean,
        lookup: (String, (String?) -> Unit) -> Unit = { _, complete -> complete(null) },
        validate: (String, String) -> Boolean = { _, _ -> true },
    ) = ShareFlow(copy, lookup, validate)

    @Test
    fun `a titled share is copied only after the screen gains focus`() {
        val copied = mutableListOf<String>()
        val flow = newFlow(copy = { text -> copied.add(text); true })

        flow.receive("https://example.com/", "Example")
        assertEquals("[Example](https://example.com/)", flow.state.preview)
        assertEquals(emptyList<String>(), copied)

        flow.focusChanged(true)
        assertEquals(listOf("[Example](https://example.com/)"), copied)
        assertEquals(ShareFlow.Status.COPIED, flow.state.status)
    }

    @Test
    fun `a missing title is fetched before the link is copied`() {
        val copied = mutableListOf<String>()
        var complete: ((String?) -> Unit)? = null
        val flow = newFlow(
            copy = { text -> copied.add(text); true },
            lookup = { _, callback -> complete = callback },
        )
        flow.focusChanged(true)
        flow.receive("https://example.com/", null)
        assertEquals(ShareFlow.Status.FETCHING, flow.state.status)
        assertEquals(emptyList<String>(), copied)

        complete!!("Fetched")
        assertEquals("[Fetched](https://example.com/)", flow.state.preview)
        assertEquals(listOf("[Fetched](https://example.com/)"), copied)
    }

    @Test
    fun `editing during lookup preserves user input when the lookup finishes`() {
        val copied = mutableListOf<String>()
        var complete: ((String?) -> Unit)? = null
        val flow = newFlow(
            copy = { text -> copied.add(text); true },
            lookup = { _, callback -> complete = callback },
        )
        flow.focusChanged(true)
        flow.receive("https://example.com/", null)
        flow.editTitle("Manual")
        complete!!("Stale")
        assertEquals("[Manual](https://example.com/)", flow.state.preview)
        assertEquals(null, flow.state.status)
        assertEquals(emptyList<String>(), copied)
    }

    @Test
    fun `multiple shared urls require a selection before fetching`() {
        val requests = mutableListOf<String>()
        val flow = newFlow(
            copy = { true },
            lookup = { url, _ -> requests.add(url) },
        )
        flow.receive("https://a.example\nhttps://b.example", null)
        assertEquals(listOf("https://a.example", "https://b.example"), flow.state.choices)
        assertEquals(emptyList<String>(), requests)
        flow.selectUrl("https://b.example")
        assertEquals(emptyList<String>(), flow.state.choices)
        assertEquals(listOf("https://b.example"), requests)
        assertEquals(ShareFlow.Status.FETCHING, flow.state.status)
    }

    @Test
    fun `failed lookup keeps the url available for a manual title`() {
        var complete: ((String?) -> Unit)? = null
        val flow = newFlow(copy = { true }, lookup = { _, callback -> complete = callback })
        flow.receive("https://example.com/", null)
        complete!!(null)
        assertEquals("https://example.com/", flow.state.url)
        assertEquals(ShareFlow.Status.FETCH_FAILED, flow.state.status)
    }

    @Test
    fun `manual copy keeps the screen open if copying fails`() {
        val flow = newFlow(copy = { false })
        flow.editUrl("https://example.com/")
        flow.editTitle("Manual")
        assertEquals(false, flow.copyNow())
        assertEquals(ShareFlow.Status.COPY_FAILED, flow.state.status)
        assertEquals("[Manual](https://example.com/)", flow.state.preview)
    }

    @Test
    fun `restoring a completed share does not copy it again`() {
        val copied = mutableListOf<String>()
        val original = newFlow(copy = { text -> copied.add(text); true })
        original.receive("https://example.com/", "Example")
        original.focusChanged(true)
        val restored = newFlow(copy = { text -> copied.add(text); true })
        restored.restore(original.snapshot())
        restored.focusChanged(true)
        assertEquals(listOf("[Example](https://example.com/)"), copied)
        assertEquals(original.state, restored.state)
    }

    @Test
    fun `restoring a pending lookup resumes it`() {
        val requests = mutableListOf<String>()
        var complete: ((String?) -> Unit)? = null
        val original = newFlow(copy = { true }, lookup = { _, _ -> })
        original.receive("https://example.com/", null)
        val restored = newFlow(
            copy = { true },
            lookup = { url, callback -> requests.add(url); complete = callback },
        )
        restored.restore(original.snapshot())
        assertEquals(listOf("https://example.com/"), requests)
        complete!!("Fetched")
        assertEquals("[Fetched](https://example.com/)", restored.state.preview)
    }

    @Test
    fun `invalid input is not sent to the clipboard`() {
        val copied = mutableListOf<String>()
        val flow = newFlow(
            copy = { text -> copied.add(text); true },
            validate = { title, _ -> title.isNotBlank() },
        )
        flow.editUrl("https://example.com/")
        assertEquals(false, flow.copyNow())
        assertEquals(ShareFlow.Status.INVALID_INPUT, flow.state.status)
        assertEquals(emptyList<String>(), copied)
    }

    @Test
    fun `observers receive completed lookup state`() {
        var complete: ((String?) -> Unit)? = null
        val states = mutableListOf<ShareFlow.State>()
        val flow = newFlow(copy = { true }, lookup = { _, callback -> complete = callback })
        flow.observe { states.add(it) }
        flow.receive("https://example.com/", null)
        complete!!("Fetched")
        assertEquals("[Fetched](https://example.com/)", states.last().preview)
    }

    @Test
    fun `sharing text without a url reports the problem`() {
        val flow = newFlow(copy = { true })
        flow.receive("No link here", null)
        assertEquals(ShareFlow.Status.NO_URL, flow.state.status)
    }

    @Test
    fun `closed flow ignores pending lookup results`() {
        val copied = mutableListOf<String>()
        var complete: ((String?) -> Unit)? = null
        val flow = newFlow(
            copy = { text -> copied.add(text); true },
            lookup = { _, callback -> complete = callback },
        )
        flow.focusChanged(true)
        flow.receive("https://example.com/", null)
        flow.close()
        complete!!("Stale")
        assertEquals(emptyList<String>(), copied)
        assertEquals("", flow.state.title)
    }

    @Test
    fun `restoring a pending copy after focus copies exactly once`() {
        val copied = mutableListOf<String>()
        val original = newFlow(copy = { true })
        original.receive("https://example.com/", "Example")
        val restored = newFlow(copy = { text -> copied.add(text); true })
        restored.focusChanged(true)
        restored.restore(original.snapshot())
        assertEquals(listOf("[Example](https://example.com/)"), copied)
        restored.focusChanged(true)
        assertEquals(1, copied.size)
    }
}
