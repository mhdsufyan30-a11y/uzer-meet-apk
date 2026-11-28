package com.example.webrtc

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

/**
 * Full WebRTC media & peer connection engine using stream-webrtc-android.
 * Manages EglBase, PeerConnectionFactory, Camera2 capture, MediaProjection screen share,
 * JavaAudioDeviceModule microphone capture, multi-peer PeerConnections, and DataChannels.
 */
class WebRtcEngine(
    private val context: Context,
    private val onIceCandidateGenerated: (targetPeerId: String, candidate: IceCandidate) -> Unit,
    private val onOfferGenerated: (targetPeerId: String, sdp: SessionDescription) -> Unit,
    private val onAnswerGenerated: (targetPeerId: String, sdp: SessionDescription) -> Unit,
    private val onRemoteVideoTrack: (peerId: String, track: VideoTrack?) -> Unit,
    private val onPeerIceStateChanged: (peerId: String, state: PeerConnection.IceConnectionState) -> Unit,
    private val onDataChannelMessage: (peerId: String, jsonText: String) -> Unit,
    private val onScreenShareStoppedExternally: () -> Unit
) {
    private val appContext = context.applicationContext
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null

    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var cameraCapturer: CameraVideoCapturer? = null
    private var screenCapturer: VideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private var localAudioTrack: AudioTrack? = null
    private var isInitialized = false
    private var isFrontCamera = true
    private var cameraHardwareAvailable = false

    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()
    private val dataChannels = ConcurrentHashMap<String, DataChannel>()

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    fun getEglContext(): EglBase.Context? {
        ensureInitialized()
        return eglBase?.eglBaseContext
    }

    @Synchronized
    fun ensureInitialized() {
        if (isInitialized) return
        try {
            val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initOptions)

            val egl = EglBase.create()
            eglBase = egl

            val adm = JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()

            factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()

            adm.release()
            isInitialized = true
        } catch (e: Throwable) {
            Log.e(TAG, "WebRTC initialization fallback: ${e.message}", e)
        }
    }

    fun startLocalAudio(enabled: Boolean) {
        ensureInitialized()
        val pcf = factory ?: return
        try {
            if (localAudioTrack == null) {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                }
                audioSource = pcf.createAudioSource(constraints)
                localAudioTrack = pcf.createAudioTrack("uzer_audio_0", audioSource)
            }
            localAudioTrack?.setEnabled(enabled)
        } catch (e: Throwable) {
            Log.w(TAG, "Audio capture unavailable: ${e.message}")
        }
    }

    fun setMicEnabled(enabled: Boolean) {
        localAudioTrack?.setEnabled(enabled)
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = enabled
        } catch (e: Throwable) {
            Log.w(TAG, "Audio routing update failed: ${e.message}")
        }
    }

    fun startCameraPreview(enabled: Boolean): Boolean {
        ensureInitialized()
        val pcf = factory ?: return false
        val egl = eglBase ?: return false

        if (!enabled) {
            _localVideoTrack.value?.setEnabled(false)
            return cameraHardwareAvailable
        }

        try {
            if (cameraCapturer == null) {
                val enumerator = Camera2Enumerator(appContext)
                val devices = enumerator.deviceNames
                val selected = devices.firstOrNull { enumerator.isFrontFacing(it) }
                    ?: devices.firstOrNull()
                if (selected == null) {
                    cameraHardwareAvailable = false
                    return false
                }
                isFrontCamera = enumerator.isFrontFacing(selected)
                val capturer = enumerator.createCapturer(selected, null) ?: return false
                cameraCapturer = capturer
                cameraHardwareAvailable = true

                if (surfaceTextureHelper == null) {
                    surfaceTextureHelper = SurfaceTextureHelper.create("UzerCaptureThread", egl.eglBaseContext)
                }
                if (videoSource == null) {
                    videoSource = pcf.createVideoSource(false)
                }
                capturer.initialize(surfaceTextureHelper, appContext, videoSource!!.capturerObserver)
                capturer.startCapture(1280, 720, 30)

                val track = pcf.createVideoTrack("uzer_video_0", videoSource)
                track.setEnabled(true)
                _localVideoTrack.value = track
                attachOrReplaceVideoTrackOnPeers(track)
            } else {
                _localVideoTrack.value?.setEnabled(true)
                runCatching { cameraCapturer?.startCapture(1280, 720, 30) }
            }
            return true
        } catch (e: Throwable) {
            Log.w(TAG, "Camera2 capture failed: ${e.message}")
            cameraHardwareAvailable = false
            return false
        }
    }

    fun stopCameraPreview() {
        _localVideoTrack.value?.setEnabled(false)
        runCatching { cameraCapturer?.stopCapture() }
    }

    fun switchCamera() {
        cameraCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                isFrontCamera = isFront
            }

            override fun onCameraSwitchError(error: String?) {
                Log.w(TAG, "Switch camera error: $error")
            }
        })
    }

    fun startScreenShare(permissionResultData: Intent): Boolean {
        ensureInitialized()
        val pcf = factory ?: return false
        val egl = eglBase ?: return false
        try {
            runCatching { cameraCapturer?.stopCapture() }
            stopScreenCaptureInternal()

            if (surfaceTextureHelper == null) {
                surfaceTextureHelper = SurfaceTextureHelper.create("UzerScreenThread", egl.eglBaseContext)
            }
            val screenSource = pcf.createVideoSource(true)
            val capturer = ScreenCapturerAndroid(
                permissionResultData,
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopScreenCaptureInternal()
                        onScreenShareStoppedExternally()
                    }
                }
            )
            capturer.initialize(surfaceTextureHelper, appContext, screenSource.capturerObserver)
            capturer.startCapture(1280, 720, 24)
            screenCapturer = capturer

            val oldSource = videoSource
            videoSource = screenSource
            oldSource?.dispose()

            val screenTrack = pcf.createVideoTrack("uzer_screen_0", screenSource)
            screenTrack.setEnabled(true)
            _localVideoTrack.value = screenTrack
            attachOrReplaceVideoTrackOnPeers(screenTrack)
            return true
        } catch (e: Throwable) {
            Log.e(TAG, "Screen share start failed: ${e.message}", e)
            return false
        }
    }

    fun stopScreenShare(resumeCamera: Boolean) {
        stopScreenCaptureInternal()
        if (resumeCamera) {
            val pcf = factory ?: return
            val egl = eglBase ?: return
            cameraCapturer?.let { cam ->
                runCatching {
                    val camSource = pcf.createVideoSource(false)
                    videoSource?.dispose()
                    videoSource = camSource
                    if (surfaceTextureHelper == null) {
                        surfaceTextureHelper = SurfaceTextureHelper.create("UzerCaptureThread", egl.eglBaseContext)
                    }
                    cam.initialize(surfaceTextureHelper, appContext, camSource.capturerObserver)
                    cam.startCapture(1280, 720, 30)
                    val camTrack = pcf.createVideoTrack("uzer_video_0", camSource)
                    camTrack.setEnabled(true)
                    _localVideoTrack.value = camTrack
                    attachOrReplaceVideoTrackOnPeers(camTrack)
                }
            }
        } else {
            _localVideoTrack.value?.setEnabled(false)
        }
    }

    private fun stopScreenCaptureInternal() {
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        screenCapturer = null
    }

    private fun attachOrReplaceVideoTrackOnPeers(newTrack: VideoTrack) {
        peerConnections.values.forEach { pc ->
            val videoSender = pc.senders.firstOrNull { it.track()?.kind() == MediaStreamTrack.VIDEO_TRACK_KIND }
            if (videoSender != null) {
                videoSender.setTrack(newTrack, false)
            } else {
                pc.addTrack(newTrack, listOf("uzer_stream"))
            }
        }
    }

    fun createOfferForPeer(remotePeerId: String) {
        val pc = getOrCreatePeerConnection(remotePeerId, createDataChannel = true) ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                pc.setLocalDescription(SimpleSdpObserver(), sdp)
                onOfferGenerated(remotePeerId, sdp)
            }
        }, constraints)
    }

    fun handleRemoteOffer(remotePeerId: String, sdpString: String) {
        val pc = getOrCreatePeerConnection(remotePeerId, createDataChannel = false) ?: return
        val offer = SessionDescription(SessionDescription.Type.OFFER, sdpString)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer == null) return
                        pc.setLocalDescription(SimpleSdpObserver(), answer)
                        onAnswerGenerated(remotePeerId, answer)
                    }
                }, constraints)
            }
        }, offer)
    }

    fun handleRemoteAnswer(remotePeerId: String, sdpString: String) {
        val pc = peerConnections[remotePeerId] ?: return
        val answer = SessionDescription(SessionDescription.Type.ANSWER, sdpString)
        pc.setRemoteDescription(SimpleSdpObserver(), answer)
    }

    fun addRemoteIceCandidate(remotePeerId: String, sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val pc = getOrCreatePeerConnection(remotePeerId, createDataChannel = false) ?: return
        pc.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
    }

    fun sendDataChannelBroadcast(jsonPayload: JSONObject) {
        val bytes = jsonPayload.toString().toByteArray(StandardCharsets.UTF_8)
        dataChannels.values.forEach { dc ->
            if (dc.state() == DataChannel.State.OPEN) {
                dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
            }
        }
    }

    fun removePeer(remotePeerId: String) {
        dataChannels.remove(remotePeerId)?.close()
        peerConnections.remove(remotePeerId)?.close()
        onRemoteVideoTrack(remotePeerId, null)
    }

    fun pollConnectionStats(onResult: (NetworkStatsSnapshot) -> Unit) {
        val firstPc = peerConnections.values.firstOrNull()
        if (firstPc == null) {
            onResult(
                NetworkStatsSnapshot(
                    iceState = "Local Ready",
                    rttMs = null,
                    bitrateKbps = null,
                    transportLabel = "WebRTC Engine Active"
                )
            )
            return
        }
        firstPc.getStats { report ->
            var rttMs: Int? = null
            report.statsMap.values.forEach { stats ->
                if (stats.type == "candidate-pair" && stats.members["state"] == "succeeded") {
                    val rttSec = (stats.members["currentRoundTripTime"] as? Number)?.toDouble()
                    if (rttSec != null) {
                        rttMs = (rttSec * 1000).toInt()
                    }
                }
            }
            onResult(
                NetworkStatsSnapshot(
                    iceState = firstPc.iceConnectionState().name,
                    rttMs = rttMs,
                    bitrateKbps = null,
                    transportLabel = "${peerConnections.size} Peer(s) Linked"
                )
            )
        }
    }

    private fun getOrCreatePeerConnection(remotePeerId: String, createDataChannel: Boolean): PeerConnection? {
        peerConnections[remotePeerId]?.let { return it }
        ensureInitialized()
        val pcf = factory ?: return null
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                state?.let { onPeerIceStateChanged(remotePeerId, it) }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate?.let { onIceCandidateGenerated(remotePeerId, it) }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    onRemoteVideoTrack(remotePeerId, track)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {
                onRemoteVideoTrack(remotePeerId, null)
            }

            override fun onDataChannel(channel: DataChannel?) {
                channel?.let { attachDataChannelObserver(remotePeerId, it) }
            }

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    onRemoteVideoTrack(remotePeerId, track)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    onRemoteVideoTrack(remotePeerId, track)
                }
            }
        }) ?: return null

        localAudioTrack?.let { pc.addTrack(it, listOf("uzer_stream")) }
        _localVideoTrack.value?.let { pc.addTrack(it, listOf("uzer_stream")) }

        if (createDataChannel) {
            val init = DataChannel.Init().apply { ordered = true }
            val dc = pc.createDataChannel("uzer-chat", init)
            attachDataChannelObserver(remotePeerId, dc)
        }

        peerConnections[remotePeerId] = pc
        return pc
    }

    private fun attachDataChannelObserver(peerId: String, channel: DataChannel) {
        dataChannels[peerId] = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {}
            override fun onMessage(buffer: DataChannel.Buffer?) {
                val data = buffer?.data ?: return
                val bytes = ByteArray(data.remaining())
                data.get(bytes)
                onDataChannelMessage(peerId, String(bytes, StandardCharsets.UTF_8))
            }
        })
    }

    fun release() {
        dataChannels.values.forEach { runCatching { it.close() } }
        dataChannels.clear()
        peerConnections.values.forEach { runCatching { it.close() } }
        peerConnections.clear()
        stopScreenCaptureInternal()
        runCatching { cameraCapturer?.stopCapture() }
        runCatching { cameraCapturer?.dispose() }
        cameraCapturer = null
        _localVideoTrack.value = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { factory?.dispose() }
        factory = null
        runCatching { eglBase?.release() }
        eglBase = null
        isInitialized = false
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "SDP create failure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w(TAG, "SDP set failure: $error")
        }
    }

    companion object {
        private const val TAG = "WebRtcEngine"
    }
}
