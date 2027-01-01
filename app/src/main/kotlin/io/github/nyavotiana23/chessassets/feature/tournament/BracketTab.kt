package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.KnockoutMatch
import io.github.nyavotiana23.chessassets.core.tournament.TiebreakStage
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.history
import io.github.nyavotiana23.chessassets.core.tournament.knockoutNextGame
import io.github.nyavotiana23.chessassets.core.tournament.knockoutStage
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ResultPicker
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import io.github.nyavotiana23.chessassets.ui.designsystem.notation

private const val MIN_ZOOM = 0.6f
private const val MAX_ZOOM = 2f
private const val ZOOM_STEP = 0.2f
private const val MIN_PLAYERS = 2

/** The tree of matches, one column per round (PRD F2.39). */
@Composable
fun BracketTab(state: DetailUiState, onAction: (DetailAction) -> Unit, onClock: OpenClock) {
    val tournament = state.tournament ?: return
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    val matches = tournament.knockoutMatches
    val transform = rememberTransformableState { change, _, _ -> zoom = (zoom * change).coerceIn(MIN_ZOOM, MAX_ZOOM) }

    Column(Modifier.fillMaxSize()) {
        if (matches.isEmpty()) {
            EmptyState(stringResource(R.string.t_ko_not_started), Modifier.weight(1f))
            if (state.readOnly) return@Column
            val enough = tournament.players.size >= MIN_PLAYERS
            if (!enough) Text(stringResource(R.string.t_need_players, MIN_PLAYERS), Modifier.padding(horizontal = Spacing.m))
            PrimaryButton(
                stringResource(R.string.t_start),
                { onAction(DetailAction.Execute(TournamentCommand.Start)) },
                Modifier.fillMaxWidth().padding(Spacing.m),
                enough && !state.busy,
            )
            return@Column
        }
        Row {
            IconButton({ zoom = (zoom - ZOOM_STEP).coerceAtLeast(MIN_ZOOM) }) {
                Icon(Icons.Rounded.ZoomOut, stringResource(R.string.t_zoom_out))
            }
            IconButton({ zoom = (zoom + ZOOM_STEP).coerceAtMost(MAX_ZOOM) }) {
                Icon(Icons.Rounded.ZoomIn, stringResource(R.string.t_zoom_in))
            }
        }
        val density = LocalDensity.current
        // Zooming scales the density, so the layout grows and both scrolls keep working.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .transformable(transform, canPan = { false })
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState()),
        ) {
            CompositionLocalProvider(LocalDensity provides Density(density.density * zoom, density.fontScale)) {
                Bracket(tournament, onOpen = { open = it })
            }
        }
        val decided = matches.all { it.winner != null }
        if (!state.readOnly && decided && tournament.status == TournamentStatus.RUNNING) {
            PrimaryButton(stringResource(R.string.t_finish), { confirmFinish = true }, Modifier.fillMaxWidth().padding(Spacing.m))
        }
        if (!state.readOnly && tournament.status == TournamentStatus.RUNNING && matches.all { it.games.isEmpty() }) {
            TextButton(
                stringResource(R.string.t_unpair),
                { onAction(DetailAction.Execute(TournamentCommand.UnpairLastRound)) },
                Modifier.fillMaxWidth(),
            )
        }
    }
    matches.find { it.id == open }?.let { match ->
        MatchSheet(state, tournament, match, onAction, onClock, onDismiss = { open = null })
    }
    FinishDialog(confirmFinish, onAction) { confirmFinish = false }
}

@Composable
private fun roundName(round: Int, last: Int): String = when (round) {
    last -> stringResource(R.string.t_final)
    last - 1 -> stringResource(R.string.t_semi)
    else -> stringResource(R.string.t_ko_round, round)
}

/** Half points of [player] in the games of [match]. */
private fun matchScore(state: TournamentState, match: KnockoutMatch, player: PlayerId): Score {
    val history = state.copy(rounds = emptyList(), knockoutMatches = listOf(match)).history()
    return Score(history[player].orEmpty().sumOf { it.points.halfPoints })
}

@Composable
private fun Bracket(state: TournamentState, onOpen: (String) -> Unit) {
    val matches = state.knockoutMatches
    val last = matches.maxOf { it.round }
    Row(Modifier.padding(Spacing.m), Arrangement.spacedBy(Spacing.m)) {
        for (round in 1..last) {
            Column(Modifier.width(220.dp), Arrangement.spacedBy(Spacing.s)) {
                Text(roundName(round, last), style = ChessAssetsType.titleM)
                matches.filter { it.round == round }.sortedBy { it.slot }.forEach { match ->
                    if (match.thirdPlace) Text(stringResource(R.string.t_third), style = ChessAssetsType.label)
                    MatchCard(state, match) { onOpen(match.id) }
                }
            }
        }
    }
}

