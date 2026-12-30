package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AppSettings
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mubasheer_settings"
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WEB_SEARCH_ENABLED = booleanPreferencesKey("web_search_enabled")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val COMPACT_CODE_FONT = booleanPreferencesKey("compact_code_font")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val storedUrl = prefs[Keys.BACKEND_BASE_URL].orEmpty().ifBlank {
            BuildConfig.DEFAULT_BACKEND_URL
        }
        val mode = prefs[Keys.THEME_MODE]?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ThemeMode.DARK

        AppSettings(
            backendBaseUrl = storedUrl,
            themeMode = mode,
            webSearchEnabled = prefs[Keys.WEB_SEARCH_ENABLED] ?: false,
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME].orEmpty(),
            compactCodeFont = prefs[Keys.COMPACT_CODE_FONT] ?: false
        )
    }

    suspend fun updateBackendUrl(url: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.BACKEND_BASE_URL] = url.trim().trimEnd('/')
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun updateWebSearchEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WEB_SEARCH_ENABLED] = enabled
        }
    }

    suspend fun updatePreferredVoice(voiceName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_VOICE_NAME] = voiceName
        }
    }

    suspend fun updateCompactCodeFont(compact: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.COMPACT_CODE_FONT] = compact
        }
    }
}
