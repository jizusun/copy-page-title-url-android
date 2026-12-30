package io.github.jizusun.copypagetitleurl

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareFlowTest {
    @Test
    fun `a titled share is copied only after the screen gains focus`() {
        val copied = mutableListOf<String>()
        val flow = ShareFlow { text -> copied.add(text); true }

        flow.receive("https://example.com/", "Example")
        assertEquals("[Example](https://example.com/)", flow.state.preview)
        assertEquals(emptyList<String>(), copied)

        flow.focusChanged(true)
        assertEquals(listOf("[Example](https://example.com/)"), copied)
        assertEquals(ShareFlow.Status.COPIED, flow.state.status)
    }
}
