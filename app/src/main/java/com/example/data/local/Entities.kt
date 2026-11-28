package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "user_accounts",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserAccountEntity(
    @PrimaryKey val id: String,
    val email: String,
    val displayName: String,
    val roleTitle: String = "Team Member",
    val passwordHash: String,
    val passwordSalt: String,
    val avatarColorArgb: Long = 0xFF1A73E8,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "meeting_history")
data class MeetingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUserId: String,
    val meetingCode: String,
    val title: String,
    val hostName: String,
    val wasHost: Boolean,
    val participantCount: Int,
    val durationSeconds: Long,
    val signalingEndpoint: String = "",
    val joinedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "meeting_notifications")
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUserId: String,
    val title: String,
    val message: String,
    val meetingCode: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
