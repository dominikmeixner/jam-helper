package at.meixner.jamhelper

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Entry point for the dashboard's buttons:
 *   jamstation://start  -> run the one-tap Jam flow
 *   jamstation://ping   -> just report whether Jam Helper is ready ("Test helper app")
 */
class StartJamActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent?.data?.host ?: "start"
        val service = JamAccessibilityService.instance
        val ready = A11y.isEnabled(this) && service != null

        when {
            action == "ping" -> Toast.makeText(
                this,
                if (ready) "Jam Helper is installed and ready ✓"
                else "Jam Helper is installed, but its accessibility service is OFF. Open Jam Helper to turn it on.",
                Toast.LENGTH_LONG,
            ).show()

            !ready -> {
                Toast.makeText(this, "Turn on Jam Helper's accessibility service first.", Toast.LENGTH_LONG).show()
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }

            service?.startFlow() == false ->
                Toast.makeText(this, "Jam Helper is already working on it…", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
