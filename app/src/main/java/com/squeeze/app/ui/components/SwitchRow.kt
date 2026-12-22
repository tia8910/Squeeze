package com.squeeze.app.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * A row that is a switch: the words turn it on as well as the switch itself, and a screen reader
 * says both together. The switch inside takes `onCheckedChange = null`.
 */
fun Modifier.switchRow(checked: Boolean, onChange: (Boolean) -> Unit): Modifier =
    toggleable(value = checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 52.dp)
