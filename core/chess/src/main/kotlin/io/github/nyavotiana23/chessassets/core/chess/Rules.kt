package io.github.nyavotiana23.chessassets.core.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece as LibPiece
import com.github.bhlangonijr.chesslib.Side as LibSide
import com.github.bhlangonijr.chesslib.Square as LibSquare
import com.github.bhlangonijr.chesslib.move.Move as LibMove
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.abs
import kotlinx.serialization.Serializable

@Serializable
enum class DrawReason { STALEMATE, INSUFFICIENT_MATERIAL, THREEFOLD, FIVEFOLD, FIFTY_MOVES, SEVENTY_FIVE_MOVES, AGREEMENT }

@Serializable
enum class WinReason { CHECKMATE, RESIGNATION, TIMEOUT, FORFEIT }

@Serializable
sealed interface GameOutcome {
    val result: GameResult

    @Serializable
    data class Win(val winner: Side, val reason: WinReason) : GameOutcome {
        override val result: GameResult get() = if (winner == Side.WHITE) GameResult.WHITE_WINS else GameResult.BLACK_WINS
    }

    @Serializable
    data class Draw(val reason: DrawReason) : GameOutcome {
        override val result: GameResult get() = GameResult.DRAW
    }
}

sealed interface FenResult {
    data class Ok(val position: Position) : FenResult

    /** The text is not a FEN. */
    data object Malformed : FenResult

    /** A FEN, but not a legal position. */
    data class Illegal(val errors: List<ValidationError>) : FenResult
}

private val SAN = Regex("([KQRBN])?([a-h])?([1-8])?[x:]?([a-h][1-8])(?:=?([QRBNqrbn]))?")

/**
 * Chess rules over our own types. chesslib stays an implementation detail behind this object.
 * Every function except [fromFen] expects a playable position (one king per side).
 */
object Rules {
    fun legalMoves(position: Position): List<Move> = board(position).legalMoves().map { it.toMove() }

    /** @throws IllegalArgumentException when [move] is not legal in [position]. */
    fun play(position: Position, move: Move): Position {
        val board = board(position)
        val lib = requireNotNull(board.legalMoves().firstOrNull { it.toMove() == move }) {
            "illegal move ${move.uci} in ${position.fen}"
        }
        board.doMove(lib)
        return requireNotNull(Position.parse(board.fen))
    }

    fun isCheck(position: Position): Boolean = board(position).isKingAttacked

    fun isCheckmate(position: Position): Boolean = board(position).let { it.isKingAttacked && it.legalMoves().isEmpty() }

    fun isStalemate(position: Position): Boolean = board(position).let { !it.isKingAttacked && it.legalMoves().isEmpty() }

    /** K v K, a single minor piece, or only bishops that all stand on squares of one colour. */
    fun isInsufficientMaterial(position: Position): Boolean {
        val others = position.pieces().filterValues { it.type != PieceType.KING }
        if (others.size <= 1) {
            return others.values.all { it.type == PieceType.KNIGHT || it.type == PieceType.BISHOP }
        }
        return others.values.all { it.type == PieceType.BISHOP } &&
            others.keys.map { (it.file + it.rank) % 2 }.distinct().size == 1
    }

    /** True when [by] attacks [square]. */
    fun isAttacked(position: Position, square: Square, by: Side): Boolean =
        board(position).squareAttackedBy(square.toLib(), if (by == Side.WHITE) LibSide.WHITE else LibSide.BLACK) != 0L

    /** SAN of a legal [move], with check and mate suffixes. */
    fun san(position: Position, move: Move): String {
        val legal = legalMoves(position)
        require(move in legal) { "illegal move ${move.uci} in ${position.fen}" }
        val piece = requireNotNull(position.pieceAt(move.from))
        val after = play(position, move)
        val suffix = when {
            isCheckmate(after) -> "#"
            isCheck(after) -> "+"
            else -> ""
        }
        if (piece.type == PieceType.KING && abs(move.to.file - move.from.file) == 2) {
            return (if (move.to.file == 6) "O-O" else "O-O-O") + suffix
        }
        val isPawn = piece.type == PieceType.PAWN
        val capture = position.pieceAt(move.to) != null || (isPawn && move.from.file != move.to.file)
        val text = StringBuilder()
        if (isPawn) {
            if (capture) text.append('a' + move.from.file)
        } else {
            text.append(piece.type.letter.uppercaseChar())
            val rivals = legal.filter { it.to == move.to && it.from != move.from && position.pieceAt(it.from) == piece }
            if (rivals.isNotEmpty()) {
                when {
                    rivals.none { it.from.file == move.from.file } -> text.append('a' + move.from.file)
                    rivals.none { it.from.rank == move.from.rank } -> text.append(move.from.rank + 1)
                    else -> text.append(move.from.name)
                }
            }
        }
        if (capture) text.append('x')
        text.append(move.to.name)
        move.promotion?.let { text.append('=').append(it.letter.uppercaseChar()) }
        return text.append(suffix).toString()
    }

