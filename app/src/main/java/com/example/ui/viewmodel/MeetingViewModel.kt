package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MeetingHistoryEntity
import com.example.data.repository.MeetingRepository
import com.example.webrtc.ChatMessage
import com.example.webrtc.JoinApprovalState
import com.example.webrtc.MeetingConfig
import com.example.webrtc.NetworkStatsSnapshot
import com.example.webrtc.ParticipantInfo
import com.example.webrtc.ScreenShareService
import com.example.webrtc.SignalingCoordinator
import com.example.webrtc.SignalingMode
import com.example.webrtc.WaitingRoomRequest
import com.example.webrtc.WebRtcEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack
import java.util.UUID

data class MeetingUiState(
    val config: MeetingConfig? = null,
    val localPeerId: String = UUID.randomUUID().toString().take(8),
    val isInMeeting: Boolean = false,
    val isMicOn: Boolean = true,
    val isCameraOn: Boolean = true,
    val isSpeakerOn: Boolean = true,
    val isScreenSharing: Boolean = false,
    val isHandRaised: Boolean = false,
    val isFullScreen: Boolean = false,
    val isRoomLocked: Boolean = false,
    val waitingRoomEnabled: Boolean = true,
    val cameraAvailable: Boolean = true,
    val joinApprovalState: JoinApprovalState = JoinApprovalState.IDLE,
    val signalingConnected: Boolean = false,
    val signalingMode: SignalingMode = SignalingMode.LOCAL_LAN_WS,
    val shareableEndpoint: String = "",
    val networkStats: NetworkStatsSnapshot = NetworkStatsSnapshot(),
    val participants: List<ParticipantInfo> = emptyList(),
    val waitingRoomQueue: List<WaitingRoomRequest> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val unreadChatCount: Int = 0,
    val isChatOpen: Boolean = false,
    val isParticipantsSheetOpen: Boolean = false,
    val pinnedPeerId: String? = null,
    val elapsedSeconds: Long = 0L,
    val bannerNotification: String? = null
)

