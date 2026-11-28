package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.WebRtcVideoView
import com.example.ui.components.copyToClipboard
import com.example.ui.components.shareMeetingInvite
import com.example.ui.theme.CallStageBlack
import com.example.ui.theme.MeetDangerRed
import com.example.ui.viewmodel.MeetingViewModel
import com.example.webrtc.MeetingConfig
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreJoinLobbyScreen(
    initialConfig: MeetingConfig,
    inviteLink: String,
    meetingViewModel: MeetingViewModel,
    onEnterMeeting: (finalConfig: MeetingConfig, hasCamera: Boolean, hasMic: Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiState by meetingViewModel.uiState.collectAsStateWithLifecycle()
    val localVideoTrack by meetingViewModel.localVideoTrack.collectAsStateWithLifecycle()

    var displayName by rememberSaveable(initialConfig.displayName) {
        mutableStateOf(initialConfig.displayName)
    }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCameraPerm = results[Manifest.permission.CAMERA] == true || hasCameraPerm
        hasMicPerm = results[Manifest.permission.RECORD_AUDIO] == true || hasMicPerm
        meetingViewModel.startLobbyPreview(
            micOn = initialConfig.initialMicOn && hasMicPerm,
            cameraOn = initialConfig.initialCameraOn && hasCameraPerm
        )
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasMicPerm) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        } else {
            meetingViewModel.startLobbyPreview(
                micOn = initialConfig.initialMicOn,
                cameraOn = initialConfig.initialCameraOn
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(initialConfig.meetingTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            initialConfig.meetingCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("lobby_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            copyToClipboard(context, "Invite link", inviteLink)
                            scope.launch { snackbarHostState.showSnackbar("Invite link copied") }
                        },
                        modifier = Modifier.testTag("lobby_copy_link_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy meeting link")
                    }
                    IconButton(
                        onClick = { shareMeetingInvite(context, initialConfig.meetingCode, inviteLink) },
                        modifier = Modifier.testTag("lobby_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share meeting invite")
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            val isWide = maxWidth >= 720.dp

            val previewCard: @Composable (Modifier) -> Unit = { mod ->
                Box(
                    modifier = mod
                        .clip(RoundedCornerShape(24.dp))
                        .background(CallStageBlack),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.isCameraOn && localVideoTrack != null && hasCameraPerm) {
                        WebRtcVideoView(
                            videoTrack = localVideoTrack,
                            eglContext = remember { meetingViewModel.getEglContext() },
                            mirror = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(Color(initialConfig.avatarColorArgb)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = displayName.trim().take(1).uppercase().ifEmpty { "U" },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                            }
                            Text(
                                text = if (!hasCameraPerm) "Camera permission needed for preview"
                                else if (!uiState.cameraAvailable) "No camera hardware detected"
                                else "Camera is off",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }

                    // Top-right Switch Camera
                    if (uiState.isCameraOn && hasCameraPerm) {
                        IconButton(
                            onClick = { meetingViewModel.switchCamera() },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .testTag("lobby_switch_camera_button")
                        ) {
                            Icon(
                                Icons.Rounded.Cameraswitch,
                                contentDescription = "Switch camera",
                                tint = Color.White
                            )
                        }
                    }

                    // Bottom Mic / Cam toggles
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        FilledIconToggleButton(
                            checked = uiState.isMicOn,
                            onCheckedChange = {
                                if (!hasMicPerm) {
                                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                } else {
                                    meetingViewModel.toggleLobbyMic(hasMicPerm)
                                }
                            },
                            colors = IconButtonDefaults.filledIconToggleButtonColors(
                                containerColor = MeetDangerRed,
                                contentColor = Color.White,
                                checkedContainerColor = Color.Black.copy(alpha = 0.55f),
                                checkedContentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("lobby_mic_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.isMicOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = if (uiState.isMicOn) "Turn off microphone" else "Turn on microphone"
                            )
                        }

                        FilledIconToggleButton(
                            checked = uiState.isCameraOn,
                            onCheckedChange = {
                                if (!hasCameraPerm) {
                                    permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                } else {
                                    meetingViewModel.toggleLobbyCamera(hasCameraPerm)
                                }
                            },
                            colors = IconButtonDefaults.filledIconToggleButtonColors(
                                containerColor = MeetDangerRed,
                                contentColor = Color.White,
                                checkedContainerColor = Color.Black.copy(alpha = 0.55f),
                                checkedContentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("lobby_camera_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = if (uiState.isCameraOn) "Turn off camera" else "Turn on camera"
                            )
                        }
                    }
                }
            }

            val joinDetails: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = if (initialConfig.isHost) "Ready to host your meeting?" else "Ready to join?",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Your display name") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lobby_display_name_input")
                    )

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = if (initialConfig.waitingRoomEnabled) {
                                        "Waiting room protection active"
                                    } else {
                                        "Direct room entry enabled"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (initialConfig.signalingEndpoint.isBlank()) {
                                        "Built-in WebRTC + Local/LAN signaling"
                                    } else {
                                        "Socket.IO signaling (${initialConfig.signalingEndpoint})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!hasCameraPerm || !hasMicPerm) {
                        OutlinedButton(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Camera & Microphone Permissions")
                        }
                    }

                    Button(
                        onClick = {
                            val cleanName = displayName.trim().ifEmpty { "Participant" }
                            onEnterMeeting(
                                initialConfig.copy(
                                    displayName = cleanName,
                                    initialMicOn = uiState.isMicOn,
                                    initialCameraOn = uiState.isCameraOn
                                ),
                                hasCameraPerm,
                                hasMicPerm
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("lobby_join_now_button")
                    ) {
                        Icon(Icons.Rounded.VideoCall, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (initialConfig.isHost) "Start Meeting" else "Join Now",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    previewCard(
                        Modifier
                            .weight(1.15f)
                            .height(380.dp)
                    )
                    joinDetails(
                        Modifier
                            .weight(0.85f)
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    previewCard(
                        Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                    )
                    joinDetails(Modifier.fillMaxWidth())
                }
            }
        }
    }
}
