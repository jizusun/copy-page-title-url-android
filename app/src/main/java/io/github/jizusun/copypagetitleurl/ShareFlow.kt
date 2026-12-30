package io.github.jizusun.copypagetitleurl

/** Call methods and complete lookups on one thread; close when the owner is destroyed. */
internal class ShareFlow(
    copy: (String) -> Boolean,
    private val lookup: (String, (String?) -> Unit) -> Unit,
    private val validate: (String, String) -> Boolean,
) {
    enum class Status { COPIED, FETCHING, FETCH_FAILED, COPY_FAILED, INVALID_INPUT, NO_URL }

    data class State(
        val title: String = "",
        val url: String = "",
        val status: Status? = null,
        val choices: List<String> = emptyList(),
    ) {
        val preview: String get() =
            if (title.isEmpty() && url.isEmpty()) "" else MarkdownLink.format(title, url)
    }
    data class Snapshot(val state: State, val pendingCopy: Boolean)

    private var observer: ((State) -> Unit)? = null
    private var copyAction: ((String) -> Boolean)? = copy
    var state = State()
        private set(value) {
            field = value
            observer?.invoke(value)
        }
    private var focused = false
    private var pendingCopy = false
    private var lookupGeneration = 0

    fun observe(observer: (State) -> Unit) {
        this.observer = observer
        observer(state)
    }

    fun close() {
        lookupGeneration++
        observer = null
        copyAction = null
    }

    fun snapshot() = Snapshot(state, pendingCopy)

    fun restore(snapshot: Snapshot) {
        lookupGeneration++
        state = snapshot.state
        pendingCopy = snapshot.pendingCopy
        if (state.status == Status.FETCHING) {
            selectPage(state.url, null)
        } else {
            copyIfFocused()
        }
    }

    fun editTitle(title: String) {
        lookupGeneration++
        state = state.copy(title = title, status = null)
    }

    fun editUrl(url: String) {
        lookupGeneration++
        state = state.copy(url = url, status = null)
    }

    fun copyNow(): Boolean {
        pendingCopy = false
        if (!validate(state.title, state.url)) {
            state = state.copy(status = Status.INVALID_INPUT)
            return false
        }
        val success = copyAction?.invoke(state.preview) == true
        state = state.copy(status = if (success) Status.COPIED else Status.COPY_FAILED)
        return success
    }

    fun selectUrl(url: String) {
        if (url in state.choices) selectPage(url, null)
    }

    fun cancelSelection() {
        state = state.copy(choices = emptyList())
    }

    fun receive(text: String, subject: String?) {
        lookupGeneration++
        pendingCopy = false
        val shared = SharedPage.parse(text, subject)
        when (shared.urls.size) {
            0 -> state = State(status = Status.NO_URL)
            1 -> selectPage(shared.urls.single(), shared.title)
            in 2..Int.MAX_VALUE -> state = State(choices = shared.urls)
        }
    }

    private fun selectPage(url: String, title: String?) {
        val generation = ++lookupGeneration
        pendingCopy = false
        if (title != null) {
            state = State(title = title, url = url)
            pendingCopy = true
            copyIfFocused()
        } else {
            state = State(url = url, status = Status.FETCHING)
            lookup(url) { fetched ->
                if (generation == lookupGeneration) {
                    if (fetched == null) {
                        state = state.copy(status = Status.FETCH_FAILED)
                    } else {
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
            copyNow()
        }
    }
}
