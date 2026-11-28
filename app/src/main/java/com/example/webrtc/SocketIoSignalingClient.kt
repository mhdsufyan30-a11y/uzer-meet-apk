package com.example.webrtc

import android.util.Log
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.net.URI

/**
 * Real Socket.IO signaling transport supporting HTTPS/WSS servers and SFU/Mesh room events.
 */
class SocketIoSignalingClient(
    private val serverUrl: String,
    private val onEvent: (JSONObject) -> Unit,
    private val onConnected: () -> Unit,
    private val onDisconnected: (String?) -> Unit
) {
    private var socket: Socket? = null

    fun connect(roomCode: String, peerId: String, displayName: String, isHost: Boolean, preferSfu: Boolean) {
        try {
            val options = IO.Options.builder()
                .setTransports(arrayOf("websocket", "polling"))
                .setReconnection(true)
                .setReconnectionAttempts(5)
                .setTimeout(10_000)
                .build()

            val s = IO.socket(URI.create(serverUrl), options)
            socket = s

            s.on(Socket.EVENT_CONNECT) {
                onConnected()
                val joinPayload = JSONObject().apply {
                    put("room", roomCode)
                    put("senderId", peerId)
                    put("displayName", displayName)
                    put("isHost", isHost)
                    put("sfuMode", preferSfu)
                }
                s.emit("join-room", joinPayload)
            }

            s.on(Socket.EVENT_DISCONNECT) { args ->
                onDisconnected(args.firstOrNull()?.toString())
            }

            s.on(Socket.EVENT_CONNECT_ERROR) { args ->
                val reason = args.firstOrNull()?.toString() ?: "Connection error"
                Log.w(TAG, "Socket.IO connect error: $reason")
                onDisconnected(reason)
            }

            val events = listOf(
                "join-approved",
                "approve-join",
                "deny-join",
                "join-request",
                "room-locked",
                "room-config",
                "peer-joined",
                "peer-left",
                "offer",
                "answer",
                "sfu-offer",
                "sfu-answer",
                "ice-candidate",
                "chat-message",
                "participant-state",
                "host-mute-all",
                "kick-participant",
                "end-meeting"
            )
            events.forEach { eventName ->
                s.on(eventName) { args ->
                    val raw = args.firstOrNull()
                    val json = when (raw) {
                        is JSONObject -> raw
                        is String -> runCatching { JSONObject(raw) }.getOrNull()
                        else -> null
                    } ?: return@on
                    if (!json.has("type")) {
                        json.put("type", eventName)
                    }
                    onEvent(json)
                }
            }

            s.connect()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Socket.IO client", e)
            onDisconnected(e.localizedMessage)
        }
    }

    fun emit(eventType: String, payload: JSONObject) {
        if (!payload.has("type")) {
            payload.put("type", eventType)
        }
        socket?.emit(eventType, payload)
    }

    fun disconnect() {
        try {
            socket?.disconnect()
            socket?.off()
        } catch (_: Exception) {
        }
        socket = null
    }

    companion object {
        private const val TAG = "SocketIoSignaling"
    }
}
