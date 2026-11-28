package com.example.webrtc

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Coordinates real-time signaling over either an external HTTPS/WSS Socket.IO server
 * or the built-in local RFC 6455 WebSocket signaling relay.
 */
class SignalingCoordinator(
    private val onEvent: (JSONObject) -> Unit,
    private val onTransportStateChanged: (connected: Boolean, mode: SignalingMode, endpointLabel: String) -> Unit
) {
    private val okHttp = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .build()

    private var localServer: LocalSignalingServer? = null
    private var wsClient: WebSocket? = null
    private var socketIoClient: SocketIoSignalingClient? = null
    private var activeMode: SignalingMode = SignalingMode.LOCAL_LAN_WS
    private var currentRoom: String = ""
    private var currentPeerId: String = ""

    var shareableWsEndpoint: String? = null
        private set

    fun startSession(config: MeetingConfig, localPeerId: String) {
        stopSession()
        currentRoom = config.meetingCode
        currentPeerId = localPeerId

        val customEndpoint = config.signalingEndpoint.trim()
        if (customEndpoint.startsWith("https://", ignoreCase = true) ||
            customEndpoint.startsWith("http://", ignoreCase = true)
        ) {
            activeMode = if (config.preferSfuMode) SignalingMode.SOCKET_IO_SFU else SignalingMode.SOCKET_IO_MESH
            socketIoClient = SocketIoSignalingClient(
                serverUrl = customEndpoint,
                onEvent = onEvent,
                onConnected = {
                    onTransportStateChanged(true, activeMode, customEndpoint)
                },
                onDisconnected = { reason ->
                    onTransportStateChanged(false, activeMode, reason ?: customEndpoint)
                }
            ).also {
                it.connect(
                    roomCode = config.meetingCode,
                    peerId = localPeerId,
                    displayName = config.displayName,
                    isHost = config.isHost,
                    preferSfu = config.preferSfuMode
                )
            }
            return
        }

        // Built-in local/LAN WebSocket signaling
        activeMode = SignalingMode.LOCAL_LAN_WS
        val targetWsUrl = if (customEndpoint.startsWith("ws://", ignoreCase = true) ||
            customEndpoint.startsWith("wss://", ignoreCase = true)
        ) {
            customEndpoint
        } else {
            val server = LocalSignalingServer()
            val port = server.start(8765)
            localServer = server
            shareableWsEndpoint = server.getLocalWsUrl()
            "ws://127.0.0.1:$port"
        }

        connectWebSocket(targetWsUrl, config, localPeerId)
    }

    private fun connectWebSocket(wsUrl: String, config: MeetingConfig, localPeerId: String) {
        val request = Request.Builder().url(wsUrl).build()
        wsClient = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val label = shareableWsEndpoint ?: wsUrl
                onTransportStateChanged(true, SignalingMode.LOCAL_LAN_WS, label)
                if (config.isHost) {
                    send(
                        "host-init",
                        JSONObject().apply {
                            put("waitingRoom", config.waitingRoomEnabled)
                            put("locked", false)
                        }
                    )
                } else {
                    send(
                        "join-request",
                        JSONObject().apply {
                            put("displayName", config.displayName)
                            put("avatarColor", config.avatarColorArgb)
                        }
                    )
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { JSONObject(text) }
                    .onSuccess { onEvent(it) }
                    .onFailure { Log.w(TAG, "Invalid signaling frame: ${it.message}") }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "WebSocket failure: ${t.message}")
                onTransportStateChanged(false, SignalingMode.LOCAL_LAN_WS, t.localizedMessage ?: "Disconnected")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onTransportStateChanged(false, SignalingMode.LOCAL_LAN_WS, reason.ifBlank { "Closed" })
            }
        })
    }

    fun send(type: String, payload: JSONObject = JSONObject()) {
        payload.put("type", type)
        payload.put("room", currentRoom)
        payload.put("senderId", currentPeerId)

        if (activeMode == SignalingMode.LOCAL_LAN_WS) {
            wsClient?.send(payload.toString())
        } else {
            socketIoClient?.emit(type, payload)
        }
    }

    fun stopSession() {
        try {
            if (currentPeerId.isNotBlank() && currentRoom.isNotBlank()) {
                send("leave-room", JSONObject())
            }
        } catch (_: Exception) {
        }
        try {
            wsClient?.close(1000, "Left meeting")
        } catch (_: Exception) {
        }
        wsClient = null
        socketIoClient?.disconnect()
        socketIoClient = null
        localServer?.stop()
        localServer = null
        shareableWsEndpoint = null
    }

    companion object {
        private const val TAG = "SignalingCoordinator"
    }
}
