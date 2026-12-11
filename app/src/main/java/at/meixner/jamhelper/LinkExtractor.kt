package at.meixner.jamhelper

import java.net.URI
import java.net.URLDecoder

/**
 * Finds a Spotify Jam invite link in arbitrary shared text and normalises it.
 *
 * Accepted:
 *  - https://open.spotify.com/socialsession/<id>[?si=...]  (what Spotify 2026 actually shares;
 *    tracking params utm_*, sci, ... are dropped, which makes the QR code far less dense)
 *  - https://spotify.link/<code> and https://spotify.app.link/<code> short links
 *
 * Rejected: http://, other hosts (including look-alikes such as spotify.link.evil.com),
 * and open.spotify.com links that are not a Jam (tracks, playlists, ...).
 */
object LinkExtractor {
    private val candidate = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val trailingJunk = Regex("""[.,;:!?)\]}»”"']+$""")
    private val socialSession = Regex("""^(?:/intl-[a-zA-Z-]+)?/socialsession/([A-Za-z0-9]+)/?$""")
    private val shortCode = Regex("""^/[A-Za-z0-9_-]+/?$""")

    fun extract(text: String?): String? {
        if (text.isNullOrBlank()) return null
        for (match in candidate.findAll(text)) {
            val cleaned = match.value.replace(trailingJunk, "")
            normalize(cleaned)?.let { return it }
        }
        return null
    }

    fun normalize(raw: String): String? {
        val uri = try {
            URI(raw)
        } catch (e: Exception) {
            return null
        }
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        if (uri.rawUserInfo != null || (uri.port != -1 && uri.port != 443)) return null
        val host = uri.host?.lowercase() ?: return null
        val path = uri.rawPath ?: ""
        return when (host) {
            "spotify.link", "spotify.app.link" ->
                if (shortCode.matches(path)) "https://$host${path.trimEnd('/')}" else null

            "open.spotify.com" -> {
                val id = socialSession.find(path)?.groupValues?.get(1) ?: return null
                val si = queryParam(uri.rawQuery, "si")
                    ?.takeIf { Regex("^[A-Za-z0-9_-]{1,64}$").matches(it) }
                "https://open.spotify.com/socialsession/$id" + (si?.let { "?si=$it" } ?: "")
            }

            else -> null
        }
    }

    private fun queryParam(rawQuery: String?, name: String): String? {
        if (rawQuery.isNullOrEmpty()) return null
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            if (pair.substring(0, idx) == name) {
                return try {
                    URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                } catch (e: Exception) {
                    null
                }
            }
        }
        return null
    }
}
