package com.example

import com.example.data.local.MeetingHistoryDao
import com.example.data.local.MeetingHistoryEntity
import com.example.data.local.NotificationDao
import com.example.data.local.NotificationEntity
import com.example.data.local.PasswordHasher
import com.example.data.repository.MeetingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    private val repo = MeetingRepository(
        historyDao = object : MeetingHistoryDao {
            override fun observeForUser(userId: String): Flow<List<MeetingHistoryEntity>> = flowOf(emptyList())
            override suspend fun insert(entry: MeetingHistoryEntity): Long = 1L
            override suspend fun deleteById(id: Long, userId: String) {}
            override suspend fun clearForUser(userId: String) {}
        },
        notificationDao = object : NotificationDao {
            override fun observeForUser(userId: String): Flow<List<NotificationEntity>> = flowOf(emptyList())
            override suspend fun insert(notification: NotificationEntity): Long = 1L
            override suspend fun markAllRead(userId: String) {}
            override suspend fun clearForUser(userId: String) {}
        }
    )

    @Test
    fun passwordHasher_verifiesCorrectAndRejectsWrongPassword() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("S3cur3Pass!", salt)
        assertTrue(PasswordHasher.verifyPassword("S3cur3Pass!", salt, hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPass!", salt, hash))
    }

    @Test
    fun meetingCode_isUniqueAndFormatted() {
        val c1 = repo.generateMeetingCode()
        val c2 = repo.generateMeetingCode()
        assertNotEquals(c1, c2)
        assertTrue(c1.matches(Regex("[a-z0-9]{3}-[a-z0-9]{4}-[a-z0-9]{3}")))
    }

    @Test
    fun parseMeetingInput_handlesCodesAndInviteUrls() {
        val fromCode = repo.parseMeetingInput("uzr-4829-kxp")
        assertNotNull(fromCode)
        assertEquals("uzr-4829-kxp", fromCode!!.meetingCode)
        assertNull(fromCode.customSignalingEndpoint)

        val fromUrl = repo.parseMeetingInput("https://uzermeet.app/join/abc-defg-hij?server=https%3A%2F%2Fsignal.uzermeet.app")
        assertNotNull(fromUrl)
        assertEquals("abc-defg-hij", fromUrl!!.meetingCode)
        assertEquals("https://signal.uzermeet.app", fromUrl.customSignalingEndpoint)

        assertNull(repo.parseMeetingInput("ab"))
    }
}
