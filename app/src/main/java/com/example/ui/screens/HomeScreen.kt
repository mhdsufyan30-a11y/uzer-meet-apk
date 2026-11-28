package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MeetingHistoryEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserSettings
import com.example.ui.components.NotificationsSheetContent
import com.example.ui.components.UzerBrandLogo
import com.example.ui.components.copyToClipboard
import com.example.ui.components.formatCallDuration
import com.example.ui.components.formatTimestamp
import com.example.ui.components.shareMeetingInvite
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalUzerColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    currentUser: UserAccountEntity?,
    settings: UserSettings,
    recentHistory: List<MeetingHistoryEntity>,
    notifications: List<NotificationEntity>,
    unreadNotificationCount: Int,
    onCreateInstantMeeting: (meetingTitle: String, waitingRoomEnabled: Boolean) -> Unit,
    onGenerateShareableCode: () -> String,
    onBuildInviteLink: (String) -> String,
    onJoinMeetingInput: (String) -> Unit,
    onRejoinHistory: (MeetingHistoryEntity) -> Unit,
    onOpenAuth: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onCycleTheme: () -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onClearNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var meetingCodeInput by rememberSaveable { mutableStateOf("") }
    var showNewMeetingSheet by rememberSaveable { mutableStateOf(false) }
    var showNotificationsSheet by rememberSaveable { mutableStateOf(false) }
    var generatedCode by rememberSaveable { mutableStateOf("") }
    var customMeetingTitle by rememberSaveable { mutableStateOf("Team Sync") }
    var waitingRoomEnabled by rememberSaveable(settings.waitingRoomDefault) {
        mutableStateOf(settings.waitingRoomDefault)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { UzerBrandLogo() },
                actions = {
                    IconButton(
                        onClick = onCycleTheme,
                        modifier = Modifier.testTag("home_theme_toggle_button")
                    ) {
                        val icon = when (settings.themeMode) {
                            AppThemeMode.DARK -> Icons.Rounded.DarkMode
                            AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                            AppThemeMode.SYSTEM -> Icons.Rounded.Brightness4
                        }
                        Icon(icon, contentDescription = "Switch theme")
                    }
                    IconButton(
                        onClick = { showNotificationsSheet = true },
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge { Text("$unreadNotificationCount") }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                        }
                    }
                    if (currentUser == null) {
                        FilledTonalButton(
                            onClick = onOpenAuth,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .height(36.dp)
                                .testTag("home_sign_in_button")
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sign in", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(currentUser.avatarColorArgb))
                                .clickable(onClick = onOpenSettings)
                                .testTag("home_profile_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentUser.displayName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            HomeActionSection(
                                displayName = currentUser?.displayName ?: settings.guestDisplayName,
                                isSignedIn = currentUser != null,
                                meetingCodeInput = meetingCodeInput,
                                onMeetingCodeChange = { meetingCodeInput = it },
                                onNewMeetingClick = {
                                    generatedCode = onGenerateShareableCode()
                                    showNewMeetingSheet = true
                                },
                                onJoinClick = {
                                    val trimmed = meetingCodeInput.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onJoinMeetingInput(trimmed)
                                    }
                                }
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item { HeroBannerCard() }
                        item {
                            RecentMeetingsHeader(
                                hasItems = recentHistory.isNotEmpty(),
                                onSeeAll = onOpenHistory
                            )
                        }
                        if (recentHistory.isEmpty()) {
                            item { EmptyRecentCard() }
                        } else {
                            items(recentHistory.take(4), key = { it.id }) { entry ->
                                RecentMeetingCard(
                                    entry = entry,
                                    onRejoin = { onRejoinHistory(entry) },
                                    onCopy = {
                                        copyToClipboard(context, "Invite link", onBuildInviteLink(entry.meetingCode))
                                        scope.launch { snackbarHostState.showSnackbar("Copied invite link") }
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item {
                        HomeActionSection(
                            displayName = currentUser?.displayName ?: settings.guestDisplayName,
                            isSignedIn = currentUser != null,
                            meetingCodeInput = meetingCodeInput,
                            onMeetingCodeChange = { meetingCodeInput = it },
                            onNewMeetingClick = {
                                generatedCode = onGenerateShareableCode()
                                showNewMeetingSheet = true
                            },
                            onJoinClick = {
                                val trimmed = meetingCodeInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    onJoinMeetingInput(trimmed)
                                }
                            }
                        )
                    }
                    item { HeroBannerCard() }
                    item {
                        RecentMeetingsHeader(
                            hasItems = recentHistory.isNotEmpty(),
                            onSeeAll = onOpenHistory
                        )
                    }
                    if (recentHistory.isEmpty()) {
                        item { EmptyRecentCard() }
                    } else {
                        items(recentHistory.take(4), key = { it.id }) { entry ->
                            RecentMeetingCard(
                                entry = entry,
                                onRejoin = { onRejoinHistory(entry) },
                                onCopy = {
                                    copyToClipboard(context, "Invite link", onBuildInviteLink(entry.meetingCode))
                                    scope.launch { snackbarHostState.showSnackbar("Copied invite link") }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewMeetingSheet) {
        ModalBottomSheet(onDismissRequest = { showNewMeetingSheet = false }) {
            val inviteLink = remember(generatedCode) { onBuildInviteLink(generatedCode) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Start or schedule a meeting", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = customMeetingTitle,
                    onValueChange = { customMeetingTitle = it },
                    label = { Text("Meeting title") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_meeting_title_input")
                )

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Meeting ID", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = generatedCode,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        copyToClipboard(context, "Meeting link", inviteLink)
                                        scope.launch { snackbarHostState.showSnackbar("Meeting link copied") }
                                    },
                                    modifier = Modifier.testTag("new_meeting_copy_link_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy meeting link")
                                }
                                IconButton(
                                    onClick = { shareMeetingInvite(context, generatedCode, inviteLink) },
                                    modifier = Modifier.testTag("new_meeting_share_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share meeting link")
                                }
                            }
                        }
                        Text(
                            text = inviteLink,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Enable Waiting Room", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Approve participants before they enter",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = waitingRoomEnabled,
                        onCheckedChange = { waitingRoomEnabled = it },
                        modifier = Modifier.testTag("new_meeting_waiting_room_switch")
                    )
                }

                Button(
                    onClick = {
                        showNewMeetingSheet = false
                        onCreateInstantMeeting(
                            customMeetingTitle.trim().ifEmpty { "UZER MEET Room" },
                            waitingRoomEnabled
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_instant_meeting_button")
                ) {
                    Icon(Icons.Rounded.VideoCall, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start Instant Meeting")
                }
            }
        }
    }

    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            NotificationsSheetContent(
                notifications = notifications,
                onMarkAllRead = onMarkNotificationsRead,
                onClearAll = onClearNotifications,
                onJoinCode = { code ->
                    showNotificationsSheet = false
                    onJoinMeetingInput(code)
                },
                onClose = { showNotificationsSheet = false }
            )
        }
    }
}

@Composable
private fun HomeActionSection(
    displayName: String,
    isSignedIn: Boolean,
    meetingCodeInput: String,
    onMeetingCodeChange: (String) -> Unit,
    onNewMeetingClick: () -> Unit,
    onJoinClick: () -> Unit
) {
    val uzerColors = LocalUzerColors.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(50.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(uzerColors.success)
                )
                Text(
                    text = if (isSignedIn) "Signed in as $displayName" else "Ready as $displayName • WebRTC HD",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Text(
            text = "Video calls and meetings for everyone",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Connect, collaborate, and share your screen from anywhere with encrypted WebRTC calling on UZER MEET.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = onNewMeetingClick,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("create_new_meeting_button")
        ) {
            Icon(Icons.Rounded.VideoCall, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_new_meeting), style = MaterialTheme.typography.titleMedium)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = meetingCodeInput,
                onValueChange = onMeetingCodeChange,
                placeholder = { Text(stringResource(R.string.hint_meeting_code)) },
                leadingIcon = { Icon(Icons.Rounded.Keyboard, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onJoinClick() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("meeting_code_input")
            )
            OutlinedButton(
                onClick = onJoinClick,
                enabled = meetingCodeInput.trim().length >= 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(56.dp)
                    .testTag("join_meeting_button")
            ) {
                Text(stringResource(R.string.action_join_meeting))
            }
        }
    }
}

@Composable
private fun HeroBannerCard() {
    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_meeting_hero),
                contentDescription = "UZER MEET HD video conferencing showcase",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.AddLink,
                        contentDescription = null,
                        tint = Color(0xFF8AB4F8),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Instant Links • Screen Share • Waiting Room",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD3E3FD)
                    )
                }
                Text(
                    text = "Crystal-clear WebRTC rooms with host moderation",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun RecentMeetingsHeader(hasItems: Boolean, onSeeAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("Recent meetings", style = MaterialTheme.typography.titleMedium)
        if (hasItems) {
            TextButton(onClick = onSeeAll) {
                Text("View all")
            }
        }
    }
}

@Composable
private fun EmptyRecentCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column {
                Text("No recent calls yet", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Start a new meeting or enter a code above to connect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecentMeetingCard(
    entry: MeetingHistoryEntity,
    onRejoin: () -> Unit,
    onCopy: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${entry.meetingCode} • ${formatCallDuration(entry.durationSeconds)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = formatTimestamp(entry.joinedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy meeting link")
            }
            FilledTonalButton(onClick = onRejoin) {
                Text("Rejoin")
            }
        }
    }
}
