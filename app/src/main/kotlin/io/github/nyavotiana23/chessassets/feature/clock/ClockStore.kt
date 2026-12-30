package io.github.nyavotiana23.chessassets.feature.clock

import android.content.Context
import androidx.core.content.edit
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import javax.inject.Inject
import kotlinx.serialization.Serializable

@Serializable
data class ClockSave(val control: TimeControl, val state: ClockState)

/** Keeps a clock across process death and app removal (PRD F1.15). */
interface ClockStore {
    fun load(key: String): String?

    /** A null [value] forgets the key. */
    fun save(key: String, value: String?)
}

class PrefsClockStore @Inject constructor(@ApplicationContext context: Context) : ClockStore {
    private val prefs = context.getSharedPreferences("clock", Context.MODE_PRIVATE)

    override fun load(key: String): String? = prefs.getString(key, null)

    override fun save(key: String, value: String?) = prefs.edit { putString(key, value) }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ClockStoreModule {
    @Binds
    fun clockStore(impl: PrefsClockStore): ClockStore
}
