package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlPresets
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Scoring
import io.github.nyavotiana23.chessassets.core.tournament.ColorChoice
import io.github.nyavotiana23.chessassets.core.tournament.KnockoutSettings
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TiebreakCode
import io.github.nyavotiana23.chessassets.core.tournament.TiebreakStage
import io.github.nyavotiana23.chessassets.core.tournament.TournamentConfig
import io.github.nyavotiana23.chessassets.core.tournament.suggestedSwissRounds
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.InfoSheet
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.StepperField
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val MAX_ROUNDS = 30
private const val MAX_PLAYERS = 1000

@Composable
fun WizardRoute(viewModel: WizardViewModel, onClose: () -> Unit, onCreated: (String) -> Unit, onManual: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.effects.collect {
            when (it) {
                WizardEffect.Close -> onClose()
                is WizardEffect.Created -> onCreated(it.id)
                is WizardEffect.Failed -> snackbar.showSnackbar(resources.errorMessage(it.error))
            }
        }
    }
    BackHandler { viewModel.onAction(WizardAction.Back) }
    WizardScreen(state, viewModel::onAction, onClose, onManual, snackbar)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WizardScreen(
    state: WizardUiState,
    onAction: (WizardAction) -> Unit,
    onClose: () -> Unit,
    onManual: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val step = state.step
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (state.editing) R.string.t_edit_title else R.string.t_new),
                        style = ChessAssetsType.titleL,
                    )
                },
                navigationIcon = { IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = Spacing.m)) {
            Text(
                stringResource(R.string.t_step, step.ordinal + 1, WizardStep.entries.size),
                style = ChessAssetsType.label,
                color = ChessAssetsTheme.colors.textMuted,
            )
            LinearProgressIndicator(
                progress = { (step.ordinal + 1f) / WizardStep.entries.size },
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
            )
            SectionHeader(stringResource(step.title))
            val change = { config: TournamentConfig -> onAction(WizardAction.Update(config)) }
            if (step == WizardStep.TIEBREAKS) {
                TiebreakStep(state.config, change, Modifier.weight(1f))
            } else {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    when (step) {
                        WizardStep.GENERAL -> GeneralStep(state.config, change)
                        WizardStep.SYSTEM -> SystemStep(state, change, onManual)
                        WizardStep.ROUNDS -> RoundsStep(state, change)
                        WizardStep.TIME -> TimeStep(state, change)
                        WizardStep.SCORING -> ScoringStep(state, change)
                        WizardStep.OPTIONS -> OptionsStep(state, change)
                        WizardStep.SUMMARY -> SummaryStep(state.config)
                        WizardStep.TIEBREAKS -> Unit
                    }
                }
            }
            state.error?.let { Text(stringResource(it), color = ChessAssetsTheme.colors.danger, style = ChessAssetsType.bodyS) }
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), Arrangement.SpaceBetween) {
                SecondaryButton(stringResource(R.string.action_back), { onAction(WizardAction.Back) })
                if (step == WizardStep.SUMMARY || state.editing) {
                    if (step != WizardStep.SUMMARY) {
                        SecondaryButton(stringResource(R.string.t_next), { onAction(WizardAction.Next) }, enabled = state.error == null)
                    }
                    PrimaryButton(
                        stringResource(if (state.editing) R.string.action_save else R.string.t_create),
                        { onAction(WizardAction.Submit) },
                        enabled = state.error == null && !state.saving,
                    )
                } else {
                    PrimaryButton(stringResource(R.string.t_next), { onAction(WizardAction.Next) }, enabled = state.error == null)
                }
            }
        }
    }
}

@Composable
private fun LockedNote(locked: Boolean) {
    if (locked) Text(stringResource(R.string.t_locked), style = ChessAssetsType.bodyS, color = ChessAssetsTheme.colors.warning)
}

