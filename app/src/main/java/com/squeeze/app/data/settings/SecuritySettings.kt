package com.squeeze.app.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * User-controlled security preferences.
 *
 * Kept in plain preferences rather than the encrypted database on purpose: these settings
 * have to be readable before the database is opened, because [com.squeeze.app.MainActivity]
 * applies them to the window on create — before the biometric gate has run and therefore
 * before there is any reason to unlock storage. They also reveal nothing on their own.
 */
@Singleton
class SecuritySettings @Inject constructor(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _blockScreenshots = MutableStateFlow(
        prefs.getBoolean(KEY_BLOCK_SCREENSHOTS, DEFAULT_BLOCK_SCREENSHOTS),
    )

    /**
     * When true, `FLAG_SECURE` is applied to the window, which blocks screenshots and
     * screen recording and keeps the app out of the recent-apps thumbnail.
     *
     * The thumbnail is the reason this setting is worth having at all: it is the most
     * likely way a body photo or a measurement is disclosed by accident, and unlike a
     * screenshot the user never chose to create it.
     */
    val blockScreenshots: StateFlow<Boolean> = _blockScreenshots.asStateFlow()

    fun setBlockScreenshots(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_SCREENSHOTS, enabled).apply()
        _blockScreenshots.value = enabled
    }

    /** Whether the app asks for a fingerprint or face on the way in. Off until the user turns it on. */
    fun isLockEnabled(): Boolean = prefs.getBoolean(KEY_LOCK, false)

    companion object {
        private const val PREFS = "squeeze_security"
        private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        private const val KEY_LOCK = "biometric_lock"

        /** Read and set from screens that have a context but no injected settings. */
        fun lockEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LOCK, false)

        /** [blockScreenshots] for a window outside MainActivity, such as the timer over the lock screen. */
        fun blocksScreenshots(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BLOCK_SCREENSHOTS, DEFAULT_BLOCK_SCREENSHOTS)

        fun setLockEnabled(context: Context, on: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOCK, on).apply()
        }

        /** Whether this phone has a fingerprint or face enrolled to lock with. */
        fun canLock(context: Context): Boolean =
            androidx.biometric.BiometricManager.from(context)
                .canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS

        /**
         * Screenshots are permitted by default.
         *
         * The privacy-maximal default would be to block them, but blocking is absolute:
         * with `FLAG_SECURE` set, the user cannot capture their own progress to share, and
         * store listing screenshots cannot be taken at all. Making it a visible, one-tap
         * setting keeps the protection available to anyone who wants it without imposing a
         * restriction most users would experience as the app being broken.
         *
         * Screens that display captured photos should apply `FLAG_SECURE` unconditionally
         * regardless of this setting; see MainActivity's documentation.
         */
        private const val DEFAULT_BLOCK_SCREENSHOTS = false
    }
}
