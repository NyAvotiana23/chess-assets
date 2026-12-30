package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Side

/**
 * The round after a manual edit, or null when the edit is impossible: unknown board or player,
 * or a change to a board that already has a result.
 */
internal fun applyEdit(state: TournamentState, round: Round, edit: PairingEdit): Round? = when (edit) {
    is PairingEdit.SwapColours -> round.boards.find { it.number == edit.board && it.result == null }?.let { board ->
        round.copy(boards = round.boards.map { if (it == board) it.copy(white = it.black, black = it.white) else it })
    }
    is PairingEdit.SwapPlayers -> swapPlayers(round, edit.first, edit.second)
    is PairingEdit.PairPlayers -> pairPlayers(state, round, edit.white, edit.black)
}?.let { edited -> edited.copy(boards = edited.boards.mapIndexed { index, board -> board.copy(number = index + 1) }) }

private fun swapPlayers(round: Round, first: PlayerId, second: PlayerId): Round? {
    val present = round.boards.flatMap { listOf(it.white, it.black) } + round.byes.map { it.player }
    val played = round.boards.filter { it.result != null }.flatMap { listOf(it.white, it.black) }
    if (first == second || listOf(first, second).any { it !in present || it in played }) return null
    fun swap(id: PlayerId) = when (id) {
        first -> second
        second -> first
        else -> id
    }
    return round.copy(
        boards = round.boards.map { if (it.result != null) it else it.copy(white = swap(it.white), black = swap(it.black)) },
        byes = round.byes.map { it.copy(player = swap(it.player)) },
    )
}

/**
 * Pairs two players. Their former unfinished opponents are paired together, or get the bye.
 * A finished board is kept, so its player ends up paired twice (and is warned about).
 */
private fun pairPlayers(state: TournamentState, round: Round, white: PlayerId, black: PlayerId): Round? {
    if (white == black || white !in state.players || black !in state.players) return null
    val pair = setOf(white, black)
    val broken = round.boards.filter { it.result == null && (it.white in pair || it.black in pair) }
    val leftovers = broken.flatMap { listOf(it.white, it.black) }.filter { it !in pair }
    val boards = (round.boards - broken.toSet()).toMutableList()
    boards += Board(boards.size + 1, white, black)
    val byes = round.byes.filter { it.player !in pair }.toMutableList()
    if (leftovers.size == 2) {
        boards += Board(boards.size + 1, leftovers[0], leftovers[1])
    } else {
        leftovers.forEach { byes += Bye(it, ByeKind.PAIRING_ALLOCATED, pairingByePoints(state)) }
    }
    return round.copy(boards = boards, byes = byes)
}

internal fun pairingByePoints(state: TournamentState): Score = when (state.config.system) {
    PairingSystemId.ROUND_ROBIN, PairingSystemId.DOUBLE_ROUND_ROBIN -> Score.ZERO
    else -> state.config.scoring.pairingBye
}

/** The rules broken by pairing [board] in [round] (PRD F2.22). */
internal fun pairingWarnings(state: TournamentState, round: Round, board: Board): List<PairingWarning> {
    val history = state.history(round.number - 1)
    fun colours(id: PlayerId): List<Side> = history[id].orEmpty().filter { it.kind == EntryKind.GAME }.mapNotNull { it.color }
    val sides = listOf(board.white to Side.WHITE, board.black to Side.BLACK)

    val meetings = history[board.white].orEmpty().count { it.opponent == board.black && it.kind == EntryKind.GAME }
    val allowed = if (state.config.system == PairingSystemId.DOUBLE_ROUND_ROBIN) 2 else 1
    val threeSame = sides.any { (id, side) -> colours(id).takeLast(2) == listOf(side, side) }
    val difference = sides.any { (id, side) ->
        val after = colours(id) + side
        kotlin.math.abs(after.count { it == Side.WHITE } - after.count { it == Side.BLACK }) > 2
    }
    val occupied = round.boards.flatMap { listOf(it.white, it.black) } + round.byes.map { it.player }
    val twice = sides.any { (id, _) -> occupied.count { it == id } > 1 }
    val withdrawn = sides.any { (id, _) -> (state.withdrawals[id] ?: Int.MAX_VALUE) <= round.number }

    return listOfNotNull(
        PairingWarning.ALREADY_PLAYED.takeIf { meetings >= allowed },
        PairingWarning.THREE_SAME_COLOURS.takeIf { threeSame },
        PairingWarning.COLOUR_DIFFERENCE.takeIf { difference },
        PairingWarning.PAIRED_TWICE.takeIf { twice },
        PairingWarning.WITHDRAWN.takeIf { withdrawn },
    )
}

/** [round] with fresh warnings on the boards that differ from [before]. */
internal fun withWarnings(state: TournamentState, before: Round, round: Round): Round {
    val unchanged = before.boards.associateBy { it.white to it.black }
    return round.copy(
        boards = round.boards.map { board ->
            unchanged[board.white to board.black]?.let { board.copy(warnings = it.warnings) }
                ?: board.copy(warnings = pairingWarnings(state, round, board))
        },
    )
}
