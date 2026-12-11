package at.meixner.jamhelper

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Onboarding + settings. Built in code to keep the app dependency-free. */
class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(32), dp(32), dp(48))
        }

        col.addView(text("Jam Helper", 30f, bold = true))
        col.addView(text("Lets the Jam Station dashboard start a Spotify Jam with one tap.", 16f, alpha = 0.7f))
        status = text("", 18f, bold = true).also { it.setPadding(0, dp(24), 0, dp(8)) }
        col.addView(status)

        col.addView(section("Step 1 · Allow restricted settings (Android 13+)"))
        col.addView(
            text(
                "Android blocks accessibility for apps installed from a file until you allow it once:\n" +
                    "App info → ⋮ (top right) → \"Eingeschränkte Einstellungen zulassen\" / " +
                    "\"Allow restricted settings\". If you don't see that menu item, skip this step.",
                15f, alpha = 0.8f,
            ),
        )
        col.addView(button("Open App info") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
            )
        })

        col.addView(section("Step 2 · Turn on the service"))
        col.addView(
            text(
                "Bedienungshilfen → Installierte Apps → Jam Helper → On.\n" +
                    "Jam Helper only taps through Spotify when you press Start Jam. It has no internet access.",
                15f, alpha = 0.8f,
            ),
        )
        col.addView(button("Open accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        col.addView(section("Step 3 · Try it"))
        col.addView(button("Start / fetch Jam now") {
            val s = JamAccessibilityService.instance
            if (s == null || !A11y.isEnabled(this)) toast("Turn on the service first (step 2).")
            else s.startFlow()
        })

        col.addView(section("Dashboard"))
        val url = EditText(this).apply {
            setText(Prefs.dashboardUrl(this@MainActivity))
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            minHeight = dp(56)
        }
        col.addView(url)
        col.addView(button("Save dashboard URL") {
            val v = url.text.toString().trim()
            if (!v.startsWith("https://")) toast("Must start with https://")
            else {
                Prefs.setDashboardUrl(this, v); toast("Saved")
            }
        })

        col.addView(section("When Spotify changes its buttons"))
        col.addView(
            text(
                "If Start Jam stops working after a Spotify update, send these reports to whoever maintains the labels.",
                15f, alpha = 0.8f,
            ),
        )
        col.addView(button("Share last failure report") { shareFile(Prefs.failureReport(this), "No failure recorded yet.") })
        col.addView(button("Capture a Spotify screen (10 s)") {
            val s = JamAccessibilityService.instance
            if (s == null) toast("Turn on the service first (step 2).")
            else {
                s.scheduleDump(10_000)
                packageManager.getLaunchIntentForPackage("com.spotify.music")?.let { startActivity(it) }
            }
        })
        col.addView(button("Share last screen dump") { shareFile(Prefs.screenDump(this), "No screen captured yet.") })
        col.addView(button("Edit labels (advanced)") { editLabels() })

        col.addView(
            text("Version ${packageManager.getPackageInfo(packageName, 0).versionName}", 13f, alpha = 0.5f)
                .also { it.setPadding(0, dp(24), 0, 0) },
        )

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        val on = A11y.isEnabled(this)
        status.text = if (on) "✓ Service is ON — Jam Helper is ready" else "✗ Service is OFF — follow steps 1 and 2"
        status.setTextColor(if (on) Color.rgb(30, 215, 96) else Color.rgb(255, 180, 80))
    }

    private fun editLabels() {
        val current = Prefs.labelsOverride(this) ?: Prefs.defaultLabelsJson(this)
        val input = EditText(this).apply {
            setText(current)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        AlertDialog.Builder(this)
            .setTitle("Spotify labels (JSON)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                try {
                    LabelConfig.parse(input.text.toString())
                    Prefs.setLabelsOverride(this, input.text.toString())
                    toast("Labels saved")
                } catch (e: IllegalArgumentException) {
                    toast("Not saved: ${e.message}")
                }
            }
            .setNeutralButton("Reset to built-in") { _, _ ->
                Prefs.setLabelsOverride(this, null); toast("Using built-in labels")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun shareFile(file: java.io.File, emptyMsg: String) {
        if (!file.exists()) {
            toast(emptyMsg); return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Jam Helper: ${file.name}")
            putExtra(Intent.EXTRA_TEXT, file.readText().take(90_000))
        }
        startActivity(Intent.createChooser(send, "Share report"))
    }

    // ---- tiny view helpers --------------------------------------------------------------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, sp: Float, bold: Boolean = false, alpha: Float = 1f) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        this.alpha = alpha
    }

    private fun section(s: String) = text(s, 20f, bold = true).also { it.setPadding(0, dp(28), 0, dp(6)) }

    private fun button(label: String, onClick: (View) -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        minHeight = dp(56)
        gravity = Gravity.CENTER
        setOnClickListener(onClick)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).also { it.topMargin = dp(8) }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
