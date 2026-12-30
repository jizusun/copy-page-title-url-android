package io.github.jizusun.copypagetitleurl

class ShareFlow(private val copy: (String) -> Boolean) {
    enum class Status { COPIED }

    data class State(val preview: String = "", val status: Status? = null)

    var state = State()
        private set
    private var focused = false
    private var pendingCopy = false

    fun receive(text: String, subject: String?) {
        val shared = SharedPage.parse(text, subject)
        if (shared.urls.size == 1 && shared.title != null) {
            state = State(preview = MarkdownLink.format(shared.title, shared.urls.single()))
            pendingCopy = true
            copyIfFocused()
        }
    }

    fun focusChanged(focused: Boolean) {
        this.focused = focused
        copyIfFocused()
    }

    private fun copyIfFocused() {
        if (focused && pendingCopy) {
            if (copy(state.preview)) state = state.copy(status = Status.COPIED)
            pendingCopy = false
        }
    }
}
