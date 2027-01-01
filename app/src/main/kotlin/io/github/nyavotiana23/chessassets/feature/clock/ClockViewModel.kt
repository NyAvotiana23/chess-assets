package io.github.nyavotiana23.chessassets.feature.clock

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.clock.ChessClock
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.CommandResult
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

enum class ClockView { PICKER, BUILDER, CLOCK }

data class ClockUiState(
    val view: ClockView = ClockView.PICKER,
    val control: TimeControl? = null,
    val clock: ClockState? = null,
    val saved: List<SavedTimeControl> = emptyList(),
    val builder: BuilderState = BuilderState(),
    val settings: AppSettings = AppSettings(),
    /** Opened from a tournament pairing: the result is recorded there. */
    val tournament: Boolean = false,
    val editing: Side? = null,
    val confirmReset: Boolean = false,
    val pickingResult: Boolean = false,
    /** Set after a forfeit: offer to withdraw these players (PRD F2.21). */
    val absent: List<Player> = emptyList(),
)

sealed interface ClockAction {
    data class Select(val control: TimeControl) : ClockAction

    data object ShowPicker : ClockAction

    data object ClosePicker : ClockAction

    /** A null [saved] starts a new time control. */
    data class OpenBuilder(val saved: SavedTimeControl? = null) : ClockAction

    data class ChangeBuilder(val builder: BuilderState) : ClockAction

    data object SaveBuilder : ClockAction

    data object UseBuilder : ClockAction

    data class Delete(val id: String) : ClockAction

    data class MoveSaved(val id: String, val offset: Int) : ClockAction

    /** A tap on [side]'s half. */
    data class Press(val side: Side) : ClockAction

    data object Tick : ClockAction

    data object PauseResume : ClockAction

    data object Background : ClockAction

    data object AskReset : ClockAction

    data object Reset : ClockAction

    data object Swap : ClockAction

    data object ToggleSound : ClockAction

    data class Edit(val side: Side) : ClockAction

    data class Adjust(val side: Side, val remaining: Duration, val moves: Int) : ClockAction

    /** Tournament games: stop the clock and record a result. */
    data object Stop : ClockAction

    data class Record(val result: GameResult) : ClockAction

    /** The answer to the withdrawal question. */
    data class Withdraw(val withdraw: Boolean) : ClockAction

    data object Dismiss : ClockAction
}

sealed interface ClockEffect {
    data class Feedback(val event: FeedbackEvent) : ClockEffect

    data class Message(@param:StringRes val text: Int) : ClockEffect

    data object Close : ClockEffect
}

private const val STANDALONE = "standalone"

