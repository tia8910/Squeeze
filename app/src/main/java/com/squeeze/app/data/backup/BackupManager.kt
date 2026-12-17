package com.squeeze.app.data.backup

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import android.util.Base64
import com.squeeze.app.BuildConfig
import com.squeeze.app.data.crypto.KeystoreSealer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Where backup stands.
 *
 * @param email the signed-in Google account, null when not connected
 * @param needsReconnect access to Drive was revoked or expired and only the user can grant it again
 */
data class BackupStatus(
    val configured: Boolean,
    val email: String? = null,
    val name: String? = null,
    val lastBackupMs: Long? = null,
    val working: Boolean = false,
    val message: String? = null,
    val needsReconnect: Boolean = false,
    /** The Google account's picture, saved on the phone at sign in, or null to show an initial. */
    val photoPath: String? = null,
)

/** The outcome of asking for Drive access. */
sealed interface DriveAccess {
    data class Granted(val token: String) : DriveAccess
    /** Google wants the user to approve; launch this and pass the result to [BackupManager.onConsentResult]. */
    data class NeedsConsent(val intent: PendingIntent) : DriveAccess
}

/**
 * Sign in with Google and automatic backup of all data to the user's own Google Drive.
 *
 * **Two steps, two purposes.** Credential Manager's *Sign in with Google* says who the user is
 * (the account shown in Settings). Drive access is a separate authorisation for the
 * `drive.appdata` scope only, which Google asks the user to approve once.
 *
 * **Automatic.** [backupIfDue] runs whenever the app goes to the background, at most once an
 * hour, using the access Google already granted — no prompt. If access was revoked it stops and
 * marks the status for reconnecting rather than prompting out of nowhere.
 *
 * **What leaves the phone:** the JSON from [BackupCodec], numbers and settings with no
 * photographs, sealed by [BackupCrypto]. The backup that was in Drive before this phone first
 * wrote is kept as a second file.
 *
 * **Backup password (optional).** Without one, the key comes from the Google account, so a new
 * phone signed in to the same account restores with no typing. With one, the backup is sealed
 * with a key from the password and only someone who knows it can open the file. The password is
 * not kept: the phone keeps only the derived key, wrapped by a Keystore key, so automatic
 * backups can still run without asking.
 */