@Composable
private fun TextInput(value: String, label: Int, onChange: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it)
        },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateInput(value: String?, label: Int, onChange: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SecondaryButton(
            "${stringResource(label)}${value?.let { ": $it" }.orEmpty()}",
            { open = true },
            Modifier.weight(1f),
        )
        if (value != null) {
            IconButton({ onChange(null) }) { Icon(Icons.Rounded.Close, stringResource(R.string.t_date_clear)) }
        }
    }
    if (open) {
        val millis = value?.let { runCatching { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull() }
        val picker = rememberDatePickerState(initialSelectedDateMillis = millis)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(stringResource(R.string.action_ok), {
                    open = false
                    picker.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                })
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { open = false }) },
        ) { DatePicker(picker) }
    }
}

@Composable
private fun GeneralStep(config: TournamentConfig, onChange: (TournamentConfig) -> Unit) {
    TextInput(config.name, R.string.t_name) { onChange(config.copy(name = it)) }
    TextInput(config.location.orEmpty(), R.string.t_location) { onChange(config.copy(location = it.ifBlank { null })) }
    TextInput(config.arbiter.orEmpty(), R.string.t_arbiter) { onChange(config.copy(arbiter = it.ifBlank { null })) }
    DateInput(config.startDate, R.string.t_start_date) { onChange(config.copy(startDate = it)) }
    DateInput(config.endDate, R.string.t_end_date) { onChange(config.copy(endDate = it)) }
}

@Composable
private fun RadioRow(selected: Boolean, label: String, onClick: () -> Unit, enabled: Boolean = true, onInfo: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = Sizes.touchTarget)
                .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            RadioButton(selected, onClick = null, enabled = enabled)
            Text(label, style = ChessAssetsType.body)
        }
        if (onInfo != null) {
            IconButton(onInfo) { Icon(Icons.Rounded.Info, stringResource(R.string.t_info, label)) }
        }
    }
}

@Composable
private fun SystemStep(state: WizardUiState, onChange: (TournamentConfig) -> Unit, onManual: () -> Unit) {
    var info by rememberSaveable { mutableStateOf<PairingSystemId?>(null) }
    LockedNote(state.editing)
    PairingSystemId.entries.forEach { system ->
        RadioRow(
            selected = state.config.system == system,
            label = stringResource(system.title),
            onClick = { onChange(state.config.copy(system = system)) },
            enabled = !state.editing,
            onInfo = { info = system },
        )
    }
    TextButton(stringResource(R.string.t_read_manual), onManual)
    info?.let { InfoSheet(stringResource(it.title), stringResource(it.info), { info = null }) }
}

@Composable
private fun ExpectedPlayers(config: TournamentConfig, locked: Boolean, onChange: (TournamentConfig) -> Unit) {
    // Refused by the domain once round 1 is paired.
    if (locked) return
    Text(stringResource(R.string.t_expected), style = ChessAssetsType.bodyS)
    StepperField(config.expectedPlayers ?: 0, { onChange(config.copy(expectedPlayers = it.takeIf { n -> n > 0 })) }, range = 0..MAX_PLAYERS)
}

@Composable
private fun RoundsStep(state: WizardUiState, onChange: (TournamentConfig) -> Unit) {
    val config = state.config
    if (!config.system.isSwiss) {
        Text(stringResource(R.string.t_rounds_computed), style = ChessAssetsType.body)
        return
    }
    Text(stringResource(R.string.t_rounds_count), style = ChessAssetsType.bodyS)
    StepperField(config.rounds, { onChange(config.copy(rounds = it)) }, range = 1..MAX_ROUNDS)
    ExpectedPlayers(config, state.locked, onChange)
    config.expectedPlayers?.let { players ->
        val suggested = suggestedSwissRounds(players)
        Text(stringResource(R.string.t_rounds_suggestion, players, suggested), style = ChessAssetsType.body)
        SecondaryButton(stringResource(R.string.t_use, suggested), { onChange(config.copy(rounds = suggested)) })
    }
}

