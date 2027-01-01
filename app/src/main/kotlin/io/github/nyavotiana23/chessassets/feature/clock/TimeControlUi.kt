package io.github.nyavotiana23.chessassets.feature.clock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlCategory
import io.github.nyavotiana23.chessassets.core.clock.TimeControlPresets
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.InputField
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.StepperField
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton

private fun TimeControlCategory.label(): Int = when (this) {
    TimeControlCategory.BULLET -> R.string.clock_category_bullet
    TimeControlCategory.BLITZ -> R.string.clock_category_blitz
    TimeControlCategory.RAPID -> R.string.clock_category_rapid
    TimeControlCategory.CLASSICAL -> R.string.clock_category_classical
}

/** The preset chips, by category (PRD F1.1). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetChips(selected: TimeControl?, onSelect: (TimeControl) -> Unit) {
    TimeControlCategory.entries.forEach { category ->
        SectionHeader(stringResource(category.label()))
        FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
            TimeControlPresets.all.filter { it.category == category }.forEach { preset ->
                FilterChip(
                    selected = selected == preset.control,
                    onClick = { onSelect(preset.control) },
                    label = { Text(preset.name) },
                )
            }
        }
    }
}

/** The clock of a game: none, a saved or preset time control, or a custom one built on another screen ([onCustom]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameClockPicker(selected: TimeControl?, saved: List<SavedTimeControl>, onSelect: (TimeControl?) -> Unit, onCustom: () -> Unit) {
    SectionHeader(stringResource(R.string.play_clock))
    FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        FilterChip(selected == null, { onSelect(null) }, { Text(stringResource(R.string.play_no_clock)) })
        saved.forEach { entry ->
            FilterChip(selected == entry.control, { onSelect(entry.control) }, { Text(entry.control.name) })
        }
        FilterChip(false, onCustom, { Text(stringResource(R.string.clock_custom)) })
    }
    PresetChips(selected, onSelect)
    // A chip shows any other choice.
    val hasChip = saved.any { it.control == selected } || TimeControlPresets.all.any { it.control == selected }
    if (selected != null && !hasChip) {
        Text(stringResource(R.string.play_selected_clock, selected.name), Modifier.padding(Spacing.m), style = ChessAssetsType.titleM)
    }
}

/** The builder as a screen of its own; [onUse] receives the finished time control. */
@Composable
fun TimeControlBuilderScreen(builder: BuilderState, onChange: (BuilderState) -> Unit, onClose: () -> Unit, onUse: (TimeControl) -> Unit) {
    BackHandler(onBack = onClose)
    ScreenScaffold(stringResource(R.string.clock_custom), onClose) {
        TimeControlBuilder(builder, onChange, { onUse(builder.toControl()) }, onSave = null)
    }
}

@Composable
fun TimeControlPicker(
    saved: List<SavedTimeControl>,
    current: TimeControl?,
    onAction: (ClockAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleting by remember { mutableStateOf<SavedTimeControl?>(null) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.l)) {
        PresetChips(current) { onAction(ClockAction.Select(it)) }
        SectionHeader(stringResource(R.string.clock_saved))
        if (saved.isEmpty()) {
            Text(
                stringResource(R.string.clock_saved_empty),
                Modifier.padding(horizontal = Spacing.m),
                ChessAssetsTheme.colors.textMuted,
                style = ChessAssetsType.bodyS,
            )
        }
        saved.forEachIndexed { index, entry ->
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
                TextButton(entry.control.name, { onAction(ClockAction.Select(entry.control)) }, Modifier.weight(1f))
                SmallAction(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.clock_move_up), index > 0) {
                    onAction(ClockAction.MoveSaved(entry.id, -1))
                }
                SmallAction(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.clock_move_down), index < saved.lastIndex) {
                    onAction(ClockAction.MoveSaved(entry.id, 1))
                }
                SmallAction(Icons.Rounded.Edit, stringResource(R.string.clock_edit)) { onAction(ClockAction.OpenBuilder(entry)) }
                SmallAction(Icons.Rounded.Delete, stringResource(R.string.action_delete)) { deleting = entry }
            }
        }
        PrimaryButton(
            stringResource(R.string.clock_custom),
            { onAction(ClockAction.OpenBuilder()) },
            Modifier.fillMaxWidth().padding(Spacing.m),
        )
    }
    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.clock_delete_title, entry.control.name)) },
            confirmButton = {
                TextButton(stringResource(R.string.action_delete), {
                    onAction(ClockAction.Delete(entry.id))
                    deleting = null
                })
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { deleting = null }) },
        )
    }
}

