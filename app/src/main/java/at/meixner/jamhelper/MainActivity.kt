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
    private lateinit var volumeStatus: TextView
    private lateinit var volumeToggle: Button
    private lateinit var capButton: Button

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

        col.addView(section("Volume remote (phone)"))
        col.addView(
            text(
                "Change the tablet's volume from any phone on your Wi-Fi: open the address below " +
                    "(or scan the Volume QR on the dashboard) and enter the PIN.",
                15f, alpha = 0.8f,
            ),
        )
        volumeStatus = text("", 17f).also { it.setPadding(0, dp(8), 0, 0) }
        col.addView(volumeStatus)
        volumeToggle = button("") {
            Prefs.setVolumeEnabled(this, !Prefs.volumeEnabled(this))
            JamAccessibilityService.instance?.applyVolumeSettings()
            volumeStatus.postDelayed({ refreshVolume() }, 300)
        }
        col.addView(volumeToggle)
        col.addView(button("Change PIN") { changePin() })
        capButton = button("") { chooseCap() }
        col.addView(capButton)
        col.addView(button("Send volume link to dashboard") {
            val s = JamAccessibilityService.instance
            when {
                s == null -> toast("Turn on the service first (step 2).")
                !s.isVolumeRunning -> toast("Turn the volume remote on first.")
                s.volumeRemoteUrl() == null -> toast("The tablet isn't on Wi-Fi.")
                else -> s.checkAddress(force = true)
            }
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
        refreshVolume()
    }

    private fun refreshVolume() {
        val enabled = Prefs.volumeEnabled(this)
        val s = JamAccessibilityService.instance
        volumeToggle.text = if (enabled) "Turn volume remote off" else "Turn volume remote on"
        capButton.text = "Max volume: ${Prefs.volumeCap(this)}% (change)"
        volumeStatus.text = when {
            !enabled -> "Off"
            s == null -> "Waiting for the service (step 2)"
            !s.isVolumeRunning -> "Could not start; try turning it off and on"
            else -> s.volumeRemoteUrl()?.let { "On · $it · PIN ${Prefs.volumePin(this)}" }
                ?: "On, but the tablet isn't on Wi-Fi"
        }
    }

    private fun changePin() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "4–8 digits"
            minHeight = dp(56)
        }
        AlertDialog.Builder(this)
            .setTitle("New volume PIN")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val pin = input.text.toString().trim()
                if (Regex("^[0-9]{4,8}$").matches(pin)) {
                    Prefs.setVolumePin(this, pin); toast("PIN changed. Phones will ask for it again."); refreshVolume()
                } else {
                    toast("PIN must be 4–8 digits")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun chooseCap() {
        val options = (10..100 step 10).toList()
        AlertDialog.Builder(this)
            .setTitle("Highest volume phones may set")
            .setItems(options.map { "$it%" }.toTypedArray()) { _, i ->
                Prefs.setVolumeCap(this, options[i]); refreshVolume()
            }
            .show()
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
