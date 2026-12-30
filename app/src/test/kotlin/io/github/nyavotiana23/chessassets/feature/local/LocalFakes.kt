package io.github.nyavotiana23.chessassets.feature.local

import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update

class FakeTime : TimeSource {
    private var now = 0L

    override fun nanoTime(): Long = now

    fun advance(by: Duration) {
        now += by.inWholeNanoseconds
    }
}

class FakeSettings : SettingsRepository {
    override val settings = MutableStateFlow(AppSettings())

    override suspend fun update(transform: (AppSettings) -> AppSettings) = settings.update(transform)
}

class FakeTimeControls : TimeControlRepository {
    val saved = MutableStateFlow(emptyList<SavedTimeControl>())

    override fun observe() = saved

    override suspend fun save(control: SavedTimeControl) = saved.update { list -> list.filter { it.id != control.id } + control }

    override suspend fun delete(id: String) = saved.update { list -> list.filter { it.id != id } }

    override suspend fun reorder(ids: List<String>) = saved.update { list -> ids.map { id -> list.first { it.id == id } } }
}

class FakeGames : GameRepository {
    val games = MutableStateFlow(emptyMap<GameId, SavedGame>())

    override fun observeAll() = MutableStateFlow(games.value.values.toList())

    override suspend fun get(id: GameId): SavedGame? = games.value[id]

    override suspend fun save(game: SavedGame) = games.update { it + (game.id to game) }

    override suspend fun delete(id: GameId) = games.update { it - id }

    override suspend fun rename(id: GameId, white: String, black: String) = Unit
}

/** For screens opened outside a tournament. */
fun unusedTournamentService(): TournamentService {
    val repository = object : TournamentRepository {
        override fun observeAll(): Flow<List<TournamentSummary>> = flowOf(emptyList())

        override fun observe(id: TournamentId): Flow<TournamentState?> = flowOf(null)

        override suspend fun append(id: TournamentId, events: List<TournamentEvent>) = Unit

        override suspend fun events(id: TournamentId, afterSeq: Long) = emptyList<TournamentEvent>()

        override suspend fun delete(id: TournamentId) = Unit

        override suspend fun setArchived(id: TournamentId, archived: Boolean) = Unit
    }
    val dutch = object : DutchPairingEngine {
        override suspend fun pair(trf: String) = error("not used")
    }
    return TournamentService(repository, dutch, { 0L })
}
