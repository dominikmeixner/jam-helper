package at.meixner.jamhelper

/** What the flow needs from Android. The real implementation lives in JamAccessibilityService. */
interface FlowHost {
    fun roots(): List<UiNode>
    fun foregroundPackage(): String?
    /** Clicks the node (or its nearest clickable parent; falls back to a tap on its bounds). */
    fun click(node: UiNode): Boolean
    fun back()
    fun launchSpotify(): Boolean
    /** Brings up ClipboardGrabActivity, which reads the copied link and opens the dashboard. */
    fun launchClipboardGrab()
    fun sleep(ms: Long)
    fun now(): Long
    fun log(msg: String)
}

sealed class FlowResult {
    /** "Link kopieren" was tapped; ClipboardGrabActivity takes it from here. */
    object CopiedToClipboard : FlowResult()

    /** Shared straight to Jam Station (or Jam Helper) via the system share sheet. */
    object SharedToTarget : FlowResult()
    data class Failed(val step: String, val reason: String) : FlowResult()
}

/**
 * The Spotify (2026, tablet layout) Jam flow, as recorded on Dominik's Galaxy Tab:
 *
 *   Erstellen (+) -> Jam -> sheet "Jam von <name>" with "Link teilen"
 *   -> Spotify share row: Link kopieren | WhatsApp | Status | Mehr
 *   -> (fallback) Mehr -> system share sheet -> Mehr -> "Jam Station"
 *
 * If a Jam is already running, the "Jam von <name>" pill above the mini player opens it,
 * and we only fetch its invite link.
 */
class JamFlow(private val host: FlowHost, private val cfg: LabelConfig) {

    fun run(): FlowResult {
        host.log("Launching Spotify")
        if (!host.launchSpotify()) return FlowResult.Failed("launch", "Spotify is not installed")
        if (!waitUntil(cfg.launchMs) { host.foregroundPackage() == cfg.spotifyPackage }) {
            return FlowResult.Failed("launch", "Spotify did not come to the front")
        }
        host.sleep(600) // let Spotify finish restoring its last screen

        if (!reachInviteSheet()) {
            return FlowResult.Failed("invite", "Could not reach the Jam invite sheet (\"Link teilen\")")
        }

        val shareLink = find("shareLink")
            ?: return FlowResult.Failed("shareLink", "\"Link teilen\" disappeared")
        host.log("Tapping Link teilen")
        val afterShare = tapAndWait(shareLink, "shareLink", listOf("copyLink", "more", "shareTarget"))
            ?: return FlowResult.Failed("shareLink", "Share options did not open")

        // Preferred: Spotify's own "Link kopieren" -> clipboard -> dashboard.
        if (afterShare.first == "copyLink") {
            host.log("Tapping Link kopieren")
            if (host.click(afterShare.second)) {
                host.sleep(500)
                host.launchClipboardGrab()
                return FlowResult.CopiedToClipboard
            }
        }

        // Fallback: Mehr -> system share sheet -> (Mehr) -> Jam Station.
        return shareViaSystemSheet()
    }

    private fun reachInviteSheet(): Boolean {
        repeat(5) { attempt ->
            host.log("Looking for the invite sheet (attempt ${attempt + 1})")
            if (find("shareLink") != null) return true

            find("invite")?.let { invite ->
                host.log("Tapping invite")
                if (tapAndWait(invite, "invite", listOf("shareLink")) != null) return true
            }

            // Check for a running Jam first, so we never start a second one.
            val pill = find("jamActive")
            if (pill != null) {
                host.log("A Jam is already running; opening it")
                tapAndWait(pill, "jamActive", listOf("shareLink", "invite"))
                return@repeat
            }

            val create = find("create")
            if (create != null) {
                host.log("Tapping Erstellen")
                val menu = tapAndWait(create, "create", listOf("jamMenuItem")) ?: return@repeat
                host.log("Tapping Jam")
                // Starting a Jam can take a moment; an already running Jam may open without the sheet.
                tapAndWait(menu.second, "jamMenuItem", listOf("shareLink", "invite"))
                return@repeat
            }

            // Probably on the full-screen player or a sub-page: go back towards Home.
            host.log("Nothing known on screen; pressing back")
            host.back()
            host.sleep(700)
            if (host.foregroundPackage() != cfg.spotifyPackage) {
                host.log("Left Spotify; relaunching")
                host.launchSpotify()
                waitUntil(cfg.launchMs) { host.foregroundPackage() == cfg.spotifyPackage }
                host.sleep(600)
            }
        }
        return find("shareLink") != null
    }

    private fun shareViaSystemSheet(): FlowResult {
        val more = waitFor(listOf("more", "shareTarget"))
            ?: return FlowResult.Failed("more", "Neither \"Link kopieren\" nor \"Mehr\" found")
        var current = more
        // Up to two "Mehr" taps: Spotify's row, then the system sheet's overflow.
        repeat(3) {
            if (current.first == "shareTarget") {
                host.log("Tapping share target")
                return if (host.click(current.second)) FlowResult.SharedToTarget
                else FlowResult.Failed("shareTarget", "Could not tap Jam Station")
            }
            host.log("Tapping Mehr")
            val before = current.second
            if (!host.click(before)) return FlowResult.Failed("more", "Could not tap Mehr")
            host.sleep(400)
            current = waitFor(listOf("shareTarget", "more"), exclude = before)
                ?: return FlowResult.Failed("shareTarget", "\"Jam Station\" not found in the share sheet")
        }
        return FlowResult.Failed("shareTarget", "\"Jam Station\" not found in the share sheet")
    }

    // ---- helpers -------------------------------------------------------------------------

    private fun find(key: String): UiNode? = NodeFinder.find(host.roots(), cfg.matcher(key))

    /** Waits until one of [keys] is on screen. Returns the key and node. */
    private fun waitFor(keys: List<String>, exclude: UiNode? = null): Pair<String, UiNode>? {
        val deadline = host.now() + cfg.stepMs
        while (true) {
            val roots = host.roots()
            for (key in keys) {
                val node = NodeFinder.find(roots, cfg.matcher(key))
                if (node != null && node != exclude) return key to node
            }
            if (host.now() >= deadline) return null
            host.sleep(cfg.pollMs)
        }
    }

    /** Taps [node] and waits for one of [next]; taps once more if the screen did not react. */
    private fun tapAndWait(node: UiNode, self: String, next: List<String>): Pair<String, UiNode>? {
        var target = node
        repeat(2) { attempt ->
            if (!host.click(target)) host.log("Click on $self reported failure")
            waitFor(next)?.let { return it }
            host.log("No reaction to $self (attempt ${attempt + 1})")
            target = find(self) ?: return null
        }
        return null
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = host.now() + timeoutMs
        while (host.now() < deadline) {
            if (condition()) return true
            host.sleep(cfg.pollMs)
        }
        return condition()
    }
}
