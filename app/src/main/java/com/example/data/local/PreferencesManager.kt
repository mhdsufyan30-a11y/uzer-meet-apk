package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "uzer_meet_prefs")

data class UserSettings(
    val loggedInUserId: String? = null,
    val guestDisplayName: String = "Guest User",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val defaultMicOn: Boolean = true,
    val defaultCameraOn: Boolean = true,
    val signalingServerUrl: String = "",
    val preferSfuMode: Boolean = true,
    val waitingRoomDefault: Boolean = true
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val LOGGED_IN_USER_ID = stringPreferencesKey("logged_in_user_id")
        val GUEST_DISPLAY_NAME = stringPreferencesKey("guest_display_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_MIC_ON = booleanPreferencesKey("default_mic_on")
        val DEFAULT_CAMERA_ON = booleanPreferencesKey("default_camera_on")
        val SIGNALING_SERVER_URL = stringPreferencesKey("signaling_server_url")
        val PREFER_SFU_MODE = booleanPreferencesKey("prefer_sfu_mode")
        val WAITING_ROOM_DEFAULT = booleanPreferencesKey("waiting_room_default")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name
        val theme = AppThemeMode.entries.firstOrNull { it.name == rawTheme } ?: AppThemeMode.SYSTEM
        UserSettings(
            loggedInUserId = prefs[Keys.LOGGED_IN_USER_ID]?.takeIf { it.isNotBlank() },
            guestDisplayName = prefs[Keys.GUEST_DISPLAY_NAME] ?: "Guest User",
            themeMode = theme,
            defaultMicOn = prefs[Keys.DEFAULT_MIC_ON] ?: true,
            defaultCameraOn = prefs[Keys.DEFAULT_CAMERA_ON] ?: true,
            signalingServerUrl = prefs[Keys.SIGNALING_SERVER_URL] ?: "",
            preferSfuMode = prefs[Keys.PREFER_SFU_MODE] ?: true,
            waitingRoomDefault = prefs[Keys.WAITING_ROOM_DEFAULT] ?: true
        )
    }

    suspend fun setLoggedInUserId(userId: String?) {
        context.dataStore.edit { prefs ->
            if (userId.isNullOrBlank()) prefs.remove(Keys.LOGGED_IN_USER_ID)
            else prefs[Keys.LOGGED_IN_USER_ID] = userId
        }
    }

    suspend fun setGuestDisplayName(name: String) {
        context.dataStore.edit { it[Keys.GUEST_DISPLAY_NAME] = name.trim().ifEmpty { "Guest User" } }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultMicOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_MIC_ON] = enabled }
    }

    suspend fun setDefaultCameraOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_CAMERA_ON] = enabled }
    }

    suspend fun setSignalingServerUrl(url: String) {
        context.dataStore.edit { it[Keys.SIGNALING_SERVER_URL] = url.trim() }
    }

    suspend fun setPreferSfuMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PREFER_SFU_MODE] = enabled }
    }

    suspend fun setWaitingRoomDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WAITING_ROOM_DEFAULT] = enabled }
    }
}
