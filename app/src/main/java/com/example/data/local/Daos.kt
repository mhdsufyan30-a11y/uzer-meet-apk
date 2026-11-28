package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM user_accounts WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<UserAccountEntity?>

    @Query("SELECT * FROM user_accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserAccountEntity?

    @Query("SELECT * FROM user_accounts WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getByEmail(email: String): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserAccountEntity)

    @Update
    suspend fun update(user: UserAccountEntity)
}

@Dao
interface MeetingHistoryDao {
    @Query("SELECT * FROM meeting_history WHERE ownerUserId = :userId ORDER BY joinedAt DESC")
    fun observeForUser(userId: String): Flow<List<MeetingHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MeetingHistoryEntity): Long

    @Query("DELETE FROM meeting_history WHERE id = :id AND ownerUserId = :userId")
    suspend fun deleteById(id: Long, userId: String)

    @Query("DELETE FROM meeting_history WHERE ownerUserId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM meeting_notifications WHERE ownerUserId = :userId ORDER BY createdAt DESC")
    fun observeForUser(userId: String): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: NotificationEntity): Long

    @Query("UPDATE meeting_notifications SET isRead = 1 WHERE ownerUserId = :userId")
    suspend fun markAllRead(userId: String)

    @Query("DELETE FROM meeting_notifications WHERE ownerUserId = :userId")
    suspend fun clearForUser(userId: String)
}
