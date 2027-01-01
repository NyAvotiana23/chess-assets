package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId

/** Starting rank order (PRD F2.4, F2.5): rating, then title, then name; unrated players last. */
val seedingComparator: Comparator<Player> = compareByDescending<Player> { it.rating ?: 0 }
    .thenBy { it.title?.ordinal ?: Int.MAX_VALUE }
    .thenBy { it.lastName.lowercase() }
    .thenBy { it.firstName.lowercase() }

/** Pure: applies one event. */
fun reduce(state: TournamentState, event: TournamentEvent): TournamentState = apply(state, event).copy(auditLog = state.auditLog + event)

private fun apply(state: TournamentState, event: TournamentEvent): TournamentState = when (event) {
    is TournamentEvent.TournamentCreated -> state.copy(config = event.config)
    is TournamentEvent.SettingsChanged -> state.copy(config = event.config)
    is TournamentEvent.PlayerAdded -> {
        val players = state.players + (event.player.id to event.player)
        state.copy(players = players, seeding = seat(state, players, event.player))
    }
    is TournamentEvent.PlayerUpdated -> {
        val players = state.players + (event.player.id to event.player)
        val old = state.players[event.player.id]
        val moved = old != null && seedingComparator.compare(old, event.player) != 0
        state.copy(players = players, seeding = if (moved && !state.isPaired) seat(state, players, event.player) else state.seeding)
    }
    is TournamentEvent.PlayerRemoved -> state.copy(
        players = state.players - event.id,
        seeding = state.seeding - event.id,
        requestedByes = state.requestedByes.mapValues { (_, ids) -> ids - event.id },
        withdrawals = state.withdrawals - event.id,
    )
    is TournamentEvent.SeedingChanged -> state.copy(seeding = event.order)
    is TournamentEvent.TournamentStarted -> state.copy(
        status = TournamentStatus.RUNNING,
        initialColor = event.initialColor,
        knockoutMatches = event.knockoutMatches,
    )
    is TournamentEvent.RoundPaired -> state.copy(rounds = state.rounds + event.round)
    is TournamentEvent.RoundUnpaired -> {
        val swiss = state.config.system == PairingSystemId.SWISS_DUTCH || state.config.system == PairingSystemId.SWISS_BAKU
        state.copy(
            rounds = state.rounds.filter { it.number < event.round },
            // A round robin or a bracket is generated as a whole, so undoing it goes back to the draft.
            status = if (swiss) state.status else TournamentStatus.DRAFT,
            knockoutMatches = if (swiss) state.knockoutMatches else emptyList(),
            // Back in the draft everyone plays again; who does not is removed there.
            withdrawals = if (swiss) state.withdrawals else emptyMap(),
        )
    }
    is TournamentEvent.PairingEdited -> state.mapRound(event.round) { round ->
        applyEdit(state, round, event.edit)?.let { withWarnings(state, round, it) } ?: round
    }
    is TournamentEvent.ResultRecorded -> state.mapRound(event.round) { round ->
        round.copy(boards = round.boards.map { if (it.number == event.board) it.copy(result = event.result) else it })
    }
    is TournamentEvent.ResultCorrected -> state.mapRound(event.round) { round ->
        round.copy(boards = round.boards.map { if (it.number == event.board) it.copy(result = event.new) else it })
    }
    is TournamentEvent.PlayerWithdrawn -> withdraw(state, event.id, event.fromRound)
    is TournamentEvent.ByeRequested -> {
        val byes = state.requestedByes[event.round].orEmpty() + event.id
        state.copy(requestedByes = state.requestedByes + (event.round to byes))
    }
    is TournamentEvent.LateEntry -> state.copy(
        lateEntries = state.lateEntries + (event.id to event.missedRoundPoints),
        rounds = state.rounds.map { it.copy(byes = it.byes + Bye(event.id, ByeKind.LATE_ENTRY, event.missedRoundPoints)) },
    )
    is TournamentEvent.KnockoutGameRecorded -> recordKnockoutGame(state, event)
    is TournamentEvent.TournamentFinished -> state.copy(status = TournamentStatus.FINISHED)
}

/** True once round 1 exists: players and settings are then frozen (PRD F2.1, F2.6). */
val TournamentState.isPaired: Boolean get() = rounds.isNotEmpty() || knockoutMatches.isNotEmpty()

/** Puts [player] at their rank without disturbing the order of the others; late entries go last. */
private fun seat(state: TournamentState, players: Map<PlayerId, Player>, player: Player): List<PlayerId> {
    val others = state.seeding - player.id
    if (state.isPaired) return others + player.id
    val index = others.indexOfFirst { seedingComparator.compare(player, players.getValue(it)) < 0 }
    return if (index < 0) others + player.id else others.take(index) + player.id + others.drop(index)
}

private fun TournamentState.mapRound(number: Int, change: (Round) -> Round): TournamentState =
    copy(rounds = rounds.map { if (it.number == number) change(it) else it })

private fun withdraw(state: TournamentState, id: PlayerId, fromRound: Int): TournamentState {
    val withdrawals = state.withdrawals + (id to fromRound)
    val roundRobin = state.config.system == PairingSystemId.ROUND_ROBIN || state.config.system == PairingSystemId.DOUBLE_ROUND_ROBIN
    // Round robin pairings exist in advance: the unplayed games of the withdrawn player disappear.
    val rounds = if (!roundRobin) {
        state.rounds
    } else {
        state.rounds.map { round ->
            val gone = round.boards.filter { round.number >= fromRound && it.result == null && (it.white == id || it.black == id) }
            round.copy(
                boards = round.boards - gone.toSet(),
                byes = round.byes.filter { round.number < fromRound || it.player != id } +
                    gone.map { Bye(if (it.white == id) it.black else it.white, ByeKind.PAIRING_ALLOCATED, pairingByePoints(state)) },
            )
        }
    }
    val matches = advanceBracket(state.knockoutMatches, state.seeding, withdrawals.keys, state.config.knockout)
    return state.copy(withdrawals = withdrawals, rounds = rounds, knockoutMatches = matches)
}

private fun recordKnockoutGame(state: TournamentState, event: TournamentEvent.KnockoutGameRecorded): TournamentState {
    val settings = state.config.knockout
    val matches = state.knockoutMatches.map { match ->
        if (match.id != event.matchId) return@map match
        val games = if (event.gameIndex < match.games.size) {
            match.games.map { if (it.index == event.gameIndex) it.copy(result = event.result) else it }
        } else {
            match.games + listOfNotNull(knockoutNextGame(match, settings, state.initialColor)?.copy(result = event.result))
        }
        // Stages are derived from the results, so a correction can move later games to another stage.
        match.copy(games = trimmedGames(match.copy(games = games), settings))
    }
    return state.copy(knockoutMatches = advanceBracket(matches, state.seeding, state.withdrawals.keys, settings))
}
