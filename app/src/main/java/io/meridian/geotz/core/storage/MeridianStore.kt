package io.meridian.geotz.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.meridian.geotz.core.model.ActiveMockState
import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.model.SavedPlace
import io.meridian.geotz.core.model.SyncHistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.meridianDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "meridian_store",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class MeridianStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val SETTINGS = stringPreferencesKey("settings_json")
        val PLACES = stringPreferencesKey("places_json")
        val HISTORY = stringPreferencesKey("history_json")
        val ACTIVE_STATE = stringPreferencesKey("active_state_json")
    }

    private val safePreferences: Flow<Preferences> = context.meridianDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences())
            else throw e
        }

    val settingsFlow: Flow<AppSettings> = safePreferences.map { prefs ->
        prefs[Keys.SETTINGS]?.let { raw ->
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
        } ?: AppSettings()
    }

    val savedPlacesFlow: Flow<List<SavedPlace>> = safePreferences.map { prefs ->
        prefs[Keys.PLACES]?.let { raw ->
            runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val historyFlow: Flow<List<SyncHistoryItem>> = safePreferences.map { prefs ->
        prefs[Keys.HISTORY]?.let { raw ->
            runCatching { json.decodeFromString<List<SyncHistoryItem>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val activeStateFlow: Flow<ActiveMockState?> = safePreferences.map { prefs ->
        prefs[Keys.ACTIVE_STATE]?.let { raw ->
            runCatching { json.decodeFromString<ActiveMockState>(raw) }.getOrNull()
        }
    }

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun currentActiveState(): ActiveMockState? = activeStateFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.meridianDataStore.edit { prefs ->
            val current = prefs[Keys.SETTINGS]?.let { raw ->
                runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
            } ?: AppSettings()
            prefs[Keys.SETTINGS] = json.encodeToString(transform(current))
        }
    }

    suspend fun addOrUpdatePlace(place: SavedPlace) {
        context.meridianDataStore.edit { prefs ->
            val current = prefs[Keys.PLACES]?.let { raw ->
                runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = listOf(place) + current.filterNot { it.id == place.id }
            prefs[Keys.PLACES] = json.encodeToString(updated)
        }
    }

    suspend fun deletePlace(id: String) {
        context.meridianDataStore.edit { prefs ->
            val current = prefs[Keys.PLACES]?.let { raw ->
                runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrNull()
            } ?: emptyList()
            prefs[Keys.PLACES] = json.encodeToString(current.filterNot { it.id == id })
        }
    }

    suspend fun appendHistory(item: SyncHistoryItem) {
        context.meridianDataStore.edit { prefs ->
            val current = prefs[Keys.HISTORY]?.let { raw ->
                runCatching { json.decodeFromString<List<SyncHistoryItem>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(item) + current).take(50)
            prefs[Keys.HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun clearHistory() {
        context.meridianDataStore.edit { prefs ->
            prefs.remove(Keys.HISTORY)
        }
    }

    suspend fun saveActiveState(state: ActiveMockState?) {
        context.meridianDataStore.edit { prefs ->
            if (state == null) {
                prefs.remove(Keys.ACTIVE_STATE)
            } else {
                prefs[Keys.ACTIVE_STATE] = json.encodeToString(state)
            }
        }
    }
}