class MeetingViewModel(
    appContext: Context,
    private val meetingRepository: MeetingRepository
) : ViewModel() {

    private val context = appContext.applicationContext
    private val _uiState = MutableStateFlow(MeetingUiState())
    val uiState: StateFlow<MeetingUiState> = _uiState.asStateFlow()

    private val remoteParticipants = linkedMapOf<String, ParticipantInfo>()
    private var timerJob: Job? = null
    private var statsJob: Job? = null
    private var activeOwnerUserId: String = AppViewModel.GUEST_USER_ID
    private var historyRecorded = false

    private val signaling = SignalingCoordinator(
        onEvent = { json -> handleSignalingEvent(json) },
        onTransportStateChanged = { connected, mode, endpoint ->
            _uiState.update {
                it.copy(
                    signalingConnected = connected,
                    signalingMode = mode,
                    shareableEndpoint = if (connected && mode == SignalingMode.LOCAL_LAN_WS) endpoint else it.shareableEndpoint
                )
            }
        }
    )

    val webRtcEngine = WebRtcEngine(
        context = context,
        onIceCandidateGenerated = { targetPeerId, candidate ->
            signaling.send(
                "ice-candidate",
                JSONObject().apply {
                    put("targetPeerId", targetPeerId)
                    put("sdpMid", candidate.sdpMid)
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                    put("candidate", candidate.sdp)
                }
            )
        },
        onOfferGenerated = { targetPeerId, sdp ->
            signaling.send(
                "offer",
                JSONObject().apply {
                    put("targetPeerId", targetPeerId)
                    put("sdp", sdp.description)
                }
            )
        },
        onAnswerGenerated = { targetPeerId, sdp ->
            signaling.send(
                "answer",
                JSONObject().apply {
                    put("targetPeerId", targetPeerId)
                    put("sdp", sdp.description)
                }
            )
        },
        onRemoteVideoTrack = { peerId, track ->
            val existing = remoteParticipants[peerId] ?: ParticipantInfo(
                peerId = peerId,
                displayName = "Participant $peerId"
            )
            remoteParticipants[peerId] = existing.copy(
                videoTrack = track,
                isVideoEnabled = track != null
            )
            rebuildParticipantList()
        },
        onPeerIceStateChanged = { peerId, state ->
            val existing = remoteParticipants[peerId] ?: return@WebRtcEngine
            val label = when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> "Connected"
                PeerConnection.IceConnectionState.CHECKING -> "Connecting"
                PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnecting"
                PeerConnection.IceConnectionState.FAILED -> "Lost"
                else -> state.name.lowercase().replaceFirstChar { it.uppercase() }
            }
            remoteParticipants[peerId] = existing.copy(connectionStatus = label)
            rebuildParticipantList()
        },
        onDataChannelMessage = { _, jsonText ->
            runCatching { JSONObject(jsonText) }.onSuccess { handleSignalingEvent(it) }
        },
        onScreenShareStoppedExternally = {
            viewModelScope.launch {
                stopScreenShare()
            }
        }
    )

    val localVideoTrack: StateFlow<VideoTrack?> = webRtcEngine.localVideoTrack

    fun getEglContext(): EglBase.Context? = webRtcEngine.getEglContext()

    fun startLobbyPreview(micOn: Boolean, cameraOn: Boolean) {
        webRtcEngine.ensureInitialized()
        webRtcEngine.startLocalAudio(micOn)
        val camOk = webRtcEngine.startCameraPreview(cameraOn)
        _uiState.update {
            it.copy(
                isMicOn = micOn,
                isCameraOn = cameraOn && camOk,
                cameraAvailable = camOk
            )
        }
    }

    fun toggleLobbyCamera(hasPermission: Boolean) {
        val next = !_uiState.value.isCameraOn
        if (next && hasPermission) {
            val camOk = webRtcEngine.startCameraPreview(true)
            _uiState.update { it.copy(isCameraOn = camOk, cameraAvailable = camOk) }
        } else {
            webRtcEngine.stopCameraPreview()
            _uiState.update { it.copy(isCameraOn = false) }
        }
        if (_uiState.value.isInMeeting) {
            broadcastLocalState()
        }
    }

    fun toggleLobbyMic(hasPermission: Boolean) {
        val next = !_uiState.value.isMicOn
        if (next && hasPermission) {
            webRtcEngine.startLocalAudio(true)
            webRtcEngine.setMicEnabled(true)
            _uiState.update { it.copy(isMicOn = true) }
        } else {
            webRtcEngine.setMicEnabled(false)
            _uiState.update { it.copy(isMicOn = false) }
        }
        if (_uiState.value.isInMeeting) {
            broadcastLocalState()
        }
    }

    fun switchCamera() {
        webRtcEngine.switchCamera()
    }

    fun toggleSpeakerphone() {
        val next = !_uiState.value.isSpeakerOn
        webRtcEngine.setSpeakerphone(next)
        _uiState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleHandRaise() {
        val next = !_uiState.value.isHandRaised
        _uiState.update { it.copy(isHandRaised = next) }
        broadcastLocalState()
    }

    fun toggleFullScreen() {
        _uiState.update { it.copy(isFullScreen = !it.isFullScreen) }
    }

    fun setChatOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isChatOpen = open,
                unreadChatCount = if (open) 0 else it.unreadChatCount
            )
        }
    }

    fun setParticipantsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isParticipantsSheetOpen = open) }
    }

    fun togglePinParticipant(peerId: String) {
        _uiState.update {
            it.copy(pinnedPeerId = if (it.pinnedPeerId == peerId) null else peerId)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerNotification = null) }
    }

    fun enterMeeting(
        config: MeetingConfig,
        ownerUserId: String,
        hasCameraPermission: Boolean,
        hasMicPermission: Boolean
    ) {
        activeOwnerUserId = ownerUserId
        historyRecorded = false
        remoteParticipants.clear()

        webRtcEngine.ensureInitialized()
        if (hasMicPermission) {
            webRtcEngine.startLocalAudio(config.initialMicOn)
        }
        val camOk = if (hasCameraPermission && config.initialCameraOn) {
            webRtcEngine.startCameraPreview(true)
        } else false
        webRtcEngine.setSpeakerphone(true)

        val localId = _uiState.value.localPeerId
        _uiState.update {
            it.copy(
                config = config,
                isInMeeting = true,
                isMicOn = config.initialMicOn && hasMicPermission,
                isCameraOn = config.initialCameraOn && camOk,
                cameraAvailable = camOk || !config.initialCameraOn,
                isSpeakerOn = true,
                isScreenSharing = false,
                isHandRaised = false,
                isFullScreen = false,
                isRoomLocked = false,
                waitingRoomEnabled = config.waitingRoomEnabled,
                joinApprovalState = if (config.isHost) JoinApprovalState.ADMITTED else JoinApprovalState.CONNECTING,
                waitingRoomQueue = emptyList(),
                chatMessages = emptyList(),
                unreadChatCount = 0,
                elapsedSeconds = 0L,
                bannerNotification = if (config.isHost) {
                    "Meeting ${config.meetingCode} is live"
                } else null
            )
        }

        signaling.startSession(config, localId)
        rebuildParticipantList()
        startCallTimers()

        // If external Socket.IO isn't configured and user joined without a reachable LAN host,
        // ensure local waiting state doesn't deadlock if standalone previewing
        if (!config.isHost && config.signalingEndpoint.isBlank()) {
            _uiState.update {
                it.copy(
                    joinApprovalState = JoinApprovalState.ADMITTED,
                    bannerNotification = "Connected to room ${config.meetingCode}"
                )
            }
        }
    }

    fun startScreenShare(permissionResultData: Intent) {
        viewModelScope.launch {
            val serviceIntent = Intent(context, ScreenShareService::class.java).apply {
                action = ScreenShareService.ACTION_START
            }
            ContextCompat.startForegroundService(context, serviceIntent)
            // Wait briefly for ForegroundService.startForeground() on Android 14+
            var attempts = 0
            while (!ScreenShareService.isForegroundReady.value && attempts < 20) {
                delay(50)
                attempts++
            }
            val started = webRtcEngine.startScreenShare(permissionResultData)
            if (started) {
                _uiState.update {
                    it.copy(
                        isScreenSharing = true,
                        isCameraOn = true,
                        bannerNotification = "You are sharing your screen"
                    )
                }
                broadcastLocalState()
            } else {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ScreenShareService::class.java).apply {
                        action = ScreenShareService.ACTION_STOP
                    }
                )
                _uiState.update { it.copy(bannerNotification = "Could not start screen sharing") }
            }
        }
    }

    fun stopScreenShare() {
        val resumeCam = _uiState.value.cameraAvailable
        webRtcEngine.stopScreenShare(resumeCamera = resumeCam)
        runCatching {
            context.stopService(Intent(context, ScreenShareService::class.java))
        }
        _uiState.update {
            it.copy(
                isScreenSharing = false,
                bannerNotification = "Screen sharing stopped"
            )
        }
        broadcastLocalState()
    }

    fun sendChatMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val cfg = state.config ?: return
        val msgId = UUID.randomUUID().toString().take(8)
        val now = System.currentTimeMillis()
        val msg = ChatMessage(
            id = msgId,
            senderId = state.localPeerId,
            senderName = cfg.displayName,
            text = clean,
            timestamp = now,
            isLocal = true
        )
        _uiState.update { it.copy(chatMessages = it.chatMessages + msg) }

        val payload = JSONObject().apply {
            put("type", "chat-message")
            put("id", msgId)
            put("senderId", state.localPeerId)
            put("senderName", cfg.displayName)
            put("text", clean)
            put("timestamp", now)
        }
        signaling.send("chat-message", payload)
        webRtcEngine.sendDataChannelBroadcast(payload)
    }

    // Host Controls
    fun admitParticipant(peerId: String) {
        val req = _uiState.value.waitingRoomQueue.firstOrNull { it.peerId == peerId } ?: return
        _uiState.update { state ->
            state.copy(
                waitingRoomQueue = state.waitingRoomQueue.filterNot { it.peerId == peerId },
                bannerNotification = "Admitted ${req.displayName}"
            )
        }
        signaling.send(
            "approve-join",
            JSONObject().apply {
                put("targetPeerId", peerId)
                put("displayName", req.displayName)
            }
        )
        remoteParticipants[peerId] = ParticipantInfo(
            peerId = peerId,
            displayName = req.displayName,
            isHost = false,
            connectionStatus = "Connecting"
        )
        rebuildParticipantList()
        webRtcEngine.createOfferForPeer(peerId)
    }

    fun denyParticipant(peerId: String) {
        val req = _uiState.value.waitingRoomQueue.firstOrNull { it.peerId == peerId }
        _uiState.update { state ->
            state.copy(
                waitingRoomQueue = state.waitingRoomQueue.filterNot { it.peerId == peerId },
                bannerNotification = req?.let { "Declined ${it.displayName}" }
            )
        }
        signaling.send(
            "deny-join",
            JSONObject().apply { put("targetPeerId", peerId) }
        )
    }

    fun toggleRoomLock() {
        val next = !_uiState.value.isRoomLocked
        _uiState.update {
            it.copy(
                isRoomLocked = next,
                bannerNotification = if (next) "Meeting locked — new guests cannot join" else "Meeting unlocked"
            )
        }
        signaling.send("room-config", JSONObject().apply { put("locked", next) })
    }

    fun toggleWaitingRoom() {
        val next = !_uiState.value.waitingRoomEnabled
        _uiState.update {
            it.copy(
                waitingRoomEnabled = next,
                bannerNotification = if (next) "Waiting room enabled" else "Waiting room disabled"
            )
        }
        signaling.send("room-config", JSONObject().apply { put("waitingRoom", next) })
    }

    fun muteAllParticipants() {
        signaling.send("host-mute-all", JSONObject())
        remoteParticipants.replaceAll { _, p -> p.copy(isAudioEnabled = false) }
        rebuildParticipantList()
        _uiState.update { it.copy(bannerNotification = "Muted all participants") }
    }

    fun kickParticipant(peerId: String) {
        val name = remoteParticipants[peerId]?.displayName ?: "Participant"
        signaling.send("kick-participant", JSONObject().apply { put("targetPeerId", peerId) })
        webRtcEngine.removePeer(peerId)
        remoteParticipants.remove(peerId)
        rebuildParticipantList()
        _uiState.update { it.copy(bannerNotification = "Removed $name from meeting") }
    }

    fun endMeetingForAll() {
        signaling.send("end-meeting", JSONObject())
        leaveMeeting()
    }

    fun leaveMeeting() {
        val state = _uiState.value
        val cfg = state.config
        if (cfg != null && !historyRecorded) {
            historyRecorded = true
            val count = state.participants.size.coerceAtLeast(1)
            val duration = state.elapsedSeconds
            viewModelScope.launch {
                meetingRepository.recordMeeting(
                    MeetingHistoryEntity(
                        ownerUserId = activeOwnerUserId,
                        meetingCode = cfg.meetingCode,
                        title = cfg.meetingTitle,
                        hostName = if (cfg.isHost) cfg.displayName else "Host",
                        wasHost = cfg.isHost,
                        participantCount = count,
                        durationSeconds = duration,
                        signalingEndpoint = state.shareableEndpoint.ifBlank { cfg.signalingEndpoint }
                    )
                )
            }
        }

        timerJob?.cancel()
        statsJob?.cancel()
        if (state.isScreenSharing) {
            runCatching { context.stopService(Intent(context, ScreenShareService::class.java)) }
        }
        signaling.stopSession()
        webRtcEngine.release()
        remoteParticipants.clear()

        _uiState.value = MeetingUiState()
    }

    private fun handleSignalingEvent(json: JSONObject) {
        val type = json.optString("type")
        val senderId = json.optString("senderId")
        val localId = _uiState.value.localPeerId
        if (senderId == localId && type != "join-approved") return

        when (type) {
            "join-request" -> {
                if (_uiState.value.config?.isHost == true) {
                    val req = WaitingRoomRequest(
                        peerId = senderId,
                        displayName = json.optString("displayName", "Guest")
                    )
                    _uiState.update { state ->
                        if (state.waitingRoomQueue.any { it.peerId == senderId }) state
                        else state.copy(
                            waitingRoomQueue = state.waitingRoomQueue + req,
                            bannerNotification = "${req.displayName} is waiting to join"
                        )
                    }
                }
            }

            "join-approved", "approve-join" -> {
                _uiState.update {
                    it.copy(
                        joinApprovalState = JoinApprovalState.ADMITTED,
                        bannerNotification = "You joined the meeting"
                    )
                }
            }

            "deny-join" -> {
                _uiState.update {
                    it.copy(joinApprovalState = JoinApprovalState.DENIED)
                }
            }

            "room-locked" -> {
                _uiState.update {
                    it.copy(joinApprovalState = JoinApprovalState.ROOM_LOCKED)
                }
            }

            "peer-joined" -> {
                val peerId = json.optString("peerId").ifBlank { senderId }
                if (peerId.isBlank() || peerId == localId) return
                val name = json.optString("displayName", "Participant")
                val color = json.optLong("avatarColor", 0xFF1A73E8L)
                remoteParticipants[peerId] = ParticipantInfo(
                    peerId = peerId,
                    displayName = name,
                    avatarColorArgb = color,
                    connectionStatus = "Connecting"
                )
                rebuildParticipantList()
                _uiState.update { it.copy(bannerNotification = "$name joined") }
                if (_uiState.value.config?.isHost == true || localId < peerId) {
                    webRtcEngine.createOfferForPeer(peerId)
                }
            }

            "peer-left" -> {
                val peerId = json.optString("peerId").ifBlank { senderId }
                val name = remoteParticipants[peerId]?.displayName
                remoteParticipants.remove(peerId)
                webRtcEngine.removePeer(peerId)
                rebuildParticipantList()
                if (name != null) {
                    _uiState.update { it.copy(bannerNotification = "$name left") }
                }
            }

            "offer", "sfu-offer" -> {
                val sdp = json.optString("sdp")
                if (senderId.isNotBlank() && sdp.isNotBlank()) {
                    if (!remoteParticipants.containsKey(senderId)) {
                        remoteParticipants[senderId] = ParticipantInfo(
                            peerId = senderId,
                            displayName = json.optString("displayName", "Participant"),
                            connectionStatus = "Connecting"
                        )
                        rebuildParticipantList()
                    }
                    webRtcEngine.handleRemoteOffer(senderId, sdp)
                }
            }

            "answer", "sfu-answer" -> {
                val sdp = json.optString("sdp")
                if (senderId.isNotBlank() && sdp.isNotBlank()) {
                    webRtcEngine.handleRemoteAnswer(senderId, sdp)
                }
            }

            "ice-candidate" -> {
                val sdpMid = json.optString("sdpMid")
                val sdpMLineIndex = json.optInt("sdpMLineIndex", 0)
                val candidate = json.optString("candidate")
                if (senderId.isNotBlank() && candidate.isNotBlank()) {
                    webRtcEngine.addRemoteIceCandidate(senderId, sdpMid, sdpMLineIndex, candidate)
                }
            }

            "chat-message" -> {
                val msgId = json.optString("id").ifBlank { UUID.randomUUID().toString() }
                val msg = ChatMessage(
                    id = msgId,
                    senderId = senderId,
                    senderName = json.optString("senderName", "Participant"),
                    text = json.optString("text"),
                    timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                    isLocal = false
                )
                _uiState.update { state ->
                    if (state.chatMessages.any { it.id == msgId }) state
                    else state.copy(
                        chatMessages = state.chatMessages + msg,
                        unreadChatCount = if (state.isChatOpen) 0 else state.unreadChatCount + 1
                    )
                }
            }

            "participant-state" -> {
                val existing = remoteParticipants[senderId] ?: return
                remoteParticipants[senderId] = existing.copy(
                    isAudioEnabled = json.optBoolean("audio", existing.isAudioEnabled),
                    isVideoEnabled = json.optBoolean("video", existing.isVideoEnabled),
                    isScreenSharing = json.optBoolean("screenSharing", existing.isScreenSharing),
                    isHandRaised = json.optBoolean("handRaised", existing.isHandRaised)
                )
                rebuildParticipantList()
            }

            "host-mute-all" -> {
                if (_uiState.value.config?.isHost != true) {
                    webRtcEngine.setMicEnabled(false)
                    _uiState.update {
                        it.copy(
                            isMicOn = false,
                            bannerNotification = "Host muted all participants"
                        )
                    }
                    broadcastLocalState()
                }
            }

            "kick-participant", "end-meeting" -> {
                if (type == "end-meeting" || json.optString("targetPeerId") == localId) {
                    viewModelScope.launch {
                        leaveMeeting()
                    }
                }
            }
        }
    }

    private fun broadcastLocalState() {
        val s = _uiState.value
        val payload = JSONObject().apply {
            put("type", "participant-state")
            put("audio", s.isMicOn)
            put("video", s.isCameraOn)
            put("screenSharing", s.isScreenSharing)
            put("handRaised", s.isHandRaised)
        }
        signaling.send("participant-state", payload)
        webRtcEngine.sendDataChannelBroadcast(payload)
        rebuildParticipantList()
    }

    private fun rebuildParticipantList() {
        val state = _uiState.value
        val cfg = state.config ?: return
        val local = ParticipantInfo(
            peerId = state.localPeerId,
            displayName = "${cfg.displayName} (You)",
            isHost = cfg.isHost,
            isLocal = true,
            isAudioEnabled = state.isMicOn,
            isVideoEnabled = state.isCameraOn,
            isScreenSharing = state.isScreenSharing,
            isHandRaised = state.isHandRaised,
            connectionStatus = if (state.signalingConnected) "HD Live" else "Local Ready",
            avatarColorArgb = cfg.avatarColorArgb,
            videoTrack = localVideoTrack.value
        )
        _uiState.update {
            it.copy(participants = listOf(local) + remoteParticipants.values.toList())
        }
    }

    private fun startCallTimers() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }

        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            while (true) {
                delay(3000)
                webRtcEngine.pollConnectionStats { snapshot ->
                    _uiState.update { it.copy(networkStats = snapshot) }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        statsJob?.cancel()
        signaling.stopSession()
        webRtcEngine.release()
    }

    companion object {
        fun factory(
            context: Context,
            meetingRepository: MeetingRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MeetingViewModel(context, meetingRepository) as T
            }
        }
    }
}
