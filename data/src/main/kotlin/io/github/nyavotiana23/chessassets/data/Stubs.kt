@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.data

import io.github.nyavotiana23.chessassets.core.chess.BookMove
import io.github.nyavotiana23.chessassets.core.chess.BookPosition
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.Opening
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BackupRepository
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.ImportMode
import io.github.nyavotiana23.chessassets.core.model.LessonProgress
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// Placeholders so the Hilt graph is complete before the real implementations exist: reads are empty,
// writes throw. Each class is replaced by a Room / DataStore implementation.

internal class StubSettingsRepository @Inject constructor() : SettingsRepository {
    override val settings: Flow<AppSettings> = flowOf(AppSettings())

    override suspend fun update(transform: (AppSettings) -> AppSettings): Unit = TODO("wave 2")
}

internal class StubGameRepository @Inject constructor() : GameRepository {
    override fun observeAll(): Flow<List<SavedGame>> = flowOf(emptyList())

    override suspend fun get(id: GameId): SavedGame? = null

    override suspend fun save(game: SavedGame): Unit = TODO("wave 2")

    override suspend fun delete(id: GameId): Unit = TODO("wave 2")

    override suspend fun rename(id: GameId, white: String, black: String): Unit = TODO("wave 2")
}

internal class StubTournamentRepository @Inject constructor() : TournamentRepository {
    override fun observeAll(): Flow<List<TournamentSummary>> = flowOf(emptyList())

    override fun observe(id: TournamentId): Flow<TournamentState?> = flowOf(null)

    override suspend fun append(id: TournamentId, events: List<TournamentEvent>): Unit = TODO("wave 2")

    override suspend fun events(id: TournamentId, afterSeq: Long): List<TournamentEvent> = emptyList()

    override suspend fun delete(id: TournamentId): Unit = TODO("wave 2")

    override suspend fun setArchived(id: TournamentId, archived: Boolean): Unit = TODO("wave 2")
}

internal class StubTimeControlRepository @Inject constructor() : TimeControlRepository {
    override fun observe(): Flow<List<SavedTimeControl>> = flowOf(emptyList())

    override suspend fun save(control: SavedTimeControl): Unit = TODO("wave 2")

    override suspend fun delete(id: String): Unit = TODO("wave 2")

    override suspend fun reorder(ids: List<String>): Unit = TODO("wave 2")
}

internal class StubOpeningBook @Inject constructor() : OpeningBook {
    override suspend fun moves(key: Long): List<BookMove> = emptyList()

    override suspend fun position(key: Long): BookPosition? = null

    override suspend fun search(text: String): List<Opening> = emptyList()

    override suspend fun family(ecoLetter: Char): List<Opening> = emptyList()
}

internal class StubRepertoireRepository @Inject constructor() : RepertoireRepository {
    override fun observeAll(): Flow<List<RepertoireEntry>> = flowOf(emptyList())

    override suspend fun save(entry: RepertoireEntry): Unit = TODO("wave 2")

    override suspend fun delete(fen: String): Unit = TODO("wave 2")
}

internal class StubManualProgressRepository @Inject constructor() : ManualProgressRepository {
    override fun observe(): Flow<Map<String, LessonProgress>> = flowOf(emptyMap())

    override suspend fun markRead(lessonId: String): Unit = TODO("wave 2")

    override suspend fun markSolved(lessonId: String, exerciseId: String): Unit = TODO("wave 2")
}

internal class StubBackupRepository @Inject constructor() : BackupRepository {
    override suspend fun export(output: OutputStream): Unit = TODO("wave 2")

    override suspend fun import(input: InputStream, mode: ImportMode): Unit = TODO("wave 2")
}
