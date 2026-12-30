package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.tournament.PlayerCard
import io.github.nyavotiana23.chessassets.core.tournament.PlayerCategory
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton

private val juniorAges = 8..20 step 2

@Composable
fun StandingsTab(state: DetailUiState, onAction: (DetailAction) -> Unit) {
    val tournament = state.tournament ?: return
    val resources = LocalResources.current
    var card by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (tournament.rounds.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.t_after_round), Modifier.padding(top = Spacing.s), style = ChessAssetsType.label)
                for (round in 1..tournament.rounds.size) {
                    FilterChip(
                        state.standingsRound == round,
                        { onAction(DetailAction.SelectStandingsRound(round)) },
                        { Text("$round") },
                    )
                }
            }
        }
        CategoryChips(tournament, state.category, onAction)
        if (state.standings.isEmpty()) {
            EmptyState(stringResource(if (tournament.players.isEmpty()) R.string.t_no_players else R.string.t_no_standings))
        } else {
            DataTable(
                resources.standingsTable(tournament, state.standings),
                Modifier.weight(1f),
                onRowClick = { card = state.standings[it].player.id.value },
            )
        }
    }
    card?.let { id ->
        val player = tournament.players.keys.find { it.value == id }
        if (player != null) {
            PlayerCardSheet(StandingsCalculator().playerCard(tournament, player, state.standingsRound)) { card = null }
        }
    }
}

@Composable
private fun CategoryChips(tournament: TournamentState, selected: PlayerCategory?, onAction: (DetailAction) -> Unit) {
    var bracket by rememberSaveable { mutableStateOf(false) }
    var clubs by rememberSaveable { mutableStateOf(false) }
    val clubNames = tournament.players.values.mapNotNull { it.club?.trim()?.takeIf(String::isNotEmpty) }.distinct().sorted()

    @Composable
    fun Chip(label: String, on: Boolean, onClick: () -> Unit) = FilterChip(on, onClick, { Text(label) })

    fun select(category: PlayerCategory?) = onAction(DetailAction.SelectCategory(category))

    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        Chip(stringResource(R.string.t_all), selected == null) { select(null) }
        Chip(stringResource(R.string.t_women), selected == PlayerCategory.Women) { select(PlayerCategory.Women) }
        juniorAges.forEach {
            Chip(stringResource(R.string.t_junior, it), selected == PlayerCategory.Junior(it)) { select(PlayerCategory.Junior(it)) }
        }
        Chip(stringResource(R.string.t_unrated), selected == PlayerCategory.Unrated) { select(PlayerCategory.Unrated) }
        val rating = selected as? PlayerCategory.RatingBracket
        Chip(
            rating?.let { stringResource(R.string.t_bracket_label, it.min, it.max) } ?: stringResource(R.string.t_bracket_filter),
            rating != null,
        ) { bracket = true }
        if (clubNames.isNotEmpty()) {
            val club = selected as? PlayerCategory.Club
            Chip(club?.name ?: stringResource(R.string.t_club_filter), club != null) { clubs = true }
        }
    }
    if (bracket) {
        BracketDialog({
            bracket = false
            select(it)
        }, { bracket = false })
    }
    if (clubs) {
        ChoiceDialog(
            stringResource(R.string.t_club_filter),
            clubNames,
            label = { it },
            onPick = {
                clubs = false
                select(PlayerCategory.Club(it))
            },
            onDismiss = { clubs = false },
        )
    }
}

private const val MAX_RATING = 4000

@Composable
private fun BracketDialog(onPick: (PlayerCategory.RatingBracket) -> Unit, onDismiss: () -> Unit) {
    var min by rememberSaveable { mutableStateOf("") }
    var max by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.t_bracket_filter)) },
        text = {
            Column {
                val number = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(
                    min,
                    { min = it },
                    label = { Text(stringResource(R.string.t_min)) },
                    keyboardOptions = number,
                    singleLine = true,
                )
                OutlinedTextField(
                    max,
                    { max = it },
                    label = { Text(stringResource(R.string.t_max)) },
                    keyboardOptions = number,
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(stringResource(R.string.action_ok), {
                onPick(PlayerCategory.RatingBracket(min.toIntOrNull() ?: 0, max.toIntOrNull() ?: MAX_RATING))
            })
        },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

/** All games of one player (PRD F2.28). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerCardSheet(card: PlayerCard, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(Spacing.m),
            Arrangement.spacedBy(Spacing.xs),
        ) {
            val player = card.player
            Text(player.titledName, style = ChessAssetsType.titleM)
            val rating = player.rating?.toString() ?: stringResource(R.string.t_unrated)
            Text("$rating · ${stringResource(R.string.t_card_rank, card.startingRank)}", style = ChessAssetsType.bodyS)
            card.performanceRating?.let { Text(stringResource(R.string.t_card_perf, it.toString()), style = ChessAssetsType.bodyS) }
            card.lines.forEach { line ->
                HorizontalDivider()
                val opponent = line.opponent?.titledName ?: stringResource(line.kind.title)
                val colour = line.color?.let {
                    stringResource(if (it == Side.WHITE) R.string.t_white else R.string.t_black)
                } ?: "–"
                val kind = if (line.opponent != null) "${stringResource(line.kind.title)} " else ""
                val result = kind + line.points.display()
                Text(
                    stringResource(R.string.t_card_line, line.round, opponent, "$colour, $result", line.runningScore.display()),
                    style = ChessAssetsType.body,
                )
            }
        }
    }
}
