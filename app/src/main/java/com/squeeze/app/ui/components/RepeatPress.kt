package com.squeeze.app.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A plus or minus: a tap is one step, holding it keeps going, faster and faster. The tap counts
 * as the finger lifts, so a scroll that starts on the button changes nothing.
 *
 * @param label what it does, for a screen reader
 */
@Composable
fun Modifier.repeatPress(label: String, onStep: () -> Unit): Modifier {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    return this
        .semantics {
            this.role = Role.Button
            this.contentDescription = label
            this.onClick(label = null) { step(); true }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    var held = false
                    val repeat = scope.launch {
                        delay(HOLD_MS)
                        held = true
                        var gap = 120L
                        while (true) {
                            step()
                            delay(gap)
                            gap = (gap - 10).coerceAtLeast(40L)
                        }
                    }
                    val lifted = tryAwaitRelease()
                    repeat.cancel()
                    if (lifted && !held) step()
                },
            )
        }
}

private const val HOLD_MS = 400L
