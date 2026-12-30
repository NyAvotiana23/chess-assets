package io.github.nyavotiana23.chessassets.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.data.db.storageJson
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val SETTINGS = stringPreferencesKey("app_settings")

/**
 * All of [AppSettings] as one JSON preference: every field, present and future, is stored without a key per
 * field. Missing or unknown values fall back to the defaults.
 */
internal class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {
    override val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { decode(it[SETTINGS]) }
        .distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { it[SETTINGS] = storageJson.encodeToString(AppSettings.serializer(), transform(decode(it[SETTINGS]))) }
    }

    private fun decode(json: String?): AppSettings =
        json?.let { runCatching { storageJson.decodeFromString(AppSettings.serializer(), it) }.getOrNull() } ?: AppSettings()
}