@Composable
private fun MatchCard(state: TournamentState, match: KnockoutMatch, onClick: () -> Unit) {
    val bye = match.round == 1 && match.playerB == null

    @Composable
    fun PlayerLine(id: PlayerId?) {
        val name = id?.let { state.players[it]?.fullName }
            ?: stringResource(if (bye) R.string.t_ko_bye else R.string.t_ko_tbd)
        val won = id != null && id == match.winner
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.xs)) {
            Text(
                if (won) "✓ $name" else name,
                Modifier.weight(1f),
                style = ChessAssetsType.bodyS,
                fontWeight = if (won) FontWeight.SemiBold else null,
            )
            if (id != null && match.games.isNotEmpty()) {
                Text(matchScore(state, match, id).display(), style = ChessAssetsType.bodyS)
            }
        }
    }

    Card(onClick, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface)) {
        Column(Modifier.padding(Spacing.s), Arrangement.spacedBy(Spacing.xxs)) {
            PlayerLine(match.playerA)
            PlayerLine(match.playerB)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchSheet(
    ui: DetailUiState,
    state: TournamentState,
    match: KnockoutMatch,
    onAction: (DetailAction) -> Unit,
    onClock: OpenClock,
    onDismiss: () -> Unit,
) {
    val settings = state.config.knockout
    val resources = LocalResources.current
    var correcting by rememberSaveable { mutableStateOf<Int?>(null) }
    val next = knockoutNextGame(match, settings, state.initialColor)
    val running = state.status != TournamentStatus.DRAFT && ui.canEnterResults

    fun name(id: PlayerId?) = id?.let { state.players[it]?.fullName }.orEmpty()

    fun stageName(stage: Int) = if (stage == 0) {
        resources.getString(R.string.t_ko_regular)
    } else {
        resources.getString(R.string.t_ko_tiebreak, stage)
    }

    fun record(index: Int, result: GameResult) {
        onAction(DetailAction.RecordResult(GameSlot(match.round, index, match.id), result))
        correcting = null
    }

    ModalBottomSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(Spacing.m),
            Arrangement.spacedBy(Spacing.xs),
        ) {
            Text("${name(match.playerA)} – ${name(match.playerB)}", style = ChessAssetsType.titleM)
            match.games.forEach { game ->
                TextButton(
                    "${resources.getString(R.string.t_ko_game, game.index + 1)} · ${stageName(game.stage)} · " +
                        "${name(game.white)} ${game.result?.notation.orEmpty()} ${name(game.black)}",
                    { if (ui.canEnterResults) correcting = game.index },
                    Modifier.fillMaxWidth(),
                )
                if (correcting == game.index) ResultPicker({ record(game.index, it) })
            }
            match.winner?.let { Text(stringResource(R.string.t_ko_winner, name(it)), style = ChessAssetsType.titleM) }
            if (next != null && running) {
                val stage = knockoutStage(settings, match.round, next.stage)
                val regular = next.stage == 0
                val clockName = if (regular) {
                    state.config.timeControlName ?: resources.getString(R.string.t_time_none)
                } else {
                    resources.stageLabel(stage)
                }
                Text(
                    stringResource(R.string.t_ko_next, next.index + 1, stageName(next.stage), clockName),
                    style = ChessAssetsType.body,
                )
                val white = stringResource(R.string.label_value, stringResource(R.string.t_white), name(next.white))
                val black = stringResource(R.string.label_value, stringResource(R.string.t_black), name(next.black))
                Text("$white · $black")
                if (stage is TiebreakStage.Armageddon) Text(resources.stageLabel(stage), style = ChessAssetsType.bodyS)
                if (ui.awaitingHost(GameSlot(match.round, next.index, match.id))) {
                    Text(stringResource(R.string.t_awaiting_host), color = ChessAssetsTheme.colors.warning, style = ChessAssetsType.label)
                }
                ResultPicker({ record(next.index, it) })
                SecondaryButton(stringResource(R.string.t_start_clock), {
                    onDismiss()
                    val json = if (regular) state.config.timeControlJson else timeControlJson(stage.timeControl())
                    // A guest has no right to write: the clock runs alone, and the result is sent from here.
                    onClock(json, ClockPairing(state.id.value, null, next.index, match.id).takeUnless { ui.readOnly })
                }, Modifier.fillMaxWidth())
            }
        }
    }
}
