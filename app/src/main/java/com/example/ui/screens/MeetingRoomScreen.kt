package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FrontHand
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.MeetingChatPanel
import com.example.ui.components.ParticipantsAndHostSheet
import com.example.ui.components.WebRtcVideoView
import com.example.ui.components.copyToClipboard
import com.example.ui.components.formatCallDuration
import com.example.ui.components.shareMeetingInvite
import com.example.ui.theme.CallControlDock
import com.example.ui.theme.CallStageBlack
import com.example.ui.theme.CallTileSurface
import com.example.ui.theme.MeetDangerRed
import com.example.ui.theme.MeetSuccessGreenDark
import com.example.ui.theme.MeetWarningAmber
import com.example.ui.theme.UzerBluePrimary
import com.example.ui.viewmodel.MeetingViewModel
import com.example.webrtc.JoinApprovalState
import com.example.webrtc.ParticipantInfo
import kotlinx.coroutines.delay
import org.webrtc.EglBase

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeetingRoomScreen(
    meetingViewModel: MeetingViewModel,
    buildInviteLink: (code: String, lanEndpoint: String?) -> String,
    onLeaveCompleted: () -> Unit
) {
    val context = LocalContext.current
    val uiState by meetingViewModel.uiState.collectAsStateWithLifecycle()
    val localVideoTrack by meetingViewModel.localVideoTrack.collectAsStateWithLifecycle()
    val eglContext = remember { meetingViewModel.getEglContext() }

    val config = uiState.config
    if (!uiState.isInMeeting || config == null) {
        LaunchedEffect(Unit) { onLeaveCompleted() }
        return
    }

    BackHandler {
        when {
            uiState.isChatOpen -> meetingViewModel.setChatOpen(false)
            uiState.isParticipantsSheetOpen -> meetingViewModel.setParticipantsSheetOpen(false)
            uiState.isFullScreen -> meetingViewModel.toggleFullScreen()
            else -> {
                meetingViewModel.leaveMeeting()
                onLeaveCompleted()
            }
        }
    }

    // Auto-dismiss transient toast banner
    LaunchedEffect(uiState.bannerNotification) {
        if (uiState.bannerNotification != null) {
            delay(3200)
            meetingViewModel.dismissBanner()
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            meetingViewModel.startScreenShare(result.data!!)
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    fun launchScreenShareFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
        }
    }

    val inviteLink = remember(config.meetingCode, uiState.shareableEndpoint) {
        buildInviteLink(
            config.meetingCode,
            uiState.shareableEndpoint.takeIf { it.isNotBlank() }
        )
    }

    // Waiting Room / Denied / Locked gating for joining guests
    if (uiState.joinApprovalState == JoinApprovalState.WAITING_FOR_HOST ||
        uiState.joinApprovalState == JoinApprovalState.CONNECTING ||
        uiState.joinApprovalState == JoinApprovalState.DENIED ||
        uiState.joinApprovalState == JoinApprovalState.ROOM_LOCKED
    ) {
        WaitingRoomGateOverlay(
            meetingCode = config.meetingCode,
            state = uiState.joinApprovalState,
            onLeave = {
                meetingViewModel.leaveMeeting()
                onLeaveCompleted()
            }
        )
        return
    }

    val participantsWithLiveLocal = remember(uiState.participants, localVideoTrack) {
        uiState.participants.map { p ->
            if (p.isLocal) p.copy(videoTrack = localVideoTrack) else p
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CallStageBlack)
    ) {
        val isWide = maxWidth >= 780.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Main Video Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        meetingViewModel.toggleFullScreen()
                    }
            ) {
                ParticipantStageGrid(
                    participants = participantsWithLiveLocal,
                    pinnedPeerId = uiState.pinnedPeerId,
                    eglContext = eglContext,
                    onPinClick = { meetingViewModel.togglePinParticipant(it) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = if (uiState.isFullScreen) 8.dp else 74.dp,
                            bottom = if (uiState.isFullScreen) 8.dp else 98.dp,
                            start = 10.dp,
                            end = 10.dp
                        )
                )

                // Top Bar (hides in full-screen)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.isFullScreen,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    MeetingTopBar(
                        meetingCode = config.meetingCode,
                        elapsedSeconds = uiState.elapsedSeconds,
                        isRoomLocked = uiState.isRoomLocked,
                        connectionText = uiState.networkStats.rttMs?.let { "${uiState.networkStats.iceState} • ${it}ms" }
                            ?: uiState.networkStats.iceState,
                        isSpeakerOn = uiState.isSpeakerOn,
                        isCameraOn = uiState.isCameraOn,
                        isFullScreen = uiState.isFullScreen,
                        onCopyCode = { copyToClipboard(context, "Meeting Invite", inviteLink) },
                        onSwitchCamera = { meetingViewModel.switchCamera() },
                        onToggleSpeaker = { meetingViewModel.toggleSpeakerphone() },
                        onToggleFullScreen = { meetingViewModel.toggleFullScreen() }
                    )
                }

                // Host Waiting Room Banner + Screen Share Banner + Status Toast
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (uiState.isFullScreen) 12.dp else 64.dp, start = 16.dp, end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (config.isHost && uiState.waitingRoomQueue.isNotEmpty()) {
                        val firstReq = uiState.waitingRoomQueue.first()
                        Surface(
                            color = CallControlDock,
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${firstReq.displayName} wants to join",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    if (uiState.waitingRoomQueue.size > 1) {
                                        Text(
                                            text = "+${uiState.waitingRoomQueue.size - 1} more waiting",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { meetingViewModel.denyParticipant(firstReq.peerId) }
                                    ) {
                                        Text("Deny", color = Color.White)
                                    }
                                    Button(
                                        onClick = { meetingViewModel.admitParticipant(firstReq.peerId) }
                                    ) {
                                        Text("Admit")
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.isScreenSharing) {
                        Surface(
                            color = UzerBluePrimary,
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ScreenShare,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "You are sharing your screen",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                Surface(
                                    color = Color.Black.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier.clickable { meetingViewModel.stopScreenShare() }
                                ) {
                                    Text(
                                        "Stop",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = uiState.bannerNotification != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = uiState.bannerNotification ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Exit Full-Screen floating pill when hidden
                if (uiState.isFullScreen) {
                    IconButton(
                        onClick = { meetingViewModel.toggleFullScreen() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .testTag("exit_fullscreen_button")
                    ) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = "Exit full screen", tint = Color.White)
                    }
                }

                // Bottom Control Dock
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.isFullScreen,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    MeetingControlDock(
                        isMicOn = uiState.isMicOn,
                        isCameraOn = uiState.isCameraOn,
                        isScreenSharing = uiState.isScreenSharing,
                        isHandRaised = uiState.isHandRaised,
                        unreadChatCount = uiState.unreadChatCount,
                        participantCount = participantsWithLiveLocal.size,
                        waitingCount = uiState.waitingRoomQueue.size,
                        onToggleMic = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasMic) {
                                permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            } else {
                                meetingViewModel.toggleLobbyMic(true)
                            }
                        },
                        onToggleCamera = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasCam) {
                                permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            } else {
                                meetingViewModel.toggleLobbyCamera(true)
                            }
                        },
                        onToggleScreenShare = {
                            if (uiState.isScreenSharing) {
                                meetingViewModel.stopScreenShare()
                            } else {
                                launchScreenShareFlow()
                            }
                        },
                        onToggleHand = { meetingViewModel.toggleHandRaise() },
                        onToggleChat = { meetingViewModel.setChatOpen(!uiState.isChatOpen) },
                        onOpenParticipants = { meetingViewModel.setParticipantsSheetOpen(true) },
                        onLeave = {
                            meetingViewModel.leaveMeeting()
                            onLeaveCompleted()
                        }
                    )
                }
            }

            // Desktop / Tablet Side Chat Pane
            if (isWide && uiState.isChatOpen) {
                MeetingChatPanel(
                    messages = uiState.chatMessages,
                    onSendMessage = { meetingViewModel.sendChatMessage(it) },
                    onClose = { meetingViewModel.setChatOpen(false) },
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                )
            }
        }
    }

    // Phone Modal Chat Sheet
    if (!LocalContext.current.resources.configuration.let { it.screenWidthDp >= 780 } && uiState.isChatOpen) {
        ModalBottomSheet(
            onDismissRequest = { meetingViewModel.setChatOpen(false) }
        ) {
            MeetingChatPanel(
                messages = uiState.chatMessages,
                onSendMessage = { meetingViewModel.sendChatMessage(it) },
                onClose = { meetingViewModel.setChatOpen(false) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
            )
        }
    }

    if (uiState.isParticipantsSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { meetingViewModel.setParticipantsSheetOpen(false) }
        ) {
            ParticipantsAndHostSheet(
                meetingCode = config.meetingCode,
                inviteLink = inviteLink,
                lanEndpoint = uiState.shareableEndpoint,
                isHost = config.isHost,
                isRoomLocked = uiState.isRoomLocked,
                waitingRoomEnabled = uiState.waitingRoomEnabled,
                participants = participantsWithLiveLocal,
                waitingQueue = uiState.waitingRoomQueue,
                pinnedPeerId = uiState.pinnedPeerId,
                onCopyInvite = { copyToClipboard(context, "Invite link", inviteLink) },
                onShareInvite = { shareMeetingInvite(context, config.meetingCode, inviteLink) },
                onAdmit = { meetingViewModel.admitParticipant(it) },
                onDeny = { meetingViewModel.denyParticipant(it) },
                onToggleLock = { meetingViewModel.toggleRoomLock() },
                onToggleWaitingRoom = { meetingViewModel.toggleWaitingRoom() },
                onMuteAll = { meetingViewModel.muteAllParticipants() },
                onKick = { meetingViewModel.kickParticipant(it) },
                onPin = { meetingViewModel.togglePinParticipant(it) },
                onEndMeetingForAll = {
                    meetingViewModel.endMeetingForAll()
                    onLeaveCompleted()
                },
                onClose = { meetingViewModel.setParticipantsSheetOpen(false) }
            )
        }
    }
}

