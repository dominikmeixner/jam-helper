package at.meixner.jamhelper

import java.net.URLDecoder
import java.security.MessageDigest

/** The tablet's media volume, abstracted so the API can be unit-tested. */
interface VolumeControl {
    val maxIndex: Int
    fun index(): Int
    fun setIndex(index: Int)
    fun isMuted(): Boolean
    fun setMuted(muted: Boolean)
}

/** Volume maths. Percent is always of the device's full range; [capPercent] is the highest allowed. */
object VolumeMath {
    fun toPercent(index: Int, maxIndex: Int): Int =
        if (maxIndex <= 0) 0 else Math.round(index * 100f / maxIndex)

    /** Highest index that stays at or under the cap (never 0, so the cap can't silence everything). */
    fun capIndex(maxIndex: Int, capPercent: Int): Int =
        (capPercent.coerceIn(1, 100) * maxIndex / 100).coerceIn(1, maxIndex.coerceAtLeast(1))

    fun toIndex(percent: Int, maxIndex: Int, capPercent: Int): Int =
        Math.round(percent.coerceIn(0, 100) * maxIndex / 100f).coerceIn(0, capIndex(maxIndex, capPercent))

    fun step(index: Int, maxIndex: Int, capPercent: Int, up: Boolean): Int =
        (if (up) index + 1 else index - 1).coerceIn(0, capIndex(maxIndex, capPercent))
}

enum class PinResult { OK, WRONG, LOCKED }

/** PIN check with a lockout after repeated wrong guesses. */
class PinGuard(
    private val maxFailures: Int = 5,
    private val lockMs: Long = 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var failures = 0
    private var lockedUntil = 0L

    @Synchronized
    fun check(expected: String, given: String?): PinResult {
        if (clock() < lockedUntil) return PinResult.LOCKED
        val ok = given != null && MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())
        if (ok) {
            failures = 0
            return PinResult.OK
        }
        failures++
        if (failures >= maxFailures) {
            failures = 0
            lockedUntil = clock() + lockMs
        }
        return PinResult.WRONG
    }
}

data class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>, // lower-case names
)

class HttpResponse(val status: Int, val contentType: String, val body: ByteArray) {
    companion object {
        fun json(status: Int, json: String) = HttpResponse(status, "application/json; charset=utf-8", json.toByteArray())
        fun text(status: Int, text: String) = HttpResponse(status, "text/plain; charset=utf-8", text.toByteArray())
        fun html(html: String) = HttpResponse(200, "text/html; charset=utf-8", html.toByteArray())
    }
}

object MiniHttp {
    /** Parses "GET /path?a=b HTTP/1.1" plus header lines. Returns null for anything malformed. */
    fun parse(requestLine: String, headerLines: List<String>): HttpRequest? {
        val parts = requestLine.split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return null
        val target = parts[1]
        if (!target.startsWith("/")) return null
        val qIdx = target.indexOf('?')
        val path = if (qIdx >= 0) target.substring(0, qIdx) else target
        val query = mutableMapOf<String, String>()
        if (qIdx >= 0) {
            for (pair in target.substring(qIdx + 1).split('&')) {
                if (pair.isEmpty()) continue
                val eq = pair.indexOf('=')
                try {
                    val k = URLDecoder.decode(if (eq >= 0) pair.substring(0, eq) else pair, "UTF-8")
                    val v = if (eq >= 0) URLDecoder.decode(pair.substring(eq + 1), "UTF-8") else ""
                    query[k] = v
                } catch (e: IllegalArgumentException) {
                    return null
                }
            }
        }
        val headers = mutableMapOf<String, String>()
        for (line in headerLines) {
            val c = line.indexOf(':')
            if (c <= 0) continue
            headers[line.substring(0, c).trim().lowercase()] = line.substring(c + 1).trim()
        }
        return HttpRequest(parts[0], path, query, headers)
    }
}

/** Routes for the phone's volume page. */
class VolumeApi(
    private val volume: VolumeControl,
    private val pin: () -> String,
    private val capPercent: () -> Int,
    private val guard: PinGuard = PinGuard(),
) {
    private val allowedHost = Regex("""^(\d{1,3}(\.\d{1,3}){3}|[A-Za-z0-9-]+\.local|localhost)(:\d{1,5})?$""")

    fun handle(req: HttpRequest, fromLocalNetwork: Boolean): HttpResponse {
        if (!fromLocalNetwork) return HttpResponse.text(403, "Only available on your home Wi-Fi")
        // Blocks DNS-rebinding: a page on some website can't pose as the tablet's address.
        val host = req.headers["host"] ?: ""
        if (!allowedHost.matches(host)) return HttpResponse.text(403, "Open this page by the tablet's IP address")

        return when {
            req.path == "/" && req.method == "GET" -> HttpResponse.html(VolumePage.HTML)
            req.path == "/api/volume" -> api(req)
            else -> HttpResponse.text(404, "Not found")
        }
    }

    private fun api(req: HttpRequest): HttpResponse {
        when (guard.check(pin(), req.headers["x-pin"])) {
            PinResult.LOCKED -> return HttpResponse.json(429, """{"error":"locked"}""")
            PinResult.WRONG -> return HttpResponse.json(401, """{"error":"pin"}""")
            PinResult.OK -> Unit
        }
        if (req.method == "POST") {
            val max = volume.maxIndex
            val cap = capPercent()
            when (req.query["action"]) {
                "set" -> {
                    val p = req.query["percent"]?.toIntOrNull()
                        ?: return HttpResponse.json(400, """{"error":"percent"}""")
                    volume.setIndex(VolumeMath.toIndex(p, max, cap))
                    if (volume.isMuted() && p > 0) volume.setMuted(false)
                }
                "up" -> {
                    if (volume.isMuted()) volume.setMuted(false)
                    volume.setIndex(VolumeMath.step(volume.index(), max, cap, up = true))
                }
                "down" -> volume.setIndex(VolumeMath.step(volume.index(), max, cap, up = false))
                "mute" -> volume.setMuted(true)
                "unmute" -> volume.setMuted(false)
                else -> return HttpResponse.json(400, """{"error":"action"}""")
            }
        } else if (req.method != "GET") {
            return HttpResponse.json(405, """{"error":"method"}""")
        }
        return HttpResponse.json(200, stateJson())
    }

    fun stateJson(): String {
        val max = volume.maxIndex
        val cap = capPercent()
        // If the volume was raised on the tablet itself above the cap, pull it back down.
        val capIdx = VolumeMath.capIndex(max, cap)
        if (volume.index() > capIdx) volume.setIndex(capIdx)
        return """{"percent":${VolumeMath.toPercent(volume.index(), max)},""" +
            """"cap":${VolumeMath.toPercent(capIdx, max)},"steps":$max,"muted":${volume.isMuted()}}"""
    }
}
