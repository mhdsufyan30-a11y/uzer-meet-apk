package com.example.data.repository

import android.util.Patterns
import com.example.data.local.PasswordHasher
import com.example.data.local.PreferencesManager
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

class AuthRepository(
    private val userDao: UserDao,
    private val prefs: PreferencesManager
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUser: Flow<UserAccountEntity?> = prefs.settingsFlow.flatMapLatest { settings ->
        val uid = settings.loggedInUserId
        if (uid.isNullOrBlank()) flowOf(null) else userDao.observeById(uid)
    }

    suspend fun register(
        displayName: String,
        email: String,
        password: String,
        roleTitle: String
    ): Result<UserAccountEntity> {
        val cleanName = displayName.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Display name must be at least 2 characters."))
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }

        val existing = userDao.getByEmail(cleanEmail)
        if (existing != null) {
            return Result.failure(IllegalStateException("An account with this email already exists."))
        }

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(password, salt)
        val palette = listOf(0xFF1A73E8L, 0xFF007B83L, 0xFF1E8E3EL, 0xFF0B57D0L, 0xFF3949ABL)
        val user = UserAccountEntity(
            id = UUID.randomUUID().toString(),
            email = cleanEmail,
            displayName = cleanName,
            roleTitle = roleTitle.trim().ifEmpty { "Meeting Host" },
            passwordHash = hash,
            passwordSalt = salt,
            avatarColorArgb = palette.random()
        )
        userDao.insert(user)
        prefs.setLoggedInUserId(user.id)
        return Result.success(user)
    }

    suspend fun login(email: String, password: String): Result<UserAccountEntity> {
        val cleanEmail = email.trim().lowercase()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your password."))
        }

        val user = userDao.getByEmail(cleanEmail)
            ?: return Result.failure(IllegalArgumentException("Invalid email or password."))

        if (!PasswordHasher.verifyPassword(password, user.passwordSalt, user.passwordHash)) {
            return Result.failure(IllegalArgumentException("Invalid email or password."))
        }
        prefs.setLoggedInUserId(user.id)
        return Result.success(user)
    }

    suspend fun updateProfile(
        userId: String,
        displayName: String,
        roleTitle: String,
        avatarColorArgb: Long
    ): Result<UserAccountEntity> {
        val cleanName = displayName.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Display name must be at least 2 characters."))
        }
        val current = userDao.getById(userId)
            ?: return Result.failure(IllegalStateException("Account not found."))
        val updated = current.copy(
            displayName = cleanName,
            roleTitle = roleTitle.trim().ifEmpty { "Team Member" },
            avatarColorArgb = avatarColorArgb
        )
        userDao.update(updated)
        return Result.success(updated)
    }

    suspend fun logout() {
        prefs.setLoggedInUserId(null)
    }
}
