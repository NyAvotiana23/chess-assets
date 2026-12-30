package io.github.nyavotiana23.chessassets.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.PositionKey
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.data.nameForPath
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The opening book stops long before this. */
private const val OPENING_PLIES = 30

enum class ResultFilter { WHITE_WINS, BLACK_WINS, DRAW, UNFINISHED }

fun GameResult?.filter(): ResultFilter = when (this) {
    GameResult.WHITE_WINS, GameResult.WHITE_FORFEIT_WIN -> ResultFilter.WHITE_WINS
    GameResult.BLACK_WINS, GameResult.BLACK_FORFEIT_WIN -> ResultFilter.BLACK_WINS
    GameResult.DRAW -> ResultFilter.DRAW
    GameResult.DOUBLE_FORFEIT, null -> ResultFilter.UNFINISHED
}

data class LibraryFilter(
    val query: String = "",
    val source: GameSource? = null,
    val result: ResultFilter? = null,
    val opening: String? = null,
)

data class LibraryRow(val game: SavedGame, val opening: String?)

data class LibraryUiState(
    val loading: Boolean = true,
    /** Games in the library, filtered out ones included. */
    val total: Int = 0,
    val rows: List<LibraryRow> = emptyList(),
    val filter: LibraryFilter = LibraryFilter(),
    val openings: List<String> = emptyList(),
)

sealed interface LibraryAction {
    data class Filter(val filter: LibraryFilter) : LibraryAction

    data class Rename(val id: GameId, val white: String, val black: String) : LibraryAction

    data class Delete(val id: GameId) : LibraryAction
}

/** The games as one PGN file. */
fun exportPgn(games: List<SavedGame>): String = games.joinToString("\n") { it.pgn.trim() + "\n" }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val games: GameRepository,
    private val book: OpeningBook,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val filter = MutableStateFlow(LibraryFilter())

    /** Opening names by game id and PGN, so each game is replayed once. */
    private val names = HashMap<Pair<GameId, String>, String>()

    private val rows = games.observeAll().transformLatest { list ->
        // The list shows at once; the opening names follow.
        emit(list.map { LibraryRow(it, it.openingName ?: names[it.id to it.pgn]?.ifEmpty { null }) })
        emit(list.map { LibraryRow(it, it.openingName ?: openingOf(it)) })
    }.flowOn(dispatchers.default)

    val state: StateFlow<LibraryUiState> = combine(rows, filter) { all, wanted ->
        LibraryUiState(
            loading = false,
            total = all.size,
            rows = all.filter { it.matches(wanted) },
            filter = wanted,
            openings = all.mapNotNull { it.opening }.distinct().sorted(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.Filter -> filter.update { action.filter }
            is LibraryAction.Rename -> viewModelScope.launch {
                games.rename(action.id, action.white.trim().ifEmpty { "?" }, action.black.trim().ifEmpty { "?" })
            }
            is LibraryAction.Delete -> viewModelScope.launch { games.delete(action.id) }
        }
    }

    private fun LibraryRow.matches(wanted: LibraryFilter): Boolean {
        val query = wanted.query.trim()
        return (query.isEmpty() || game.white.contains(query, true) || game.black.contains(query, true)) &&
            (wanted.source == null || game.source == wanted.source) &&
            (wanted.result == null || game.result.filter() == wanted.result) &&
            (wanted.opening == null || opening == wanted.opening)
    }

    private suspend fun openingOf(game: SavedGame): String? {
        val cached = names[game.id to game.pgn]
        if (cached != null) return cached.ifEmpty { null }
        // A missing or damaged opening database only hides the names.
        val name = runCatching {
            val line = Pgn.parseAll(game.pgn).firstOrNull()?.tree?.mainLine().orEmpty().take(OPENING_PLIES + 1)
            book.nameForPath(line.map { PositionKey.of(it.position) })?.name
        }.getOrNull()
        names[game.id to game.pgn] = name.orEmpty()
        return name
    }
}
