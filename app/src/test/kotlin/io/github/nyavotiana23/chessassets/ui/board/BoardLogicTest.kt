package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.ui.geometry.Offset
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

private fun square(name: String) = requireNotNull(Square.parse(name))

private fun move(uci: String) = requireNotNull(Move.parse(uci))

private fun position(fen: String) = requireNotNull(Position.parse(fen))

class BoardLogicTest {
    @Test
    fun mapsSquaresAndPixelsForBothOrientations() {
        val white = BoardGeometry(10f, 5f, Side.WHITE)
        val black = white.copy(orientation = Side.BLACK)
        assertEquals(Offset(5f, 75f), white.topLeft(square("a1")))
        assertEquals(Offset(75f, 5f), black.topLeft(square("a1")))
        for (geometry in listOf(white, black)) {
            Square.all.forEach { assertEquals(it, geometry.squareAt(geometry.center(it))) }
        }
        assertNull(white.squareAt(Offset(4f, 40f)))
        assertNull(white.squareAt(Offset(40f, 85f)))
    }

    @Test
    fun animatesCastlingCapturesAndPromotions() {
        fun after(fen: String, uci: String) = transition(position(fen), Rules.play(position(fen), move(uci)))
        val castling = after("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1", "e1g1")
        assertEquals(setOf("e1g1", "h1f1"), castling.motions.map { it.from.name + it.to.name }.toSet())
        val capture = after("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5")
        assertEquals("e4d5", capture.motions.single().let { it.from.name + it.to.name })
        assertEquals(setOf(square("d5")), capture.fading.keys)
        val promotion = after("4k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7a8q")
        assertEquals(PieceType.QUEEN, promotion.motions.single().piece.type)
        assertTrue(promotion.fading.isEmpty())
        val enPassant = after("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6")
        assertEquals(setOf(square("d5")), enPassant.fading.keys)
    }

    @Test
    fun controllerPlaysPremovesAndTakesBack() {
        val board = BoardController()
        board.onIntent(BoardIntent.Tap(square("e2")))
        assertEquals(2, board.boardState().legalMoves.size)
        assertEquals(move("e2e4"), board.onIntent(BoardIntent.MovePiece(move("e2e4"))))
        board.premoveSide = Side.WHITE
        assertNull(board.onIntent(BoardIntent.MovePiece(move("d2d4"))))
        assertTrue(board.play(move("e7e5")))
        assertEquals(move("d2d4"), board.playPremove())
        board.takeback(2)
        assertEquals(listOf("e2e4"), board.uciMoves)
        assertNull(board.onIntent(BoardIntent.MovePiece(move("e7e4"))))
    }

    @Test
    fun laysOutVariationsUnderTheMoveTheyReplace() {
        val tree = Pgn.parseAll("1. e4 e5 (1... c5 2. Nf3 (2. c3)) 2. Nf3 *").single().tree
        val text = moveRows(tree).map { row ->
            when (row) {
                is MoveRow.Main -> "${row.number}:${row.white?.node?.san}/${row.black?.node?.san}"
                is MoveRow.VariationRow -> "${row.depth}:" + row.moves.joinToString(" ") { it.node.san.orEmpty() }
            }
        }
        assertEquals(listOf("1:e4/e5", "1:c5 Nf3", "2:c3", "2:Nf3/null"), text)
    }

    @Test
    fun formatsEvaluationsAndMaterial() {
        assertEquals("+0.8", evalLabel(EngineScore.Cp(80)))
        assertEquals("−2.3", evalLabel(EngineScore.Cp(-230)))
        assertEquals("M3", evalLabel(EngineScore.Mate(3)))
        assertEquals("−M2", evalLabel(EngineScore.Mate(-2)))
        val balance = MaterialBalance.of(position("rnb1kbnr/pppppppp/8/8/8/8/PPPPPPP1/RNBQKBNR w KQkq - 0 1"))
        assertEquals(listOf(PieceType.QUEEN), balance.captured(Side.WHITE))
        assertEquals(listOf(PieceType.PAWN), balance.captured(Side.BLACK))
        assertEquals(8, balance.advantage(Side.WHITE))
        assertEquals(0, balance.advantage(Side.BLACK))
    }
}
