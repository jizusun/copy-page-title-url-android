package io.github.jizusun.copypagetitleurl

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var flow: ShareFlow
    private lateinit var titleField: EditText
    private lateinit var urlField: EditText
    private lateinit var preview: TextView
    private lateinit var status: TextView
    private var rendering = false
    private var chooser: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        if (Build.VERSION.SDK_INT >= 35) {
            findViewById<View>(R.id.content).setOnApplyWindowInsetsListener { view, windowInsets ->
                val insets = windowInsets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
                )
                view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
                windowInsets
            }
        }
        titleField = findViewById(R.id.title)
        urlField = findViewById(R.id.url)
        preview = findViewById(R.id.preview)
        status = findViewById(R.id.status)
        val mainHandler = Handler(Looper.getMainLooper())
        flow = ShareFlow(
            copy = ::copyToClipboard,
            validate = ::validLink,
            lookup = { url, complete ->
                Thread {
                    val title = runCatching { PageTitle.fetch(url) }.getOrNull()
                    mainHandler.post { complete(title) }
                }.start()
            },
        )
        titleField.addTextChangedListener(watchText { flow.editTitle(it) })
        urlField.addTextChangedListener(watchText { flow.editUrl(it) })
        findViewById<Button>(R.id.copy).setOnClickListener {
            if (flow.copyNow()) finish()
        }
        flow.observe(::render)
        if (savedInstanceState == null && intent.action == Intent.ACTION_SEND) {
            flow.receive(
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
            )
        }
    }

    private fun watchText(onChange: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            if (!rendering) onChange(s.toString())
        }
        override fun afterTextChanged(s: Editable?) = Unit
    }

    private fun render(state: ShareFlow.State) {
        rendering = true
        if (titleField.text.toString() != state.title) titleField.setText(state.title)
        if (urlField.text.toString() != state.url) urlField.setText(state.url)
        rendering = false
        preview.text = state.preview
        val message = when (state.status) {
            ShareFlow.Status.COPIED -> R.string.copied
            ShareFlow.Status.FETCHING -> R.string.fetching
            ShareFlow.Status.FETCH_FAILED -> R.string.fetch_failed
            ShareFlow.Status.COPY_FAILED -> R.string.copy_failed
            ShareFlow.Status.INVALID_INPUT -> R.string.invalid_input
            ShareFlow.Status.NO_URL -> R.string.no_url
            null -> null
        }
        if (message == null) status.text = "" else status.setText(message)
        if (state.choices.isNotEmpty() && chooser == null) {
            chooser = AlertDialog.Builder(this)
                .setTitle(R.string.choose_url)
                .setItems(state.choices.toTypedArray()) { _, index -> flow.selectUrl(state.choices[index]) }
                .setNegativeButton(android.R.string.cancel) { _, _ -> flow.cancelSelection() }
                .setOnCancelListener { flow.cancelSelection() }
                .create()
            chooser?.setOnDismissListener { chooser = null }
            chooser?.show()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (::flow.isInitialized) flow.focusChanged(hasFocus)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val snapshot = flow.snapshot()
        outState.putString("share.title", snapshot.state.title)
        outState.putString("share.url", snapshot.state.url)
        outState.putString("share.status", snapshot.state.status?.name)
        outState.putStringArrayList("share.choices", ArrayList(snapshot.state.choices))
        outState.putBoolean("share.pendingCopy", snapshot.pendingCopy)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        val status = savedInstanceState.getString("share.status")?.let { ShareFlow.Status.valueOf(it) }
        flow.restore(
            ShareFlow.Snapshot(
                state = ShareFlow.State(
                    title = savedInstanceState.getString("share.title").orEmpty(),
                    url = savedInstanceState.getString("share.url").orEmpty(),
                    status = status,
                    choices = savedInstanceState.getStringArrayList("share.choices").orEmpty(),
                ),
                pendingCopy = savedInstanceState.getBoolean("share.pendingCopy"),
            ),
        )
    }

    override fun onDestroy() {
        flow.close()
        chooser?.dismiss()
        super.onDestroy()
    }

    private fun copyToClipboard(text: String): Boolean = try {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("Markdown link", text))
        true
    } catch (_: RuntimeException) {
        false
    }
}

private fun validLink(title: String, rawUrl: String): Boolean {
    val url = rawUrl.trim()
    val parsed = Uri.parse(url)
    return title.isNotBlank() && parsed.scheme in listOf("http", "https") &&
        !parsed.host.isNullOrBlank() && url.none { it.isWhitespace() }
}
