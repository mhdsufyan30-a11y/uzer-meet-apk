package com.example.webrtc

import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Embedded RFC 6455 WebSocket signaling relay for zero-setup local & LAN meetings.
 * Routes join approvals, WebRTC SDP offers/answers, ICE candidates, chat, and host controls.
 */
class LocalSignalingServer {

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()
    private val clients = ConcurrentHashMap<String, ClientConnection>()
    private val peerRooms = ConcurrentHashMap<String, String>()
    private val roomLocks = ConcurrentHashMap<String, Boolean>()
    private val roomWaitingEnabled = ConcurrentHashMap<String, Boolean>()
    private val roomHosts = ConcurrentHashMap<String, String>()

    var boundPort: Int = 0
        private set

    fun start(preferredPort: Int = 8765): Int {
        if (running.get() && boundPort > 0) return boundPort
        val socket = try {
            ServerSocket(preferredPort)
        } catch (_: Exception) {
            ServerSocket(0)
        }
        serverSocket = socket
        boundPort = socket.localPort
        running.set(true)

        executor.execute {
            while (running.get()) {
                try {
                    val clientSocket = socket.accept()
                    executor.execute { handleClient(clientSocket) }
                } catch (e: Exception) {
                    if (running.get()) {
                        Log.w(TAG, "Accept error: ${e.message}")
                    }
                }
            }
        }
        return boundPort
    }

    fun stop() {
        running.set(false)
        clients.values.forEach { it.closeQuietly() }
        clients.clear()
        peerRooms.clear()
        roomLocks.clear()
        roomWaitingEnabled.clear()
        roomHosts.clear()
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        boundPort = 0
    }

    fun getLocalWsUrl(): String {
        val ip = findLanIpv4Address() ?: "127.0.0.1"
        return "ws://$ip:$boundPort"
    }

    private fun handleClient(socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream())
        val output = socket.getOutputStream()
        var registeredPeerId: String? = null