@Composable
private fun MeetingTopBar(
    meetingCode: String,
    elapsedSeconds: Long,
    isRoomLocked: Boolean,
    connectionText: String,
    isSpeakerOn: Boolean,
    isCameraOn: Boolean,
    isFullScreen: Boolean,
    onCopyCode: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleFullScreen: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onCopyCode)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            if (isRoomLocked) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = "Locked",
                    tint = MeetWarningAmber,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = meetingCode,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy meeting code",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MeetSuccessGreenDark)
                    )
                    Text(
                        text = "${formatCallDuration(elapsedSeconds)} • $connectionText",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isCameraOn) {
                IconButton(
                    onClick = onSwitchCamera,
                    modifier = Modifier.testTag("meeting_switch_camera_button")
                ) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                }
            }
            IconButton(
                onClick = onToggleSpeaker,
                modifier = Modifier.testTag("meeting_speaker_button")
            ) {
                Icon(
                    imageVector = if (isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = if (isSpeakerOn) "Speaker on" else "Speaker off",
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onToggleFullScreen,
                modifier = Modifier.testTag("meeting_fullscreen_button")
            ) {
                Icon(
                    imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "Toggle full screen",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun ParticipantStageGrid(
    participants: List<ParticipantInfo>,
    pinnedPeerId: String?,
    eglContext: EglBase.Context?,
    onPinClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pinned = participants.firstOrNull { it.peerId == pinnedPeerId }
    if (pinned != null && participants.size > 1) {
        val others = participants.filterNot { it.peerId == pinned.peerId }
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ParticipantTile(
                participant = pinned,
                isPinned = true,
                eglContext = eglContext,
                onPinClick = { onPinClick(pinned.peerId) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                others.take(3).forEach { person ->
                    ParticipantTile(
                        participant = person,
                        isPinned = false,
                        eglContext = eglContext,
                        onPinClick = { onPinClick(person.peerId) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
        return
    }

    if (participants.size <= 1) {
        val sole = participants.firstOrNull()
        if (sole != null) {
            ParticipantTile(
                participant = sole,
                isPinned = false,
                eglContext = eglContext,
                onPinClick = { onPinClick(sole.peerId) },
                modifier = modifier
            )
        }
    } else if (participants.size == 2) {
        BoxWithConstraints(modifier = modifier) {
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    participants.forEach { person ->
                        ParticipantTile(
                            participant = person,
                            isPinned = false,
                            eglContext = eglContext,
                            onPinClick = { onPinClick(person.peerId) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    participants.forEach { person ->
                        ParticipantTile(
                            participant = person,
                            isPinned = false,
                            eglContext = eglContext,
                            onPinClick = { onPinClick(person.peerId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(2.dp)
        ) {
            items(participants, key = { it.peerId }) { person ->
                ParticipantTile(
                    participant = person,
                    isPinned = false,
                    eglContext = eglContext,
                    onPinClick = { onPinClick(person.peerId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                )
            }
        }
    }
}

@Composable
private fun ParticipantTile(
    participant: ParticipantInfo,
    isPinned: Boolean,
    eglContext: EglBase.Context?,
    onPinClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CallTileSurface)
            .then(
                if (participant.isScreenSharing || isPinned) {
                    Modifier.border(2.dp, UzerBluePrimary, RoundedCornerShape(18.dp))
                } else {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                }
            )
    ) {
        if (participant.isVideoEnabled && participant.videoTrack != null) {
            WebRtcVideoView(
                videoTrack = participant.videoTrack,
                eglContext = eglContext,
                mirror = participant.isLocal && !participant.isScreenSharing,
                isScreenShare = participant.isScreenSharing,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(Color(participant.avatarColorArgb)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = participant.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
            }
        }

        // Top badges (Hand Raised / Pin)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (participant.isHandRaised) {
                Surface(color = MeetWarningAmber, shape = CircleShape) {
                    Icon(
                        Icons.Rounded.FrontHand,
                        contentDescription = "Hand raised",
                        tint = Color.Black,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
            }
            Surface(
                color = Color.Black.copy(alpha = 0.5f),
                shape = CircleShape,
                modifier = Modifier.clickable(onClick = onPinClick)
            ) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = "Pin tile",
                    tint = if (isPinned) UzerBluePrimary else Color.White,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(16.dp)
                )
            }
        }

        // Bottom name & audio pill
        Surface(
            color = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!participant.isAudioEnabled) {
                    Icon(
                        Icons.Rounded.MicOff,
                        contentDescription = "Muted",
                        tint = Color(0xFFF28B82),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = participant.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MeetingControlDock(
    isMicOn: Boolean,
    isCameraOn: Boolean,
    isScreenSharing: Boolean,
    isHandRaised: Boolean,
    unreadChatCount: Int,
    participantCount: Int,
    waitingCount: Int,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleHand: () -> Unit,
    onToggleChat: () -> Unit,
    onOpenParticipants: () -> Unit,
    onLeave: () -> Unit
) {
    Surface(
        color = CallControlDock.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockIconButton(
                active = isMicOn,
                activeColor = Color(0xFF2B3445),
                inactiveColor = MeetDangerRed,
                onClick = onToggleMic,
                testTag = "meeting_mic_button"
            ) {
                Icon(
                    if (isMicOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    contentDescription = if (isMicOn) "Mute microphone" else "Unmute microphone",
                    tint = Color.White
                )
            }

            DockIconButton(
                active = isCameraOn,
                activeColor = Color(0xFF2B3445),
                inactiveColor = MeetDangerRed,
                onClick = onToggleCamera,
                testTag = "meeting_camera_button"
            ) {
                Icon(
                    if (isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    contentDescription = if (isCameraOn) "Turn off camera" else "Turn on camera",
                    tint = Color.White
                )
            }

            DockIconButton(
                active = !isScreenSharing,
                activeColor = Color(0xFF2B3445),
                inactiveColor = UzerBluePrimary,
                onClick = onToggleScreenShare,
                testTag = "meeting_screenshare_button"
            ) {
                Icon(
                    if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                    contentDescription = if (isScreenSharing) "Stop screen sharing" else "Share screen",
                    tint = Color.White
                )
            }

            DockIconButton(
                active = !isHandRaised,
                activeColor = Color(0xFF2B3445),
                inactiveColor = MeetWarningAmber,
                onClick = onToggleHand,
                testTag = "meeting_hand_button"
            ) {
                Icon(
                    Icons.Rounded.FrontHand,
                    contentDescription = if (isHandRaised) "Lower hand" else "Raise hand",
                    tint = if (isHandRaised) Color.Black else Color.White
                )
            }

            DockIconButton(
                active = true,
                activeColor = Color(0xFF2B3445),
                inactiveColor = Color(0xFF2B3445),
                onClick = onToggleChat,
                testTag = "meeting_chat_button"
            ) {
                BadgedBox(
                    badge = {
                        if (unreadChatCount > 0) {
                            Badge { Text("$unreadChatCount") }
                        }
                    }
                ) {
                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = "Open chat", tint = Color.White)
                }
            }

            DockIconButton(
                active = true,
                activeColor = Color(0xFF2B3445),
                inactiveColor = Color(0xFF2B3445),
                onClick = onOpenParticipants,
                testTag = "meeting_participants_button"
            ) {
                BadgedBox(
                    badge = {
                        val badgeText = if (waitingCount > 0) "+$waitingCount" else "$participantCount"
                        Badge(
                            containerColor = if (waitingCount > 0) MeetWarningAmber else UzerBluePrimary,
                            contentColor = if (waitingCount > 0) Color.Black else Color.White
                        ) {
                            Text(badgeText)
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Group, contentDescription = "Participants and host controls", tint = Color.White)
                }
            }

            Button(
                onClick = onLeave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeetDangerRed,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("meeting_leave_button")
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = "Leave meeting")
            }
        }
    }
}

@Composable
private fun DockIconButton(
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (active) activeColor else inactiveColor)
            .testTag(testTag)
    ) {
        content()
    }
}

@Composable
private fun WaitingRoomGateOverlay(
    meetingCode: String,
    state: JoinApprovalState,
    onLeave: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CallStageBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = CallTileSurface),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (state) {
                    JoinApprovalState.WAITING_FOR_HOST, JoinApprovalState.CONNECTING -> {
                        CircularProgressIndicator(color = UzerBluePrimary)
                        Icon(
                            Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Asking to join $meetingCode",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "You'll enter the call automatically as soon as the meeting host admits you.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                    JoinApprovalState.DENIED -> {
                        Text(
                            text = "Entry declined",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFFF28B82)
                        )
                        Text(
                            text = "The host declined your request to join $meetingCode.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    JoinApprovalState.ROOM_LOCKED -> {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MeetWarningAmber,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Meeting is locked",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "The host has locked $meetingCode to new participants.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    else -> {}
                }
                Spacer(Modifier.height(6.dp))
                FilledTonalButton(
                    onClick = onLeave,
                    modifier = Modifier.testTag("waiting_room_leave_button")
                ) {
                    Text("Return to Home")
                }
            }
        }
    }
}
