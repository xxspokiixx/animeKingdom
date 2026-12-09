package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppLanguage
import com.example.model.ContentRating
import com.example.security.BiometricAuthHelper
import com.example.security.GoogleAuthManager
import com.example.ui.components.XtreamCredentialsDialog
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(
    viewModel: KuroStreamViewModel,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val strings = LocalAppStrings.current

    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var showSetupPinDialog by remember { mutableStateOf(false) }
    var showXtreamDialog by remember { mutableStateOf(false) }
    var pendingParentalEnable by remember { mutableStateOf(false) }
    var pendingMaxRating by remember { mutableStateOf(prefs.parsedMaxRating) }
    var biometricNotice by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { _ -> }
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Multi-device Sync Account Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Devices, null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile?.displayName ?: "KuroStream Member", style = MaterialTheme.typography.titleLarge)
                            Text(
                                profile?.email.orEmpty().ifBlank { "Google Account Synced" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "${strings.activeDeviceLabel}: ${profile?.lastActiveDevice ?: "Android"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    OutlinedButton(
                        onClick = {
                            GoogleAuthManager.signOut(credentialManager, scope, onSignedOut)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.signOut)
                    }
                }
            }
        }

        // App Language Card (English / Español)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Translate, null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.appLanguageTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings.appLanguageSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = prefs.parsedAppLanguage == lang,
                                onClick = { viewModel.setAppLanguage(lang) },
                                label = { Text(lang.label) },
                                modifier = Modifier.testTag("lang_chip_${lang.code}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Biometric Authentication Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Fingerprint, null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.biometricLockTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings.biometricLockDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.biometricLockEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val activity = context as? FragmentActivity
                                    if (activity != null && BiometricAuthHelper.canAuthenticate(context)) {
                                        BiometricAuthHelper.authenticate(
                                            activity = activity,
                                            title = strings.biometricLockTitle,
                                            subtitle = strings.biometricLockDesc,
                                            onSuccess = {
                                                biometricNotice = null
                                                viewModel.toggleBiometricLock(true)
                                            },
                                            onError = { err -> biometricNotice = err },
                                        )
                                    } else {
                                        biometricNotice = "Enroll a screen lock or fingerprint in Android Settings first."
                                    }
                                } else {
                                    viewModel.toggleBiometricLock(false)
                                }
                            },
                            modifier = Modifier.testTag("biometric_toggle"),
                        )
                    }
                    if (biometricNotice != null) {
                        Text(biometricNotice!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Parental Controls Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.parentalControlsTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings.parentalControlsDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.parentalControlEnabled,
                            onCheckedChange = { enable ->
                                pendingParentalEnable = enable
                                pendingMaxRating = if (enable && prefs.parsedMaxRating == ContentRating.MATURE) {
                                    ContentRating.TEEN
                                } else {
                                    prefs.parsedMaxRating
                                }
                                showSetupPinDialog = true
                            },
                            modifier = Modifier.testTag("parental_toggle"),
                        )
                    }

                    Text(strings.maxAllowedRating, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ContentRating.entries.forEach { rating ->
                            FilterChip(
                                selected = prefs.parsedMaxRating == rating,
                                onClick = {
                                    pendingParentalEnable = prefs.parentalControlEnabled
                                    pendingMaxRating = rating
                                    showSetupPinDialog = true
                                },
                                label = { Text(rating.label) },
                            )
                        }
                    }
                }
            }
        }

        // Accessibility & Default Playback Speed Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Speed, null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.accessibilityPlaybackTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(strings.defaultPlaybackSpeed, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.75, 1.0, 1.25, 1.5, 2.0).forEach { spd ->
                            FilterChip(
                                selected = kotlin.math.abs(prefs.playbackSpeed - spd) < 0.01,
                                onClick = {
                                    viewModel.updatePlaybackSettings(
                                        speed = spd,
                                        subtitleLang = prefs.defaultSubtitleLang,
                                        subtitleScale = prefs.subtitleFontScale,
                                        readerDirection = prefs.parsedReaderDirection,
                                    )
                                },
                                label = { Text("${spd}x") },
                            )
                        }
                    }
                    Text(strings.defaultSubtitleLang, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ES" to "Español", "EN" to "English", "OFF" to "Off").forEach { (code, label) ->
                            FilterChip(
                                selected = prefs.defaultSubtitleLang == code,
                                onClick = {
                                    viewModel.updatePlaybackSettings(
                                        speed = prefs.playbackSpeed,
                                        subtitleLang = code,
                                        subtitleScale = prefs.subtitleFontScale,
                                        readerDirection = prefs.parsedReaderDirection,
                                    )
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        // Automated & Real-Time Notifications Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.notificationsTitle, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.weight(1f))
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            TextButton(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            ) {
                                Text(strings.enableOsAlerts)
                            }
                        }
                    }
                    NotificationToggleRow(
                        label = strings.notifyNewEpisodes,
                        checked = prefs.notifyNewEpisodes,
                        onCheckedChange = {
                            viewModel.updateNotificationToggles(it, prefs.notifyAccountActivity, prefs.notifyOfflineStatus)
                        },
                    )
                    NotificationToggleRow(
                        label = strings.notifyAccountActivity,
                        checked = prefs.notifyAccountActivity,
                        onCheckedChange = {
                            viewModel.updateNotificationToggles(prefs.notifyNewEpisodes, it, prefs.notifyOfflineStatus)
                        },
                    )
                    NotificationToggleRow(
                        label = strings.notifyOfflineStatus,
                        checked = prefs.notifyOfflineStatus,
                        onCheckedChange = {
                            viewModel.updateNotificationToggles(prefs.notifyNewEpisodes, prefs.notifyAccountActivity, it)
                        },
                    )
                }
            }
        }

        // Xtream Experimental credentials (per device)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Xtream Experimental", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Enter Xtream URL, user and password for this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { showXtreamDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("xtream_settings_button"),
                    ) {
                        Text("Xtream Experimental")
                    }
                }
            }
        }
    }

    if (showXtreamDialog) {
        XtreamCredentialsDialog(onDismiss = { showXtreamDialog = false })
    }

    if (showSetupPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }
        val hasExistingPin = !prefs.parentalPinHash.isNullOrBlank()

        AlertDialog(
            onDismissRequest = { showSetupPinDialog = false },
            title = { Text(strings.enterParentalPin) },
            text = {
                Column {
                    Text(
                        strings.restrictedMessage,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                        label = { Text("4-6 PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = pinError != null,
                    )
                    if (pinError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(pinError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (hasExistingPin) {
                            if (viewModel.unlockParentalTemporarily(pinInput)) {
                                viewModel.updateParentalControls(pendingParentalEnable, null, pendingMaxRating)
                                showSetupPinDialog = false
                            } else {
                                pinError = "Incorrect PIN"
                            }
                        } else {
                            viewModel.updateParentalControls(pendingParentalEnable, pinInput, pendingMaxRating)
                            showSetupPinDialog = false
                        }
                    },
                    enabled = pinInput.length >= 4,
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetupPinDialog = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun NotificationToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
