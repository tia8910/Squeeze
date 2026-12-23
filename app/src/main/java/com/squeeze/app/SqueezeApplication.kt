package com.squeeze.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import androidx.core.content.ContextCompat
import com.squeeze.app.billing.BillingManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SqueezeApplication : Application() {

    /** Lazy: the coach alarm starts the app before the first unlock, when billing cannot load. */
    @Inject lateinit var billingManager: dagger.Lazy<BillingManager>

    override fun onCreate() {
        super.onCreate()
        com.squeeze.app.data.CrashNote.watch(this)
        // After a reboot the coach alarm wakes the app before the phone is first unlocked, when
        // only the alarm's own device storage can be read. Everything else waits for the unlock.
        val users = getSystemService(UserManager::class.java)
        if (users != null && !users.isUserUnlocked) {
            ContextCompat.registerReceiver(
                this,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        runCatching { unregisterReceiver(this) }
                        startUnlocked()
                    }
                },
                IntentFilter(Intent.ACTION_USER_UNLOCKED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            return
        }
        startUnlocked()
    }

    private fun startUnlocked() {
        // Before anything draws or posts: the app's language, and how numbers and dates read.
        com.squeeze.app.i18n.Translator.apply(this)

        // Usage stats follow the user's choice in Settings › Privacy; off unless turned on.
        com.squeeze.app.data.settings.UsageStats.apply(this)

        // Restores Pro from the Play Store's cache (works offline) and loads the plans.
        billingManager.get().start()

        // Reminders are booked with the alarm clock, so they arrive while the app is closed.
        // Off the main thread: it reads preferences and talks to AlarmManager, and the first
        // frame should not wait for it.
        val app = this
        Thread({ runCatching { com.squeeze.app.notify.Reminders.schedule(app) } }, "squeeze-reminders").start()
    }

    /** The phone's language changed: follow it when the app is set to the phone's language. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Before the first unlock the language setting cannot be read yet.
        runCatching { com.squeeze.app.i18n.Translator.apply(this) }
    }
}
