package com.squeeze.app.ui.backup

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.backup.BackupManager
import com.squeeze.app.data.backup.BackupPasswordNeeded
import com.squeeze.app.data.backup.WrongBackupPassword
import com.squeeze.app.data.backup.BackupStatus
import com.squeeze.app.data.backup.DriveAccess
import com.squeeze.app.data.backup.RemoteBackup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

data class BackupUi(
    /** Google's consent screen, waiting to be launched. */
    val consent: PendingIntent? = null,
    /** A backup found in Drive, waiting for the user to restore it or not. */
    val found: RemoteBackup? = null,
    /** Entries on this phone, shown beside the backup so replacing it is a clear choice. */
    val localEntries: Int? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** A backup locked with a password, waiting for the user to type it. */
    val locked: RemoteBackup? = null,
    /** The last password typed did not open [locked]; nothing was changed. */
    val wrongPassword: Boolean = false,
    /** A short note after the backup password was set or turned off. */
    val passwordNote: String? = null,
    /** Just signed in: show the confirmation with the account. */
    val signedIn: Boolean = false,
)

/** What to do once Drive access is granted. */
private enum class Then { CHECK, BACKUP }

@HiltViewModel
class BackupViewModel @Inject constructor(private val backup: BackupManager) : ViewModel() {

    val status: StateFlow<BackupStatus> = backup.status
    val entitlement: StateFlow<com.squeeze.app.billing.EntitlementState> = backup.entitlement
    val passwordSet: StateFlow<Boolean> = backup.passwordSet

    private val _ui = MutableStateFlow(BackupUi())
    val ui: StateFlow<BackupUi> = _ui.asStateFlow()

    private var token: String? = null
    private var then = Then.CHECK

    /** Sign in, get Drive access, then look for a backup to restore. */
    fun connect(activity: Activity) = withDrive(Then.CHECK) { backup.signIn(activity) }

    fun backupNow(activity: Activity) = withDrive(Then.BACKUP) { backup.authorize(activity) }

    fun reconnect(activity: Activity) = withDrive(Then.BACKUP) { backup.authorize(activity) }

    private fun withDrive(next: Then, access: suspend () -> DriveAccess) {
        then = next
        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true, error = null)
            try {
                when (val a = access()) {
                    is DriveAccess.Granted -> proceed(a.token)
                    is DriveAccess.NeedsConsent -> _ui.value = _ui.value.copy(consent = a.intent, busy = false)
                }
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(busy = false, error = e.message ?: "Couldn't reach Google")
            }
        }
    }

    fun signedInSeen() {
        _ui.value = _ui.value.copy(signedIn = false)
    }

    fun consentLaunched() {
        _ui.value = _ui.value.copy(consent = null)
    }

    fun onConsent(data: android.content.Intent?) {
        val granted = try {
            backup.onConsentResult(data)
        } catch (e: Exception) {
            _ui.value = _ui.value.copy(busy = false, error = e.message ?: "Couldn't reach Google")
            return
        }
        if (granted == null) {
            _ui.value = _ui.value.copy(busy = false, error = "Allow Google Drive to turn on backup.")
            return
        }
        viewModelScope.launch { proceed(granted) }
    }

    private suspend fun proceed(granted: String) {
        token = granted
        if (then == Then.CHECK) _ui.value = _ui.value.copy(signedIn = true)
        try {
            // Both paths ask first when a backup in Drive has not been restored or turned
            // down yet: nothing is uploaded over it before the user has chosen.
            val found = backup.needsDecision(granted)
            if (found != null) {
                _ui.value = _ui.value.copy(found = found, localEntries = backup.localEntries())
            } else {
                backup.backupNow(granted)
            }
            _ui.value = _ui.value.copy(busy = false)
        } catch (e: Exception) {
            _ui.value = _ui.value.copy(busy = false, error = e.message ?: "Couldn't reach Google Drive")
        }
    }

    fun restore() {
        val t = token ?: return
        val found = _ui.value.found ?: return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(found = null, busy = true)
            try {
                backup.restore(t, found)
            } catch (e: BackupPasswordNeeded) {
                _ui.value = _ui.value.copy(locked = found, wrongPassword = false)
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(error = e.message)
            }
            _ui.value = _ui.value.copy(busy = false)
        }
    }

    /** Tries the typed password on the locked backup. A wrong one changes nothing on the phone. */
    fun restoreWithPassword(password: String) {
        val t = token ?: return
        val locked = _ui.value.locked ?: return
        val chars = password.toCharArray()
        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true, wrongPassword = false)
            try {
                backup.restore(t, locked, chars)
                _ui.value = _ui.value.copy(locked = null)
            } catch (e: WrongBackupPassword) {
                _ui.value = _ui.value.copy(wrongPassword = true)
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(locked = null, error = e.message)
            } finally {
                chars.fill(' ')
            }
            _ui.value = _ui.value.copy(busy = false)
        }
    }

    /** Closes the password question. Nothing was restored or uploaded; it is asked again next time. */
    fun cancelPassword() {
        _ui.value = _ui.value.copy(locked = null, wrongPassword = false)
    }

    fun setPassword(password: String) {
        val chars = password.toCharArray()
        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true, passwordNote = null)
            try {
                backup.setPassword(chars)
                _ui.value = _ui.value.copy(passwordNote = "Backup password set. Your next backup uses it.")
                backup.backupAfterChange()
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(error = "The backup password could not be saved. Try again.")
            } finally {
                chars.fill(' ')
            }
            _ui.value = _ui.value.copy(busy = false)
        }
    }

    fun removePassword() {
        backup.removePassword()
        _ui.value = _ui.value.copy(passwordNote = "Backup password turned off.")
        backup.backupAfterChange()
    }

    /**
     * Keeps this phone's data: it becomes the backup, and the one in Drive is kept as the
     * second file. Only from the explicit button, never from dismissing the question.
     */
    fun keepLocal() {
        val t = token
        _ui.value = _ui.value.copy(found = null)
        if (t != null) viewModelScope.launch { backup.keepThisPhone(t) }
    }

    /** Closes the question without choosing. Nothing is uploaded; it is asked again next time. */
    fun later() {
        _ui.value = _ui.value.copy(found = null)
    }

    fun signOut() {
        viewModelScope.launch { backup.signOut() }
    }
}