@Composable
private fun SmallAction(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) { Icon(icon, description) }
}

/** The builder form; [onSave] is null when the screen cannot save. */
@Composable
fun TimeControlBuilder(
    state: BuilderState,
    onChange: (BuilderState) -> Unit,
    onUse: () -> Unit,
    onSave: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(Spacing.m), Arrangement.spacedBy(Spacing.s)) {
        InputField(state.name, { onChange(state.copy(name = it.take(MAX_NAME))) }, stringResource(R.string.clock_name))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(R.string.clock_asymmetric), Modifier.weight(1f))
            Switch(state.asymmetric, { on -> onChange(state.copy(asymmetric = on, black = if (on) state.white else state.black)) })
        }
        if (state.asymmetric) SectionHeader(stringResource(R.string.clock_white), inset = 0.dp)
        Periods(state.white) { onChange(state.copy(white = it)) }
        if (state.asymmetric) {
            SectionHeader(stringResource(R.string.clock_black), inset = 0.dp)
            Periods(state.black) { onChange(state.copy(black = it)) }
        }
        state.error?.let {
            val message = when (it) {
                BuilderError.NO_TIME -> R.string.clock_error_no_time
                BuilderError.REST_NOT_LAST -> R.string.clock_error_rest_not_last
            }
            Text(stringResource(message), color = ChessAssetsTheme.colors.danger)
        }
        PrimaryButton(stringResource(R.string.clock_use), onUse, Modifier.fillMaxWidth(), state.error == null)
        if (onSave != null) {
            SecondaryButton(stringResource(R.string.action_save), onSave, Modifier.fillMaxWidth(), state.error == null)
        }
    }
}

private const val MAX_NAME = 40
private const val MAX_MOVES = 200
private const val MAX_BONUS = 600

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Periods(periods: List<PeriodDraft>, onChange: (List<PeriodDraft>) -> Unit) {
    val rest = stringResource(R.string.clock_rest_of_game)
    periods.forEachIndexed { index, period ->
        val set = { changed: PeriodDraft -> onChange(periods.toMutableList().also { it[index] = changed }) }
        Text(stringResource(R.string.clock_period, index + 1), style = ChessAssetsType.titleM)
        Labelled(R.string.clock_moves) {
            StepperField(period.moves, { set(period.copy(moves = it)) }, range = 0..MAX_MOVES, format = { if (it == 0) rest else "$it" })
        }
        Labelled(R.string.clock_hours) { StepperField(period.hours, { set(period.copy(hours = it)) }, range = 0..23) }
        Labelled(R.string.clock_minutes) { StepperField(period.minutes, { set(period.copy(minutes = it)) }, range = 0..59) }
        Labelled(R.string.clock_seconds) { StepperField(period.seconds, { set(period.copy(seconds = it)) }, range = 0..59) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            ModeKind.entries.forEach { kind ->
                FilterChip(period.kind == kind, { set(period.copy(kind = kind)) }, { Text(stringResource(kind.label())) })
            }
        }
        if (period.hasBonus) {
            Labelled(R.string.clock_bonus_seconds) {
                StepperField(period.bonus, { set(period.copy(bonus = it)) }, range = 0..MAX_BONUS)
            }
        }
        if (periods.size > 1) {
            TextButton(stringResource(R.string.clock_remove_period), { onChange(periods.filterIndexed { i, _ -> i != index }) })
        }
    }
    TextButton(stringResource(R.string.clock_add_period), {
        // The previous last period needs a move count for the new one to be reached.
        val last = periods.last()
        val closed = if (last.moves == 0) last.copy(moves = 40) else last
        onChange(periods.dropLast(1) + closed + last.copy(moves = 0))
    })
}

private fun ModeKind.label(): Int = when (this) {
    ModeKind.SUDDEN_DEATH -> R.string.clock_mode_none
    ModeKind.FISCHER -> R.string.clock_mode_fischer
    ModeKind.BRONSTEIN -> R.string.clock_mode_bronstein
    ModeKind.DELAY -> R.string.clock_mode_delay
    ModeKind.HOURGLASS -> R.string.clock_mode_hourglass
}

@Composable
private fun Labelled(label: Int, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        content()
    }
}
