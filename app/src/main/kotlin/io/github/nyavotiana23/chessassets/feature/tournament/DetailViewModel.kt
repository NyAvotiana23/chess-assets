package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.CommandResult
import io.github.nyavotiana23.chessassets.core.tournament.Csv
import io.github.nyavotiana23.chessassets.core.tournament.DomainError
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.PairingWarning
import io.github.nyavotiana23.chessassets.core.tournament.PlayerCategory
import io.github.nyavotiana23.chessassets.core.tournament.Standing
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TrfReader
import io.github.nyavotiana23.chessassets.core.tournament.isPaired
import io.github.nyavotiana23.chessassets.core.tournament.laterRoundsUseResult
import io.github.nyavotiana23.chessassets.sync.SyncRole
import io.github.nyavotiana23.chessassets.sync.SyncSession
import io.github.nyavotiana23.chessassets.sync.SyncState
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A question to the arbiter before (or after) a command. */
sealed interface Prompt {
    data class Duplicate(val name: String, val retry: TournamentCommand) : Prompt

    data class Warnings(val warnings: List<PairingWarning>, val retry: TournamentCommand) : Prompt

    /** PRD F2.16. */
    data class Correction(val round: Int, val command: TournamentCommand, val undo: TournamentCommand) : Prompt

    /** PRD F2.21. */
    data class Withdraw(val players: List<PlayerId>, val fromRound: Int) : Prompt
}

data class DetailUiState(
    val loading: Boolean = true,
    val tournament: TournamentState? = null,
    /** The round shown in the Rounds tab. */
    val round: Int = 1,
    val standingsRound: Int = 0,
    val category: PlayerCategory? = null,
    val standings: List<Standing> = emptyList(),
    val prompt: Prompt? = null,
    val busy: Boolean = false,
    val sync: SyncState = SyncState(),
) {
    /** A copy received from the host: only the host changes it (PRD F3.3). */
    val readOnly: Boolean
        get() = sync.role == SyncRole.GUEST && sync.tournamentId == tournament?.id

    /** A deputy sends results to the host instead of recording them (PRD F3.4). */
    val canEnterResults: Boolean get() = !readOnly || sync.isDeputy

    fun awaitingHost(game: GameSlot): Boolean = readOnly && game in sync.awaiting
}

sealed interface DetailAction {
    data class Execute(val command: TournamentCommand) : DetailAction

    /** Like [Execute] on a result, but warns first when later rounds are paired. A null [result] clears the board. */
    data class RecordResult(val game: GameSlot, val result: GameResult?) : DetailAction

    /** [missedPoints] is set for a late entry. */
    data class SavePlayer(val player: Player, val isNew: Boolean, val missedPoints: Score? = null) : DetailAction

    /** CSV or TRF text. */
    data class ImportPlayers(val text: String) : DetailAction

    data class SelectRound(val round: Int) : DetailAction

    data class SelectStandingsRound(val round: Int) : DetailAction

    data class SelectCategory(val category: PlayerCategory?) : DetailAction

    data object ConfirmPrompt : DetailAction

    data object DismissPrompt : DetailAction
}

sealed interface DetailEffect {
    data class Failed(val error: DomainError) : DetailEffect

    data class PlayerSaved(val name: String) : DetailEffect

    data class Imported(val added: Int, val skipped: Int) : DetailEffect

    data class ImportFailed(val reason: String) : DetailEffect

    data object ProposalNotSent : DetailEffect

    /** A result that was already entered has changed; [undo] puts the old one back (DESIGN §4). */
    data class Corrected(val undo: TournamentCommand) : DetailEffect
}

private data class Selection(
    val round: Int? = null,
    val standingsRound: Int? = null,
    val category: PlayerCategory? = null,
    val prompt: Prompt? = null,
    val busy: Boolean = false,
)

