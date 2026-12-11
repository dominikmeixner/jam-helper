package at.meixner.jamhelper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** A simulated Spotify, built from the screens in the 2026-12-11 screen recording. */
class JamFlowTest {

    class Node(
        override val text: CharSequence?,
        override val children: List<UiNode> = emptyList(),
        override val description: CharSequence? = null,
        override val isVisible: Boolean = true,
        val onClick: (() -> Unit)? = null,
    ) : UiNode

    inner class FakeHost : FlowHost {
        var screen: List<UiNode> = emptyList()
        var spotifyInstalled = true
        var foreground: String? = "com.sec.android.app.launcher"
        var time = 0L
        var clipboardGrabbed = false
        var onBack: () -> Unit = {}
        val clicks = mutableListOf<String>()

        override fun roots() = screen
        override fun foregroundPackage() = foreground
        override fun click(node: UiNode): Boolean {
            clicks += (node.text ?: node.description).toString()
            (node as Node).onClick?.invoke()
            return true
        }
        override fun back() { clicks += "BACK"; onBack() }
        override fun launchSpotify(): Boolean {
            if (!spotifyInstalled) return false
            foreground = "com.spotify.music"; return true
        }
        override fun launchClipboardGrab() { clipboardGrabbed = true }
        override fun sleep(ms: Long) { time += ms }
        override fun now() = time
        override fun log(msg: String) {}
    }

    private val cfg = LabelConfig.parse(File("src/main/assets/spotify_labels.json").readText())
    private lateinit var host: FakeHost

    // Screens
    private lateinit var home: List<UiNode>
    private lateinit var homeWithJam: List<UiNode>
    private lateinit var createMenu: List<UiNode>
    private lateinit var jamSheet: List<UiNode>
    private lateinit var spotifyShare: Node
    private lateinit var spotifyShareNoCopy: Node
    private lateinit var systemSheet: Node
    private lateinit var appsGrid: Node
    private lateinit var nowPlaying: List<UiNode>

    @Before fun setUp() {
        host = FakeHost()
        appsGrid = Node(null, listOf(Node("OneDrive"), Node("Jam Station", onClick = {}), Node("WhatsApp")))
        systemSheet = Node(
            null,
            listOf(Node("Join my Jam"), Node("URL kopieren"), Node("Chrome"), Node("Gmail"),
                Node("Mehr", onClick = { host.screen = listOf(appsGrid) })),
        )
        spotifyShareNoCopy = Node(
            null,
            listOf(Node("WhatsApp"), Node("Status"),
                Node("Mehr", onClick = { host.screen = listOf(systemSheet, spotifyShareNoCopy) })),
        )
        spotifyShare = Node(
            null,
            listOf(Node("Suchen"), Node("Link kopieren", onClick = {}), Node("WhatsApp"),
                Node("Mehr", onClick = { host.screen = listOf(systemSheet) })),
        )
        jamSheet = listOf(Node(null, listOf(
            Node("Jam von Donnie"),
            Node("Lade Freund*innen zu deinem Jam ein"),
            Node("Link teilen", onClick = { host.screen = listOf(spotifyShare) }),
        )))
        createMenu = listOf(Node(null, listOf(
            Node("Playlist"), Node("Gemeinsame Playlist"), Node("Gemixte Playlist"), Node("Gemeinsamer Mix"),
            Node("Jam", onClick = { host.screen = jamSheet }),
            Node("Gemeinsam Musik hören, egal wo"),
        )))
        home = listOf(Node(null, listOf(
            Node("Alle"), Node("Musik"), Node("Start"), Node("Suchen"), Node("Bibliothek"),
            Node("Erstellen", onClick = { host.screen = createMenu }),
        )))
        homeWithJam = listOf(Node(null, listOf(
            Node("Start"), Node("Erstellen", onClick = { host.screen = createMenu }),
            Node("Jam von Donnie", onClick = { host.screen = jamSheet }),
        )))
        nowPlaying = listOf(Node(null, listOf(Node("Calm Down"), Node("Rema, Selena Gomez"))))
    }

    @Test fun startsNewJamAndCopiesLink() {
        host.screen = home
        val result = JamFlow(host, cfg).run()
        assertEquals(FlowResult.CopiedToClipboard, result)
        assertTrue(host.clipboardGrabbed)
        assertEquals(listOf("Erstellen", "Jam", "Link teilen", "Link kopieren"), host.clicks)
    }

    @Test fun existingJamIsReusedNotRestarted() {
        host.screen = homeWithJam
        val result = JamFlow(host, cfg).run()
        assertEquals(FlowResult.CopiedToClipboard, result)
        assertFalse("must not start a second Jam", "Erstellen" in host.clicks)
        assertEquals(listOf("Jam von Donnie", "Link teilen", "Link kopieren"), host.clicks)
    }

    @Test fun inviteSheetAlreadyOpen() {
        host.screen = jamSheet
        assertEquals(FlowResult.CopiedToClipboard, JamFlow(host, cfg).run())
        assertEquals(listOf("Link teilen", "Link kopieren"), host.clicks)
    }

    @Test fun fallsBackToSystemShareSheetWhenNoCopyButton() {
        jamSheet = listOf(Node(null, listOf(
            Node("Link teilen", onClick = { host.screen = listOf(spotifyShareNoCopy) }),
        )))
        host.screen = jamSheet
        val result = JamFlow(host, cfg).run()
        assertEquals(FlowResult.SharedToTarget, result)
        // Spotify's Mehr, then the system sheet's Mehr (not Spotify's again), then Jam Station.
        assertEquals(listOf("Link teilen", "Mehr", "Mehr", "Jam Station"), host.clicks)
        assertFalse(host.clipboardGrabbed)
    }

    @Test fun goesBackFromFullScreenPlayer() {
        host.screen = nowPlaying
        host.onBack = { host.screen = home }
        assertEquals(FlowResult.CopiedToClipboard, JamFlow(host, cfg).run())
        assertEquals(listOf("BACK", "Erstellen", "Jam", "Link teilen", "Link kopieren"), host.clicks)
    }

    @Test fun failsCleanlyOnUnknownScreen() {
        host.screen = nowPlaying // back does nothing: labels never appear
        val result = JamFlow(host, cfg).run()
        assertTrue(result is FlowResult.Failed)
        assertEquals("invite", (result as FlowResult.Failed).step)
        assertTrue("should give up within a minute of simulated time", host.time < 60_000)
    }

    @Test fun failsWhenSpotifyMissing() {
        host.spotifyInstalled = false
        val result = JamFlow(host, cfg).run()
        assertEquals(FlowResult.Failed("launch", "Spotify is not installed"), result)
    }

    @Test fun retriesATapThatDidNothing() {
        var tapsOnCreate = 0
        home = listOf(Node(null, listOf(Node("Erstellen", onClick = {
            tapsOnCreate++
            if (tapsOnCreate >= 2) host.screen = createMenu
        }))))
        host.screen = home
        assertEquals(FlowResult.CopiedToClipboard, JamFlow(host, cfg).run())
        assertEquals(2, tapsOnCreate)
    }
}
