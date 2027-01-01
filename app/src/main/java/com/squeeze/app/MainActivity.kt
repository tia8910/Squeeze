package com.squeeze.app

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import com.squeeze.app.ui.theme.drawEdgeToEdge
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.squeeze.app.audio.LocalSoundEngine
import com.squeeze.app.audio.SoundEngine
import com.squeeze.app.data.settings.SecuritySettings
import com.squeeze.app.data.settings.UiSettings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import com.squeeze.app.ui.SqueezeApp
import com.squeeze.app.ui.lock.LockScreen
import com.squeeze.app.ui.theme.SqueezeTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hosts the whole app.
 *
 * Two window-level protections are applied here rather than per screen, because getting
 * them wrong on one screen is the same as not having them:
 *
 *  - [WindowManager.LayoutParams.FLAG_SECURE], applied when the user has asked for it via
 *    [SecuritySettings.blockScreenshots]. It blocks screenshots and screen recording, and
 *    keeps the app's contents out of the recent-apps thumbnail.
 *  - A biometric gate stands in front of the UI whenever the device has one enrolled.
 *
 * Screenshots are permitted by default. `FLAG_SECURE` is all-or-nothing, so leaving it on
 * unconditionally would stop the user capturing their own progress to share and would make
 * store listing screenshots impossible to produce. It stays one tap away in Settings for
 * anyone who wants it.
 *
 * That holds for screens with a body photo too: a screenshot is the user's own choice. The
 * recents thumbnail is not, so those screens blank it with
 * [com.squeeze.app.ui.components.PhotoScreen].
 *
 * Extends [FragmentActivity] because BiometricPrompt requires a fragment host.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var securitySettings: SecuritySettings
    @Inject lateinit var uiSettings: UiSettings
    @Inject lateinit var soundEngine: SoundEngine
    @Inject lateinit var backupManager: com.squeeze.app.data.backup.BackupManager
    @Inject lateinit var appUpdates: com.squeeze.app.play.AppUpdates
    @Inject lateinit var appReview: com.squeeze.app.play.AppReview
    @Inject lateinit var coachRepository: com.squeeze.app.data.CoachRepository
    @Inject lateinit var billing: com.squeeze.app.billing.BillingManager

    /** Play's update sheet. A cancelled flexible update is remembered so it is not re-asked. */
    private val updateLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
    ) { result -> if (result.resultCode != RESULT_OK) appUpdates.declined() }

    /** Android 13+ notification permission, asked once; reminders are rebooked either way. */
    private val notificationLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { com.squeeze.app.notify.Reminders.schedule(this) }

    private var unlocked by mutableStateOf(false)

    /** Drives the lock screen's fingerprint button: idle, reading, then a check. */
    private var lockStage by mutableStateOf(com.squeeze.app.ui.lock.LockStage.IDLE)

    /**
     * True once the user has got in at least once during this activity's life.
     *
     * This is what keeps the app's UI composed behind the lock instead of being torn down
     * and rebuilt. See [setContent] below for why that matters.
     */
    private var everUnlocked by mutableStateOf(false)

    /** A screen a tapped notification asked for, opened once the app is unlocked. */
    private var openRequest by mutableStateOf<String?>(null)

    /** Guards against stacking prompts when onStart runs again with one already showing. */
    private var promptShowing = false

    /** Elapsed-realtime clock reading from when the app last left the foreground. */
    private var leftForegroundAt = 0L

    /** The lock is on only when the user chose it and the phone has a biometric enrolled. */
    private fun biometricsAvailable(): Boolean =
        securitySettings.isLockEnabled() && BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeOpenRequest(intent)?.let { openRequest = it }
    }

    /**
     * The screen a notification or a squeeze.fit/open link asked for, removed from [intent] so a recreated activity does
     * not open it again. Null for anything unreadable: this activity is exported, so the extras
     * can come from anywhere.
     */
    private fun takeOpenRequest(intent: android.content.Intent?): String? {
        if (intent == null) return null
        val open = try {
            intent.getStringExtra(com.squeeze.app.notify.Reminders.EXTRA_OPEN) ?: linkTarget(intent.data)
        } catch (e: Exception) {
            null
        }
        try {
            // Which reminder brought the user here, so that kind keeps coming.
            intent.getStringExtra(com.squeeze.app.notify.Reminders.EXTRA_KIND)?.let { name ->
                com.squeeze.app.notify.ReminderKind.entries.firstOrNull { it.name == name }?.let {
                    com.squeeze.app.notify.Reminders.noteOpened(this, it)
                    com.squeeze.app.data.settings.UsageStats.event(this, com.squeeze.app.data.settings.UsageStats.Event.REMINDER_OPENED, "kind" to it.name.lowercase())
                }
            }
            intent.removeExtra(com.squeeze.app.notify.Reminders.EXTRA_KIND)
            intent.removeExtra(com.squeeze.app.notify.Reminders.EXTRA_OPEN)
        } catch (e: Exception) {
            // An extras bundle that cannot be read has nothing to remove.
        }
        if (intent.data != null) intent.data = null
        return open
    }

    /**
     * "scan" from https://squeeze.fit/open/scan, or null for any other address. Only a name: the
     * screens it may open are the fixed list in AppLinks, and anything else is ignored.
     */
    private fun linkTarget(data: android.net.Uri?): String? {
        if (data == null || data.scheme != "https" || data.host != "squeeze.fit") return null
        val path = data.pathSegments
        if (path.size !in 2..3 || path[0] != "open") return null
        // Read here first, so only a screen the app knows and the details it takes go further.
        val text = path.drop(1).joinToString("/") + (data.encodedQuery?.let { "?$it" } ?: "")
        return com.squeeze.core.link.AppLinks.parse(text)?.text()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_EVER_UNLOCKED, everUnlocked)
        // Still unlocked here (older Android saves before onStop): the user was in until now.
        outState.putLong(STATE_LEFT_AT, if (unlocked) SystemClock.elapsedRealtime() else leftForegroundAt)
        outState.putString(STATE_OPEN, openRequest)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android resets the default locale as the screen is created; set the app's again.
        com.squeeze.app.i18n.Translator.apply(this)
        com.squeeze.app.audio.GymSounds.warmUp(this)
        // The bars follow the app's own theme, not the phone's: light icons on the night ground,
        // dark icons on the light one. SystemBarIcons below keeps them in step as the theme or
        // the screen changes.
        val startDark = when (uiSettings.themeMode.value) {
            com.squeeze.app.ui.theme.ThemeMode.DARK -> true
            com.squeeze.app.ui.theme.ThemeMode.LIGHT -> false
            com.squeeze.app.ui.theme.ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        drawEdgeToEdge(darkBars = startDark)

        applyScreenshotPolicy()
        applyAmbientPolicy()

        // With no enrolled biometric there is nothing to prompt for. Blocking access would
        // lock the user out of their own data with no recovery path, since there is no
        // account to reset against.
        val lockOn = biometricsAvailable()
        // With the lock on, the recents thumbnail stays blank: the cover drawn in onStop
        // comes after Android has taken it.
        com.squeeze.app.ui.components.RecentsPreview.lock(this, lockOn)
        if (savedInstanceState == null) {
            unlocked = !lockOn
            everUnlocked = unlocked
            openRequest = takeOpenRequest(intent)
        } else {
            // Recreated (rotation, a language change, or the process coming back): the unlock
            // and a not yet opened request carry over, and the deep link is not read again.
            // The unlock itself is not restored: onStart lets the user straight back in when the
            // saved time is inside the grace period, as after a rotation, and asks otherwise.
            leftForegroundAt = savedInstanceState.getLong(STATE_LEFT_AT, 0L)
            val recent = leftForegroundAt != 0L &&
                SystemClock.elapsedRealtime() - leftForegroundAt in 0L until GRACE_PERIOD_MS
            unlocked = !lockOn
            everUnlocked = unlocked ||
                (savedInstanceState.getBoolean(STATE_EVER_UNLOCKED, false) && recent)
            openRequest = savedInstanceState.getString(STATE_OPEN)
        }

        // The animated logo plays on a cold start only, not after a rotation or process restore.
        val coldStart = savedInstanceState == null
        setContent {
            // The questions are answered and Home is up.
            var settledIn by remember { mutableStateOf(false) }
            var showIntro by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(coldStart) }
            // Read here rather than inside SqueezeApp so the lock screen — which renders
            // before the main UI exists — already wears the user's chosen theme.
            val themeMode by uiSettings.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val appDark = when (themeMode) {
                com.squeeze.app.ui.theme.ThemeMode.DARK -> true
                com.squeeze.app.ui.theme.ThemeMode.LIGHT -> false
                com.squeeze.app.ui.theme.ThemeMode.SYSTEM -> systemDark
            }
            com.squeeze.app.ui.theme.SystemBarIcons(darkGround = appDark)

            SqueezeTheme(themeMode = themeMode) {
                CompositionLocalProvider(LocalSoundEngine provides soundEngine) {
                    Box(Modifier.fillMaxSize()) {
                        // Kept in the composition while locked, and covered rather than
                        // replaced. Swapping it out for the lock screen destroyed the
                        // NavController and every ViewModel hanging off it, so returning
                        // from a biometric prompt dropped the user back at the dashboard
                        // and threw away whatever they were part-way through. A scan whose
                        // results had not been saved yet was simply gone — the app looked
                        // like it had reset itself, because it had.
                        //
                        // Not composed at all before the first unlock: there is no state to
                        // preserve yet, and building the dashboard behind the gate would
                        // read the database before the user has proven the phone is theirs.
                        if (everUnlocked) {
                            // While the lock is up the app underneath is hidden from screen
                            // readers as well as from sight.
                            // imePadding: the app draws edge to edge, so the window no longer
                            // shrinks for the keyboard. This keeps every text field above it.
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .imePadding()
                                    .then(if (unlocked) Modifier else Modifier.clearAndSetSemantics { }),
                            ) {
                                SqueezeApp(
                                    openRequest = openRequest.takeIf { unlocked },
                                    onOpened = { openRequest = null },
                                    onHome = { settledIn = true },
                                )
                            }
                        }

                        // Play's update and rating flows wait until the user is past the
                        // lock, so neither ever appears over the biometric gate.
                        val updateReady by appUpdates.readyToInstall.collectAsState()
                        val reviewDue by appReview.due.collectAsState()
                        androidx.compose.runtime.LaunchedEffect(unlocked) {
                            if (unlocked) appUpdates.check(updateLauncher)
                        }
                        // Asked once, on Home: in the middle of the first questions there is no
                        // reason yet to say yes.
                        androidx.compose.runtime.LaunchedEffect(unlocked, settledIn) {
                            val reminders = com.squeeze.app.notify.Reminders
                            if (unlocked && settledIn &&
                                android.os.Build.VERSION.SDK_INT >= 33 &&
                                reminders.enabled(this@MainActivity) &&
                                !reminders.permissionAsked(this@MainActivity) &&
                                !reminders.canPost(this@MainActivity)
                            ) {
                                kotlinx.coroutines.delay(NOTIFICATION_ASK_DELAY_MS)
                                reminders.markPermissionAsked(this@MainActivity)
                                notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        androidx.compose.runtime.LaunchedEffect(reviewDue, unlocked) {
                            if (reviewDue && unlocked) {
                                // Lets the saved confirmation land before Play's card slides up.
                                kotlinx.coroutines.delay(REVIEW_DELAY_MS)
                                appReview.ask(this@MainActivity)
                            }
                        }
                        if (updateReady && unlocked) {
                            com.squeeze.app.ui.components.UpdateReadyCard(
                                onRestart = appUpdates::install,
                                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                            )
                        }

                        // LockScreen paints an opaque ground over the full size, so nothing
                        // underneath is visible here or in the recents thumbnail. The layer under
                        // it takes every touch, so no tap reaches the app behind the lock.
                        if (!unlocked) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent().changes.forEach { it.consume() }
                                            }
                                        }
                                    },
                            ) {
                                LockScreen(onAuthenticate = ::promptForBiometric, stage = lockStage)
                            }
                        }

                        // The animated logo after Android's splash, over everything else.
                        if (showIntro) {
                            com.squeeze.app.ui.brand.LaunchIntro(onDone = { showIntro = false })
                        }
                    }
                }
            }
        }
    }

    /**
     * Asks for the biometric on the way in, rather than making the user tap first.
     *
     * In [onStart] rather than [onCreate] so it also covers coming back from the background,
     * which is the common case: the previous version prompted only on creation, so every
     * return left the user staring at a lock screen waiting to be tapped.
     */
    override fun onStart() {
        super.onStart()
        com.squeeze.app.notify.Reminders.inFront = true
        // Health Connect sync was removed: clear any background job an older version left.
        runCatching {
            androidx.work.WorkManager.getInstance(this).apply {
                cancelUniqueWork("health-sync")
                cancelUniqueWork("health-sync-now")
            }
        }
        // Resets the comeback countdown; a date only, nothing about what was done.
        com.squeeze.app.notify.Reminders.noteOpen(this)

        if (unlocked || !biometricsAvailable()) return

        // A short absence is not a handover. Stepping out to the gallery to pick a photo,
        // answering a permission dialog, or glancing at a notification all stop the activity,
        // and demanding a fingerprint for each of them teaches the user to resent the lock.
        // Longer than this and the phone has plausibly left the user's hands, which is the
        // case the gate exists for.
        if (everUnlocked &&
            leftForegroundAt != 0L &&
            SystemClock.elapsedRealtime() - leftForegroundAt < GRACE_PERIOD_MS
        ) {
            unlocked = true
            return
        }

        promptForBiometric()
    }

    /**
     * Keeps the window's secure flag in step with the user's preference.
     *
     * Collected for the lifetime of the activity rather than read once, so toggling the
     * setting takes effect immediately instead of on the next launch — a setting that
     * appears not to work is worse than no setting.
     */
    private fun applyScreenshotPolicy() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                securitySettings.blockScreenshots.collect { block ->
                    if (block) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
    }

    /**
     * Runs the ambient bed only while the app is genuinely in front of the user.
     *
     * Scoped to RESUMED rather than STARTED, and stopped when that scope ends, so the music
     * dies the moment the app is backgrounded or a dialog takes over. A backing track that
     * outlives the screen it belongs to is the single most common way this feature becomes
     * the reason someone uninstalls an app.
     *
     * Gated on [unlocked] as well: nothing should play over the biometric gate, when the
     * user has not yet proven the phone is theirs.
     */
    private fun applyAmbientPolicy() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    uiSettings.ambientEnabled.collect { enabled ->
                        if (enabled && unlocked) {
                            soundEngine.startAmbient()
                        } else {
                            soundEngine.stopAmbient()
                        }
                    }
                } finally {
                    // Reached when the RESUMED scope is cancelled, i.e. on pause. The engine
                    // stops on its own dispatcher, so this survives the cancellation.
                    soundEngine.stopAmbient()
                }
            }
        }
    }

    private fun promptForBiometric() {
        if (promptShowing) return
        promptShowing = true
        lockStage = com.squeeze.app.ui.lock.LockStage.SCANNING

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    promptShowing = false
                    // The app is composed behind the lock now, so it is ready the moment the
                    // check has shown; the short pause lets the green tick land first.
                    everUnlocked = true
                    lockStage = com.squeeze.app.ui.lock.LockStage.DONE
                    lifecycleScope.launch {
                        kotlinx.coroutines.delay(UNLOCK_CHECK_MS)
                        // Not if the app was left during the pause: onStop has locked it again.
                        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                            unlocked = true
                        }
                        lockStage = com.squeeze.app.ui.lock.LockStage.IDLE
                    }
                    // The ambient collector already ran while locked and chose silence, and
                    // it will not re-emit for a change it cannot see. Start it here instead.
                    if (uiSettings.ambientEnabled.value) soundEngine.startAmbient()
                }

                // Cancelling leaves the lock screen up with its button, which is the right
                // outcome. What this has to do is clear the flag, or that button and the
                // next onStart would both be dead.
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    promptShowing = false
                    lockStage = com.squeeze.app.ui.lock.LockStage.IDLE
                }
            },
        )

        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_title))
                .setSubtitle(getString(R.string.lock_subtitle))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText(getString(R.string.lock_cancel))
                .build(),
        )
    }

    override fun onResume() {
        super.onResume()
        // Follows the lock setting as it is now, not as it was when the activity was created.
        com.squeeze.app.ui.components.RecentsPreview.lock(this, biometricsAvailable())
        // Picks up promo codes redeemed in the Play Store, pending purchases that settled, and
        // subscriptions that lapsed or were refunded while the app was away.
        billing.start()
        // A stopwatch or interval session that was running when the app was stopped carries
        // on: its service starts again while the app is in front, where that is allowed.
        runCatching { com.squeeze.app.timer.WorkoutTimer.restore(this) }
        // An update that downloaded while the app was away gets its restart card, and an
        // urgent one left part way carries on. Only past the lock.
        if (everUnlocked) lifecycleScope.launch { appUpdates.resume(updateLauncher) }
    }

    override fun onStop() {
        super.onStop()
        com.squeeze.app.notify.Reminders.inFront = false
        // Leaving the app is when the home screen is about to be seen: bring the widgets up to
        // date. Only after the user has unlocked once, so the gate is never bypassed.
        if (everUnlocked) lifecycleScope.launch { coachRepository.refreshWidgets() }
        soundEngine.stopAmbient()

        // Leaving the app is the natural moment to back up: whatever was logged is done.
        // A no-op unless the user signed in with Google, and at most hourly.
        backupManager.backupIfDue()

        // Cover the UI the moment the app leaves the foreground, so handing someone the
        // phone does not hand them the measurement history, and so the recents thumbnail
        // shows the lock screen rather than the dashboard.
        //
        // Whether the user has to authenticate again is decided in onStart, not here: this
        // only draws the cover. The app itself stays composed underneath, so restoring is
        // free and nothing they were doing is lost either way.
        if (biometricsAvailable()) {
            leftForegroundAt = SystemClock.elapsedRealtime()
            unlocked = false
        }
    }

    private companion object {
        /**
         * How long the app may be away before it insists on a fingerprint again.
         *
         * Short enough that a phone put down on a desk is protected within about the time it
         * takes to walk away from it, long enough to cover the gallery picker and permission
         * dialogs the app itself puts the user through.
         */
        const val GRACE_PERIOD_MS = 30_000L
        const val REVIEW_DELAY_MS = 1_500L
        const val NOTIFICATION_ASK_DELAY_MS = 1_200L
        const val UNLOCK_CHECK_MS = 450L
        const val STATE_EVER_UNLOCKED = "ever_unlocked"
        const val STATE_LEFT_AT = "left_foreground_at"
        const val STATE_OPEN = "open_request"
    }
}