@HiltViewModel
class DetailViewModel(
    private val service: TournamentService,
    private val calculator: StandingsCalculator,
    repository: TournamentRepository,
    dispatchers: DispatcherProvider,
    savedState: SavedStateHandle,
    private val sync: StateFlow<SyncState>,
    private val propose: suspend (game: GameSlot, result: GameResult) -> Boolean,
) : ViewModel() {
    @Inject
    constructor(
        service: TournamentService,
        calculator: StandingsCalculator,
        repository: TournamentRepository,
        dispatchers: DispatcherProvider,
        savedState: SavedStateHandle,
        session: SyncSession,
    ) : this(service, calculator, repository, dispatchers, savedState, session.state, session::proposeResult)

    val id = TournamentId(checkNotNull(savedState.get<String>("id")))
    private val selection = MutableStateFlow(Selection())
    private val effectChannel = Channel<DetailEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    // The screen is updated only from the stored tournament (ARCHITECTURE §7).
    val state = combine(repository.observe(id), selection, sync) { tournament, selected, session ->
        if (tournament == null) return@combine DetailUiState(loading = false)
        val played = tournament.rounds.size
        val round = selected.round?.coerceIn(1, played.coerceAtLeast(1))
            ?: tournament.rounds.firstOrNull { !it.isComplete }?.number
            ?: played.coerceAtLeast(1)
        val after = selected.standingsRound?.coerceAtMost(played) ?: played
        val category = selected.category
        val standings = if (category == null) {
            calculator.standings(tournament, after)
        } else {
            calculator.category(tournament, category, after)
        }
        DetailUiState(false, tournament, round, after, category, standings, selected.prompt, selected.busy, session)
    }.flowOn(dispatchers.default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    /** Read from the session itself: the screen state may be a step behind. */
    private val isGuest: Boolean
        get() = sync.value.role == SyncRole.GUEST && sync.value.tournamentId == id

    fun onAction(action: DetailAction) {
        val writes = action is DetailAction.Execute || action is DetailAction.SavePlayer || action is DetailAction.ImportPlayers
        if (writes && isGuest) return
        when (action) {
            is DetailAction.Execute -> run(action.command)
            is DetailAction.RecordResult -> record(action)
            is DetailAction.SavePlayer -> save(action)
            is DetailAction.ImportPlayers -> import(action.text)
            is DetailAction.SelectRound -> selection.update { it.copy(round = action.round) }
            is DetailAction.SelectStandingsRound -> selection.update { it.copy(standingsRound = action.round) }
            is DetailAction.SelectCategory -> selection.update { it.copy(category = action.category) }
            DetailAction.ConfirmPrompt -> confirm()
            DetailAction.DismissPrompt -> selection.update { it.copy(prompt = null) }
        }
    }

    private fun record(action: DetailAction.RecordResult) {
        if (isGuest) {
            val result = action.result
            if (result == null || !sync.value.isDeputy) return
            viewModelScope.launch {
                if (!propose(action.game, result)) effectChannel.send(DetailEffect.ProposalNotSent)
            }
            return
        }
        val tournament = state.value.tournament ?: return
        val (round, board, matchId) = action.game
        val old = if (matchId == null) {
            tournament.rounds.getOrNull(round - 1)?.boards?.find { it.number == board }?.result
        } else {
            tournament.knockoutMatches.find { it.id == matchId }?.games?.getOrNull(board)?.result
        }
        val command = action.result?.let(action.game::record) ?: TournamentCommand.RecordResult(round, board, null)
        val undo = old?.takeIf { it != action.result }?.let(action.game::record)
        if (undo != null && matchId == null && laterRoundsUseResult(tournament, round)) {
            selection.update { it.copy(prompt = Prompt.Correction(round, command, undo)) }
        } else {
            run(command, undo)
        }
    }

    private fun save(action: DetailAction.SavePlayer) {
        val command = when {
            !action.isNew -> TournamentCommand.UpdatePlayer(action.player)
            action.missedPoints != null -> TournamentCommand.AddLateEntry(action.player, action.missedPoints)
            else -> TournamentCommand.AddPlayer(action.player)
        }
        run(command)
    }

    private fun confirm() {
        val prompt = selection.value.prompt ?: return
        selection.update { it.copy(prompt = null) }
        when (prompt) {
            is Prompt.Duplicate -> run(prompt.retry)
            is Prompt.Warnings -> run(prompt.retry)
            is Prompt.Correction -> run(prompt.command, prompt.undo)
            is Prompt.Withdraw -> prompt.players.forEach { run(TournamentCommand.Withdraw(it, prompt.fromRound)) }
        }
    }

    /** [undo] is offered once the command has succeeded. */
    private fun run(command: TournamentCommand, undo: TournamentCommand? = null) {
        val pairing = command == TournamentCommand.PairNextRound || command == TournamentCommand.Start
        // Pairing takes a moment: a second tap must not pair twice.
        if (pairing && selection.value.busy) return
        if (pairing) selection.update { it.copy(busy = true, round = null, standingsRound = null) }
        viewModelScope.launch {
            val result = service.execute(id, command)
            if (pairing) selection.update { it.copy(busy = false) }
            when (result) {
                is CommandResult.Success -> {
                    onSuccess(command, result)
                    undo?.let { effectChannel.send(DetailEffect.Corrected(it)) }
                }
                is CommandResult.Failure -> onFailure(command, result.error)
            }
        }
    }

    private suspend fun onSuccess(command: TournamentCommand, result: CommandResult.Success) {
        if (result.suggestWithdrawal.isNotEmpty() && command is TournamentCommand.RecordResult) {
            selection.update { it.copy(prompt = Prompt.Withdraw(result.suggestWithdrawal, command.round + 1)) }
        }
        val saved = when (command) {
            is TournamentCommand.AddPlayer -> command.player
            is TournamentCommand.AddLateEntry -> command.player
            is TournamentCommand.UpdatePlayer -> command.player
            else -> null
        }
        saved?.let { effectChannel.send(DetailEffect.PlayerSaved(it.fullName)) }
    }

    private suspend fun onFailure(command: TournamentCommand, error: DomainError) {
        val prompt = when {
            error is DomainError.DuplicatePlayer && command is TournamentCommand.AddPlayer ->
                Prompt.Duplicate(command.player.fullName, command.copy(allowDuplicate = true))
            error is DomainError.DuplicatePlayer && command is TournamentCommand.AddLateEntry ->
                Prompt.Duplicate(command.player.fullName, command.copy(allowDuplicate = true))
            error is DomainError.NeedsConfirmation && command is TournamentCommand.EditPairing ->
                Prompt.Warnings(error.warnings, command.copy(confirmed = true))
            else -> null
        }
        if (prompt != null) {
            selection.update { it.copy(prompt = prompt) }
        } else {
            effectChannel.send(DetailEffect.Failed(error))
        }
    }

    private fun import(text: String) {
        viewModelScope.launch {
            val players = runCatching { readPlayers(text) }.getOrElse {
                effectChannel.send(DetailEffect.ImportFailed(it.message.orEmpty()))
                return@launch
            }
            var added = 0
            var skipped = 0
            val late = state.value.tournament?.isPaired == true
            for (player in players) {
                val command = if (late) TournamentCommand.AddLateEntry(player) else TournamentCommand.AddPlayer(player)
                when (val result = service.execute(id, command)) {
                    is CommandResult.Success -> added++
                    is CommandResult.Failure -> if (result.error is DomainError.DuplicatePlayer) {
                        skipped++
                    } else {
                        effectChannel.send(DetailEffect.Failed(result.error))
                        break
                    }
                }
            }
            effectChannel.send(DetailEffect.Imported(added, skipped))
        }
    }

    private fun readPlayers(text: String): List<Player> = if (text.lineSequence().any { it.startsWith("001 ") }) {
        // TRF ids are only unique inside their file.
        TrfReader.read(text).players.map { it.copy(id = PlayerId(UUID.randomUUID().toString())) }
    } else {
        Csv.readPlayers(text)
    }
}
