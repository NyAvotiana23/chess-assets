package io.github.nyavotiana23.chessassets.engine

import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.EngineError
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.chess.SearchRequest
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

class UciTest {
    private val spawned = mutableListOf<FakeEngine>()

    private fun engine(idle: Duration = 1.minutes, onGo: FakeEngine.(String) -> List<String>): UciEngine {
        val spawn = { FakeEngine(onGo).also { spawned += it } }
        return UciEngine(StockfishProcess(spawn, CoroutineScope(SupervisorJob() + Dispatchers.IO), idle), 8, 64)
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(1.minutes) { block() } }

    private fun info(depth: Int, multipv: Int, score: String = "cp 30") =
        "info depth $depth seldepth 2 multipv $multipv score $score nodes 100 nps 5000 pv e2e4 e7e5"

    @Test
    fun parsesInfoLines() {
        val line = parseInfo("info depth 7 multipv 2 score mate -3 nodes 12 nps 34 hashfull 0 pv a2a3 b7b6")!!
        assertEquals(EngineScore.Mate(-3), line.score)
        assertEquals(listOf(7L, 2L, 12L, 34L), listOf(line.depth.toLong(), line.multipv.toLong(), line.nodes, line.nps))
        assertEquals(listOf("a2a3", "b7b6"), line.pv)
        assertNull(parseInfo("info depth 7 score cp 3 lowerbound pv a2a3"))
        assertNull(parseInfo("info depth 7 score cp 3 upperbound pv a2a3"))
        assertNull(parseInfo("info string score cp 1 pv x"))
        assertNull(parseInfo("info depth 9 currmove e2e4"))
    }

    @Test
    fun aggregatesMultiPvBlocksAndSendsTheCommands() = test {
        // Only two legal moves although three lines are asked.
        val engine = engine { listOf(info(1, 1), info(1, 2), info(2, 1), info(2, 2, "cp -5"), "bestmove e2e4") }
        engine.configure(EngineOptions(threads = 99, hashMb = 999))
        val results = engine.analyse(AnalysisRequest(START, listOf("e2e4"), multiPv = 3, limit = SearchLimit.Depth(2))).toList()
        assertEquals(2, results.last().depth)
        assertEquals(listOf(1, 2), results.last().lines.map { it.multipv })
        assertEquals(EngineScore.Cp(-5), results.last().lines[1].score)
        val commands = spawned.single().commands
        assertTrue("setoption name Threads value 8" in commands)
        assertTrue("setoption name Hash value 64" in commands)
        assertTrue("setoption name MultiPV value 3" in commands)
        assertTrue("position fen $START moves e2e4" in commands)
        assertTrue("go depth 2" in commands)
    }

    @Test
    fun cancellingAnAnalysisSendsStop() = test {
        val engine = engine { listOf(info(1, 1)) }
        engine.analyse(AnalysisRequest(START)).first()
        withTimeout(2000.milliseconds) { while ("stop" !in spawned.single().commands) delay(10) }
    }

    @Test
    fun aNewSearchStopsTheRunningOne() = test {
        val engine = engine { if (it == "go infinite") listOf(info(1, 1)) else listOf("bestmove d2d4") }
        val analysis = async { engine.analyse(AnalysisRequest(START)).toList() }
        while (spawned.isEmpty() || "go infinite" !in spawned.single().commands) delay(10)
        assertEquals("d2d4", engine.bestMove(SearchRequest(START, limit = SearchLimit.MoveTime(10))).uci)
        analysis.await()
        val commands = spawned.single().commands
        assertTrue(commands.indexOf("stop") < commands.indexOf("go movetime 10"))
    }

    @Test
    fun restartsOnceAfterACrashThenFails() = test {
        var crashes = 1
        val engine = engine {
            if (crashes-- > 0) {
                crash()
                emptyList()
            } else {
                listOf("bestmove d2d4 ponder d7d5")
            }
        }
        val move = engine.bestMove(SearchRequest(START, limit = SearchLimit.Clock(1000, 1000)))
        assertEquals("d2d4" to "d7d5", move.uci to move.ponder)
        assertEquals(2, spawned.size)
        crashes = 2
        assertFailsWith<EngineError.Crashed> { engine.bestMove(SearchRequest(START, limit = SearchLimit.Depth(1))) }
    }

    @Test
    fun stopsTheProcessWhenIdle() = test {
        val engine = engine(idle = 100.milliseconds) { listOf("bestmove d2d4") }
        engine.bestMove(SearchRequest(START, limit = SearchLimit.Depth(1)))
        while (!spawned.single().destroyed) delay(20)
        engine.bestMove(SearchRequest(START, limit = SearchLimit.Depth(1)))
        assertEquals(2, spawned.size)
    }

    @Test
    fun rejectsInvalidInputAndReportsNoMove() = test {
        val engine = engine { listOf("info depth 0 score mate 0", "bestmove (none)") }
        listOf("garbage", "8/8/8/8/8/8/8/8 w - - 0 1", "$START\nquit").forEach {
            assertFailsWith<EngineError.IllegalPosition> { engine.bestMove(SearchRequest(it, limit = SearchLimit.Depth(1))) }
        }
        assertFailsWith<EngineError.IllegalPosition> {
            engine.bestMove(SearchRequest(START, listOf("e2e4\nquit"), SearchLimit.Depth(1)))
        }
        assertFailsWith<EngineError.IllegalPosition> { engine.bestMove(SearchRequest(START, limit = SearchLimit.Depth(1))) }
    }
}
