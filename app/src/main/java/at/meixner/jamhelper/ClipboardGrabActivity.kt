package at.meixner.jamhelper

import android.app.Activity
import android.content.ClipboardManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Android 10+ only lets the focused app read the clipboard, so this invisible activity takes focus
 * for a moment right after "Link kopieren", reads the Jam link and hands it to the dashboard.
 */
class ClipboardGrabActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Safety net in case focus never arrives.
        handler.postDelayed({ grab() }, 3000)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) handler.postDelayed({ grab() }, 150)
    }

    private fun grab() {
        if (done || isFinishing) return
        done = true
        handler.removeCallbacksAndMessages(null)
        val text = try {
            val cm = getSystemService(ClipboardManager::class.java)
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (e: Exception) {
            null
        }
        val link = LinkExtractor.extract(text)
        if (link != null) {
            Dashboard.openWithLink(this, link)
        } else {
            Fallback.show(this, "no Jam link on the clipboard")
        }
        finish()
    }
}
