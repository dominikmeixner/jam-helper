package at.meixner.jamhelper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LabelConfigTest {
    private val bundled = File("src/main/assets/spotify_labels.json").readText()

    @Test fun bundledConfigParses() {
        val cfg = LabelConfig.parse(bundled)
        assertEquals("com.spotify.music", cfg.spotifyPackage)
        LabelConfig.REQUIRED_KEYS.forEach { cfg.matcher(it) }
    }

    @Test fun germanLabelsFromRecordingMatch() {
        val cfg = LabelConfig.parse(bundled)
        assertTrue(cfg.matcher("create").matches("Erstellen"))
        assertTrue(cfg.matcher("jamMenuItem").matches("Jam"))
        assertTrue(cfg.matcher("shareLink").matches("Link teilen"))
        assertTrue(cfg.matcher("copyLink").matches("Link kopieren"))
        assertTrue(cfg.matcher("more").matches("Mehr"))
        assertTrue(cfg.matcher("shareTarget").matches("Jam Station"))
        assertTrue(cfg.matcher("jamActive").matches("Jam von Donnie"))
    }

    @Test fun englishLabelsMatch() {
        val cfg = LabelConfig.parse(bundled)
        assertTrue(cfg.matcher("create").matches("Create"))
        assertTrue(cfg.matcher("shareLink").matches("share link"))
        assertTrue(cfg.matcher("jamActive").matches("Donnie's Jam"))
        assertTrue(cfg.matcher("jamActive").matches("Donnie’s Jam"))
    }

    @Test fun exactMatchesDoNotOverreach() {
        val cfg = LabelConfig.parse(bundled)
        // The Jam menu row's subtitle must not count as the "Jam" item itself.
        assertFalse(cfg.matcher("jamMenuItem").matches("Gemeinsam Musik hören, egal wo"))
        assertFalse(cfg.matcher("jamMenuItem").matches("Jam von Donnie"))
        assertFalse(cfg.matcher("jamActive").matches("Jam"))
        assertFalse(cfg.matcher("more").matches("Mehr anzeigen und so"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingKey() {
        LabelConfig.parse("""{"labels":{"create":["Erstellen"]}}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBadJson() {
        LabelConfig.parse("{not json")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBadRegex() {
        val broken = bundled.replace("\"re:^Jam von .+\"", "\"re:([\"")
        LabelConfig.parse(broken)
    }
}
