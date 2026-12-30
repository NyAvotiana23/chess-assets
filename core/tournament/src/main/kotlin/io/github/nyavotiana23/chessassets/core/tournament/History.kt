package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Scoring
import io.github.nyavotiana23.chessassets.core.model.Side

/** What happened to a player in one round (FIDE C.07 art. 16.2 categories). */
enum class EntryKind {
    GAME,
    FORFEIT_WIN,
    FORFEIT_LOSS,
    PAIRING_BYE,
    REQUESTED_BYE,

    /** Not paired at all: withdrawn or not yet entered. */
    ABSENT,

    /** Paired, no result yet. */
    PENDING,
    ;

    /** Voluntary unplayed round. */
    val isVoluntaryUnplayed: Boolean get() = this == FORFEIT_LOSS || this == REQUESTED_BYE || this == ABSENT
}

data class RoundEntry(
    val round: Int,
    val kind: EntryKind,
    val points: Score = Score.ZERO,
    val opponent: PlayerId? = null,
    val color: Side? = null,
)

/**
 * One entry per player and round up to [throughRound] (knockout: one per recorded game).
 * The single source of points for standings, tiebreaks, player cards and TRF.
 */
fun TournamentState.history(throughRound: Int = rounds.size): Map<PlayerId, List<RoundEntry>> {
    val history = players.keys.associateWith { mutableListOf<RoundEntry>() }

    fun addGame(round: Int, white: PlayerId, black: PlayerId, result: GameResult?) {
        history[white]?.add(entryOf(round, result, Side.WHITE, black, config.scoring))
        history[black]?.add(entryOf(round, result, Side.BLACK, white, config.scoring))
    }

    for (round in rounds.take(throughRound)) {
        round.boards.forEach { addGame(round.number, it.white, it.black, it.result) }
        for (bye in round.byes) {
            val kind = if (bye.kind == ByeKind.PAIRING_ALLOCATED) EntryKind.PAIRING_BYE else EntryKind.REQUESTED_BYE
            history[bye.player]?.add(RoundEntry(round.number, kind, bye.points))
        }
        history.values.forEach { if (it.lastOrNull()?.round != round.number) it.add(RoundEntry(round.number, EntryKind.ABSENT)) }
    }
    for (match in knockoutMatches.sortedBy { it.round }) {
        match.games.forEach { addGame(match.round, it.white, it.black, it.result) }
    }
    return history
}

private fun entryOf(round: Int, result: GameResult?, side: Side, opponent: PlayerId, scoring: Scoring): RoundEntry {
    val white = side == Side.WHITE
    val (kind, points) = when (result) {
        null -> EntryKind.PENDING to Score.ZERO
        GameResult.WHITE_WINS -> EntryKind.GAME to if (white) scoring.win else scoring.loss
        GameResult.BLACK_WINS -> EntryKind.GAME to if (white) scoring.loss else scoring.win
        GameResult.DRAW -> EntryKind.GAME to scoring.draw
        GameResult.WHITE_FORFEIT_WIN ->
            if (white) EntryKind.FORFEIT_WIN to scoring.forfeitWin else EntryKind.FORFEIT_LOSS to scoring.loss
        GameResult.BLACK_FORFEIT_WIN ->
            if (white) EntryKind.FORFEIT_LOSS to scoring.loss else EntryKind.FORFEIT_WIN to scoring.forfeitWin
        GameResult.DOUBLE_FORFEIT -> EntryKind.FORFEIT_LOSS to scoring.loss
    }
    return RoundEntry(round, kind, points, opponent, side)
}