/**
 * Sign in with Google and Drive backup, for onboarding ([compact]) and Settings.
 */
@Composable
fun GoogleBackupCard(compact: Boolean, modifier: Modifier = Modifier, viewModel: BackupViewModel = hiltViewModel()) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val pro = viewModel.entitlement.collectAsStateWithLifecycle().value.pro
    val activity = LocalContext.current.findActivity()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsent(result.data)
    }
    LaunchedEffect(ui.consent) {
        ui.consent?.let {
            launcher.launch(IntentSenderRequest.Builder(it.intentSender).build())
            viewModel.consentLaunched()
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (status.email == null) {
            OutlinedButton(
                onClick = { activity?.let(viewModel::connect) },
                enabled = !ui.busy && status.configured,
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.squeeze.app.R.drawable.ic_google_g),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text("Continue with Google", modifier = Modifier.padding(start = 10.dp))
            }
            Text(
                if (status.configured) {
                    when {
                        compact && pro -> "Sign in to restore, or to back up automatically to your own Drive."
                        compact -> "Sign in to restore, or to back up to your own Drive."
                        pro -> "Automatic backup to your own Google Drive."
                        else -> "Back up to your own Google Drive. Automatic every day with Pro."
                    }
                } else {
                    "Google sign-in isn't available in this build."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("Signed in as ${status.email}", style = MaterialTheme.typography.titleSmall)
            Text(
                when {
                    status.needsReconnect -> "Tap Reconnect to restore your backup."
                    status.lastBackupMs != null -> (if (pro) "Backs up automatically · last backup " else "Last backup ") +
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(status.lastBackupMs!!))
                    pro -> "Backs up automatically once you have data."
                    else -> "Tap Back up now to save a copy. Automatic every day with Pro."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status.needsReconnect) {
                        com.squeeze.app.ui.components.SecondaryButton("Reconnect", { activity?.let(viewModel::reconnect) }, Modifier.weight(1f), enabled = !ui.busy)
                    } else {
                        com.squeeze.app.ui.components.SecondaryButton("Back up now", { activity?.let(viewModel::backupNow) }, Modifier.weight(1f), enabled = !ui.busy)
                    }
                    TextButton(onClick = viewModel::signOut, enabled = !ui.busy, colors = com.squeeze.app.ui.components.readableTextButtonColors()) { Text("Sign out") }
                }
            }
        }
        Text(
            "Your numbers and logs are backed up. Photos stay here.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!compact && status.email != null) BackupPasswordSection(viewModel, ui)
        if (ui.busy || status.working) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Talking to Google…", style = MaterialTheme.typography.bodySmall)
            }
        }
        (ui.error ?: status.message)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (ui.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
    }

    if (ui.signedIn && ui.found == null && !ui.busy && status.email != null) {
        SignedInDialog(status, onDone = viewModel::signedInSeen)
    }

    ui.found?.let { found ->
        AlertDialog(
            // Dismissing only closes the question; it never replaces the backup.
            onDismissRequest = viewModel::later,
            title = { Text("Restore your backup?") },
            text = {
                Text(
                    "A Squeeze backup is in your Google Drive" +
                        (found.modifiedMs?.let { " from " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) } ?: "") +
                        ". Restoring brings back your profile, measurements, workouts and plans" +
                        (if (compact) ". Starting fresh makes your new data the backup, and the old one is kept as a second copy." else ", replacing what's on this phone.") +
                        (ui.localEntries?.let { n ->
                            " " + if (n == 1) com.squeeze.app.i18n.tr("This phone has 1 entry.")
                            else com.squeeze.app.i18n.tr("This phone has {0} entries.").replace("{0}", "$n")
                        } ?: ""),
                )
            },
            confirmButton = { TextButton(onClick = viewModel::restore) { Text("Restore") } },
            dismissButton = {
                TextButton(onClick = viewModel::keepLocal) { Text(if (compact) "Start fresh" else "Keep this phone's data") }
            },
        )
    }

    if (ui.locked != null) {
        UnlockBackupDialog(ui, onRestore = viewModel::restoreWithPassword, onCancel = viewModel::cancelPassword)
    }
}

