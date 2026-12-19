package com.squeeze.app.ui.stopwatch

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.squeeze.app.MainActivity
import com.squeeze.app.data.settings.SecuritySettings
import com.squeeze.app.notify.Reminders
import com.squeeze.app.timer.WorkoutTimer
import com.squeeze.app.ui.theme.SqueezeTheme
import com.squeeze.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The stopwatch alone, over the lock screen, opened from the timer's notification.
 *
 * It shows only the running timer: the ring, the time, the phase, the coach's line and the
 * Pause, Lap and Stop buttons. Nothing else of the app is reachable from here, so the biometric
 * lock in [MainActivity] is never stepped around: "Open app" asks the phone to unlock first and
 * then opens the app, behind its own lock as usual. The database is not touched; the timer
 * lives in plain preferences.
 *
 * It sits over the lock screen only while a session is under way (running or paused). When the
 * session is stopped, or a few seconds after its last round, it lets the lock screen back and
 * closes. Tapped while the phone is unlocked, it hands straight over to the app's own
 * stopwatch screen and closes.
 */
class TimerLockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android resets the default locale as the screen is created; set the app's again.
        runCatching { com.squeeze.app.i18n.Translator.apply(this) }
        val session = WorkoutTimer.load(this)
        if (!locked() || !session.started) {
            // Unlocked, or nothing running: the app's own screen is the place for it.
            openApp()
            return
        }
        overLockScreen(true)
        if (SecuritySettings.blocksScreenshots(this)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        // Stopped from here or from the notification, or finished: the lock screen comes back.
        lifecycleScope.launch {
            WorkoutTimer.state.collectLatest { s ->
                if (!s.started) {
                    close()
                } else if (s.finished) {
                    delay(FINISHED_LINGER_MS)
                    close()
                }
            }
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            SqueezeTheme(themeMode = ThemeMode.DARK) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .systemBarsPadding(),
                ) {
                    StopwatchScreen(overLockScreen = true, onOpenApp = ::openApp)
                }
            }
        }
    }

    private fun locked(): Boolean =
        runCatching { getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)

    /** Shows this window over the lock screen, and wakes the screen for it, or stops doing so. */
    private fun overLockScreen(on: Boolean) {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(on)
            setTurnScreenOn(on)
        } else {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (on) window.addFlags(flags) else window.clearFlags(flags)
        }
    }

    private fun close() {
        overLockScreen(false)
        if (!isFinishing) finish()
    }

    /** The app's stopwatch screen, after the phone is unlocked when it is locked. */
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(Reminders.EXTRA_OPEN, "stopwatch")
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard != null && locked()) {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        runCatching { startActivity(intent) }
                        close()
                    }

                    // Unlock cancelled: back to the timer, or to the lock screen when no timer runs.
                    override fun onDismissCancelled() {
                        if (!WorkoutTimer.state.value.started) close()
                    }

                    override fun onDismissError() {
                        if (!WorkoutTimer.state.value.started) close()
                    }
                },
            )
        } else {
            runCatching { startActivity(intent) }
            close()
        }
    }

    private companion object {
        /** How long "Done" stays over the lock screen after the last round. */
        const val FINISHED_LINGER_MS = 6_000L
    }
}
