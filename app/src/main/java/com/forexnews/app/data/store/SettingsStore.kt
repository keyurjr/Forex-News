package com.forexnews.app.data.store

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forexnews.app.domain.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "forex_news_settings")

class SettingsStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val key = stringPreferencesKey("settings_json")

    val settings: Flow<Settings> = context.dataStore.data.map { prefs ->
        val raw = prefs[key]
        if (raw.isNullOrBlank()) {
            Settings()
        } else {
            runCatching { json.decodeFromString<Settings>(raw) }.getOrDefault(Settings())
        }
    }

    suspend fun current(): Settings = settings.first()

    suspend fun update(settings: Settings) {
        context.dataStore.edit { prefs ->
            prefs[key] = json.encodeToString(settings)
        }
    }
}
