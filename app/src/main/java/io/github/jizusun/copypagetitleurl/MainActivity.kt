package io.github.jizusun.copypagetitleurl

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class MainActivity : Activity() {
    private var pendingCopy: String? = null
    private var focused = false
    private lateinit var titleField: EditText
    private lateinit var urlField: EditText
    private lateinit var preview: TextView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        titleField = findViewById(R.id.title)
        urlField = findViewById(R.id.url)
        preview = findViewById(R.id.preview)
        status = findViewById(R.id.status)
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                preview.text = MarkdownLink.format(titleField.text.toString(), urlField.text.toString())
                if (pendingCopy != null) pendingCopy = preview.text.toString()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        }
        titleField.addTextChangedListener(watcher)
        urlField.addTextChangedListener(watcher)
        findViewById<Button>(R.id.copy).setOnClickListener {
            if (copy(preview.text.toString())) finish()
            pendingCopy = null
        }
        if (intent.action == Intent.ACTION_SEND) {
            val shared = SharedPage.parse(
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
            )
            when (shared.urls.size) {
                0 -> status.setText(R.string.no_url)
                1 -> selectPage(shared.urls.single(), shared.title)
                else -> AlertDialog.Builder(this)
                    .setTitle(R.string.choose_url)
                    .setItems(shared.urls.toTypedArray()) { _, index -> selectPage(shared.urls[index], null) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun selectPage(url: String, title: String?) {
        urlField.setText(url)
        if (title != null) {
            titleField.setText(title)
            pendingCopy = preview.text.toString()
            copyIfFocused()
        } else {
            status.setText(R.string.fetching)
            Thread {
                val fetched = runCatching { PageTitle.fetch(url) }.getOrNull()
                runOnUiThread {
                    if (!isDestroyed && urlField.text.toString() == url && titleField.text.isEmpty()) {
                        if (fetched == null) {
                            status.setText(R.string.fetch_failed)
                        } else {
                            titleField.setText(fetched)
                            pendingCopy = preview.text.toString()
                            copyIfFocused()
                        }
                    }
                }
            }.start()
        }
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
