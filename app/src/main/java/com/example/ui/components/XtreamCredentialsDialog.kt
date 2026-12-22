package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.remote.XtreamConfigStore
import com.example.ui.theme.KuroMotion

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
    var urlEdited by remember { mutableStateOf(false) }
    var userEdited by remember { mutableStateOf(false) }
    var passwordEdited by remember { mutableStateOf(false) }
    val urlInvalid = url.isBlank() && (showErrors || urlEdited)
    val userInvalid = user.isBlank() && (showErrors || userEdited)
    val passwordInvalid = password.isBlank() && (showErrors || passwordEdited)
    val saveErrorProgress by animateFloatAsState(
        targetValue = if (showErrors && (urlInvalid || userInvalid || passwordInvalid)) 1f else 0f,
        animationSpec = tween(KuroMotion.DurationMs),
        label = "xtream_save_error",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("xtream_credentials_dialog"),
        title = { Text("Xtream Experimental credentials") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlEdited = true
                    },
                    label = { Text("Server URL") },
                    singleLine = true,
                    isError = urlInvalid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xtream_url_field"),
                )
                if (urlInvalid) {
                    Text("URL is required", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = user,
                    onValueChange = {
                        user = it
                        userEdited = true
                    },
                    label = { Text("User") },
                    singleLine = true,
                    isError = userInvalid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xtream_user_field"),
                )
                if (userInvalid) {
                    Text("User is required", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        passwordEdited = true
                    },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = passwordInvalid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xtream_password_field"),
                )
                if (passwordInvalid) {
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
                colors = ButtonDefaults.buttonColors(
                    containerColor = lerp(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.error,
                        saveErrorProgress,
                    ),
                ),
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
