package com.squeeze.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.squeeze.app.health.HealthAvailability
import com.squeeze.app.health.HealthData
import com.squeeze.app.health.HealthSync
import com.squeeze.app.health.HealthSyncEntryPoint
import com.squeeze.app.health.HealthSyncWorker
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

/** The app's one [HealthSync], for composables outside a view model. */
@Composable
internal fun rememberHealthSync(): HealthSync {
    val context = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(context, HealthSyncEntryPoint::class.java).healthSync() }
}

/** "Connected" or "Off", for the row on the You screen. */
@Composable
internal fun healthRowValue(): String {
    val sync = rememberHealthSync()
    val status by sync.status.collectAsState()
    return if (status.connected) "Connected" else "Off"
}

/**
 * The Health apps screen: connect to Health Connect, choose what flows each way, see when it
 * last synced, sync now, and disconnect.
 */
@Composable
internal fun HealthSheetContent() {
    val context = LocalContext.current
    val sync = rememberHealthSync()
    val status by sync.status.collectAsState()
    val scope = rememberCoroutineScope()
    var availability by remember { mutableStateOf(sync.availability()) }
    var granted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refused by remember { mutableStateOf(false) }

    LaunchedEffect(status.connected, status.lastSyncAt) {
        availability = sync.availability()
        granted = sync.grantedPermissions()
    }

    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { result ->
        scope.launch {
            granted = sync.grantedPermissions()
            if (result.any { it in HealthSync.PERMISSIONS } || granted.any { it in HealthSync.PERMISSIONS }) {
                refused = false
                sync.setEnabled(true)
            } else {
                refused = true
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Health apps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            "Phones, watches and smart scales that share through Health Connect: weight and body fat in, your scans, workouts and meals out.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when {
            availability == HealthAvailability.UNSUPPORTED -> BrandCard(Modifier.fillMaxWidth()) {
                Text("Health Connect is not available on this phone.", style = MaterialTheme.typography.bodyMedium)
            }

            availability == HealthAvailability.NEEDS_UPDATE -> BrandCard(Modifier.fillMaxWidth()) {
                Text("Health Connect needs installing or updating first.", style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = {
                        runCatching { context.startActivity(sync.installIntent()) }.onFailure {
                            com.squeeze.app.ui.pro.openWeb(context, "https://play.google.com/store/apps/details?id=${HealthSync.PROVIDER}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) { Text("Get Health Connect") }
            }

            !status.connected -> BrandCard(Modifier.fillMaxWidth()) {
                Text("Choose what to share on the next screen. You can change it any time.", style = MaterialTheme.typography.bodyMedium)
                if (refused) {
                    Text(
                        "Nothing was allowed. Allow at least one kind of data to connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Button(
                    onClick = { launcher.launch(HealthSync.PERMISSIONS + HealthSync.BACKGROUND_PERMISSION) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) { Text("Connect Health Connect") }
            }

            else -> {
                BrandCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (status.syncing) "Syncing…" else lastSyncLine(status.lastSyncAt),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (!status.syncing && status.lastSyncAt > 0) {
                                androidx.compose.material3.Text(
                                    tr("{0} in · {1} out").replace("{0}", "${status.imported}").replace("{1}", "${status.exported}"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (status.failed) {
                                Text(
                                    "Part of the last sync did not finish. It tries again on its own.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (status.syncing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                    status.stepsToday?.let { steps ->
                        androidx.compose.material3.Text(
                            tr("{0} steps today").replace("{0}", "%,d".format(java.util.Locale.ENGLISH, steps)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Button(
                        onClick = { scope.launch { sync.sync() } },
                        enabled = !status.syncing,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) { Text("Sync now") }
                }

                BrandCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    Column {
                        DataSwitch(sync, HealthData.BODY_IN, "Weight and body fat", "From smart scales and other apps")
                        Hairline()
                        DataSwitch(sync, HealthData.BODY_OUT, "Your measurements", "Weight, body fat, lean mass and height to Health Connect")
                        Hairline()
                        DataSwitch(sync, HealthData.WORKOUTS_IN, "Workouts from your watch", "Runs, rides, swims and more")
                        Hairline()
                        DataSwitch(sync, HealthData.WORKOUTS_OUT, "Your workouts", "Strength days and logged sessions to Health Connect")
                        Hairline()
                        DataSwitch(sync, HealthData.MEALS_OUT, "Meals", "Ticked meals to Health Connect")
                        Hairline()
                        DataSwitch(sync, HealthData.STEPS, "Steps", "Today's steps from your phone or watch")
                    }
                }

                if (granted.isNotEmpty() && !granted.containsAll(HealthSync.PERMISSIONS)) {
                    Text(
                        "Some data is not allowed yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { launcher.launch(HealthSync.PERMISSIONS + HealthSync.BACKGROUND_PERMISSION) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow more data")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { runCatching { context.startActivity(sync.manageIntent()) } },
                        modifier = Modifier.weight(1f),
                    ) { Text("Health Connect") }
                    TextButton(
                        onClick = { scope.launch { sync.disconnect(); granted = emptySet() } },
                        modifier = Modifier.weight(1f),
                    ) { Text("Disconnect", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun DataSwitch(sync: HealthSync, kind: HealthData, title: String, detail: String) {
    var on by remember { mutableStateOf(sync.dataEnabled(kind)) }
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = on,
            onCheckedChange = {
                on = it
                sync.setDataEnabled(kind, it)
                if (it) HealthSyncWorker.now(context)
            },
        )
    }
}

@Composable
private fun Hairline() {
    HorizontalDivider(thickness = 0.5.dp, color = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line)
}

private fun lastSyncLine(at: Long): String {
    if (at <= 0) return tr("Not synced yet")
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> tr("Synced just now")
        minutes < 60 -> tr("Synced {0} min ago").replace("{0}", "$minutes")
        minutes < 24 * 60 -> tr("Synced {0} h ago").replace("{0}", "${minutes / 60}")
        else -> tr("Synced {0} days ago").replace("{0}", "${minutes / (24 * 60)}")
    }
}
