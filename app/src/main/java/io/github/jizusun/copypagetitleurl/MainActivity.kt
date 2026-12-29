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
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class MainActivity : Activity() {
    private var pendingCopy: String? = null
    private var fetchingUrl: String? = null
    private var choosingUrl = false
    private var focused = false
    private lateinit var titleField: EditText
    private lateinit var urlField: EditText
    private lateinit var preview: TextView
    private lateinit var status: TextView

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
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                preview.text = MarkdownLink.format(titleField.text.toString(), urlField.text.toString())
                if (pendingCopy != null) pendingCopy = preview.text.toString()
                fetchingUrl = null
                status.text = ""
            }
            override fun afterTextChanged(s: Editable?) = Unit
        }
        titleField.addTextChangedListener(watcher)
        urlField.addTextChangedListener(watcher)
        findViewById<Button>(R.id.copy).setOnClickListener {
            if (copy(preview.text.toString())) finish()
            pendingCopy = null
        }
        if (savedInstanceState == null && intent.action == Intent.ACTION_SEND) {
            val shared = SharedPage.parse(
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
            )
            when (shared.urls.size) {
                0 -> status.setText(R.string.no_url)
                1 -> selectPage(shared.urls.single(), shared.title)
                else -> showUrlChooser()
            }
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        titleField.setText(savedInstanceState.getString("title"))
        urlField.setText(savedInstanceState.getString("url"))
        status.text = savedInstanceState.getCharSequence("status")
        pendingCopy = savedInstanceState.getString("pendingCopy")
        savedInstanceState.getString("fetchingUrl")?.let { fetchTitle(it) }
        if (savedInstanceState.getBoolean("choosingUrl")) showUrlChooser()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("title", titleField.text.toString())
        outState.putString("url", urlField.text.toString())
        outState.putCharSequence("status", status.text)
        outState.putString("pendingCopy", pendingCopy)
        outState.putString("fetchingUrl", fetchingUrl)
        outState.putBoolean("choosingUrl", choosingUrl)
    }

    private fun showUrlChooser() {
        val urls = SharedPage.parse(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(), null).urls
        choosingUrl = true
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_url)
            .setItems(urls.toTypedArray()) { _, index ->
                choosingUrl = false
                selectPage(urls[index], null)
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> choosingUrl = false }
            .setOnCancelListener { choosingUrl = false }
            .show()
    }

    private fun selectPage(url: String, title: String?) {
        urlField.setText(url)
        if (title != null) {
            titleField.setText(title)
            pendingCopy = preview.text.toString()
            copyIfFocused()
        } else {
            fetchTitle(url)
        }
    }

    private fun fetchTitle(url: String) {
        fetchingUrl = url
        status.setText(R.string.fetching)
        Thread {
            val fetched = runCatching { PageTitle.fetch(url) }.getOrNull()
            runOnUiThread {
                if (!isDestroyed && !isFinishing && fetchingUrl == url) {
                    fetchingUrl = null
                    if (urlField.text.toString() == url && titleField.text.isEmpty()) {
                        if (fetched == null) {
                            status.setText(R.string.fetch_failed)
                        } else {
                            titleField.setText(fetched)
                            pendingCopy = preview.text.toString()
                            copyIfFocused()
                        }
                    }
                }
            }
        }.start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        focused = hasFocus
        copyIfFocused()
    }

    private fun copyIfFocused() {
        if (focused) {
            pendingCopy?.let {
                copy(it)
                pendingCopy = null
            }
        }
    }

    private fun copy(text: String): Boolean {
        val url = urlField.text.toString().trim()
        val parsed = Uri.parse(url)
        if (titleField.text.isBlank() || parsed.scheme !in listOf("http", "https") ||
            parsed.host.isNullOrBlank() || url.any { it.isWhitespace() }
        ) {
            status.setText(R.string.invalid_input)
            return false
        }
        return try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("Markdown link", text))
            status.setText(R.string.copied)
            true
        } catch (_: RuntimeException) {
            status.setText(R.string.copy_failed)
            false
        }
    }
}
