package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.foundation.layout.Arrangement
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ContinueViewModel @Inject constructor(repository: TournamentRepository) : ViewModel() {
    val last = repository.observeAll()
        .map { all -> all.filter { !it.archived && it.status != TournamentStatus.FINISHED }.maxByOrNull { it.updatedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** The "Continue" row of the home hub (DESIGN §5.1); nothing when no tournament is in progress. */
@Composable
fun ContinueTournamentRow(onOpen: (String) -> Unit, modifier: Modifier = Modifier, viewModel: ContinueViewModel = hiltViewModel()) {
    val last by viewModel.last.collectAsStateWithLifecycle()
    last?.let { ContinueCard(it, { onOpen(it.id.value) }, modifier) }
}

@Composable
private fun ContinueCard(summary: TournamentSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick, modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface)) {
        Row(
            Modifier.heightIn(min = Sizes.touchTarget).padding(Spacing.m),
            Arrangement.spacedBy(Spacing.s),
            Alignment.CenterVertically,
        ) {
            val round = if (summary.currentRound > 0) " R${summary.currentRound}" else ""
            Text(
                "${stringResource(R.string.home_continue)}: ${summary.name}$round",
                style = ChessAssetsType.titleM,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}
