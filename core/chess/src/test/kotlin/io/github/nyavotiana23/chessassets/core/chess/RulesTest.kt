package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

private const val KIWIPETE = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"

private fun position(fen: String) = requireNotNull(Position.parse(fen))

/** Plays SAN moves from [start]; returns every position, [start] first. */
private fun play(vararg sans: String, start: Position = Position.START): List<Position> =
    sans.runningFold(start) { p, san -> Rules.play(p, requireNotNull(Rules.parseSan(p, san)) { san }) }

class RulesTest {
    private fun perft(position: Position, depth: Int): Long {
        val moves = Rules.legalMoves(position)
        return if (depth == 1) moves.size.toLong() else moves.sumOf { perft(Rules.play(position, it), depth - 1) }
    }

    @Test
    fun perftStartPosition() {
        assertEquals(listOf(20L, 400L, 8902L, 197281L), (1..4).map { perft(Position.START, it) })
    }

    @Test
    fun perftKiwipete() {
        assertEquals(listOf(48L, 2039L, 97862L), (1..3).map { perft(position(KIWIPETE), it) })
    }

    @Test
    fun sanRoundTripsOnTacticalPositions() {
        val fens = listOf(
            KIWIPETE,
            "n1n5/PPPk4/8/8/8/8/4Kppp/5N1N w - - 0 1",
            "2k5/8/8/8/Q6Q/8/8/K6Q w - - 0 1",
        )
        for (position in fens.map(::position)) {
            for (move in Rules.legalMoves(position)) {
                assertEquals(move, Rules.parseSan(position, Rules.san(position, move)), "${position.fen} ${move.uci}")
            }
        }
    }

    @Test
    fun writesDisambiguatedCapturingAndPromotingSan() {
        fun san(fen: String, uci: String) = Rules.san(position(fen), requireNotNull(Move.parse(uci)))
        assertEquals("Qa1b2", san("4k3/8/8/8/8/Q7/6K1/Q1Q5 w - - 0 1", "a1b2"))
        assertEquals("Rab1", san("4k3/8/8/8/8/8/4K3/R1R5 w - - 0 1", "a1b1"))
        assertEquals("axb8=Q+", san("1r2k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7b8q"))
        assertEquals("O-O-O", san("4k3/8/8/8/8/8/8/R3K3 w Q - 0 1", "e1c1"))
        assertEquals("exd6", san("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 2", "e5d6"))
    }

