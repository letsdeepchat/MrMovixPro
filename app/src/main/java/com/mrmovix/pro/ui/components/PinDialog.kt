package com.mrmovix.pro.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * PIN entry dialog. With [create] = true it asks for the PIN twice.
 * [onSubmit] returns an error message to show, or null on success (dialog then closes).
 */
@Composable
fun PinDialog(
    title: String,
    message: String? = null,
    create: Boolean = false,
    confirmLabel: String = "OK",
    onDismiss: () -> Unit,
    onSubmit: suspend (String) -> String?,
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val digits = { s: String -> s.filter { it.isDigit() }.take(8) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium); Spacer(Modifier.height(12.dp)) }
                OutlinedTextField(
                    value = pin, onValueChange = { pin = digits(it); error = null },
                    label = { Text(if (create) "New PIN (4-8 digits)" else "PIN") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                if (create) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirm, onValueChange = { confirm = digits(it); error = null },
                        label = { Text("Confirm PIN") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && pin.length >= 4, onClick = {
                if (create && pin != confirm) { error = "PINs don't match."; return@TextButton }
                busy = true
                scope.launch {
                    val e = onSubmit(pin)
                    busy = false
                    if (e == null) onDismiss() else { error = e; pin = ""; confirm = "" }
                }
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