@Composable
private fun TimeStep(state: WizardUiState, onChange: (TournamentConfig) -> Unit) {
    val config = state.config
    LockedNote(state.locked)
    fun choose(id: String?, control: TimeControl?) {
        onChange(
            config.copy(timeControlId = id, timeControlName = control?.name, timeControlJson = control?.let(::timeControlJson)),
        )
    }
    RadioRow(config.timeControlId == null, stringResource(R.string.t_time_none), { choose(null, null) }, !state.locked)
    if (state.savedControls.isNotEmpty()) {
        SectionHeader(stringResource(R.string.t_time_saved))
        state.savedControls.forEach {
            RadioRow(config.timeControlId == it.id, it.control.name, { choose(it.id, it.control) }, !state.locked)
        }
    }
    SectionHeader(stringResource(R.string.t_time_presets))
    TimeControlPresets.all.forEach {
        RadioRow(config.timeControlId == it.id, it.name, { choose(it.id, it.control) }, !state.locked)
    }
}

@Composable
private fun PointsRow(label: Int, value: Score, enabled: Boolean, onChange: (Score) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = ChessAssetsType.body)
        StepperField(
            value.halfPoints,
            { onChange(Score(it)) },
            range = if (enabled) 0..12 else value.halfPoints..value.halfPoints,
            format = { Score(it).display() },
        )
    }
}

@Composable
private fun ScoringStep(state: WizardUiState, onChange: (TournamentConfig) -> Unit) {
    val config = state.config
    val scoring = config.scoring
    val enabled = !state.locked
    fun set(new: Scoring) = onChange(config.copy(scoring = new))
    LockedNote(state.locked)
    val standard = Scoring()
    val football = Scoring(win = Score(6), draw = Score(2), pairingBye = Score(6), requestedBye = Score(2), forfeitWin = Score(6))
    SegmentedControl(
        listOf(standard, football),
        scoring,
        label = { if (it == standard) "1 / ½ / 0" else "3 / 1 / 0" },
        onSelect = { if (enabled) set(it) },
    )
    PointsRow(R.string.t_points_win, scoring.win, enabled) { set(scoring.copy(win = it)) }
    PointsRow(R.string.t_points_draw, scoring.draw, enabled) { set(scoring.copy(draw = it)) }
    PointsRow(R.string.t_points_loss, scoring.loss, enabled) { set(scoring.copy(loss = it)) }
    PointsRow(R.string.t_points_pab, scoring.pairingBye, enabled) { set(scoring.copy(pairingBye = it)) }
    PointsRow(R.string.t_points_req, scoring.requestedBye, enabled) { set(scoring.copy(requestedBye = it)) }
    PointsRow(R.string.t_points_forfeit, scoring.forfeitWin, enabled) { set(scoring.copy(forfeitWin = it)) }
}

private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

@Composable
private fun TiebreakStep(config: TournamentConfig, onChange: (TournamentConfig) -> Unit, modifier: Modifier = Modifier) {
    if (config.system == PairingSystemId.KNOCKOUT) {
        Text(stringResource(R.string.t_tiebreaks_ko), modifier, style = ChessAssetsType.body)
        return
    }
    var info by rememberSaveable { mutableStateOf<TiebreakCode?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val tiebreaks = config.tiebreaks
    val set = { new: List<TiebreakCode> -> onChange(config.copy(tiebreaks = new)) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = tiebreaks.indexOfFirst { it == from.key }
        val toIndex = tiebreaks.indexOfFirst { it == to.key }
        if (fromIndex >= 0 && toIndex >= 0) set(tiebreaks.moved(fromIndex, toIndex))
    }
    Column(modifier) {
        Text(stringResource(R.string.t_tiebreaks_hint), style = ChessAssetsType.bodyS)
        LazyColumn(Modifier.weight(1f), listState) {
            items(tiebreaks, key = { it }) { code ->
                val index = tiebreaks.indexOf(code)
                val name = stringResource(code.title)
                ReorderableItem(reorder, key = code) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton({}, Modifier.draggableHandle()) {
                                Icon(Icons.Rounded.DragHandle, stringResource(R.string.t_drag))
                            }
                            Text("${index + 1}. $name", Modifier.weight(1f), style = ChessAssetsType.body)
                            IconButton({ info = code }) { Icon(Icons.Rounded.Info, stringResource(R.string.t_info, name)) }
                        }
                        Row(Modifier.fillMaxWidth(), Arrangement.End) {
                            IconButton({ set(tiebreaks.moved(index, index - 1)) }, enabled = index > 0) {
                                Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.t_move_up))
                            }
                            IconButton({ set(tiebreaks.moved(index, index + 1)) }, enabled = index < tiebreaks.lastIndex) {
                                Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.t_move_down))
                            }
                            IconButton({ set(tiebreaks - code) }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.t_remove))
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
        val missing = TiebreakCode.entries - tiebreaks.toSet()
        if (missing.isNotEmpty()) SecondaryButton(stringResource(R.string.t_tiebreaks_add), { adding = true })
        if (adding) {
            ChoiceDialog(
                stringResource(R.string.t_tiebreaks_add),
                missing,
                label = { stringResource(it.title) },
                onPick = {
                    adding = false
                    set(tiebreaks + it)
                },
                onDismiss = { adding = false },
            )
        }
    }
    info?.let { InfoSheet(stringResource(it.title), stringResource(it.info), { info = null }) }
}