/** The optional backup password: what it protects, and setting, changing or turning it off. */
@Composable
private fun BackupPasswordSection(viewModel: BackupViewModel, ui: BackupUi) {
    val on by viewModel.passwordSet.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Backup password", style = MaterialTheme.typography.titleSmall)
        Text(
            if (on) {
                "On. With a password, only you can open your backup. Keep it somewhere safe: without it the backup cannot be restored."
            } else {
                "Off. Your backup opens with your Google account, so a new phone signed in to it restores with no typing."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!on) {
            Text(
                "With a password, only you can open your backup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.squeeze.app.ui.components.SecondaryButton(
                if (on) "Change password" else "Set a backup password",
                { editing = true },
                Modifier.weight(1f),
                enabled = !ui.busy,
            )
            if (on) TextButton(onClick = { confirmOff = true }, enabled = !ui.busy, colors = com.squeeze.app.ui.components.readableTextButtonColors()) { Text("Turn off") }
        }
        ui.passwordNote?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = com.squeeze.app.ui.components.Ink.accent)
        }
    }

    if (editing) {
        SetPasswordDialog(
            changing = on,
            onSave = { password ->
                editing = false
                viewModel.setPassword(password)
            },
            onDismiss = { editing = false },
        )
    }
    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text("Turn off the backup password?") },
            text = { Text("Your next backup opens with your Google account instead of a password.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmOff = false
                    viewModel.removePassword()
                }) { Text("Turn off") }
            },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SetPasswordDialog(changing: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    // Plain remember, not saveable: the password is not written into saved state.
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val longEnough = first.length >= MIN_PASSWORD
    val matches = first == second
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (changing) "Change backup password" else "Set a backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "With a password, only you can open your backup. If you forget it, the backup cannot be restored.",
                    style = MaterialTheme.typography.bodySmall,
                )
                PasswordField(first, { first = it }, "Password")
                PasswordField(second, { second = it }, "Repeat password")
                Text(
                    when {
                        first.isNotEmpty() && !longEnough -> "At least 8 characters."
                        second.isNotEmpty() && !matches -> "The passwords do not match."
                        else -> "At least 8 characters."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if ((first.isNotEmpty() && !longEnough) || (second.isNotEmpty() && !matches)) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(first) }, enabled = longEnough && matches, colors = com.squeeze.app.ui.components.readableTextButtonColors()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Asks for the password of a locked backup. A wrong one says so and changes nothing. */
@Composable
private fun UnlockBackupDialog(ui: BackupUi, onRestore: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Enter your backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This backup is locked with a password. Enter it to restore.", style = MaterialTheme.typography.bodySmall)
                PasswordField(password, { password = it }, "Backup password")
                if (ui.wrongPassword) {
                    Text(
                        "Wrong password. Nothing on this phone was changed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (ui.busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Unlocking…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onRestore(password)
                    password = ""
                },
                enabled = password.isNotEmpty() && !ui.busy,
            ) { Text("Restore") }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !ui.busy, colors = com.squeeze.app.ui.components.readableTextButtonColors()) { Text("Cancel") } },
    )
}

private const val MIN_PASSWORD = 8

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}


/** The confirmation after signing in: the account, and where the backup goes. */
@Composable
private fun SignedInDialog(status: com.squeeze.app.data.backup.BackupStatus, onDone: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDone) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(com.squeeze.app.ui.components.SqueezeShape.Card)
                .background(MaterialTheme.colorScheme.surface)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                AccountAvatar(status, size = 84.dp)
                Box(
                    Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(androidx.compose.ui.graphics.Color(0xFF1768FF)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Rounded.Check,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text("You're signed in", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            status.name?.let {
                androidx.compose.material3.Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            }
            status.email?.takeIf { '@' in it }?.let {
                androidx.compose.material3.Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "Your numbers back up to your own Google Drive. Photos stay on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            com.squeeze.app.ui.components.PrimaryButton(text = "Done", onClick = onDone, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/**
 * The signed in Google account as a round icon: its picture when one was saved, else the first
 * letter of the name on the brand blue, inside a thin blue ring.
 */
@Composable
fun AccountAvatar(status: com.squeeze.app.data.backup.BackupStatus, size: androidx.compose.ui.unit.Dp = 36.dp, modifier: Modifier = Modifier) {
    val bitmap = androidx.compose.runtime.remember(status.photoPath) {
        status.photoPath?.let { path -> runCatching { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
    }
    val shape = androidx.compose.foundation.shape.CircleShape
    Box(
        modifier
            .size(size)
            .clip(shape)
            .border(1.5.dp, androidx.compose.ui.graphics.Color(0xFF36A0FF), shape)
            .padding(2.dp)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF1768FF), androidx.compose.ui.graphics.Color(0xFF081C45)))),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(bitmap, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val letter = (status.name ?: status.email)?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "G"
            androidx.compose.material3.Text(
                letter,
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
    }
}
