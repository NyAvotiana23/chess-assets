package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import kotlinx.serialization.Serializable

/** Rule breaks of a manual pairing (PRD F2.22). */
@Serializable
enum class PairingWarning { ALREADY_PLAYED, THREE_SAME_COLOURS, COLOUR_DIFFERENCE, PAIRED_TWICE, WITHDRAWN }

@Serializable
data class Board(
    val number: Int,
    val white: PlayerId,
    val black: PlayerId,
    val result: GameResult? = null,
    val warnings: List<PairingWarning> = emptyList(),
)

@Serializable
enum class ByeKind { PAIRING_ALLOCATED, REQUESTED, LATE_ENTRY }

@Serializable
data class Bye(val player: PlayerId, val kind: ByeKind, val points: Score)

@Serializable
data class Round(val number: Int, val boards: List<Board>, val byes: List<Bye> = emptyList()) {
    val isComplete: Boolean get() = boards.all { it.result != null }
}

/** [stage] 0 = regular games, n = n-th tiebreak stage of [KnockoutSettings.tiebreakStages]. */
@Serializable
data class KnockoutGame(val index: Int, val white: PlayerId, val black: PlayerId, val stage: Int = 0, val result: GameResult? = null)

/** [round] starts at 1, [slot] is the position of the match in its round, from 0. [playerA] is the higher seed. */
@Serializable
data class KnockoutMatch(
    val id: String,
    val round: Int,
    val slot: Int,
    val playerA: PlayerId? = null,
    val playerB: PlayerId? = null,
    val games: List<KnockoutGame> = emptyList(),
    val winner: PlayerId? = null,
    val thirdPlace: Boolean = false,
)

@Serializable
sealed interface PairingEdit {
    @Serializable
    data class SwapPlayers(val first: PlayerId, val second: PlayerId) : PairingEdit

    @Serializable
    data class SwapColours(val board: Int) : PairingEdit

    @Serializable
    data class PairPlayers(val white: PlayerId, val black: PlayerId) : PairingEdit
}
