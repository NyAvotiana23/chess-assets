package io.github.nyavotiana23.chessassets.feature.sync

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.sync.SyncSession
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SyncViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    val session: SyncSession,
    private val tournaments: TournamentRepository,
    games: GameRepository,
) : ViewModel() {
    /** The tournament to share, or null to join or send games. */
    val tournamentId: TournamentId? = savedState.get<String>("tournamentId")?.let(::TournamentId)

    private val pgn: String? = savedState["pgn"]

    /** The screen was opened to share something, not to join. */
    val sharing: Boolean get() = tournamentId != null || pgn != null

    val state = session.state

    /** The tournament of the session, for the names behind a proposal. */
    val shared: StateFlow<TournamentState?> = session.state
        .map { it.tournamentId }
        .distinctUntilChanged()
        .flatMapLatest { id -> id?.let(tournaments::observe) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val library: StateFlow<List<SavedGame>> =
        games.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    /** Both happen once per visit, also after a rotation. */
    var autoShared: Boolean
        get() = savedState["autoShared"] ?: false
        set(value) = savedState.set("autoShared", value)
    var opened: Boolean
        get() = savedState["opened"] ?: false
        set(value) = savedState.set("opened", value)

    /** [gamesName] names the session when games are sent. */
    fun share(gamesName: String) {
        pgn?.let { session.shareGames(it, gamesName) }
        val id = tournamentId ?: return
        viewModelScope.launch {
            val tournament = tournaments.observe(id).first() ?: return@launch
            session.host(id, tournament.config.name)
        }
    }
}
