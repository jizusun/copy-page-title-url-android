package io.github.jizusun.copypagetitleurl

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.Insets
import android.os.Looper
import android.text.SpannableString
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 37])
class MainActivityTest {
    @Test
    @Config(sdk = [37])
    fun `content avoids system bars cutouts and the keyboard`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.systemBars(), Insets.of(0, 20, 0, 24))
            .setInsets(WindowInsets.Type.displayCutout(), Insets.of(80, 0, 0, 0))
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 100))
            .build()
        content.dispatchApplyWindowInsets(insets)
        assertTrue(content.paddingLeft >= 80)
        assertTrue(content.paddingTop >= 20)
        assertTrue(content.paddingBottom >= 100)
    }

    @Test
    fun `copy remains reachable with a long preview in a short window`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.findViewById<EditText>(R.id.title).setText("A very long title ".repeat(80))
        val root = activity.findViewById<View>(android.R.id.content)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(150, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 600, 150)
        val button = activity.findViewById<Button>(R.id.copy)
        button.requestRectangleOnScreen(Rect(0, 0, button.width, button.height), true)
        val rootLocation = IntArray(2)
        val buttonLocation = IntArray(2)
        root.getLocationInWindow(rootLocation)
        button.getLocationInWindow(buttonLocation)
        assertTrue(button.height > 0)
        assertTrue(buttonLocation[1] >= rootLocation[1])
        assertTrue(buttonLocation[1] + button.height <= rootLocation[1] + root.height)
    }

    @Test
    fun `recreation resumes an unfinished title lookup`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("<title>Old</title>").setBodyDelay(1, TimeUnit.SECONDS))
            server.enqueue(MockResponse().setBody("<title>Fetched</title>"))
            val context = ApplicationProvider.getApplicationContext<Context>()
            val url = server.url("/").toString()
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
            }
            val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
            assertTrue(server.takeRequest(2, TimeUnit.SECONDS) != null)
            controller.recreate()
            controller.get().onWindowFocusChanged(true)
            val expected = "[Fetched]($url)"
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            while (controller.get().findViewById<TextView>(R.id.preview).text.toString() != expected &&
                System.nanoTime() < deadline
            ) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            assertEquals(expected, controller.get().findViewById<TextView>(R.id.preview).text.toString())
        }
    }

    @Test
    fun `editing during lookup clears the fetching status and preserves the edit`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("<title>Fetched</title>").setBodyDelay(1, TimeUnit.SECONDS))
            val context = ApplicationProvider.getApplicationContext<Context>()
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, server.url("/").toString())
            }
            val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
            assertEquals("Fetching page title…", activity.findViewById<TextView>(R.id.status).text.toString())
            activity.findViewById<EditText>(R.id.title).setText("Manual")
            assertEquals("", activity.findViewById<TextView>(R.id.status).text.toString())
        }
    }

    @Test
    fun `recreation preserves edits without repeating an automatic copy`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://example.com/")
            putExtra(Intent.EXTRA_SUBJECT, "Example")
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        controller.get().onWindowFocusChanged(true)
        controller.get().findViewById<EditText>(R.id.title).setText("Edited")
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("other", "other"))
        controller.recreate()
        controller.get().onWindowFocusChanged(true)
        assertEquals("Edited", controller.get().findViewById<EditText>(R.id.title).text.toString())
        assertEquals("other", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun `sharing styled text copies its url`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, SpannableString("https://example.com/"))
            putExtra(Intent.EXTRA_SUBJECT, "Example")
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
        activity.onWindowFocusChanged(true)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("[Example](https://example.com/)", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun `sharing a titled url previews and copies the markdown link`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://example.com/")
            putExtra(Intent.EXTRA_SUBJECT, "Example")
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
        activity.onWindowFocusChanged(true)
        assertEquals("[Example](https://example.com/)", activity.findViewById<TextView>(R.id.preview).text.toString())
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("[Example](https://example.com/)", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun `user can edit the title and copy again`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://example.com/")
            putExtra(Intent.EXTRA_SUBJECT, "Example")
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
        activity.onWindowFocusChanged(true)
        activity.findViewById<EditText>(R.id.title).setText("Edited")
        activity.findViewById<Button>(R.id.copy).performClick()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("[Edited](https://example.com/)", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun `sharing a url without a title fetches and copies its page title`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("<title>Fetched title</title>"))
            val context = ApplicationProvider.getApplicationContext<Context>()
            val url = server.url("/").toString()
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
            }
            val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
            activity.onWindowFocusChanged(true)
            val expected = "[Fetched title]($url)"
            repeat(100) {
                shadowOf(Looper.getMainLooper()).idle()
                if (activity.findViewById<TextView>(R.id.preview).text.toString() == expected) return@repeat
                Thread.sleep(25)
            }
            assertEquals(expected, activity.findViewById<TextView>(R.id.preview).text.toString())
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals(expected, clipboard.primaryClip?.getItemAt(0)?.text.toString())
        }
    }

    @Test
    fun `failed title lookup preserves url and lets user copy a manual title`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(500))
            val context = ApplicationProvider.getApplicationContext<Context>()
            val url = server.url("/").toString()
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
            }
            val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
            activity.onWindowFocusChanged(true)
            repeat(100) {
                shadowOf(Looper.getMainLooper()).idle()
                if (activity.findViewById<TextView>(R.id.status).text.toString().contains("enter a title")) return@repeat
                Thread.sleep(25)
            }
            assertEquals("Could not fetch the title. Please enter a title.", activity.findViewById<TextView>(R.id.status).text.toString())
            assertEquals(url, activity.findViewById<EditText>(R.id.url).text.toString())
            activity.findViewById<EditText>(R.id.title).setText("Manual")
            activity.findViewById<Button>(R.id.copy).performClick()
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("[Manual]($url)", clipboard.primaryClip?.getItemAt(0)?.text.toString())
        }
    }

    @Test
    fun `user chooses which url to use when multiple are shared`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("<title>Selected</title>"))
            val context = ApplicationProvider.getApplicationContext<Context>()
            val first = server.url("/first").toString()
            val second = server.url("/second").toString()
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "$first\n$second")
            }
            val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            dialog.listView.performItemClick(dialog.listView.getChildAt(1), 1, 1)
            assertEquals(second, activity.findViewById<EditText>(R.id.url).text.toString())
        }
    }

    @Test
    fun `copy rejects an empty title without overwriting the clipboard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("existing", "existing"))
        activity.findViewById<EditText>(R.id.url).setText("https://example.com/")
        activity.findViewById<Button>(R.id.copy).performClick()
        assertEquals("existing", clipboard.primaryClip?.getItemAt(0)?.text.toString())
        assertEquals("Enter a title and a valid web URL.", activity.findViewById<TextView>(R.id.status).text.toString())
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `successful manual copy returns to the previous app`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://example.com/")
            putExtra(Intent.EXTRA_SUBJECT, "Example")
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
        activity.onWindowFocusChanged(true)
        activity.findViewById<Button>(R.id.copy).performClick()
        assertTrue(activity.isFinishing)
    }
}