    /** Returns null when [san] is not a legal move in [position]. */
    fun parseSan(position: Position, san: String): Move? {
        val text = san.trim().trimEnd('+', '#', '!', '?').replace('0', 'O')
        val legal = legalMoves(position)
        if (text == "O-O" || text == "O-O-O") {
            val file = if (text == "O-O") 6 else 2
            return legal.firstOrNull {
                position.pieceAt(it.from)?.type == PieceType.KING && it.to.file == file && abs(it.to.file - it.from.file) == 2
            }
        }
        val match = SAN.matchEntire(text) ?: return null
        val letter = match.groupValues[1]
        val file = match.groupValues[2]
        val rank = match.groupValues[3]
        val target = match.groupValues[4]
        val promotion = match.groupValues[5]
        val type = if (letter.isEmpty()) PieceType.PAWN else PieceType.fromLetter(letter[0])
        val promoted = promotion.firstOrNull()?.let(PieceType::fromLetter)
        return legal.singleOrNull {
            it.to.name == target && position.pieceAt(it.from)?.type == type && it.promotion == promoted &&
                (file.isEmpty() || it.from.file == file[0] - 'a') && (rank.isEmpty() || it.from.rank == rank[0] - '1') &&
                // "d5" never means a capture from another file.
                (type != PieceType.PAWN || file.isNotEmpty() || it.from.file == it.to.file)
        }
    }

    fun fromFen(fen: String): FenResult {
        val position = Position.parse(fen) ?: return FenResult.Malformed
        val errors = PositionValidator.validate(position)
        return if (errors.isEmpty()) FenResult.Ok(position) else FenResult.Illegal(errors)
    }

    /**
     * How the game stands after the positions [history] (oldest first, current last): an automatic end
     * (mate, stalemate, insufficient material, fivefold, 75 moves) or null when the game goes on.
     * For a [GameTree] line pass `tree.pathTo(id).map { it.position }`.
     */
    fun outcome(history: List<Position>): GameOutcome? {
        val current = history.last()
        val board = board(current)
        if (board.legalMoves().isEmpty()) {
            return if (board.isKingAttacked) {
                GameOutcome.Win(current.sideToMove.opposite, WinReason.CHECKMATE)
            } else {
                GameOutcome.Draw(DrawReason.STALEMATE)
            }
        }
        return when {
            isInsufficientMaterial(current) -> GameOutcome.Draw(DrawReason.INSUFFICIENT_MATERIAL)
            repetitions(history) >= 5 -> GameOutcome.Draw(DrawReason.FIVEFOLD)
            current.halfmoveClock >= 150 -> GameOutcome.Draw(DrawReason.SEVENTY_FIVE_MOVES)
            else -> null
        }
    }

    /** The flag of [flagged] fell: a loss, or a draw when the other side has nothing to mate with (FIDE 6.9). */
    fun timeout(position: Position, flagged: Side): GameOutcome {
        val pieces = position.pieces().values.filter { it.type != PieceType.KING }
        val (own, other) = pieces.partition { it.side == flagged }
        // ponytail: covers the bare king and the lone minor against a bare king; rarer dead material counts as a win.
        val minor = other.singleOrNull()?.type.let { it == PieceType.BISHOP || it == PieceType.KNIGHT }
        return if (other.isEmpty() || (minor && own.isEmpty())) {
            GameOutcome.Draw(DrawReason.INSUFFICIENT_MATERIAL)
        } else {
            GameOutcome.Win(flagged.opposite, WinReason.TIMEOUT)
        }
    }

    /** A draw the player to move may claim now (threefold or fifty moves), or null. PRD F7.5. */
    fun claimableDraw(history: List<Position>): DrawReason? = when {
        repetitions(history) >= 3 -> DrawReason.THREEFOLD
        history.last().halfmoveClock >= 100 -> DrawReason.FIFTY_MOVES
        else -> null
    }

    /** How many times the last position of [history] has occurred, itself included. */
    private fun repetitions(history: List<Position>): Int {
        // Only positions since the last capture or pawn move can repeat.
        val recent = history.takeLast(history.last().halfmoveClock + 1)
        val key = PositionKey.of(history.last())
        return recent.count { PositionKey.of(it) == key }
    }

    private fun board(position: Position): Board = Board().apply { loadFromFen(position.fen) }

    private fun Square.toLib(): LibSquare = LibSquare.squareAt(index)

    private fun LibSquare.toSquare(): Square = Square.ofIndex(ordinal)

    private fun LibMove.toMove(): Move =
        Move(from.toSquare(), to.toSquare(), promotion.takeIf { it != LibPiece.NONE }?.let { PieceType.fromLetter(it.fenSymbol[0]) })
}