        try {
            val headers = readHttpHeaders(input) ?: return
            val wsKey = headers["sec-websocket-key"] ?: return
            val acceptKey = computeAcceptKey(wsKey)

            val response = buildString {
                append("HTTP/1.1 101 Switching Protocols\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Accept: $acceptKey\r\n\r\n")
            }
            output.write(response.toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            val tempId = "conn_${System.nanoTime()}"
            val conn = ClientConnection(socket, output)

            while (running.get() && !socket.isClosed) {
                val frame = readTextFrame(input) ?: break
                val json = try {
                    JSONObject(frame)
                } catch (_: Exception) {
                    continue
                }
                val type = json.optString("type")
                val room = json.optString("room")
                val senderId = json.optString("senderId").ifBlank { tempId }

                if (registeredPeerId == null && senderId.isNotBlank()) {
                    registeredPeerId = senderId
                    clients[senderId] = conn
                    if (room.isNotBlank()) {
                        peerRooms[senderId] = room
                    }
                }

                when (type) {
                    "host-init" -> {
                        if (room.isNotBlank()) {
                            roomHosts[room] = senderId
                            roomWaitingEnabled[room] = json.optBoolean("waitingRoom", true)
                            roomLocks[room] = json.optBoolean("locked", false)
                            peerRooms[senderId] = room
                        }
                    }

                    "room-config" -> {
                        if (room.isNotBlank() && roomHosts[room] == senderId) {
                            if (json.has("waitingRoom")) {
                                roomWaitingEnabled[room] = json.getBoolean("waitingRoom")
                            }
                            if (json.has("locked")) {
                                roomLocks[room] = json.getBoolean("locked")
                            }
                            broadcastToRoom(room, json, excludePeerId = senderId)
                        }
                    }

                    "join-request" -> {
                        val isLocked = roomLocks[room] ?: false
                        if (isLocked) {
                            conn.sendText(
                                JSONObject().apply {
                                    put("type", "room-locked")
                                    put("room", room)
                                }.toString()
                            )
                        } else {
                            val waitingRequired = roomWaitingEnabled[room] ?: true
                            val hostId = roomHosts[room]
                            if (waitingRequired && hostId != null && hostId != senderId) {
                                clients[hostId]?.sendText(json.toString())
                            } else {
                                conn.sendText(
                                    JSONObject().apply {
                                        put("type", "join-approved")
                                        put("room", room)
                                    }.toString()
                                )
                                broadcastToRoom(
                                    room,
                                    JSONObject().apply {
                                        put("type", "peer-joined")
                                        put("room", room)
                                        put("peerId", senderId)
                                        put("displayName", json.optString("displayName", "Guest"))
                                        put("avatarColor", json.optLong("avatarColor", 0xFF1A73E8))
                                    },
                                    excludePeerId = senderId
                                )
                            }
                        }
                    }

                    "approve-join", "deny-join" -> {
                        val targetId = json.optString("targetPeerId")
                        clients[targetId]?.sendText(json.toString())
                        if (type == "approve-join") {
                            broadcastToRoom(
                                room,
                                JSONObject().apply {
                                    put("type", "peer-joined")
                                    put("room", room)
                                    put("peerId", targetId)
                                    put("displayName", json.optString("displayName", "Participant"))
                                    put("avatarColor", json.optLong("avatarColor", 0xFF1A73E8))
                                },
                                excludePeerId = targetId
                            )
                        }
                    }

                    "offer", "answer", "ice-candidate" -> {
                        val targetId = json.optString("targetPeerId")
                        if (targetId.isNotBlank()) {
                            clients[targetId]?.sendText(json.toString())
                        } else if (room.isNotBlank()) {
                            broadcastToRoom(room, json, excludePeerId = senderId)
                        }
                    }

                    "kick-participant" -> {
                        val targetId = json.optString("targetPeerId")
                        clients[targetId]?.sendText(json.toString())
                    }

                    else -> {
                        if (room.isNotBlank()) {
                            broadcastToRoom(room, json, excludePeerId = senderId)
                        }
                    }
                }
            }
        } catch (_: EOFException) {
            // Normal disconnect
        } catch (e: Exception) {
            Log.d(TAG, "Client disconnected: ${e.message}")
        } finally {
            registeredPeerId?.let { peerId ->
                clients.remove(peerId)
                val room = peerRooms.remove(peerId)
                if (!room.isNullOrBlank()) {
                    broadcastToRoom(
                        room,
                        JSONObject().apply {
                            put("type", "peer-left")
                            put("room", room)
                            put("peerId", peerId)
                        },
                        excludePeerId = peerId
                    )
                }
            }
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun broadcastToRoom(room: String, payload: JSONObject, excludePeerId: String?) {
        val text = payload.toString()
        peerRooms.forEach { (peerId, peerRoom) ->
            if (peerRoom == room && peerId != excludePeerId) {
                clients[peerId]?.sendText(text)
            }
        }
    }

    private fun readHttpHeaders(input: InputStream): Map<String, String>? {
        val reader = StringBuilder()
        var prev = -1
        var lineEndCount = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            val ch = b.toChar()
            reader.append(ch)
            if (ch == '\n' && prev == '\r'.code) {
                lineEndCount++
                if (reader.endsWith("\r\n\r\n")) break
            } else if (ch != '\r') {
                lineEndCount = 0
            }
            prev = b
            if (reader.length > 8192) return null
        }
        val headers = mutableMapOf<String, String>()
        reader.toString().split("\r\n").drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        return headers
    }

    private fun computeAcceptKey(key: String): String {
        val combined = key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(combined.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    private fun readTextFrame(input: InputStream): String? {
        while (true) {
            val b1 = input.read()
            if (b1 == -1) return null
            val opcode = b1 and 0x0F
            val b2 = input.read()
            if (b2 == -1) return null
            val masked = (b2 and 0x80) != 0
            var len = (b2 and 0x7F).toLong()
            if (len == 126L) {
                val hi = input.read()
                val lo = input.read()
                if (hi == -1 || lo == -1) return null
                len = ((hi shl 8) or lo).toLong()
            } else if (len == 127L) {
                len = 0L
                repeat(8) {
                    val v = input.read()
                    if (v == -1) return null
                    len = (len shl 8) or (v.toLong() and 0xFF)
                }
            }
            val maskKey = if (masked) {
                ByteArray(4).also { if (!readExact(input, it)) return null }
            } else null

            if (len > 2_000_000) return null
            val payload = ByteArray(len.toInt())
            if (!readExact(input, payload)) return null
            if (maskKey != null) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
                }
            }

            when (opcode) {
                0x8 -> return null // Close
                0x9 -> continue // Ping
                0xA -> continue // Pong
                0x1, 0x0 -> return String(payload, StandardCharsets.UTF_8)
            }
        }
    }

    private fun readExact(input: InputStream, buffer: ByteArray): Boolean {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read == -1) return false
            offset += read
        }
        return true
    }

    private class ClientConnection(
        private val socket: Socket,
        private val output: OutputStream
    ) {
        private val writeLock = Any()

        fun sendText(text: String) {
            val bytes = text.toByteArray(StandardCharsets.UTF_8)
            val out = ByteArrayOutputStream()
            out.write(0x81) // FIN + text frame
            when {
                bytes.size <= 125 -> out.write(bytes.size)
                bytes.size <= 65535 -> {
                    out.write(126)
                    out.write((bytes.size ushr 8) and 0xFF)
                    out.write(bytes.size and 0xFF)
                }
                else -> {
                    out.write(127)
                    val len = bytes.size.toLong()
                    for (shift in 56 downTo 0 step 8) {
                        out.write(((len ushr shift) and 0xFF).toInt())
                    }
                }
            }
            out.write(bytes)
            synchronized(writeLock) {
                try {
                    output.write(out.toByteArray())
                    output.flush()
                } catch (_: Exception) {
                }
            }
        }

        fun closeQuietly() {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val TAG = "LocalSignalingServer"

        fun findLanIpv4Address(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    for (addr in intf.inetAddresses) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return addr.hostAddress
                        }
                    }
                }
                null
            } catch (_: Exception) {
                null
            }
        }
    }
}
