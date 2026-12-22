package at.meixner.jamhelper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Wraps an AccessibilityNodeInfo. Equality follows the underlying node (same view, same window). */
class A11yNode(val info: AccessibilityNodeInfo) : UiNode {
    override val text: CharSequence? get() = info.text
    override val description: CharSequence? get() = info.contentDescription
    override val isVisible: Boolean get() = info.isVisibleToUser
    override val children: List<UiNode>
        get() = (0 until info.childCount).mapNotNull { info.getChild(it)?.let(::A11yNode) }

    override fun equals(other: Any?) = other is A11yNode && other.info == info
    override fun hashCode() = info.hashCode()
}

class JamAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "JamHelper"

        @Volatile
        var instance: JamAccessibilityService? = null
            private set
    }

    private val main = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)

    private var volumeServer: VolumeServer? = null
    private var addressWatcher: ScheduledExecutorService? = null

    override fun onServiceConnected() {
        instance = this
        applyVolumeSettings()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // The flow polls the screen itself; events are not needed.
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        stopVolume()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        stopVolume()
        super.onDestroy()
    }

    // ---- volume remote ------------------------------------------------------------------------

    /** The address phones open, e.g. http://192.168.1.50:8765, or null without Wi-Fi. */
    fun volumeRemoteUrl(): String? = LanAddress.current()?.let { "http://$it:${VolumeServer.PORT}" }

    val isVolumeRunning: Boolean get() = volumeServer?.isRunning == true

    /** Starts or stops the phone volume remote to match the setting. Safe to call repeatedly. */
    @Synchronized
    fun applyVolumeSettings() {
        if (!Prefs.volumeEnabled(this)) {
            stopVolume()
            return
        }
        if (volumeServer?.isRunning != true) {
            val app = applicationContext
            val api = VolumeApi(AndroidVolume(app), pin = { Prefs.volumePin(app) }, capPercent = { Prefs.volumeCap(app) })
            volumeServer = VolumeServer(VolumeServer.PORT, api).also {
                if (!it.start()) toast("Jam Helper: volume remote could not start (port ${VolumeServer.PORT} busy)")
            }
        }
        if (addressWatcher == null) {
            addressWatcher = Executors.newSingleThreadScheduledExecutor().also {
                it.scheduleWithFixedDelay({ checkAddress(force = false) }, 5, 60, TimeUnit.SECONDS)
            }
        }
    }

    /** When the tablet's address changes, tell the dashboard so its Volume QR stays correct. */
    fun checkAddress(force: Boolean) {
        val url = volumeRemoteUrl() ?: return
        if (!isVolumeRunning || running.get()) return
        if (!force && url == Prefs.lastVolumeUrl(this)) return
        Prefs.setLastVolumeUrl(this, url)
        main.post {
            try {
                Dashboard.sendVolumeUrl(this, url)
            } catch (e: Exception) {
                Log.w(TAG, "Could not open dashboard", e)
            }
        }
    }

    @Synchronized
    private fun stopVolume() {
        addressWatcher?.shutdownNow()
        addressWatcher = null
        volumeServer?.stop()
        volumeServer = null
    }

    /** Starts the Jam flow on a worker thread. Returns false if one is already running. */
    fun startFlow(): Boolean {
        if (!running.compareAndSet(false, true)) return false
        val cfg = try {
            Prefs.labels(this)
        } catch (e: Exception) {
            running.set(false)
            toast("Jam Helper: label config is broken (${e.message})")
            return false
        }
        thread(name = "JamFlow") {
            val log = StringBuilder()
            val host = RealHost(cfg, log)
            val result = try {
                JamFlow(host, cfg).run()
            } catch (e: Exception) {
                Log.e(TAG, "Flow crashed", e)
                FlowResult.Failed("crash", e.toString())
            }
            Log.i(TAG, "Flow result: $result")
            if (result is FlowResult.Failed) {
                writeReport("Flow failed at step '${result.step}': ${result.reason}", log)
                main.post { Fallback.show(this, result.reason) }
            }
            running.set(false)
        }
        return true
    }

    /** Captures whatever is on screen after [delayMs], for updating labels. */
    fun scheduleDump(delayMs: Long) {
        toast("Jam Helper: open the Spotify screen now; capturing in ${delayMs / 1000} s")
        main.postDelayed({
            thread(name = "JamDump") {
                Prefs.screenDump(this).writeText(header("Screen dump") + ScreenDumper.dump(currentRoots()))
                toast("Jam Helper: screen captured. Open Jam Helper → Share last screen dump.")
            }
        }, delayMs)
    }

    // ---- internals --------------------------------------------------------------------------

    private fun currentRoots(): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { result.add(it) }
        try {
            windows.mapNotNull { it.root }.forEach { root -> if (result.none { it == root }) result.add(root) }
        } catch (e: Exception) {
            // windows can throw while the screen is changing
        }
        return result
    }

    private fun header(title: String): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val version = try {
            packageManager.getPackageInfo("com.spotify.music", 0).versionName
        } catch (e: Exception) {
            "not installed"
        }
        return "$title — $ts\nAndroid SDK ${android.os.Build.VERSION.SDK_INT}, " +
            "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Spotify $version\n\n"
    }

    private fun writeReport(summary: String, log: StringBuilder) {
        try {
            Prefs.failureReport(this).writeText(
                header("Failure report") + summary + "\n\nSteps:\n" + log +
                    "\nScreen at failure:\n" + ScreenDumper.dump(currentRoots()),
            )
        } catch (e: Exception) {
            Log.e(TAG, "Could not write report", e)
        }
    }

    private fun toast(msg: String) = main.post { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }

    private inner class RealHost(private val cfg: LabelConfig, private val steps: StringBuilder) : FlowHost {
        override fun roots(): List<UiNode> = currentRoots().map(::A11yNode)

        override fun foregroundPackage(): String? = rootInActiveWindow?.packageName?.toString()

        override fun click(node: UiNode): Boolean {
            val info = (node as A11yNode).info
            // Walk up a few levels to the nearest clickable container (e.g. a row or button).
            var current: AccessibilityNodeInfo? = info
            var depth = 0
            while (current != null && depth < 5) {
                if (current.isClickable && current.isEnabled) {
                    if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                }
                current = current.parent
                depth++
            }
            // Nothing clickable: tap the centre of the element we found (bounds come from the node, not hardcoded).
            val r = Rect()
            info.getBoundsInScreen(r)
            if (r.isEmpty) return false
            val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
                .build()
            return dispatchGesture(gesture, null, null)
        }

        override fun back() {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }

        override fun launchSpotify(): Boolean {
            val intent = packageManager.getLaunchIntentForPackage(cfg.spotifyPackage) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            startActivity(intent)
            return true
        }

        override fun launchClipboardGrab() {
            startActivity(
                Intent(this@JamAccessibilityService, ClipboardGrabActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }

        override fun sleep(ms: Long) = SystemClock.sleep(ms)
        override fun now(): Long = SystemClock.uptimeMillis()
        override fun log(msg: String) {
            Log.i(TAG, msg)
            steps.append("• ").append(msg).append('\n')
        }
    }
}
