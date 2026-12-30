package io.github.nyavotiana23.chessassets.engine

import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.chess.SearchRequest
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** Runs the real host build (`scripts/build-native-stockfish.sh host`), Linux only; skipped when absent. */
class StockfishBinaryTest {
    private val binary = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "native/out/host/stockfish") }
        .firstOrNull { it.canExecute() && System.getProperty("os.name") == "Linux" }
    private var process: StockfishProcess? = null
    private lateinit var engine: UciEngine

    @BeforeEach
    fun setUp() {
        assumeTrue(binary != null, "no host Stockfish binary")
        val started = StockfishProcess(
            { ProcessBuilder(binary!!.path).redirectErrorStream(true).start() },
            CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        process = started
        engine = UciEngine(started, 2, 64)
    }

    @AfterEach
    fun tearDown() {
        process?.close()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(2.minutes) { block() } }

    @Test
    fun findsTheMateInTwo() = test {
        // 1.Re8+ Rxe8 2.Rxe8#
        val fen = "2r3k1/5ppp/8/8/8/8/4RPPP/4R1K1 w - - 0 1"
        assertEquals("e2e8", engine.bestMove(SearchRequest(fen, limit = SearchLimit.Depth(10))).uci)
        val info = engine.analyse(AnalysisRequest(fen, limit = SearchLimit.Depth(10))).last()
        assertEquals(EngineScore.Mate(2), info.lines.first().score)
    }

    @Test
    fun multiPvReturnsThreeLines() = test {
        val info = engine.analyse(AnalysisRequest(START, multiPv = 3, limit = SearchLimit.Depth(10))).last()
        assertEquals(listOf(1, 2, 3), info.lines.map { it.multipv })
    }

    @Test
    fun stoppingAnInfiniteSearchIsQuick() = test {
        engine.analyse(AnalysisRequest(START)).first() // cancels the collection, which sends stop
        val time = measureTime { engine.bestMove(SearchRequest(START, limit = SearchLimit.Depth(1))) }
        assertTrue(time < 3.seconds, "took $time")
    }
}
