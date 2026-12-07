package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserPreferences
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vplayDataStore: DataStore<Preferences> by preferencesDataStore(name = "vplay_settings")

class PreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.vplayDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SPEED = floatPreferencesKey("default_playback_speed")
        val AUTO_RESUME = booleanPreferencesKey("auto_resume_enabled")
    }

    val preferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.DARK
        val speed = (prefs[Keys.DEFAULT_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f)
        val autoResume = prefs[Keys.AUTO_RESUME] ?: true
        UserPreferences(
            themeMode = theme,
            defaultPlaybackSpeed = speed,
            autoResumeEnabled = autoResume
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        dataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setAutoResume(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_RESUME] = enabled }
    }
}
