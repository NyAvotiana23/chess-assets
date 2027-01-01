package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Events to append, or why the command is refused. */
private class Refused(val error: DomainError) : Exception()

private fun refuse(error: DomainError): Nothing = throw Refused(error)

private fun refuse(reason: String): Nothing = refuse(DomainError.InvalidCommand(reason))

/** Collects the events of one command, keeping the resulting state up to date. */
private class Draft(var state: TournamentState, private val now: Long) {
    val events = mutableListOf<TournamentEvent>()
    var suggestWithdrawal = emptyList<PlayerId>()

    fun emit(event: (seq: Long, at: Long) -> TournamentEvent) {
        val next = event(state.lastSeq + 1, now)
        events += next
        state = reduce(state, next)
    }
}

/** Validates commands against the current state and appends the resulting events. */
class TournamentService(
    private val repository: TournamentRepository,
    private val dutch: DutchPairingEngine,
    /** Epoch milliseconds. */
    private val clock: () -> Long,
    private val random: Random = Random.Default,
) {
    private val mutex = Mutex()

    suspend fun create(config: TournamentConfig): TournamentId = store { draft ->
        draft.emit { seq, at -> TournamentEvent.TournamentCreated(seq, at, config) }
    }

    suspend fun execute(id: TournamentId, command: TournamentCommand): CommandResult = mutex.withLock {
        val events = repository.events(id)
        if (events.isEmpty()) return@withLock CommandResult.Failure(DomainError.TournamentNotFound)
        val draft = Draft(replay(id, events), clock())
        try {
            draft.run(command)
        } catch (e: Refused) {
            return@withLock CommandResult.Failure(e.error)
        }
        if (draft.events.isNotEmpty()) repository.append(id, draft.events)
        CommandResult.Success(draft.state, draft.suggestWithdrawal)
    }

    /** New draft with the same settings and players (PRD F2.33). */
    suspend fun duplicate(id: TournamentId): TournamentId {
        val source = replay(id, repository.events(id))
        require(source.lastSeq > 0) { "Unknown tournament" }
        return store { draft ->
            draft.emit { seq, at -> TournamentEvent.TournamentCreated(seq, at, source.config) }
            for (player in source.seeding.map(source.players::getValue)) {
                draft.emit { seq, at -> TournamentEvent.PlayerAdded(seq, at, player) }
            }
            draft.emit { seq, at -> TournamentEvent.SeedingChanged(seq, at, source.seeding) }
        }
    }

    /** Creates a tournament from a TRF file (PRD F2.32). @throws IllegalArgumentException */
    suspend fun importTrf(text: String): TournamentId {
        val import = TrfReader.read(text)
        return store { draft ->
            draft.emit { seq, at -> TournamentEvent.TournamentCreated(seq, at, import.config) }
            for (player in import.players) draft.emit { seq, at -> TournamentEvent.PlayerAdded(seq, at, player) }
            // The file's starting ranks win over the default seeding.
            draft.emit { seq, at -> TournamentEvent.SeedingChanged(seq, at, import.players.map { it.id }) }
            if (import.rounds.isNotEmpty()) {
                draft.emit { seq, at -> TournamentEvent.TournamentStarted(seq, at, import.initialColor) }
                for (round in import.rounds) draft.emit { seq, at -> TournamentEvent.RoundPaired(seq, at, round) }
                for ((player, round) in import.withdrawals) {
                    draft.emit { seq, at -> TournamentEvent.PlayerWithdrawn(seq, at, player, round) }
                }
                for ((round, players) in import.requestedByes) {
                    for (player in players) draft.emit { seq, at -> TournamentEvent.ByeRequested(seq, at, player, round) }
                }
            }
        }
    }

    private suspend fun store(build: (Draft) -> Unit): TournamentId {
        val id = TournamentId(UUID.randomUUID().toString())
        val draft = Draft(TournamentState(id), clock())
        build(draft)
        repository.append(id, draft.events)
        return id
    }

    private suspend fun Draft.run(command: TournamentCommand) {
        when (command) {
            is TournamentCommand.ChangeSettings -> changeSettings(command.config)
            is TournamentCommand.AddPlayer -> addPlayer(command)
            is TournamentCommand.UpdatePlayer -> updatePlayer(command.player)
            is TournamentCommand.RemovePlayer -> removePlayer(command.id)
            is TournamentCommand.ReorderSeeding -> reorder(command.order)
            TournamentCommand.Start -> start()
            TournamentCommand.PairNextRound -> pairNextRound()
            TournamentCommand.UnpairLastRound -> unpair()
            is TournamentCommand.EditPairing -> editPairing(command)
            is TournamentCommand.RecordResult -> recordResult(command)
            is TournamentCommand.Withdraw -> withdraw(command)
            is TournamentCommand.RequestBye -> requestBye(command)
            is TournamentCommand.AddLateEntry -> lateEntry(command)
            is TournamentCommand.RecordKnockoutGame -> knockoutGame(command)
            TournamentCommand.Finish -> finish()
        }
    }

    private val TournamentState.isSwiss: Boolean
        get() = config.system == PairingSystemId.SWISS_DUTCH || config.system == PairingSystemId.SWISS_BAKU

    private fun Draft.requireStatus(vararg allowed: TournamentStatus) {
        if (state.status !in allowed) refuse(DomainError.NotAllowedInStatus(state.status))
    }

    private fun Draft.requirePlayer(id: PlayerId) {
        if (id !in state.players) refuse(DomainError.UnknownPlayer(id))
    }

    private fun Draft.requireNewPlayer(player: Player, allowDuplicate: Boolean) {
        if (player.id in state.players) refuse("This player is already entered")
        val existing = state.players.values.find {
            it.lastName.trim().equals(player.lastName.trim(), ignoreCase = true) &&
                it.firstName.trim().equals(player.firstName.trim(), ignoreCase = true)
        }
        if (existing != null && !allowDuplicate) refuse(DomainError.DuplicatePlayer(existing.id))
    }

    private fun Draft.changeSettings(config: TournamentConfig) {
        val old = state.config
        if (config.system != old.system) refuse(DomainError.SettingLocked("system"))
        // Metadata, tiebreaks and (Swiss) the number of rounds stay editable after round 1 (PRD F2.1).
        if (state.isPaired) {
            val locked = old.copy(
                name = config.name,
                location = config.location,
                startDate = config.startDate,
                endDate = config.endDate,
                arbiter = config.arbiter,
                tiebreaks = config.tiebreaks,
                rounds = if (state.isSwiss) config.rounds else old.rounds,
            )
            if (locked != config) refuse(DomainError.SettingLocked(changedSetting(locked, config)))
            if (state.isSwiss && config.rounds < state.rounds.size) refuse("${state.rounds.size} rounds are already paired")
        }
        if (config.rounds < 1) refuse("A tournament has at least one round")
        if (config != old) emit { seq, at -> TournamentEvent.SettingsChanged(seq, at, config) }
    }

    private fun changedSetting(expected: TournamentConfig, actual: TournamentConfig): String = when {
        expected.rounds != actual.rounds -> "rounds"
        expected.scoring != actual.scoring -> "scoring"
        expected.knockout != actual.knockout -> "knockout"
        expected.acceleratedRounds != actual.acceleratedRounds -> "acceleratedRounds"
        expected.topSeedColor != actual.topSeedColor -> "topSeedColor"
        else -> "timeControl"
    }

    private fun Draft.addPlayer(command: TournamentCommand.AddPlayer) {
        if (state.isPaired) refuse("Use a late entry once round 1 is paired")
        requireStatus(TournamentStatus.DRAFT, TournamentStatus.RUNNING)
        requireNewPlayer(command.player, command.allowDuplicate)
        emit { seq, at -> TournamentEvent.PlayerAdded(seq, at, command.player) }
    }

    private fun Draft.updatePlayer(player: Player) {
        requirePlayer(player.id)
        emit { seq, at -> TournamentEvent.PlayerUpdated(seq, at, player) }
    }

    private fun Draft.removePlayer(id: PlayerId) {
        requirePlayer(id)
        if (state.isPaired) refuse("Withdraw the player once round 1 is paired")
        emit { seq, at -> TournamentEvent.PlayerRemoved(seq, at, id) }
    }

    private fun Draft.reorder(order: List<PlayerId>) {
        if (state.isPaired) refuse("The starting rank is fixed once round 1 is paired")
        if (order.size != state.seeding.size || order.toSet() != state.seeding.toSet()) refuse("The order must list every player once")
        emit { seq, at -> TournamentEvent.SeedingChanged(seq, at, order) }
    }

    private suspend fun Draft.start() {
        requireStatus(TournamentStatus.DRAFT)
        val count = state.players.size
        if (count < 2) refuse(DomainError.NotEnoughPlayers(2))
        val system = state.config.system
        val computed = when (system) {
            PairingSystemId.ROUND_ROBIN -> count - 1 + count % 2
            PairingSystemId.DOUBLE_ROUND_ROBIN -> 2 * (count - 1 + count % 2)
            PairingSystemId.KNOCKOUT -> 32 - (count - 1).countLeadingZeroBits()
            else -> state.config.rounds
        }
        if (computed != state.config.rounds) {
            val config = state.config.copy(rounds = computed)
            emit { seq, at -> TournamentEvent.SettingsChanged(seq, at, config) }
        }
        val choice = if (system == PairingSystemId.KNOCKOUT) state.config.knockout.higherSeedColor else state.config.topSeedColor
        val colour = when (choice) {
            ColorChoice.WHITE -> Side.WHITE
            ColorChoice.BLACK -> Side.BLACK
            ColorChoice.RANDOM -> if (random.nextBoolean()) Side.WHITE else Side.BLACK
        }
        val pairing = when (system) {
            PairingSystemId.ROUND_ROBIN -> RoundRobinPairing()
            PairingSystemId.DOUBLE_ROUND_ROBIN -> DoubleRoundRobinPairing()
            PairingSystemId.KNOCKOUT -> KnockoutPairing()
            // Swiss rounds are paired one at a time.
            else -> null
        }
        val outcome = pairing?.pair(state)?.paired()
        emit { seq, at -> TournamentEvent.TournamentStarted(seq, at, colour, outcome?.knockoutMatches.orEmpty()) }
        for (round in outcome?.rounds.orEmpty()) emit { seq, at -> TournamentEvent.RoundPaired(seq, at, round) }
    }

    private fun PairingOutcome.paired(): PairingOutcome.Paired = when (this) {
        is PairingOutcome.Paired -> this
        is PairingOutcome.Failed -> refuse(error)
    }

    private suspend fun Draft.pairNextRound() {
        if (state.status == TournamentStatus.DRAFT && state.isSwiss) start()
        requireStatus(TournamentStatus.RUNNING)
        if (state.config.system == PairingSystemId.KNOCKOUT) refuse("The bracket advances with the results")
        if (!state.isSwiss) refuse(DomainError.NoMoreRounds)
        requireRoundsComplete()
        val number = state.rounds.size + 1
        if (number > state.config.rounds) refuse(DomainError.NoMoreRounds)
        val available = state.players.keys.count {
            (state.withdrawals[it] ?: Int.MAX_VALUE) > number && it !in state.requestedByes[number].orEmpty()
        }
        if (available < 2) refuse(DomainError.NotEnoughPlayers(2))
        val round = SwissDutchPairing(dutch, state.config.system).pair(state).paired().rounds.single()
        emit { seq, at -> TournamentEvent.RoundPaired(seq, at, round) }
    }

    private fun Draft.requireRoundsComplete() {
        val open = state.rounds.find { !it.isComplete } ?: return
        refuse(DomainError.RoundIncomplete(open.number, open.boards.filter { it.result == null }.map { it.number }))
    }

    private fun Draft.unpair() {
        requireStatus(TournamentStatus.RUNNING)
        if (!state.isPaired) refuse("Nothing is paired")
        val number = when {
            state.isSwiss -> state.rounds.size
            else -> 1
        }
        val played = state.rounds.filter { it.number >= number }.firstOrNull { round -> round.boards.any { it.result != null } }
        if (played != null) refuse(DomainError.ResultsAlreadyEntered(played.number))
        if (state.knockoutMatches.any { it.games.isNotEmpty() }) refuse(DomainError.ResultsAlreadyEntered(1))
        emit { seq, at -> TournamentEvent.RoundUnpaired(seq, at, number) }
    }

    private fun Draft.editPairing(command: TournamentCommand.EditPairing) {
        requireStatus(TournamentStatus.RUNNING)
        val round = state.rounds.getOrNull(command.round - 1) ?: refuse(DomainError.UnknownBoard)
        val edited = applyEdit(state, round, command.edit) ?: refuse("This change is not possible (unknown player or finished board)")
        val before = round.boards.map { it.white to it.black }.toSet()
        val warnings = withWarnings(state, round, edited).boards.filter {
            it.white to it.black !in before
        }.flatMap { it.warnings }.distinct()
        if (warnings.isNotEmpty() && !command.confirmed) refuse(DomainError.NeedsConfirmation(warnings))
        emit { seq, at -> TournamentEvent.PairingEdited(seq, at, command.round, command.edit, warnings) }
    }

    private fun Draft.recordResult(command: TournamentCommand.RecordResult) {
        requireStatus(TournamentStatus.RUNNING, TournamentStatus.FINISHED)
        val board = state.rounds.getOrNull(command.round - 1)?.boards?.find { it.number == command.board }
            ?: refuse(DomainError.UnknownBoard)
        val old = board.result
        val new = command.result
        if (old == new) return
        if (old == null) {
            emit { seq, at -> TournamentEvent.ResultRecorded(seq, at, command.round, command.board, new!!) }
        } else {
            if (new == null && state.status == TournamentStatus.FINISHED) refuse("A finished tournament keeps all its results")
            emit { seq, at -> TournamentEvent.ResultCorrected(seq, at, command.round, command.board, old, new) }
        }
        // PRD F2.21: in a Swiss, offer to withdraw who did not show up.
        if (state.isSwiss && command.round == state.rounds.size && command.round < state.config.rounds) {
            val absent = when (new) {
                GameResult.WHITE_FORFEIT_WIN -> listOf(board.black)
                GameResult.BLACK_FORFEIT_WIN -> listOf(board.white)
                GameResult.DOUBLE_FORFEIT -> listOf(board.white, board.black)
                else -> emptyList()
            }
            suggestWithdrawal = absent.filter { it !in state.withdrawals }
        }
    }

    private fun Draft.withdraw(command: TournamentCommand.Withdraw) {
        requireStatus(TournamentStatus.RUNNING)
        requirePlayer(command.id)
        if (!state.isPaired) refuse("Remove the player before round 1 is paired")
        if (command.fromRound < 1) refuse("Bad round number")
        if (command.id in state.withdrawals) refuse("This player is already withdrawn")
        emit { seq, at -> TournamentEvent.PlayerWithdrawn(seq, at, command.id, command.fromRound) }
    }

    private fun Draft.requestBye(command: TournamentCommand.RequestBye) {
        requireStatus(TournamentStatus.DRAFT, TournamentStatus.RUNNING)
        requirePlayer(command.id)
        if (!state.isSwiss) refuse("Requested byes exist only in Swiss tournaments")
        if (command.round <= state.rounds.size || command.round > state.config.rounds) refuse("Only a future round can be a bye")
        if (command.id in state.requestedByes[command.round].orEmpty()) return
        emit { seq, at -> TournamentEvent.ByeRequested(seq, at, command.id, command.round) }
    }

    private fun Draft.lateEntry(command: TournamentCommand.AddLateEntry) {
        requireStatus(TournamentStatus.RUNNING)
        if (!state.isSwiss) refuse("Late entries exist only in Swiss tournaments")
        if (!state.isPaired) refuse("Add the player normally before round 1 is paired")
        requireNewPlayer(command.player, command.allowDuplicate)
        if (command.missedRoundPoints < Score.ZERO || command.missedRoundPoints > state.config.scoring.win) refuse("Bad bye points")
        emit { seq, at -> TournamentEvent.PlayerAdded(seq, at, command.player) }
        emit { seq, at -> TournamentEvent.LateEntry(seq, at, command.player.id, command.missedRoundPoints) }
    }

    private fun Draft.knockoutGame(command: TournamentCommand.RecordKnockoutGame) {
        requireStatus(TournamentStatus.RUNNING, TournamentStatus.FINISHED)
        val match = state.knockoutMatches.find { it.id == command.matchId } ?: refuse(DomainError.UnknownBoard)
        if (match.playerA == null || match.playerB == null) refuse("Both players of this match are not known yet")
        val isNew = command.gameIndex == match.games.size && match.winner == null
        if (!isNew && command.gameIndex !in match.games.indices) refuse("This game is not to be played")
        if (!isNew && match.games[command.gameIndex].result == command.result) return
        val before = state.knockoutMatches.associateBy { it.id }
        emit { seq, at -> TournamentEvent.KnockoutGameRecorded(seq, at, command.matchId, command.gameIndex, command.result) }
        // A correction must not throw away games already played further down the bracket.
        val lost = state.knockoutMatches.any { it.id != command.matchId && it.games.size < before.getValue(it.id).games.size }
        if (lost) refuse("The next match has already started with the other player")
    }

    private fun Draft.finish() {
        requireStatus(TournamentStatus.RUNNING)
        requireRoundsComplete()
        if (state.knockoutMatches.any { it.winner == null }) refuse("The bracket still has open matches")
        emit { seq, at -> TournamentEvent.TournamentFinished(seq, at) }
    }
}
