package io.github.nyavotiana23.chessassets.core.chess

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Port to a UCI engine (ARCHITECTURE §6.1). One search at a time: a new request stops the running one. */
interface ChessEngine {
    /** Emits MultiPV updates while searching; cancelling the collection stops the search. Fails with [EngineError]. */
    fun analyse(request: AnalysisRequest): Flow<AnalysisInfo>

    /** @throws EngineError */
    suspend fun bestMove(request: SearchRequest): EngineMove

    /** @throws EngineError */
    suspend fun configure(options: EngineOptions)
}

/** The position is [fen] followed by [moves] (UCI notation), so the engine sees repetitions. */
data class AnalysisRequest(
    val fen: String,
    val moves: List<String> = emptyList(),
    val multiPv: Int = 1,
    val limit: SearchLimit = SearchLimit.Infinite,
)

data class SearchRequest(val fen: String, val moves: List<String> = emptyList(), val limit: SearchLimit)

sealed interface SearchLimit {
    data object Infinite : SearchLimit

    data class MoveTime(val millis: Long) : SearchLimit

    data class Depth(val depth: Int) : SearchLimit

    /** Times in milliseconds. */
    data class Clock(val wtime: Long, val btime: Long, val winc: Long = 0, val binc: Long = 0, val movesToGo: Int? = null) : SearchLimit
}

data class AnalysisInfo(
    val depth: Int,
    val nps: Long,
    val nodes: Long,
    /** Sorted by [PvLine.multipv], best first. */
    val lines: List<PvLine>,
)

data class PvLine(
    val multipv: Int,
    val score: EngineScore,
    /** UCI moves. */
    val moves: List<String>,
)

/**
 * A score in centipawns or moves to mate. From the engine it is relative to the side to move (UCI);
 * stored evaluations ([GameNode.eval], [ReviewedPly.eval]) are from White's point of view.
 */
@Serializable
sealed interface EngineScore {
    @Serializable
    @SerialName("cp")
    data class Cp(val value: Int) : EngineScore

    /** Positive: mating; negative: being mated. */
    @Serializable
    @SerialName("mate")
    data class Mate(val moves: Int) : EngineScore
}

data class EngineMove(val uci: String, val ponder: String? = null)

data class EngineOptions(val threads: Int, val hashMb: Int)

sealed class EngineError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NotAvailable(message: String, cause: Throwable? = null) : EngineError(message, cause)

    class Crashed(message: String, cause: Throwable? = null) : EngineError(message, cause)

    class Timeout(message: String) : EngineError(message)

    class IllegalPosition(message: String) : EngineError(message)
}
