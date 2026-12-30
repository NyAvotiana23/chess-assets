package io.github.nyavotiana23.chessassets.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class GameResult { WHITE_WINS, DRAW, BLACK_WINS, WHITE_FORFEIT_WIN, BLACK_FORFEIT_WIN, DOUBLE_FORFEIT }

@Serializable
data class Scoring(
    val win: Score = Score.ONE,
    val draw: Score = Score.HALF,
    val loss: Score = Score.ZERO,
    val pairingBye: Score = win,
    val requestedBye: Score = draw,
    val forfeitWin: Score = win,
)