@Composable
private fun ColorControl(label: Int, selected: ColorChoice, enabled: Boolean, onSelect: (ColorChoice) -> Unit) {
    Text(stringResource(label), style = ChessAssetsType.bodyS)
    SegmentedControl(
        ColorChoice.entries,
        selected,
        label = {
            stringResource(
                when (it) {
                    ColorChoice.WHITE -> R.string.t_white
                    ColorChoice.BLACK -> R.string.t_black
                    ColorChoice.RANDOM -> R.string.t_random
                },
            )
        },
        onSelect = { if (enabled) onSelect(it) },
    )
}

@Composable
private fun OptionsStep(state: WizardUiState, onChange: (TournamentConfig) -> Unit) {
    val config = state.config
    val enabled = !state.locked
    LockedNote(state.locked)
    ExpectedPlayers(config, state.locked, onChange)
    if (config.system.isSwiss) {
        ColorControl(R.string.t_top_color, config.topSeedColor, enabled) { onChange(config.copy(topSeedColor = it)) }
    }
    if (config.system == PairingSystemId.SWISS_BAKU) {
        Text(stringResource(R.string.t_accelerated), style = ChessAssetsType.bodyS)
        StepperField(
            config.acceleratedRounds,
            { if (enabled) onChange(config.copy(acceleratedRounds = it)) },
            range = 1..config.rounds.coerceAtLeast(1),
        )
    }
    if (config.system == PairingSystemId.KNOCKOUT) {
        KnockoutOptions(config.knockout, config.expectedPlayers, enabled) { onChange(config.copy(knockout = it)) }
    }
}

private val matchLengths = listOf(1, 2, 4)

@Composable
private fun KnockoutOptions(settings: KnockoutSettings, expected: Int?, enabled: Boolean, onChange: (KnockoutSettings) -> Unit) {
    fun change(new: KnockoutSettings) {
        if (enabled) onChange(new)
    }
    Text(stringResource(R.string.t_games_per_match), style = ChessAssetsType.bodyS)
    SegmentedControl(matchLengths, settings.gamesPerMatch, label = { it.toString() }, onSelect = {
        change(settings.copy(gamesPerMatch = it))
    })
    // Per-round lengths; the number of rounds is only known from an expected player count.
    val rounds = maxOf(expected?.let { suggestedSwissRounds(it) - 1 } ?: 0, settings.gamesPerRound.keys.maxOrNull() ?: 0)
    for (round in 1..rounds) {
        Text(stringResource(R.string.t_games_in_round, round), style = ChessAssetsType.bodyS)
        SegmentedControl(
            listOf(0) + matchLengths,
            settings.gamesPerRound[round] ?: 0,
            label = { if (it == 0) stringResource(R.string.t_games_default) else it.toString() },
            onSelect = {
                val map = if (it == 0) settings.gamesPerRound - round else settings.gamesPerRound + (round to it)
                change(settings.copy(gamesPerRound = map))
            },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.t_third_place), Modifier.weight(1f), style = ChessAssetsType.body)
        Switch(settings.thirdPlaceMatch, { change(settings.copy(thirdPlaceMatch = it)) }, enabled = enabled)
    }
    ColorControl(R.string.t_higher_color, settings.higherSeedColor, enabled) { change(settings.copy(higherSeedColor = it)) }
    Stages(settings.tiebreakStages, enabled) { change(settings.copy(tiebreakStages = it)) }
}

