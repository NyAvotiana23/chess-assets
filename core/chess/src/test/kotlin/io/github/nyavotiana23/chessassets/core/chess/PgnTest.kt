package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.GameResult
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class PgnTest {
    private val games = Pgn.parseAll(File("../../testdata/pgn/annotated.pgn").readText())

    @Test
    fun readsTagsCommentsNagsVariationsAndEvals() {
        assertEquals(2, games.size)
        val game = games[0]
        assertEquals(emptyList(), game.warnings)
        assertEquals("Casual \"blitz\"", game.tags["Event"])
        assertEquals(GameResult.WHITE_WINS, game.result)
        assertEquals("Start", game.tree.root.comment)
        val line = game.tree.mainLine()
        assertEquals(listOf("e4", "e5", "Qh5", "Nc6", "Bc4", "Nf6", "Qxf7#"), line.drop(1).map { it.san })
        assertEquals(EngineScore.Cp(35), line[1].eval)
        assertEquals("[%clk 0:03:00] best by test", line[1].comment)
        assertEquals(listOf(6), line[3].nags)
        assertEquals(EngineScore.Mate(1), line[6].eval)
        val sicilian = game.tree.node(line[1].children[1])
        assertEquals("c5", sicilian.san)
        assertEquals(listOf(14), sicilian.nags)
        assertEquals(listOf("Nf3", "c3"), sicilian.children.map { game.tree.node(it).san })
    }

    @Test
    fun readsACustomStartPosition() {
        val game = games[1]
        assertNull(game.result)
        assertEquals("4k3/8/8/8/8/8/4P3/4K3 b - - 0 40", game.tree.root.position.fen)
        assertEquals(listOf("Kd7", "e4", "Ke6"), game.tree.mainLine().drop(1).map { it.san })
        assertEquals("or", game.tree.node(game.tree.mainLine()[1].children[1]).comment)
    }

    @Test
    fun writeThenParseKeepsEverything() {
        for (game in games) {
            val text = Pgn.write(game, includeEvals = true)
            val again = Pgn.parseAll(text).single()
            assertEquals(emptyList(), again.warnings, text)
            assertEquals(game.result, again.result)
            assertEquals(shape(game.tree, game.tree.rootId), shape(again.tree, again.tree.rootId), text)
            assertEquals(text, Pgn.write(again, includeEvals = true))
        }
        assertTrue("Qh5?!" in Pgn.write(games[0]))
        assertTrue("%eval" !in Pgn.write(games[0]).replace("[%clk 0:03:00]", ""))
    }

    private fun shape(tree: GameTree, id: NodeId): String = tree.node(id).let { node ->
        "${node.san}|${node.comment}|${node.nags}|${node.eval}(${node.children.joinToString { shape(tree, it) }})"
    }

    @Test
    fun neverThrowsOnBadInput() {
        val bad = Pgn.parseAll("1. e4 e5 2. Ke3 Nc6 (2... d6) 3. d4 1-0\n\n[Event \"x\"]\n\n1. d4 *")
        assertEquals(2, bad.size)
        assertEquals(listOf("e4", "e5"), bad[0].tree.mainLine().drop(1).map { it.san })
        assertTrue(bad[0].warnings.single().contains("Ke3"))
        assertEquals(GameResult.WHITE_WINS, bad[0].result)
        assertEquals("d4", bad[1].tree.mainLine()[1].san)
        listOf("", "(((", ")) } {", "[FEN \"junk\"]\n1. e4", "1. e4 ( ( e5 ) ) $999999999999 {unterminated").forEach {
            Pgn.parseAll(it)
        }
        val long = "x".repeat(100_000)
        assertEquals(long, Pgn.parseAll("[Event \"$long\"]\n\n1. e4 {$long} *").single().tags["Event"])
    }
}
