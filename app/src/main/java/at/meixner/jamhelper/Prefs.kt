package at.meixner.jamhelper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import java.io.File
import java.net.URLEncoder

object Prefs {
    const val DEFAULT_DASHBOARD = "https://spotijam.lovable.app"
    private const val FILE = "jam_helper"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun dashboardUrl(c: Context): String =
        sp(c).getString("dashboard", null)?.takeIf { it.startsWith("https://") } ?: DEFAULT_DASHBOARD

    fun setDashboardUrl(c: Context, url: String) = sp(c).edit().putString("dashboard", url.trim()).apply()

    fun labelsOverride(c: Context): String? = sp(c).getString("labels", null)
    fun setLabelsOverride(c: Context, json: String?) = sp(c).edit().putString("labels", json).apply()

    fun defaultLabelsJson(c: Context): String =
        c.assets.open("spotify_labels.json").bufferedReader().use { it.readText() }

    /** The user's override if it parses, otherwise the bundled file. */
    fun labels(c: Context): LabelConfig {
        labelsOverride(c)?.let { override ->
            try {
                return LabelConfig.parse(override)
            } catch (e: IllegalArgumentException) {
                // fall through to the bundled labels
            }
        }
        return LabelConfig.parse(defaultLabelsJson(c))
    }

    fun failureReport(c: Context) = File(c.filesDir, "last_failure.txt")
    fun screenDump(c: Context) = File(c.filesDir, "last_screen_dump.txt")
}

object Dashboard {
    /** Uses the dashboard's existing Web Share Target route, so no dashboard change is needed. */
    fun shareUrl(base: String, link: String): String =
        base.trimEnd('/') + "/share?text=" + URLEncoder.encode(link, "UTF-8")

    fun openWithLink(c: Context, link: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(shareUrl(Prefs.dashboardUrl(c), link)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(intent)
    }
}

object A11y {
    fun isEnabled(c: Context): Boolean {
        val enabled = Settings.Secure.getString(
            c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val cn = ComponentName(c, JamAccessibilityService::class.java)
        return enabled.split(':').any {
            it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true)
        }
    }
}

object Fallback {
    const val MANUAL_HINT = "In Spotify: Link teilen → Mehr → Jam Station"

    fun show(c: Context, reason: String) {
        Toast.makeText(c, "Jam Helper: couldn't finish automatically ($reason).\n$MANUAL_HINT", Toast.LENGTH_LONG).show()
    }
}
