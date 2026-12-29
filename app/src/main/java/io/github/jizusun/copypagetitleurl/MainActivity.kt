package io.github.jizusun.copypagetitleurl

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
            copy(preview.text.toString())
            pendingCopy = null
        }
        if (intent.action == Intent.ACTION_SEND) {
            val shared = SharedPage.parse(
                intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty(),
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
            )
            if (shared.urls.size == 1) {
                urlField.setText(shared.urls.single())
                if (shared.title != null) {
                    titleField.setText(shared.title)
                    pendingCopy = preview.text.toString()
                } else {
                    val url = shared.urls.single()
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

    private fun copy(text: String) {
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("Markdown link", text))
            status.setText(R.string.copied)
        } catch (_: RuntimeException) {
            status.setText(R.string.copy_failed)
        }
    }
}
