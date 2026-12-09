package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.remote.XtreamConfigStore

@Composable
fun XtreamCredentialsDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {},
) {
    val context = LocalContext.current
    // Settings screens reach this dialog without going through the chip helpers, which bind the store.
    val stored = remember(context) {
        XtreamConfigStore.bind(context)
        XtreamConfigStore.load()
    }

    var url by remember { mutableStateOf(stored?.url.orEmpty()) }
    var user by remember { mutableStateOf(stored?.user.orEmpty()) }
    var password by remember { mutableStateOf(stored?.password.orEmpty()) }
    var showErrors by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("xtream_credentials_dialog"),
        title = { Text("Xtream Experimental credentials") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Server URL") },
                    singleLine = true,
                    isError = showErrors && url.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xtream_url_field"),
                )
                if (showErrors && url.isBlank()) {
                    Text("URL is required", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("User") },
                    singleLine = true,
                    isError = showErrors && user.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xtream_user_field"),
                )
                if (showErrors && user.isBlank()) {
                    Text("User is required", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = showErrors && password.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xtream_password_field"),
                )
                if (showErrors && password.isBlank()) {
                    Text("Password is required", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "Credentials are stored on this device only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (url.isBlank() || user.isBlank() || password.isBlank()) {
                        showErrors = true
                        return@Button
                    }
                    XtreamConfigStore.save(url.trim(), user.trim(), password)
                    onSaved()
                    onDismiss()
                },
                modifier = Modifier.testTag("xtream_save_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    XtreamConfigStore.clear()
                    onDismiss()
                },
                modifier = Modifier.testTag("xtream_clear_button"),
            ) {
                Text("Clear")
            }
        },
    )
}