@Composable
private fun Stages(stages: List<TiebreakStage>, enabled: Boolean, onChange: (List<TiebreakStage>) -> Unit) {
    val resources = LocalResources.current
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    SectionHeader(stringResource(R.string.t_stages))
    stages.forEachIndexed { index, stage ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${index + 1}. ${resources.stageLabel(stage)}",
                Modifier.weight(1f).clickable(enabled) { editing = index }.heightIn(min = Sizes.touchTarget).padding(vertical = Spacing.s),
                style = ChessAssetsType.body,
            )
            IconButton({ onChange(stages.filterIndexed { i, _ -> i != index }) }, enabled = enabled) {
                Icon(Icons.Rounded.Close, stringResource(R.string.t_remove))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SecondaryButton(stringResource(R.string.t_stage_add), { onChange(stages + TiebreakStage.Games(2, 5, 3)) }, enabled = enabled)
        SecondaryButton(stringResource(R.string.t_armageddon), { onChange(stages + TiebreakStage.Armageddon()) }, enabled = enabled)
    }
    editing?.let { index ->
        stages.getOrNull(index)?.let { stage ->
            StageDialog(stage, { new -> onChange(stages.mapIndexed { i, old -> if (i == index) new else old }) }, { editing = null })
        }
    }
}

@Composable
private fun NumberRow(label: Int, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column {
        Text(stringResource(label), style = ChessAssetsType.bodyS)
        StepperField(value, onChange, range = range)
    }
}

@Composable
private fun StageDialog(stage: TiebreakStage, onChange: (TiebreakStage) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.t_stage_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (stage) {
                    is TiebreakStage.Games -> {
                        NumberRow(R.string.t_stage_games_label, stage.games, 1..8) { onChange(stage.copy(games = it)) }
                        NumberRow(R.string.t_stage_minutes, stage.minutes, 1..180) { onChange(stage.copy(minutes = it)) }
                        NumberRow(R.string.t_stage_increment, stage.incrementSeconds, 0..60) {
                            onChange(stage.copy(incrementSeconds = it))
                        }
                    }
                    is TiebreakStage.Armageddon -> {
                        NumberRow(R.string.t_stage_white_minutes, stage.whiteMinutes, 1..60) { onChange(stage.copy(whiteMinutes = it)) }
                        NumberRow(R.string.t_stage_black_minutes, stage.blackMinutes, 1..60) { onChange(stage.copy(blackMinutes = it)) }
                        NumberRow(R.string.t_stage_increment, stage.incrementSeconds, 0..60) {
                            onChange(stage.copy(incrementSeconds = it))
                        }
                        NumberRow(R.string.t_stage_from_move, stage.incrementFromMove, 1..100) {
                            onChange(stage.copy(incrementFromMove = it))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(stringResource(R.string.action_ok), onDismiss) },
    )
}

@Composable
private fun SummaryStep(config: TournamentConfig) {
    val resources = LocalResources.current
    val lines = buildList {
        add(config.name)
        config.location?.let { add(it) }
        config.arbiter?.let { add(it) }
        listOfNotNull(config.startDate, config.endDate).takeIf { it.isNotEmpty() }?.let { add(it.joinToString(" – ")) }
        add(resources.getString(config.system.title))
        if (config.system.isSwiss) add("${resources.getString(R.string.t_rounds_count)}: ${config.rounds}")
        add(
            "${resources.getString(R.string.t_step_time)}: ${config.timeControlName ?: resources.getString(R.string.t_time_none)}",
        )
        val s = config.scoring
        add("${s.win.display()} / ${s.draw.display()} / ${s.loss.display()}")
        if (config.tiebreaks.isNotEmpty()) add(config.tiebreaks.joinToString(" · ") { it.code })
    }
    lines.forEach { Text(it, style = ChessAssetsType.body) }
}

@Preview
@Composable
private fun WizardPreview() {
    ChessAssetsTheme { WizardScreen(WizardUiState(loading = false), {}, {}, {}) }
}
