package io.github.jizusun.copypagetitleurl

class ShareFlow(
    private val copy: (String) -> Boolean,
    private val lookup: (String, (String?) -> Unit) -> Unit = { _, complete -> complete(null) },
) {
    enum class Status { COPIED, FETCHING }

    data class State(val title: String = "", val url: String = "", val status: Status? = null) {
        val preview: String get() = MarkdownLink.format(title, url)
    }

    var state = State()
        private set
    private var focused = false
    private var pendingCopy = false
    private var lookupGeneration = 0

    fun editTitle(title: String) {
        lookupGeneration++
        state = state.copy(title = title, status = null)
    }

    fun receive(text: String, subject: String?) {
        val generation = ++lookupGeneration
        val shared = SharedPage.parse(text, subject)
        if (shared.urls.size == 1) {
            val url = shared.urls.single()
            val title = shared.title
            if (title != null) {
                state = State(title = title, url = url)
                pendingCopy = true
                copyIfFocused()
            } else {
                state = State(url = url, status = Status.FETCHING)
                lookup(url) { fetched ->
                    if (generation == lookupGeneration && fetched != null) {
                        state = state.copy(title = fetched, status = null)
                        pendingCopy = true
                        copyIfFocused()
                    }
                }
            }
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
