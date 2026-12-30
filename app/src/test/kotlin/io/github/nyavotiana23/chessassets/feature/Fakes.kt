package io.github.nyavotiana23.chessassets.feature

import io.github.nyavotiana23.chessassets.core.chess.AnalysisInfo
import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.BookMove
import io.github.nyavotiana23.chessassets.core.chess.BookPosition
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineMove
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Opening
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PvLine
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.chess.SearchRequest
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach

/** Runs viewModelScope eagerly on the test scheduler. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class ViewModelTest {
    protected val main: TestDispatcher = UnconfinedTestDispatcher()

    protected val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = this@ViewModelTest.main
        override val io: CoroutineDispatcher = this@ViewModelTest.main
        override val default: CoroutineDispatcher = this@ViewModelTest.main
    }

    @BeforeEach
    fun setMain() = Dispatchers.setMain(main)

    @AfterEach
    fun resetMain() = Dispatchers.resetMain()
}

/** Plays [replies] in order (else the first legal move) and scores every position [score]. */
class FakeEngine(var score: EngineScore = EngineScore.Cp(0), vararg replies: String) : ChessEngine {
    private val replies = ArrayDeque(replies.toList())
    val searches = mutableListOf<SearchRequest>()

    override fun analyse(request: AnalysisRequest): Flow<AnalysisInfo> = flow {
        val position = position(request.fen, request.moves)
        val best = Rules.legalMoves(position).first().uci
        emit(AnalysisInfo(10, 1_000, 1_000, listOf(PvLine(1, score, listOf(best)))))
    }

    override suspend fun bestMove(request: SearchRequest): EngineMove {
        searches += request
        return EngineMove(replies.removeFirstOrNull() ?: Rules.legalMoves(position(request.fen, request.moves)).first().uci)
    }

    override suspend fun configure(options: EngineOptions) = Unit

    private fun position(fen: String, moves: List<String>): Position =
        moves.fold(requireNotNull(Position.parse(fen))) { position, uci -> Rules.play(position, requireNotNull(Move.parse(uci))) }
}

class FakeGames(vararg initial: SavedGame) : GameRepository {
    val games = MutableStateFlow(initial.toList())

    override fun observeAll(): Flow<List<SavedGame>> = games

    override suspend fun get(id: GameId): SavedGame? = games.value.firstOrNull { it.id == id }

    override suspend fun save(game: SavedGame) {
        games.value = games.value.filterNot { it.id == game.id } + game
    }

    override suspend fun delete(id: GameId) {
        games.value = games.value.filterNot { it.id == id }
    }

    override suspend fun rename(id: GameId, white: String, black: String) {
        games.value = games.value.map { if (it.id == id) it.copy(white = white, black = black) else it }
    }
}

class FakeSettings(var value: AppSettings = AppSettings()) : SettingsRepository {
    override val settings: Flow<AppSettings> get() = flowOf(value)

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        value = transform(value)
    }
}

class FakeTimeControls : TimeControlRepository {
    override fun observe(): Flow<List<SavedTimeControl>> = flowOf(emptyList())

    override suspend fun save(control: SavedTimeControl) = Unit

    override suspend fun delete(id: String) = Unit

    override suspend fun reorder(ids: List<String>) = Unit
}

class FakeBook : OpeningBook {
    override suspend fun moves(key: Long): List<BookMove> = emptyList()

    override suspend fun position(key: Long): BookPosition? = null

    override suspend fun search(text: String): List<Opening> = emptyList()

    override suspend fun family(ecoLetter: Char): List<Opening> = emptyList()
}

class FakeRepertoire : RepertoireRepository {
    val entries = mutableListOf<RepertoireEntry>()

    override fun observeAll(): Flow<List<RepertoireEntry>> = flowOf(entries)

    override suspend fun save(entry: RepertoireEntry) {
        entries += entry
    }

    override suspend fun delete(fen: String) = Unit
}
