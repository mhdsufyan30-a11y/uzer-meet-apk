package com.example.webrtc

import org.webrtc.VideoTrack

enum class ConnectionQuality {
    EXCELLENT,
    GOOD,
    RECONNECTING,
    LOCAL_READY
}

enum class SignalingMode {
    LOCAL_LAN_WS,
    SOCKET_IO_SFU,
    SOCKET_IO_MESH
}

enum class JoinApprovalState {
    IDLE,
    CONNECTING,
    WAITING_FOR_HOST,
    ADMITTED,
    DENIED,
    ROOM_LOCKED
}

data class ParticipantInfo(
    val peerId: String,
    val displayName: String,
    val isHost: Boolean = false,
    val isLocal: Boolean = false,
    val isAudioEnabled: Boolean = true,
    val isVideoEnabled: Boolean = true,
    val isScreenSharing: Boolean = false,
    val isHandRaised: Boolean = false,
    val connectionStatus: String = "Connected",
    val avatarColorArgb: Long = 0xFF1A73E8,
    val videoTrack: VideoTrack? = null
)

data class WaitingRoomRequest(
    val peerId: String,
    val displayName: String,
    val requestedAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isLocal: Boolean = false
)

data class MeetingConfig(
    val meetingCode: String,
    val meetingTitle: String = "UZER MEET Room",
    val isHost: Boolean = true,
    val displayName: String = "Host",
    val avatarColorArgb: Long = 0xFF1A73E8,
    val initialMicOn: Boolean = true,
    val initialCameraOn: Boolean = true,
    val waitingRoomEnabled: Boolean = true,
    val signalingEndpoint: String = "",
    val preferSfuMode: Boolean = true
)

data class NetworkStatsSnapshot(
    val iceState: String = "Ready",
    val rttMs: Int? = null,
    val bitrateKbps: Int? = null,
    val transportLabel: String = "WebRTC P2P"
)
