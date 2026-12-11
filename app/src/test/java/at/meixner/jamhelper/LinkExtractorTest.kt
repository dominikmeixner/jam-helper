package at.meixner.jamhelper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkExtractorTest {
    // Decoded from the QR in the screen recording of 2026-12-11.
    private val real = "https://open.spotify.com/socialsession/4J9y41GgmttZyoS9yedcrx?si=H-D8KJe8RhmeSBeCCWE_8g" +
        "&utm_source=share-options-sheet&utm_medium=share-link&sci=spotify%3Acard-config%3A6zwKQB8HYYfm8nWiG9HcIl"
    private val clean = "https://open.spotify.com/socialsession/4J9y41GgmttZyoS9yedcrx?si=H-D8KJe8RhmeSBeCCWE_8g"

    @Test fun realLinkIsStrippedOfTracking() = assertEquals(clean, LinkExtractor.extract(real))

    @Test fun findsLinkInsideShareText() =
        assertEquals(clean, LinkExtractor.extract("Join my Jam 🎶 Listen together in real time\n$real"))

    @Test fun germanShareText() =
        assertEquals(clean, LinkExtractor.extract("Nimm an meinem Jam teil: $real."))

    @Test fun linkWithoutSi() = assertEquals(
        "https://open.spotify.com/socialsession/abc123",
        LinkExtractor.extract("https://open.spotify.com/socialsession/abc123"),
    )

    @Test fun intlPathPrefix() = assertEquals(
        "https://open.spotify.com/socialsession/abc123",
        LinkExtractor.extract("https://open.spotify.com/intl-de/socialsession/abc123"),
    )

    @Test fun shortLink() = assertEquals(
        "https://spotify.link/AbCdEf123",
        LinkExtractor.extract("hey (https://spotify.link/AbCdEf123)!"),
    )

    @Test fun appLink() = assertEquals(
        "https://spotify.app.link/XyZ_9-a",
        LinkExtractor.extract("https://spotify.app.link/XyZ_9-a?_p=c12345"),
    )

    @Test fun skipsJunkThenFindsJam() = assertEquals(
        clean,
        LinkExtractor.extract("https://example.com/x then https://open.spotify.com/track/1 then $real"),
    )

    @Test fun rejectsTrackLinks() = assertNull(LinkExtractor.extract("https://open.spotify.com/track/7ouMYWpwJ422jRcDASZB7P"))
    @Test fun rejectsPlaylistLinks() = assertNull(LinkExtractor.extract("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
    @Test fun rejectsHttp() = assertNull(LinkExtractor.extract("http://open.spotify.com/socialsession/abc123"))
    @Test fun rejectsLookalikeHost() = assertNull(LinkExtractor.extract("https://spotify.link.evil.example/phish"))
    @Test fun rejectsLookalikeOpenHost() = assertNull(LinkExtractor.extract("https://open.spotify.com.evil.example/socialsession/abc"))
    @Test fun rejectsUserInfo() = assertNull(LinkExtractor.extract("https://spotify.link@evil.example/abc"))
    @Test fun rejectsJavascript() = assertNull(LinkExtractor.extract("javascript:alert(1)"))
    @Test fun rejectsEmpty() = assertNull(LinkExtractor.extract(""))
    @Test fun rejectsNull() = assertNull(LinkExtractor.extract(null))
    @Test fun rejectsBareShortHost() = assertNull(LinkExtractor.extract("https://spotify.link/"))
    @Test fun rejectsWeirdSi() = assertEquals(
        "https://open.spotify.com/socialsession/abc",
        LinkExtractor.extract("https://open.spotify.com/socialsession/abc?si=%3Cscript%3E"),
    )

    @Test fun dashboardUrlEncodesLink() = assertEquals(
        "https://spotijam.lovable.app/share?text=https%3A%2F%2Fopen.spotify.com%2Fsocialsession%2Fabc%3Fsi%3Dx",
        Dashboard.shareUrl("https://spotijam.lovable.app/", "https://open.spotify.com/socialsession/abc?si=x"),
    )
}
