package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "orbitscan_prefs")

data class AppPreferences(
    val autoSharpenOnCapture: Boolean = true,
    val defaultTargetKb: Int = 50,
    val workerUrl: String = "",
    val useDarkTheme: Boolean = false,
    val geminiApiKey: String = ""
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AUTO_SHARPEN = booleanPreferencesKey("auto_sharpen_on_capture")
        val DEFAULT_TARGET_KB = intPreferencesKey("default_target_kb")
        val WORKER_URL = stringPreferencesKey("deblur_worker_url")
        val USE_DARK_THEME = booleanPreferencesKey("use_dark_theme")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            autoSharpenOnCapture = prefs[Keys.AUTO_SHARPEN] ?: true,
            defaultTargetKb = prefs[Keys.DEFAULT_TARGET_KB] ?: 50,
            workerUrl = prefs[Keys.WORKER_URL] ?: "",
            useDarkTheme = prefs[Keys.USE_DARK_THEME] ?: false,
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: ""
        )
    }

    suspend fun setAutoSharpen(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SHARPEN] = enabled }
    }

    suspend fun setDefaultTargetKb(kb: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_TARGET_KB] = kb.coerceIn(10, 5000) }
    }

    suspend fun setWorkerUrl(url: String) {
        context.dataStore.edit { it[Keys.WORKER_URL] = url.trim() }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_DARK_THEME] = enabled }
    }

    suspend fun setGeminiApiKey(key: String) {
        context.dataStore.edit { it[Keys.GEMINI_API_KEY] = key.trim() }
    }
}
