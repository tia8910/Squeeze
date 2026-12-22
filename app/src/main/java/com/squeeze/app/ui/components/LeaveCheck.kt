package com.squeeze.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.squeeze.app.ui.i18n.Text

/**
 * Asks before a Back, or a tap on the close button, loses something that is not saved.
 *
 * @param losing whether leaving now would lose it; false leaves at once
 * @return what the screen's own close button calls, so both ways out ask the same question
 */
@Composable
fun rememberLeaveCheck(losing: Boolean, title: String, detail: String, leave: String = "Leave", stay: String = "Stay", onLeave: () -> Unit): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    BackHandler(enabled = losing) { asking = true }
    if (asking && losing) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(title) },
            text = { Text(detail) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    onLeave()
                }) { Text(leave) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stay) } },
        )
    }
    return { if (losing) asking = true else onLeave() }
}
