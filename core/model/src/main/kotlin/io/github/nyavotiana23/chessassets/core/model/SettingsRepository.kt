package io.github.nyavotiana23.chessassets.core.model

import kotlinx.coroutines.flow.Flow

/** Port for user settings, implemented in `:data`. */
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun update(transform: (AppSettings) -> AppSettings)
}
