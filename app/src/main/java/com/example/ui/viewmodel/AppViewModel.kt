package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MeetingHistoryEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserSettings
import com.example.data.repository.AuthRepository
import com.example.data.repository.MeetingRepository
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class AppViewModel(
    private val authRepository: AuthRepository,
    val meetingRepository: MeetingRepository,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferencesManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val currentUser: StateFlow<UserAccountEntity?> = authRepository.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<List<MeetingHistoryEntity>> = settings
        .map { it.loggedInUserId ?: GUEST_USER_ID }
        .flatMapLatest { uid -> meetingRepository.observeHistory(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val notifications: StateFlow<List<NotificationEntity>> = settings
        .map { it.loggedInUserId ?: GUEST_USER_ID }
        .flatMapLatest { uid -> meetingRepository.observeNotifications(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _authUiState = MutableStateFlow(AuthUiState())
    val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

    fun activeUserId(): String = currentUser.value?.id ?: GUEST_USER_ID

    fun effectiveDisplayName(): String =
        currentUser.value?.displayName ?: settings.value.guestDisplayName

    fun effectiveAvatarColor(): Long =
        currentUser.value?.avatarColorArgb ?: 0xFF1A73E8L

    fun login(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _authUiState.value = AuthUiState(isLoading = true)
            val result = authRepository.login(email, password)
            result.fold(
                onSuccess = { user ->
                    _authUiState.value = AuthUiState(successMessage = "Welcome back, ${user.displayName}")
                    meetingRepository.addNotification(
                        userId = user.id,
                        title = "Signed in to UZER MEET",
                        message = "Your meeting history and preferences are synced to your profile."
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _authUiState.value = AuthUiState(errorMessage = err.message ?: "Sign in failed.")
                }
            )
        }
    }

    fun register(
        displayName: String,
        email: String,
        password: String,
        roleTitle: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _authUiState.value = AuthUiState(isLoading = true)
            val result = authRepository.register(displayName, email, password, roleTitle)
            result.fold(
                onSuccess = { user ->
                    _authUiState.value = AuthUiState(successMessage = "Account created for ${user.displayName}")
                    meetingRepository.addNotification(
                        userId = user.id,
                        title = "Welcome to UZER MEET",
                        message = "Your secure account is ready. Create or join an HD video meeting anytime."
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _authUiState.value = AuthUiState(errorMessage = err.message ?: "Registration failed.")
                }
            )
        }
    }

    fun clearAuthFeedback() {
        _authUiState.value = AuthUiState()
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _authUiState.value = AuthUiState()
        }
    }

    fun updateProfile(
        displayName: String,
        roleTitle: String,
        avatarColorArgb: Long,
        onComplete: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val user = currentUser.value
            if (user == null) {
                preferencesManager.setGuestDisplayName(displayName)
                onComplete(Result.success(Unit))
            } else {
                val res = authRepository.updateProfile(user.id, displayName, roleTitle, avatarColorArgb)
                onComplete(res.map { Unit })
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesManager.setThemeMode(mode) }
    }

    fun cycleThemeMode() {
        val next = when (settings.value.themeMode) {
            AppThemeMode.SYSTEM -> AppThemeMode.DARK
            AppThemeMode.DARK -> AppThemeMode.LIGHT
            AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
        }
        setThemeMode(next)
    }

    fun setDefaultMicOn(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setDefaultMicOn(enabled) }
    }

    fun setDefaultCameraOn(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setDefaultCameraOn(enabled) }
    }

    fun setSignalingServerUrl(url: String) {
        viewModelScope.launch { preferencesManager.setSignalingServerUrl(url) }
    }

    fun setPreferSfuMode(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setPreferSfuMode(enabled) }
    }

    fun setWaitingRoomDefault(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setWaitingRoomDefault(enabled) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            meetingRepository.markAllNotificationsRead(activeUserId())
        }
    }

    fun clearNotifications() {
        viewModelScope.launch {
            meetingRepository.clearNotifications(activeUserId())
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            meetingRepository.deleteHistoryItem(id, activeUserId())
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            meetingRepository.clearHistory(activeUserId())
        }
    }

    fun recordCreatedOrJoinedNotification(meetingCode: String, title: String, wasHost: Boolean) {
        viewModelScope.launch {
            meetingRepository.addNotification(
                userId = activeUserId(),
                title = if (wasHost) "Meeting started ($meetingCode)" else "Joined meeting ($meetingCode)",
                message = title,
                meetingCode = meetingCode
            )
        }
    }

    companion object {
        const val GUEST_USER_ID = "guest_local"

        fun factory(
            authRepository: AuthRepository,
            meetingRepository: MeetingRepository,
            preferencesManager: PreferencesManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AppViewModel(authRepository, meetingRepository, preferencesManager) as T
            }
        }
    }
}
