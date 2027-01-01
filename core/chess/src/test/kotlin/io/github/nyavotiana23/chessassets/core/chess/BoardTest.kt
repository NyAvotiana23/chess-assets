package io.github.nyavotiana23.chessassets.core.chess

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class BoardTest {
    @Test
    fun fenRoundTrips() {
        val fens = listOf(Position.START_FEN, "r3k2r/8/8/3pP3/8/8/8/R3K2R w Kq d6 3 12")
        fens.forEach { assertEquals(it, Position.parse(it)?.fen) }
    }

    @Test
    fun rejectsMalformedFen() {
        val malformed = listOf("", "8/8/8 w - -", "9/8/8/8/8/8/8/8 w - - 0 1", "8/8/8/8/8/8/8/8 x - - 0 1")
        val counters = listOf("8/8/8/8/8/8/8/8 w - - -5 1", "8/8/8/8/8/8/8/8 w - - 2147483647 1", "8/8/8/8/8/8/8/8 w - - 0 -1")
        (malformed + counters).forEach {
            assertNull(Position.parse(it))
        }
    }

    @Test
    fun parsesSquaresAndMoves() {
        assertEquals("e4", Square.parse("e4")?.name)
        assertNull(Square.parse("i9"))
        assertEquals("e7e8q", Move.parse("e7e8q")?.uci)
        assertNull(Move.parse("e2"))
    }

    @Test
    fun promotesAndDeletesVariations() {
        fun node(id: Int, parent: Int?, vararg children: Int) =
            GameNode(NodeId(id), parent?.let(::NodeId), null, null, Position.START, children = children.map(::NodeId))
        val tree = GameTree(listOf(node(0, null, 1, 2), node(1, 0), node(2, 0, 3), node(3, 2)).associateBy { it.id }, NodeId(0))

        assertEquals(listOf(0, 2, 3), tree.promoteVariation(NodeId(3)).mainLine().map { it.id.value })
        assertEquals(setOf(0, 1), tree.deleteVariation(NodeId(2)).nodes.keys.map { it.value }.toSet())
        assertEquals(listOf(0, 2, 3), tree.pathTo(NodeId(3)).map { it.id.value })
    }

    @Test
    fun winChancesAreSymmetric() {
        assertEquals(50.0, WinChances.of(0))
        assertEquals(100.0, WinChances.of(300) + WinChances.of(-300), 1e-9)
    }
}
