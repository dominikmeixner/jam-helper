package at.meixner.jamhelper

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Manual route: Share -> Jam Helper from Spotify (or anywhere) forwards a Jam link to the dashboard. */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = listOfNotNull(
            intent?.getStringExtra(Intent.EXTRA_TEXT),
            intent?.getStringExtra(Intent.EXTRA_SUBJECT),
        ).joinToString(" ")
        val link = LinkExtractor.extract(text)
        if (link != null) {
            Dashboard.openWithLink(this, link)
        } else {
            Toast.makeText(this, "No Spotify Jam link in what you shared.", Toast.LENGTH_LONG).show()
        }
        finish()
    }
}
