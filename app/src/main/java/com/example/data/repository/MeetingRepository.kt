package com.example.data.repository

import com.example.data.local.MeetingHistoryDao
import com.example.data.local.MeetingHistoryEntity
import com.example.data.local.NotificationDao
import com.example.data.local.NotificationEntity
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom

class MeetingRepository(
    private val historyDao: MeetingHistoryDao,
    private val notificationDao: NotificationDao
) {
    private val random = SecureRandom()

    fun observeHistory(userId: String): Flow<List<MeetingHistoryEntity>> =
        historyDao.observeForUser(userId)

    fun observeNotifications(userId: String): Flow<List<NotificationEntity>> =
        notificationDao.observeForUser(userId)

    suspend fun recordMeeting(entry: MeetingHistoryEntity): Long =
        historyDao.insert(entry)

    suspend fun deleteHistoryItem(id: Long, userId: String) =
        historyDao.deleteById(id, userId)

    suspend fun clearHistory(userId: String) =
        historyDao.clearForUser(userId)

    suspend fun addNotification(
        userId: String,
        title: String,
        message: String,
        meetingCode: String = ""
    ) {
        notificationDao.insert(
            NotificationEntity(
                ownerUserId = userId,
                title = title,
                message = message,
                meetingCode = meetingCode
            )
        )
    }

    suspend fun markAllNotificationsRead(userId: String) =
        notificationDao.markAllRead(userId)

    suspend fun clearNotifications(userId: String) =
        notificationDao.clearForUser(userId)

    fun generateMeetingCode(): String {
        val alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
        fun segment(length: Int): String = buildString(length) {
            repeat(length) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
        return "${segment(3)}-${segment(4)}-${segment(3)}"
    }

    data class ParsedMeetingInput(
        val meetingCode: String,
        val customSignalingEndpoint: String? = null
    )

    fun parseMeetingInput(rawInput: String): ParsedMeetingInput? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        // Handle full web link: https://uzermeet.app/join/abc-defg-hij or ?host=ws://...
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("ws://", ignoreCase = true) ||
            trimmed.startsWith("wss://", ignoreCase = true)
        ) {
            val hostParam = Regex("[?&]server=([^&]+)").find(trimmed)?.groupValues?.get(1)
            val cleanedPath = trimmed.substringBefore("?").trimEnd('/')
            val codeSegment = cleanedPath.substringAfterLast('/')
                .lowercase()
                .replace(Regex("[^a-z0-9-]"), "")
            if (codeSegment.length >= 4) {
                val decodedServer = hostParam?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                return ParsedMeetingInput(
                    meetingCode = normalizeCode(codeSegment),
                    customSignalingEndpoint = decodedServer
                )
            }
        }

        val normalized = normalizeCode(trimmed)
        if (normalized.replace("-", "").length < 4) return null
        return ParsedMeetingInput(meetingCode = normalized)
    }

    private fun normalizeCode(raw: String): String {
        val alphanumeric = raw.lowercase().replace(Regex("[^a-z0-9]"), "")
        return if (alphanumeric.length == 10 && !raw.contains("-")) {
            "${alphanumeric.substring(0, 3)}-${alphanumeric.substring(3, 7)}-${alphanumeric.substring(7, 10)}"
        } else {
            raw.lowercase().replace(Regex("[^a-z0-9-]"), "")
        }
    }

    fun buildInviteLink(meetingCode: String, lanHostUrl: String? = null): String {
        val base = "https://uzermeet.app/join/$meetingCode"
        return if (!lanHostUrl.isNullOrBlank()) {
            val encoded = java.net.URLEncoder.encode(lanHostUrl, "UTF-8")
            "$base?server=$encoded"
        } else base
    }
}
