package com.squeeze.app.health

import android.app.Activity
import android.os.Bundle

/**
 * Health Connect opens this when someone asks why Squeeze wants their health data, from the
 * permission screen or from Health Connect's own settings. It shows the privacy policy, which
 * sets out what is read and written and that it stays on the phone.
 */
class HealthPermissionsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.squeeze.app.ui.pro.openWeb(this, com.squeeze.app.ui.pro.PRIVACY_URL)
        finish()
    }
}
