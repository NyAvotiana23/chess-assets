package io.github.nyavotiana23.chessassets.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentConfig
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.data.db.ChessAssetsDatabase
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

object TestDispatchers : DispatcherProvider {
    override val main: CoroutineDispatcher = Dispatchers.Unconfined
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
}

internal fun memoryDatabase(): ChessAssetsDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ChessAssetsDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal fun settingsIn(directory: File, scope: CoroutineScope) =
    DataStoreSettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(directory, "s.preferences_pb") })

/** Stands in for `reduce`, which another module implements: enough to see which events were applied. */
internal fun fakeReduce(state: TournamentState, event: TournamentEvent): TournamentState {
    val next = when (event) {
        is TournamentEvent.TournamentCreated -> state.copy(config = event.config)
        is TournamentEvent.PlayerAdded -> state.copy(players = state.players + (event.player.id to event.player))
        else -> state
    }
    return next.copy(auditLog = state.auditLog + event)
}

/** A "created" event followed by one player per event. */
internal fun eventLog(count: Int, name: String = "Open"): List<TournamentEvent> =
    listOf<TournamentEvent>(TournamentEvent.TournamentCreated(1, 1, TournamentConfig(name = name))) +
        (2..count).map {
            TournamentEvent.PlayerAdded(it.toLong(), it.toLong(), Player(PlayerId("p$it"), "Doe", "$it", Gender.FEMALE, rating = null))
        }
