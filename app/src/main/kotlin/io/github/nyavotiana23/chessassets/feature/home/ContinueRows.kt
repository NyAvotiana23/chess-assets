package io.github.nyavotiana23.chessassets.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MS = 5_000L

@HiltViewModel
class ContinueViewModel @Inject constructor(tournaments: TournamentRepository, games: GameRepository) : ViewModel() {
    val tournament = tournaments.observeAll()
        .map { all -> all.filter { !it.archived && it.status != TournamentStatus.FINISHED }.maxByOrNull { it.updatedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The last game played on this phone, when it was left unfinished. */
    val game = games.observeAll()
        .map { all -> all.firstOrNull { it.source == GameSource.LOCAL || it.source == GameSource.BOT }?.takeIf { it.result == null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)
}

/** The "Continue" rows of the home hub (DESIGN §5.1): the last tournament and the last game in progress, if any. */
@Composable
fun ContinueRows(onTournament: (id: String) -> Unit, onGame: (SavedGame) -> Unit, viewModel: ContinueViewModel = hiltViewModel()) {
    val tournament by viewModel.tournament.collectAsStateWithLifecycle()
    val game by viewModel.game.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        tournament?.let {
            ContinueCard(if (it.currentRound > 0) "${it.name} R${it.currentRound}" else it.name) { onTournament(it.id.value) }
        }
        game?.let { ContinueCard("${it.white} – ${it.black}") { onGame(it) } }
    }
}

@Composable
private fun ContinueCard(name: String, onClick: () -> Unit) {
    Card(onClick, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface)) {
        Row(Modifier.heightIn(min = Sizes.touchTarget).padding(Spacing.m), Arrangement.spacedBy(Spacing.s), Alignment.CenterVertically) {
            Text(
                stringResource(R.string.home_continue, name),
                Modifier.weight(1f),
                style = ChessAssetsType.titleM,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}
