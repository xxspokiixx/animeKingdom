package com.example.ui.update

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

private const val MAX_RELEASE_NOTES = 400

@Composable
fun UpdateDialog(
    version: String,
    releaseNotes: String,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Update available") },
        text = {
            val trimmed = releaseNotes.trim()
            val notes = if (trimmed.length > MAX_RELEASE_NOTES) {
                trimmed.take(MAX_RELEASE_NOTES) + "…"
            } else {
                trimmed
            }
            Text(
                buildString {
                    append("Version $version is ready to install.")
                    if (notes.isNotBlank()) {
                        append("\n\n")
                        append(notes)
                    }
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onUpdate) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Later") }
        },
    )
}
