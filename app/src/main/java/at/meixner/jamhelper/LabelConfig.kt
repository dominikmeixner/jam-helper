package at.meixner.jamhelper

import org.json.JSONObject

/** Matches a UI label against a list of patterns from spotify_labels.json. */
class LabelMatcher(val patterns: List<String>) {
    private val exact = patterns.filterNot { it.startsWith("re:") }.map { it.trim().lowercase() }.toSet()
    private val regexes = patterns.filter { it.startsWith("re:") }
        .map { Regex(it.removePrefix("re:"), RegexOption.IGNORE_CASE) }

    fun matches(label: CharSequence?): Boolean {
        if (label.isNullOrBlank()) return false
        val s = label.toString().trim()
        if (s.lowercase() in exact) return true
        return regexes.any { it.containsMatchIn(s) }
    }
}

data class LabelConfig(
    val spotifyPackage: String,
    val labels: Map<String, LabelMatcher>,
    val launchMs: Long,
    val stepMs: Long,
    val pollMs: Long,
) {
    fun matcher(key: String): LabelMatcher =
        labels[key] ?: throw IllegalStateException("Label '$key' missing from config")

    companion object {
        val REQUIRED_KEYS = listOf(
            "jamActive", "create", "jamMenuItem", "invite",
            "shareLink", "copyLink", "more", "shareTarget",
        )

        /** Parses and validates a config. Throws IllegalArgumentException with a readable message. */
        fun parse(json: String): LabelConfig {
            val root = try {
                JSONObject(json)
            } catch (e: Exception) {
                throw IllegalArgumentException("Not valid JSON: ${e.message}")
            }
            val labelsObj = root.optJSONObject("labels")
                ?: throw IllegalArgumentException("Missing \"labels\" object")
            val labels = mutableMapOf<String, LabelMatcher>()
            for (key in REQUIRED_KEYS) {
                val arr = labelsObj.optJSONArray(key)
                    ?: throw IllegalArgumentException("labels.$key must be a list of strings")
                val list = (0 until arr.length()).map { arr.optString(it, "") }.filter { it.isNotBlank() }
                if (list.isEmpty()) throw IllegalArgumentException("labels.$key is empty")
                try {
                    labels[key] = LabelMatcher(list)
                } catch (e: Exception) {
                    throw IllegalArgumentException("labels.$key has an invalid re: pattern: ${e.message}")
                }
            }
            val t = root.optJSONObject("timeouts")
            return LabelConfig(
                spotifyPackage = root.optString("spotifyPackage", "com.spotify.music"),
                labels = labels,
                launchMs = t?.optLong("launchMs", 8000L) ?: 8000L,
                stepMs = t?.optLong("stepMs", 6000L) ?: 6000L,
                pollMs = t?.optLong("pollMs", 250L) ?: 250L,
            )
        }
    }
}
