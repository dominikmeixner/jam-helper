package at.meixner.jamhelper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VolumeApiTest {
    class FakeVolume(override val maxIndex: Int = 15, var idx: Int = 6, var muted: Boolean = false) : VolumeControl {
        override fun index() = idx
        override fun setIndex(index: Int) { idx = index }
        override fun isMuted() = muted
        override fun setMuted(muted: Boolean) { this.muted = muted }
    }

    private var now = 0L
    private lateinit var vol: FakeVolume
    private lateinit var api: VolumeApi
    private var cap = 80

    @Before fun setUp() {
        vol = FakeVolume()
        api = VolumeApi(vol, pin = { "4821" }, capPercent = { cap }, guard = PinGuard(clock = { now }))
    }

    private fun req(method: String, target: String, pin: String? = "4821", host: String = "192.168.1.50:8765"): HttpRequest {
        val headers = mutableListOf("Host: $host")
        if (pin != null) headers += "X-Pin: $pin"
        return MiniHttp.parse("$method $target HTTP/1.1", headers)!!
    }

    private fun body(r: HttpResponse) = String(r.body)

    @Test fun servesPageWithoutPin() {
        val r = api.handle(req("GET", "/", pin = null), fromLocalNetwork = true)
        assertEquals(200, r.status)
        assertTrue(body(r).contains("Jam Station"))
    }

    @Test fun rejectsOutsideHomeNetwork() =
        assertEquals(403, api.handle(req("GET", "/"), fromLocalNetwork = false).status)

    @Test fun rejectsForeignHostHeader() =
        assertEquals(403, api.handle(req("GET", "/api/volume", host = "evil.example.com"), true).status)

    @Test fun acceptsLocalHostnames() =
        assertEquals(200, api.handle(req("GET", "/api/volume", host = "galaxy-tab.local:8765"), true).status)

    @Test fun readsState() {
        val r = api.handle(req("GET", "/api/volume"), true)
        assertEquals(200, r.status)
        assertEquals("""{"percent":40,"cap":80,"steps":15,"muted":false}""", body(r))
    }

    @Test fun wrongPinIs401() =
        assertEquals(401, api.handle(req("GET", "/api/volume", pin = "0000"), true).status)

    @Test fun missingPinIs401() =
        assertEquals(401, api.handle(req("GET", "/api/volume", pin = null), true).status)

    @Test fun locksAfterFiveWrongPinsThenRecovers() {
        repeat(5) { assertEquals(401, api.handle(req("GET", "/api/volume", pin = "1111"), true).status) }
        // Even the right PIN is refused while locked.
        assertEquals(429, api.handle(req("GET", "/api/volume"), true).status)
        now += 61_000
        assertEquals(200, api.handle(req("GET", "/api/volume"), true).status)
    }

    @Test fun setsPercent() {
        api.handle(req("POST", "/api/volume?action=set&percent=60"), true)
        assertEquals(9, vol.idx) // 60% of 15
    }

    @Test fun setIsCapped() {
        api.handle(req("POST", "/api/volume?action=set&percent=100"), true)
        assertEquals(12, vol.idx) // 80% of 15
    }

    @Test fun upStopsAtCap() {
        vol.idx = 12
        api.handle(req("POST", "/api/volume?action=up"), true)
        assertEquals(12, vol.idx)
    }

    @Test fun downStopsAtZero() {
        vol.idx = 0
        api.handle(req("POST", "/api/volume?action=down"), true)
        assertEquals(0, vol.idx)
    }

    @Test fun upUnmutes() {
        vol.muted = true
        api.handle(req("POST", "/api/volume?action=up"), true)
        assertFalse(vol.muted)
        assertEquals(7, vol.idx)
    }

    @Test fun muteAndUnmute() {
        api.handle(req("POST", "/api/volume?action=mute"), true)
        assertTrue(vol.muted)
        api.handle(req("POST", "/api/volume?action=unmute"), true)
        assertFalse(vol.muted)
    }

    @Test fun volumeRaisedOnTabletAboveCapIsPulledBack() {
        vol.idx = 15
        api.handle(req("GET", "/api/volume"), true)
        assertEquals(12, vol.idx)
    }

    @Test fun badActionIs400() =
        assertEquals(400, api.handle(req("POST", "/api/volume?action=explode"), true).status)

    @Test fun badPercentIs400() =
        assertEquals(400, api.handle(req("POST", "/api/volume?action=set&percent=lots"), true).status)

    @Test fun otherMethodsAre405() =
        assertEquals(405, api.handle(req("DELETE", "/api/volume"), true).status)

    @Test fun unknownPathIs404() =
        assertEquals(404, api.handle(req("GET", "/admin"), true).status)

    @Test fun capNeverSilences() {
        assertEquals(1, VolumeMath.capIndex(15, 1))
        assertEquals(15, VolumeMath.capIndex(15, 100))
    }

    @Test fun parserRejectsGarbage() {
        assertNull(MiniHttp.parse("GARBAGE", emptyList()))
        assertNull(MiniHttp.parse("GET noslash HTTP/1.1", emptyList()))
        assertNull(MiniHttp.parse("GET /?a=%zz HTTP/1.1", emptyList()))
        assertNotNull(MiniHttp.parse("GET /?a=1&b HTTP/1.1", emptyList()))
    }

    @Test fun dashboardVolumeUrl() = assertEquals(
        "https://spotijam.lovable.app/?volume=http%3A%2F%2F192.168.1.50%3A8765",
        Dashboard.volumeUrl("https://spotijam.lovable.app", "http://192.168.1.50:8765"),
    )
}
