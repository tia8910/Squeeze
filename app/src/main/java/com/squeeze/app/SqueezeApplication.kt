package com.squeeze.app

import android.app.Application
import com.squeeze.app.billing.BillingManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SqueezeApplication : Application() {

    @Inject lateinit var billingManager: BillingManager

    override fun onCreate() {
        super.onCreate()
        // Before anything draws or posts: the app's language, and how numbers and dates read.
        com.squeeze.app.i18n.Translator.apply(this)

        // Restores Pro from the Play Store's cache (works offline) and loads the plans.
        billingManager.start()

        // Reminders are booked with the alarm clock, so they arrive while the app is closed.
        com.squeeze.app.notify.Reminders.schedule(this)
    }

    /** The phone's language changed: follow it when the app is set to the phone's language. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.squeeze.app.i18n.Translator.apply(this)
    }
}
