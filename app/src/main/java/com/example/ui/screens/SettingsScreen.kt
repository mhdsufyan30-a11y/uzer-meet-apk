package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserSettings
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUser: UserAccountEntity?,
    settings: UserSettings,
    onOpenAuth: () -> Unit,
    onLogout: () -> Unit,
    onSaveProfile: (displayName: String, roleTitle: String, avatarColor: Long, onDone: (Result<Unit>) -> Unit) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onDefaultMicChange: (Boolean) -> Unit,
    onDefaultCameraChange: (Boolean) -> Unit,
    onWaitingRoomDefaultChange: (Boolean) -> Unit,
    onSignalingServerUrlChange: (String) -> Unit,
    onPreferSfuChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var displayName by rememberSaveable(currentUser?.id, settings.guestDisplayName) {
        mutableStateOf(currentUser?.displayName ?: settings.guestDisplayName)
    }
    var roleTitle by rememberSaveable(currentUser?.id) {
        mutableStateOf(currentUser?.roleTitle ?: "Meeting Guest")
    }
    var selectedColor by rememberSaveable(currentUser?.id) {
        mutableLongStateOf(currentUser?.avatarColorArgb ?: 0xFF1A73E8L)
    }
    var serverUrlDraft by rememberSaveable(settings.signalingServerUrl) {
        mutableStateOf(settings.signalingServerUrl)
    }

    val avatarPalette = listOf(0xFF1A73E8L, 0xFF007B83L, 0xFF1E8E3EL, 0xFF0B57D0L, 0xFF111418L)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text("Profile & Settings") })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Account & Profile Card
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(selectedColor)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = displayName.trim().take(1).uppercase().ifEmpty { "U" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentUser?.displayName ?: settings.guestDisplayName,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = currentUser?.email ?: "Local guest session",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (currentUser == null) {
                                Button(
                                    onClick = onOpenAuth,
                                    modifier = Modifier.testTag("settings_sign_in_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign In")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onLogout,
                                    modifier = Modifier.testTag("settings_logout_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign out")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display name") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_display_name_input")
                        )

                        if (currentUser != null) {
                            OutlinedTextField(
                                value = roleTitle,
                                onValueChange = { roleTitle = it },
                                label = { Text("Role / title") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_role_input")
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Avatar color", style = MaterialTheme.typography.bodyMedium)
                                avatarPalette.forEach { argb ->
                                    val isSelected = selectedColor == argb
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .then(
                                                if (isSelected) Modifier.border(
                                                    2.5.dp,
                                                    MaterialTheme.colorScheme.onBackground,
                                                    CircleShape
                                                ) else Modifier
                                            )
                                            .clickable { selectedColor = argb },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = "Selected color",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                onSaveProfile(displayName, roleTitle, selectedColor) { result ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (result.isSuccess) "Profile updated"
                                            else result.exceptionOrNull()?.message ?: "Update failed"
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("settings_save_profile_button")
                        ) {
                            Text("Save Profile")
                        }
                    }
                }
            }

            // Theme Card
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            AppThemeMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = AppThemeMode.entries.size
                                    ),
                                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                                ) {
                                    Text(
                                        when (mode) {
                                            AppThemeMode.SYSTEM -> "System"
                                            AppThemeMode.LIGHT -> "Light"
                                            AppThemeMode.DARK -> "Dark"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Audio / Video / Host Defaults
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Meeting Defaults", style = MaterialTheme.typography.titleMedium)
                        SettingsToggleRow(
                            icon = Icons.Rounded.Mic,
                            title = "Join with microphone on",
                            subtitle = "Enable audio capture automatically",
                            checked = settings.defaultMicOn,
                            onCheckedChange = onDefaultMicChange,
                            testTag = "settings_default_mic_switch"
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.Videocam,
                            title = "Join with camera on",
                            subtitle = "Start live front camera preview",
                            checked = settings.defaultCameraOn,
                            onCheckedChange = onDefaultCameraChange,
                            testTag = "settings_default_cam_switch"
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.Security,
                            title = "Waiting room by default",
                            subtitle = "Require host approval for new meetings",
                            checked = settings.waitingRoomDefault,
                            onCheckedChange = onWaitingRoomDefaultChange,
                            testTag = "settings_waiting_room_switch"
                        )
                    }
                }
            }

            // Socket.IO & SFU Architecture Settings
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Signaling & SFU Server", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Leave blank to use UZER MEET's built-in local/LAN WebSocket signaling server, or enter an HTTPS Socket.IO / SFU server URL for cloud rooms.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = serverUrlDraft,
                            onValueChange = { serverUrlDraft = it },
                            label = { Text("Socket.IO / Signaling URL (optional)") },
                            placeholder = { Text("https://meet-signal.yourdomain.com") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_signaling_url_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Prefer SFU topology", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Use Selective Forwarding Unit routing on Socket.IO servers",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.preferSfuMode,
                                onCheckedChange = onPreferSfuChange,
                                modifier = Modifier.testTag("settings_sfu_switch")
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                onSignalingServerUrlChange(serverUrlDraft)
                                scope.launch { snackbarHostState.showSnackbar("Signaling endpoint saved") }
                            },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("settings_save_server_button")
                        ) {
                            Text("Save Server URL")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
