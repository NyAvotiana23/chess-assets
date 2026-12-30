package io.github.nyavotiana23.chessassets.engine

import io.github.nyavotiana23.chessassets.core.chess.AnalysisInfo
import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineError
import io.github.nyavotiana23.chessassets.core.chess.EngineMove
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.chess.PvLine
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.chess.SearchRequest
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** [ChessEngine] on a UCI process. A crash restarts the process and retries once. */
internal class UciEngine(private val process: StockfishProcess, private val maxThreads: Int, private val maxHashMb: Int) : ChessEngine {
    @Volatile
    private var options = EngineOptions(threads = (maxThreads - 1).coerceAtLeast(1), hashMb = minOf(DEFAULT_HASH_MB, maxHashMb))

    override suspend fun configure(options: EngineOptions) {
        // Applied before the next search: UCI forbids setoption while searching.
        this.options = EngineOptions(
            threads = options.threads.coerceIn(1, maxThreads),
            hashMb = options.hashMb.coerceIn(1, maxHashMb),
        )
    }

    override fun analyse(request: AnalysisRequest): Flow<AnalysisInfo> {
        val multiPv = request.multiPv.coerceIn(1, MAX_MULTI_PV)
        return flow {
            val position = positionCommand(request.fen, request.moves)
            process.use { client ->
                var expected = multiPv
                val block = mutableListOf<UciEvent.Info>()
                suspend fun flush() {
                    if (block.isEmpty()) return
                    emit(analysisInfo(block))
                    block.clear()
                }
                client.search(position, goCommand(request.limit), uciOptions(multiPv)).collect { event ->
                    when (event) {
                        is UciEvent.Info -> {
                            // A new block: the previous one was complete with fewer lines than asked (few legal moves).
                            if (event.multipv == 1 && block.isNotEmpty()) {
                                expected = block.size
                                flush()
                            }
                            block += event
                            if (block.size == expected) flush()
                        }

                        is UciEvent.BestMove -> flush()
                    }
                }
            }
        }.retryWhen { cause, attempt -> cause is EngineError.Crashed && attempt == 0L }
            .conflate() // a slow collector must not keep the search running
            .flowOn(Dispatchers.IO)
    }

    override suspend fun bestMove(request: SearchRequest): EngineMove {
        require(request.limit != SearchLimit.Infinite) { "bestMove needs a limited search" }
        val position = positionCommand(request.fen, request.moves)
        return withContext(Dispatchers.IO) {
            val best = flow {
                process.use { client -> client.search(position, goCommand(request.limit), uciOptions(1)).collect { emit(it) } }
            }.retryWhen { cause, attempt -> cause is EngineError.Crashed && attempt == 0L }
                .filterIsInstance<UciEvent.BestMove>()
            val moveTime = (request.limit as? SearchLimit.MoveTime)?.millis
            val result = if (moveTime == null) {
                best.first()
            } else {
                withTimeoutOrNull(moveTime.milliseconds + MOVE_GRACE) { best.first() }
                    ?: throw EngineError.Timeout("No move after $moveTime ms")
            }
            EngineMove(result.move ?: throw EngineError.IllegalPosition("No legal move: ${request.fen}"), result.ponder)
        }
    }

    private fun uciOptions(multiPv: Int): Map<String, String> =
        mapOf("Threads" to "${options.threads}", "Hash" to "${options.hashMb}", "MultiPV" to "$multiPv")

    private fun analysisInfo(block: List<UciEvent.Info>): AnalysisInfo {
        val best = block.first()
        return AnalysisInfo(best.depth, best.nps, best.nodes, block.map { PvLine(it.multipv, it.score, it.pv) })
    }

    private companion object {
        const val DEFAULT_HASH_MB = 128
        const val MAX_MULTI_PV = 256
        val MOVE_GRACE = 20.seconds

        val MOVE = Regex("[a-h][1-8][a-h][1-8][qrbn]?")
        val FEN = Regex("[pnbrqkPNBRQK1-8/]+ [wb]( [-KQkqA-Ha-h]+( (-|[a-h][36])( \\d+( \\d+)?)?)?)?")

        /** The only untrusted text sent to the engine (PGN, sync): validate it, a bad position can crash Stockfish. */
        fun positionCommand(fen: String, moves: List<String>): String {
            val board = fen.substringBefore(' ')
            val valid = FEN.matches(fen) && board.split('/').size == 8 && board.count { it == 'K' } == 1 &&
                board.count { it == 'k' } == 1 && moves.all(MOVE::matches)
            if (!valid) throw EngineError.IllegalPosition("Invalid position: $fen")
            return "position fen $fen" + if (moves.isEmpty()) "" else moves.joinToString(" ", prefix = " moves ")
        }

        fun goCommand(limit: SearchLimit): String = when (limit) {
            SearchLimit.Infinite -> "go infinite"

            is SearchLimit.MoveTime -> "go movetime ${limit.millis}"

            is SearchLimit.Depth -> "go depth ${limit.depth}"

            is SearchLimit.Clock ->
                "go wtime ${limit.wtime} btime ${limit.btime} winc ${limit.winc} binc ${limit.binc}" +
                    (limit.movesToGo?.let { " movestogo $it" } ?: "")
        }
    }
}
