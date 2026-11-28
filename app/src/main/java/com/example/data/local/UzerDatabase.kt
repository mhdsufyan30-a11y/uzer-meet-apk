package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserAccountEntity::class,
        MeetingHistoryEntity::class,
        NotificationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class UzerDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun meetingHistoryDao(): MeetingHistoryDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile
        private var INSTANCE: UzerDatabase? = null

        fun getInstance(context: Context): UzerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UzerDatabase::class.java,
                    "uzer_meet.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