    @Test
    fun castlingEnPassantAndPromotionUpdateTheBoard() {
        val castled = Rules.play(position("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), requireNotNull(Move.parse("e1g1")))
        assertEquals("r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1", castled.fen)
        val taken = play("e4", "a6", "e5", "d5", "exd6").last()
        assertNull(taken.pieceAt(requireNotNull(Square.parse("d5"))))
        val promoted = Rules.play(position("4k3/P7/8/8/8/8/8/4K3 w - - 0 1"), requireNotNull(Move.parse("a7a8n")))
        assertEquals('N', promoted.pieceAt(requireNotNull(Square.parse("a8")))?.fenChar)
        // Capturing a rook on its square removes the right.
        val rookTaken = Rules.play(position("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), requireNotNull(Move.parse("a1a8")))
        assertEquals("Kk", rookTaken.castling.toFen())
    }

    @Test
    fun detectsMateStalemateAndMaterial() {
        val mate = play("f3", "e5", "g4", "Qh4#")
        assertTrue(Rules.isCheckmate(mate.last()))
        assertEquals(GameOutcome.Win(Side.BLACK, WinReason.CHECKMATE), Rules.outcome(mate))
        val stalemate = position("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(Rules.isStalemate(stalemate))
        assertEquals(GameOutcome.Draw(DrawReason.STALEMATE), Rules.outcome(listOf(stalemate)))
    }

    @Test
    fun timeoutNeedsMatingMaterial() {
        fun flagged(fen: String) = Rules.timeout(requireNotNull(Position.parse(fen)), flagged = Side.WHITE)
        val loss = GameOutcome.Win(Side.BLACK, WinReason.TIMEOUT)
        val draw = GameOutcome.Draw(DrawReason.INSUFFICIENT_MATERIAL)
        assertEquals(draw, flagged("4k3/8/8/8/8/8/8/Q3K3 w - -"))
        assertEquals(draw, flagged("4k1n1/8/8/8/8/8/8/4K3 w - -"))
        // A helpmate is possible with a white pawn on the board.
        assertEquals(loss, flagged("4k1n1/8/8/8/8/8/P7/4K3 w - -"))
        assertEquals(loss, flagged("4k3/p7/8/8/8/8/8/4K3 w - -"))
        listOf("4k3/8/8/8/8/8/8/4K3 w - - 0 1", "4k3/8/8/8/8/8/8/4KN2 w - - 0 1", "2b1k3/8/8/8/8/8/8/4KB2 w - - 0 1")
            .forEach { assertTrue(Rules.isInsufficientMaterial(position(it)), it) }
        listOf("4kn2/8/8/8/8/8/8/4KN2 w - - 0 1", "4k3/8/8/8/8/8/P7/4K3 w - - 0 1")
            .forEach { assertTrue(!Rules.isInsufficientMaterial(position(it)), it) }
    }

    @Test
    fun claimsThreefoldAndEndsOnFivefold() {
        val shuffle = arrayOf("Nf3", "Nf6", "Ng1", "Ng8")
        assertNull(Rules.claimableDraw(play(*shuffle)))
        assertEquals(DrawReason.THREEFOLD, Rules.claimableDraw(play(*shuffle, *shuffle)))
        assertNull(Rules.outcome(play(*shuffle, *shuffle, *shuffle)))
        assertEquals(GameOutcome.Draw(DrawReason.FIVEFOLD), Rules.outcome(play(*shuffle, *shuffle, *shuffle, *shuffle)))
    }

    @Test
    fun claimsFiftyMovesAndEndsOnSeventyFive() {
        fun rooks(clock: Int) = listOf(position("4k3/8/8/8/8/8/8/R3K3 w - - $clock 90"))
        assertNull(Rules.claimableDraw(rooks(99)))
        assertEquals(DrawReason.FIFTY_MOVES, Rules.claimableDraw(rooks(100)))
        assertEquals(GameOutcome.Draw(DrawReason.SEVENTY_FIVE_MOVES), Rules.outcome(rooks(150)))
    }

    @Test
    fun positionKeyIgnoresClocksAndUselessEnPassant() {
        fun key(fen: String) = PositionKey.of(position(fen))
        val withEp = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        assertEquals(key(withEp), key(withEp.replace(" e3 0 1", " - 5 9")))
        val real = "4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 1"
        assertNotEquals(key(real), key(real.replace("e3", "-")))
        // Pinned value: changing the scheme invalidates openings.db.
        assertEquals(-4023440654941972366L, PositionKey.of(Position.START))
    }

    @Test
    fun validatesEditorPositions() {
        fun errors(fen: String) = PositionValidator.validate(position(fen))
        assertEquals(emptyList(), errors(Position.START_FEN))
        assertEquals(listOf<ValidationError>(ValidationError.MissingKing(Side.BLACK)), errors("8/8/8/8/8/8/8/4K3 w - - 0 1"))
        assertEquals(listOf<ValidationError>(ValidationError.TooManyKings(Side.WHITE, 2)), errors("4k3/8/8/8/8/8/8/3KK3 w - - 0 1"))
        assertTrue(errors("P3k3/8/8/8/8/8/8/4K3 w - - 0 1").single() is ValidationError.PawnOnBackRank)
        assertEquals(listOf<ValidationError>(ValidationError.OpponentInCheck(Side.BLACK)), errors("4k3/8/8/8/8/8/4R3/4K3 w - - 0 1"))
        assertTrue(errors("4k3/8/8/8/8/8/8/4K3 w K - 0 1").single() is ValidationError.InvalidCastlingRight)
        assertTrue(errors("4k3/8/8/8/8/8/8/4K3 w - e6 0 1").single() is ValidationError.InvalidEnPassant)
        assertTrue(errors("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1").isEmpty())
        assertTrue(errors("4k3/8/8/8/8/P7/PPPPPPPP/4K3 w - - 0 1").single() is ValidationError.TooManyPieces)
        assertEquals(FenResult.Malformed, Rules.fromFen("nonsense"))
    }
}