@HiltViewModel
class ClockViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val settingsRepository: SettingsRepository,
    private val timeControls: TimeControlRepository,
    private val time: TimeSource,
    private val store: ClockStore,
    private val tournaments: TournamentService,
) : ViewModel() {
    private val tournamentId: String? = savedStateHandle["tournamentId"]
    private val round: Int? = savedStateHandle["round"]
    private val board: Int? = savedStateHandle["board"]
    private val matchId: String? = savedStateHandle["matchId"]
    private val paired = tournamentId != null && board != null && (round != null || matchId != null)
    private val key = if (paired) "$tournamentId:${matchId ?: round}:$board" else STANDALONE

    private var chessClock: ChessClock? = null

    private val mutableState = MutableStateFlow(ClockUiState(tournament = paired))
    val state = mutableState.asStateFlow()

    private val effectChannel = Channel<ClockEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    init {
        val requested = savedStateHandle.get<String>("timeControlJson")?.let { decode<TimeControl>(it) }
        val saved = store.load(key)?.let { decode<ClockSave>(it) }
        when {
            saved != null && (requested == null || requested == saved.control) -> load(saved.control, saved.state)
            requested != null -> load(requested, null)
        }
        viewModelScope.launch { timeControls.observe().collect { list -> mutableState.update { it.copy(saved = list) } } }
        viewModelScope.launch { settingsRepository.settings.collect { s -> mutableState.update { it.copy(settings = s) } } }
    }

    fun onAction(action: ClockAction) {
        when (action) {
            is ClockAction.Select -> {
                load(action.control, null)
                persist()
            }
            ClockAction.ShowPicker -> {
                mutate { it.pause() }
                mutableState.update { it.copy(view = ClockView.PICKER) }
            }
            ClockAction.ClosePicker -> if (chessClock == null) {
                send(ClockEffect.Close)
            } else {
                mutableState.update { it.copy(view = ClockView.CLOCK) }
            }
            is ClockAction.OpenBuilder -> mutableState.update {
                val builder = action.saved?.let { s -> BuilderState.from(s.control, s.id) } ?: BuilderState()
                it.copy(view = ClockView.BUILDER, builder = builder)
            }
            is ClockAction.ChangeBuilder -> mutableState.update { it.copy(builder = action.builder) }
            ClockAction.SaveBuilder -> saveBuilder()
            ClockAction.UseBuilder -> {
                val builder = state.value.builder
                if (builder.error == null) onAction(ClockAction.Select(builder.toControl()))
            }
            is ClockAction.Delete -> viewModelScope.launch { timeControls.delete(action.id) }
            is ClockAction.MoveSaved -> moveSaved(action.id, action.offset)
            is ClockAction.Press -> press(action.side)
            ClockAction.Tick -> tick()
            ClockAction.PauseResume -> mutate { if (it.state.value.running) it.pause() else it.resume() }
            ClockAction.Background -> mutate { it.pause() }
            ClockAction.AskReset -> {
                mutate { it.pause() }
                mutableState.update { it.copy(confirmReset = true) }
            }
            ClockAction.Reset -> {
                mutableState.update { it.copy(confirmReset = false) }
                mutate { it.reset() }
            }
            ClockAction.Swap -> mutate { it.swapSides() }
            ClockAction.ToggleSound -> viewModelScope.launch {
                settingsRepository.update { it.copy(sound = it.sound.copy(clock = !it.sound.clock)) }
            }
            is ClockAction.Edit -> mutableState.update { it.copy(editing = action.side) }
            is ClockAction.Adjust -> {
                mutableState.update { it.copy(editing = null) }
                mutate { it.adjust(action.side, action.remaining, action.moves) }
            }
            ClockAction.Stop -> {
                mutate { it.pause() }
                mutableState.update { it.copy(pickingResult = true) }
            }
            is ClockAction.Record -> record(action.result)
            is ClockAction.Withdraw -> answerWithdrawal(action.withdraw)
            ClockAction.Dismiss -> mutableState.update { it.copy(editing = null, confirmReset = false, pickingResult = false) }
        }
    }

    private fun load(control: TimeControl, restored: ClockState?) {
        val clock = ChessClock(control, time, restored)
        chessClock = clock
        mutableState.update { it.copy(view = ClockView.CLOCK, control = control, clock = clock.state.value) }
    }

    private fun mutate(change: (ChessClock) -> Unit) {
        val clock = chessClock ?: return
        tick()
        change(clock)
        mutableState.update { it.copy(clock = clock.state.value) }
        persist()
    }

    private fun press(side: Side) {
        val clock = chessClock ?: return
        tick()
        val before = clock.state.value
        // While paused or flagged a half opens the arbiter's correction (PRD F1.7).
        if (before.paused || before.flagged != null) {
            onAction(ClockAction.Edit(side))
            return
        }
        clock.press(side)
        val after = clock.state.value
        if (after.active != before.active) send(ClockEffect.Feedback(FeedbackEvent.CLOCK_PRESS))
        mutableState.update { it.copy(clock = after) }
        persist()
    }

    private fun tick() {
        val clock = chessClock ?: return
        val before = state.value.clock ?: return
        val after = clock.refresh()
        val side = after.active
        mutableState.update { it.copy(clock = after) }
        if (after.flagged != null && before.flagged == null) {
            send(ClockEffect.Feedback(FeedbackEvent.FLAG))
            if (paired) mutableState.update { it.copy(pickingResult = true) }
            persist()
        } else if (side != null && after.running) {
            val threshold = state.value.settings.clock.lowTimeThresholdMs.milliseconds
            if (!before.isLowTime(side, threshold) && after.isLowTime(side, threshold)) {
                send(ClockEffect.Feedback(FeedbackEvent.LOW_TIME))
            }
        }
    }

    private fun persist() {
        val control = state.value.control ?: return
        val clock = chessClock ?: return
        store.save(key, Json.encodeToString(ClockSave(control, clock.state.value)))
    }

    private fun saveBuilder() {
        val builder = state.value.builder
        if (builder.error != null) return
        val existing = state.value.saved.firstOrNull { it.id == builder.editingId }
        val entry = SavedTimeControl(
            id = existing?.id ?: UUID.randomUUID().toString(),
            control = builder.toControl(),
            order = existing?.order ?: ((state.value.saved.maxOfOrNull { it.order } ?: -1) + 1),
        )
        viewModelScope.launch {
            timeControls.save(entry)
            mutableState.update { it.copy(view = ClockView.PICKER) }
        }
    }

    private fun moveSaved(id: String, offset: Int) {
        val ids = state.value.saved.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + offset
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { timeControls.reorder(ids) }
    }

    private fun record(result: GameResult) {
        val id = tournamentId ?: return
        val boardNumber = board ?: return
        val command = if (matchId != null) {
            TournamentCommand.RecordKnockoutGame(matchId, boardNumber, result)
        } else {
            TournamentCommand.RecordResult(round ?: return, boardNumber, result)
        }
        mutableState.update { it.copy(pickingResult = false) }
        viewModelScope.launch {
            val outcome = runCatching {
                tournaments.execute(TournamentId(id), command)
            }
            outcome.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val success = outcome.getOrNull() as? CommandResult.Success
            if (success != null) {
                store.save(key, null)
                val absent = success.suggestWithdrawal.mapNotNull { success.state.players[it] }
                if (absent.isEmpty()) send(ClockEffect.Close) else mutableState.update { it.copy(absent = absent) }
            } else {
                send(ClockEffect.Message(R.string.clock_record_failed))
            }
        }
    }

    private fun answerWithdrawal(withdraw: Boolean) {
        val id = tournamentId ?: return
        val players = state.value.absent
        val fromRound = (round ?: return) + 1
        mutableState.update { it.copy(absent = emptyList()) }
        viewModelScope.launch {
            if (withdraw) players.forEach { tournaments.execute(TournamentId(id), TournamentCommand.Withdraw(it.id, fromRound)) }
            send(ClockEffect.Close)
        }
    }

    private fun send(effect: ClockEffect) {
        effectChannel.trySend(effect)
    }

    private inline fun <reified T> decode(json: String): T? = runCatching { Json.decodeFromString<T>(json) }.getOrNull()
}