@Singleton
class BackupManager @Inject constructor(
    private val context: Context,
    private val codec: BackupCodec,
    private val drive: DriveClient,
    private val scope: CoroutineScope,
    private val entitlements: com.squeeze.app.billing.Entitlements,
) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** Kept apart from [prefs] so signing out does not quietly drop the password protection. */
    private val passwordPrefs = context.getSharedPreferences(PASSWORD_PREFS, Context.MODE_PRIVATE)
    private val sealer = KeystoreSealer(PASSWORD_KEY_ALIAS)

    private val _passwordSet = MutableStateFlow(passwordPrefs.contains(KEY_PW_KEY))

    /** True when backups are sealed with the user's backup password. */
    val passwordSet: StateFlow<Boolean> = _passwordSet.asStateFlow()

    private val _status = MutableStateFlow(
        BackupStatus(
            configured = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank(),
            email = prefs.getString(KEY_EMAIL, null),
            name = prefs.getString(KEY_NAME, null),
            lastBackupMs = prefs.getLong(KEY_LAST, 0L).takeIf { it > 0 },
            needsReconnect = prefs.getBoolean(KEY_RECONNECT, false),
            photoPath = photoFile().takeIf { it.exists() }?.path,
        ),
    )

    private fun photoFile() = java.io.File(context.filesDir, "account_photo.jpg")

    /** Saves the account picture once, small, so the account icon shows it without asking again. */
    private fun savePhoto(url: String) {
        scope.launch(Dispatchers.IO) {
            val sized = if (url.contains("googleusercontent.com")) url.substringBefore("=") + "=s192-c" else url
            val ok = runCatching {
                val conn = java.net.URL(sized).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                try {
                    if (conn.responseCode != 200) return@runCatching false
                    val tmp = java.io.File(context.filesDir, "account_photo.part")
                    conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    tmp.renameTo(photoFile())
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
            if (ok) _status.value = _status.value.copy(photoPath = photoFile().path)
        }
    }
    val status: StateFlow<BackupStatus> = _status.asStateFlow()

    /** Pro backs up automatically; everyone else backs up with "Back up now". */
    val entitlement: StateFlow<com.squeeze.app.billing.EntitlementState> get() = entitlements.state

    private val _restores = MutableStateFlow(0)

    /** Counts restores, so screens that read the database once know to read it again. */
    val restores: StateFlow<Int> = _restores.asStateFlow()

    // ── Sign-in ──────────────────────────────────────────────────────────────────────────

    /**
     * Connects Google Drive in one step: Google's own sheet picks the account and grants the
     * hidden app folder together.
     *
     * This used to be two steps, a Credential Manager account picker and then authorization.
     * The picker needs the Web client ID to match as well as the Android client, and when any
     * part of that did not line up it reported "cancelled" without ever showing a screen, so a
     * setup problem looked like the user backing out. Authorization alone needs only the
     * Android client (package name and signing SHA-1), and its errors carry a code.
     */
    suspend fun signIn(activity: Activity): DriveAccess {
        check(_status.value.configured) { NOT_CONFIGURED }
        return authorize(activity)
    }

    /** Drive access: a token straight away if already granted, otherwise Google's consent screen. */
    suspend fun authorize(from: Context = context): DriveAccess {
        val request = AuthorizationRequest.builder()
            // Drive alone. Asking for a second scope (email) made Google show a checkbox per
            // scope, and an unticked Drive box returned a token Drive then refused with 403.
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA)))
            .build()
        val result = try {
            Identity.getAuthorizationClient(from).authorize(request).await()
        } catch (e: com.google.android.gms.common.api.ApiException) {
            throw IllegalStateException(explain(e.statusCode))
        }
        val pending = result.pendingIntent
        return if (result.hasResolution() && pending != null) {
            DriveAccess.NeedsConsent(pending)
        } else {
            if (!grantsDrive(result)) throw IllegalStateException(DRIVE_NOT_ALLOWED)
            remember(result)
            setReconnect(false)
            DriveAccess.Granted(result.accessToken ?: error("Google returned no access token"))
        }
    }

    /** Whether the token covers Drive. An empty list means Google did not report scopes at all. */
    private fun grantsDrive(result: com.google.android.gms.auth.api.identity.AuthorizationResult): Boolean {
        val granted = result.grantedScopes
        return granted.isEmpty() || DRIVE_APPDATA in granted
    }

    /** Records which Google account holds the backup, for the backup card and its key. */
    private fun remember(result: com.google.android.gms.auth.api.identity.AuthorizationResult) {
        val account = runCatching { result.toGoogleSignInAccount() }.getOrNull()
        val email = account?.email ?: _status.value.email ?: "Google account"
        val name = account?.displayName ?: _status.value.name
        prefs.edit()
            .putString(KEY_EMAIL, email)
            .putString(KEY_NAME, name)
            .apply { account?.id?.let { putString(KEY_ACCOUNT_ID, it) } }
            .apply()
        _status.value = _status.value.copy(email = email, name = name, message = null)
        account?.photoUrl?.toString()?.let(::savePhoto)
    }

    /** Google's error codes, in words someone can act on. */
    private fun explain(code: Int): String = when (code) {
        com.google.android.gms.common.api.CommonStatusCodes.DEVELOPER_ERROR ->
            "Google sign in is not set up for this version of Squeeze yet (code 10)."
        com.google.android.gms.common.api.CommonStatusCodes.NETWORK_ERROR ->
            "No connection to Google. Check your internet and try again."
        com.google.android.gms.common.api.CommonStatusCodes.CANCELED, 12501 -> "Sign in cancelled"
        else -> "Google sign in failed (code $code). Try again in a moment."
    }

    /**
     * The token from Google's consent screen, or null if the user declined. When Google itself
     * refused (an app it does not recognise, no connection), throws with the reason and its code,
     * so the screen says what went wrong instead of asking to allow Drive again.
     */
    fun onConsentResult(data: Intent?): String? {
        if (data == null) return null
        val result = try {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        } catch (e: com.google.android.gms.common.api.ApiException) {
            if (e.statusCode == com.google.android.gms.common.api.CommonStatusCodes.CANCELED || e.statusCode == 12501) return null
            throw IllegalStateException(explain(e.statusCode))
        } catch (e: Exception) {
            return null
        }
        val token = result.accessToken ?: return null
        if (!grantsDrive(result)) return null
        remember(result)
        setReconnect(false)
        return token
    }

    suspend fun signOut() {
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        prefs.edit().clear().apply()
        runCatching { photoFile().delete() }
        _status.value = BackupStatus(configured = _status.value.configured)
    }

    // ── Backup and restore ───────────────────────────────────────────────────────────────

    /**
     * True once this phone has settled what to do with a backup already in Drive: there was
     * none, the user restored it, or the user chose to keep this phone's data. Until then
     * nothing is uploaded, so a new phone cannot write over the only copy of years of data.
     * A phone that has backed up before counts as settled.
     */
    private fun decided(): Boolean = prefs.getBoolean(KEY_DECIDED, false) || prefs.getLong(KEY_LAST, 0L) > 0L

    private fun markDecided() {
        prefs.edit().putBoolean(KEY_DECIDED, true).apply()
    }

    /** The backup in Drive, if there is one. Finding none settles the restore question. */
    suspend fun findBackup(token: String): RemoteBackup? = try {
        drive.find(token).also { if (it == null) markDecided() }
    } catch (e: DriveUnauthorized) {
        setReconnect(true)
        throw e
    }

    /** True when a backup in Drive is waiting for the user to restore it or not. */
    suspend fun needsDecision(token: String): RemoteBackup? =
        if (decided()) null else findBackup(token)

    /** The user chose this phone's data over the backup in Drive; that backup is kept as the second file. */
    suspend fun keepThisPhone(token: String): Boolean {
        markDecided()
        return backupNow(token)
    }

    /** How many entries this phone holds, for the restore question. */
    suspend fun localEntries(): Int = codec.entries()

    /** Uploads now, unless a backup in Drive is still waiting for the restore decision. */
    suspend fun backupNow(token: String): Boolean = lock.withLock { upload(token) }

    private suspend fun upload(token: String): Boolean {
        if (!codec.hasData()) return false
        if (!decided()) return false
        _status.value = _status.value.copy(working = true, message = null)
        return try {
            val existing = drive.find(token)
            // A file this phone did not write (another phone's, or one from before this
            // install) is kept as the second copy before it is replaced.
            if (existing != null && existing.modifiedMs != prefs.getLong(KEY_REMOTE_MODIFIED, -1L)) {
                drive.keepAsPrevious(token, existing)
            }
            val plain = codec.export()
            val sealed = if (passwordPrefs.contains(KEY_PW_KEY)) {
                // A password was set: never fall back to the account key without it.
                val key = storedPasswordKey() ?: throw IllegalStateException(PASSWORD_KEY_LOST)
                try {
                    BackupCrypto.sealWithPassword(plain, key)
                } finally {
                    key.key.fill(0)
                }
            } else {
                BackupCrypto.seal(plain, sealIdentity())
            }
            val written = drive.upload(token, sealed, existing?.id)
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST, now).putLong(KEY_REMOTE_MODIFIED, written ?: -1L).apply()
            _status.value = _status.value.copy(working = false, lastBackupMs = now, message = "Backed up to Google Drive")
            true
        } catch (e: Exception) {
            if (e is DriveUnauthorized) setReconnect(true)
            _status.value = _status.value.copy(working = false, message = "Backup didn't finish: ${e.message}")
            false
        }
    }

    /**
     * Restores [backup] over this phone's data. A backup sealed with a password opens with the
     * key this phone keeps when it fits, otherwise with [password]; with neither it throws
     * [BackupPasswordNeeded], and a password that does not fit throws [WrongBackupPassword].
     * Both are thrown before anything on the phone is changed.
     */
    suspend fun restore(token: String, backup: RemoteBackup, password: CharArray? = null): Unit = lock.withLock {
        _status.value = _status.value.copy(working = true, message = null)
        try {
            val text = drive.download(token, backup.id)
            var learned: PasswordKey? = null
            val plain = when {
                !BackupCrypto.isSealed(text) -> text
                BackupCrypto.needsPassword(text) -> withContext(Dispatchers.Default) {
                    val stored = storedPasswordKey()
                    val withStored = try {
                        BackupCrypto.openWithStoredKey(text, stored)
                    } finally {
                        stored?.key?.fill(0)
                    }
                    withStored ?: run {
                        if (password == null) throw BackupPasswordNeeded()
                        val (opened, key) = BackupCrypto.openWithPassword(text, password)
                        learned = key
                        opened
                    }
                }
                else -> BackupCrypto.open(text, openIdentities())
            }
            codec.restore(plain)
            // The backup was locked with a password: later backups from this phone use it too.
            learned?.let { key ->
                storePasswordKey(key)
                key.key.fill(0)
            }
            markDecided()
            _restores.value += 1
            // What was just restored is what Drive already holds.
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST, now).putLong(KEY_REMOTE_MODIFIED, backup.modifiedMs ?: -1L).apply()
            _status.value = _status.value.copy(working = false, lastBackupMs = now, message = "Restored from Google Drive")
        } catch (e: BackupPasswordNeeded) {
            _status.value = _status.value.copy(working = false)
            throw e
        } catch (e: WrongBackupPassword) {
            _status.value = _status.value.copy(working = false)
            throw e
        } catch (e: Exception) {
            _status.value = _status.value.copy(working = false, message = "Restore didn't finish: ${e.message}")
            throw e
        }
    }

    // ── Backup password ──────────────────────────────────────────────────────────────────

    /**
     * Sets or changes the backup password. Derives the key (slow on purpose, off the main
     * thread) and keeps only that key, wrapped by the Keystore. The caller clears [password].
     */
    suspend fun setPassword(password: CharArray) {
        val key = withContext(Dispatchers.Default) { BackupCrypto.deriveNew(password) }
        try {
            storePasswordKey(key)
        } finally {
            key.key.fill(0)
        }
    }

    /** Turns the backup password off: later backups open with the Google account again. */
    fun removePassword() {
        passwordPrefs.edit().clear().commit()
        sealer.destroy()
        _passwordSet.value = false
    }

    /**
     * Backs up straight away after the password changed, so the copy in Drive matches what the
     * screen says. Silent: does nothing when Drive access needs the user.
     */
    fun backupAfterChange() {
        val s = _status.value
        if (!s.configured || s.email == null || s.needsReconnect || !decided()) return
        scope.launch {
            when (val access = runCatching { authorize() }.getOrNull()) {
                is DriveAccess.Granted -> backupNow(access.token)
                is DriveAccess.NeedsConsent -> setReconnect(true)
                null -> Unit
            }
        }
    }

    private fun storePasswordKey(key: PasswordKey) {
        val wrapped = sealer.seal(key.key)
        passwordPrefs.edit()
            .putString(KEY_PW_KEY, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(KEY_PW_SALT, Base64.encodeToString(key.salt, Base64.NO_WRAP))
            .putInt(KEY_PW_ITER, key.iterations)
            .commit()
        _passwordSet.value = true
    }

    /** The kept password key, or null when none is set or the Keystore can no longer open it. */
    private fun storedPasswordKey(): PasswordKey? {
        val wrapped = passwordPrefs.getString(KEY_PW_KEY, null) ?: return null
        val salt = passwordPrefs.getString(KEY_PW_SALT, null) ?: return null
        val iterations = passwordPrefs.getInt(KEY_PW_ITER, 0).takeIf { it > 0 } ?: return null
        val key = runCatching { sealer.open(Base64.decode(wrapped, Base64.NO_WRAP)) }.getOrNull() ?: return null
        return PasswordKey(key, Base64.decode(salt, Base64.NO_WRAP), iterations)
    }

    /** The identity the backup key is derived from: the account's email, else its id. */
    private fun sealIdentity(): String =
        prefs.getString(KEY_EMAIL, null)?.takeIf { '@' in it }
            ?: prefs.getString(KEY_ACCOUNT_ID, null)
            ?: ACCOUNT_FALLBACK

    private fun openIdentities(): List<String> = listOfNotNull(
        prefs.getString(KEY_EMAIL, null)?.takeIf { '@' in it },
        prefs.getString(KEY_ACCOUNT_ID, null),
        ACCOUNT_FALLBACK,
    )

    /**
     * Backs up in the background when signed in and the last backup is over an hour old.
     * Silent: never shows a prompt, so a revoked grant just marks the status for reconnecting.
     * Waits while a backup in Drive has not been restored or turned down yet.
     */
    fun backupIfDue() {
        val s = _status.value
        if (!s.configured || s.email == null || s.needsReconnect || s.working) return
        // Automatic backup is part of Pro; a restore and "Back up now" stay open to everyone.
        if (!entitlements.state.value.pro) return
        if (!decided()) return
        if (System.currentTimeMillis() - (s.lastBackupMs ?: 0L) < MIN_INTERVAL_MS) return
        scope.launch {
            val access = runCatching { authorize() }.getOrNull() ?: return@launch
            when (access) {
                is DriveAccess.Granted -> backupNow(access.token)
                is DriveAccess.NeedsConsent -> setReconnect(true)
            }
        }
    }

    private fun setReconnect(value: Boolean) {
        prefs.edit().putBoolean(KEY_RECONNECT, value).apply()
        _status.value = _status.value.copy(needsReconnect = value)
    }

    private companion object {
        const val PREFS = "google_backup"
        const val KEY_EMAIL = "email"
        const val DRIVE_NOT_ALLOWED = "Google Drive access was not allowed. Tap Continue with Google and allow Google Drive."
        const val KEY_NAME = "name"
        const val KEY_LAST = "last_backup_ms"
        const val KEY_RECONNECT = "needs_reconnect"
        const val KEY_DECIDED = "restore_decided"
        const val KEY_ACCOUNT_ID = "account_id"
        const val KEY_REMOTE_MODIFIED = "remote_modified_ms"
        const val ACCOUNT_FALLBACK = "squeeze-google-account"
        const val DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        const val MIN_INTERVAL_MS = 60 * 60 * 1000L
        const val PASSWORD_PREFS = "google_backup_password"
        const val PASSWORD_KEY_ALIAS = "squeeze_backup_password_key"
        const val KEY_PW_KEY = "wrapped_key"
        const val KEY_PW_SALT = "salt"
        const val KEY_PW_ITER = "iterations"
        const val PASSWORD_KEY_LOST = "Set your backup password again to keep backing up."
        const val NOT_CONFIGURED = "Google sign-in isn't set up in this build yet (no web client ID)."
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
