package dev.pi0trdotsys.homebrewweather.update

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.pi0trdotsys.homebrewweather.MainActivity

/**
 * What the user asked for by touching the notification; the web app takes it once (HbwPlugin.takeUpdateRequest).
 * Only [UpdateOpenActivity], which is not exported, sets it. An extra on the exported MainActivity would let another app
 * start a download.
 */
object UpdateRequest {
    /** Show the updates in ./settings. */
    @Volatile
    var open = false

    /** Start the download as well, like the button there. */
    @Volatile
    var install = false

    /** The app is on the screen. */
    @Volatile
    var appOnScreen = false
}

/** Where the notification leads. It has no screen of its own; from Android 12 a receiver may not open one, so this is an activity. */
class UpdateOpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Unlike a tap, the button does not close the notification by itself.
        UpdateChecker.clearNotification(this)
        UpdateRequest.install = intent.getBooleanExtra(EXTRA_INSTALL, false)
        UpdateRequest.open = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    companion object {
        const val EXTRA_INSTALL = "install"
    }
}
