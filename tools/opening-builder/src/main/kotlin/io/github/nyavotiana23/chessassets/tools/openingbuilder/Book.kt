package io.github.nyavotiana23.chessassets.tools.openingbuilder

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveList
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PositionKey

/** One row of the TSV files. */
data class Line(val eco: String, val name: String, val pgn: String)

data class NamedOpening(val line: Line, val key: Long)

data class Edge(val key: Long, val uci: String)

/** [lines] counts the named openings through a move, the other counters its games; [ratingSum] is over those games. */
class EdgeInfo(val san: String) {
    var lines = 0
    var white = 0
    var draws = 0
    var black = 0
    var ratingSum = 0L
    val averageRating: Long get() = (white + draws + black).let { if (it == 0) 0 else ratingSum / it }
}

/** Centipawns or moves to mate, from White's point of view. */
data class Eval(val cp: Int?, val mate: Int?, val depth: Int)

/** [line] names the position, or is null. */
class PositionInfo(val fen: String, var line: Line? = null, @Volatile var eval: Eval? = null)

class Book(val positions: MutableMap<Long, PositionInfo>, val moves: MutableMap<Edge, EdgeInfo>, val openings: List<NamedOpening>)

private val MOVE_NUMBER = Regex("\\d+\\.+")

/** The position key of a FEN: delegates to `core.chess.PositionKey`, the scheme the app uses. */
fun positionKey(fen: String): Long = PositionKey.of(requireNotNull(Position.parse(fen)) { "bad FEN $fen" })

/** Columns: eco, name, pgn; the first line is the header. */
fun parseTsv(text: String): List<Line> = text.lineSequence().drop(1).filter { it.isNotBlank() }.map { row ->
    val (eco, name, pgn) = row.split('\t')
    Line(eco, name, pgn.trim())
}.toList()

fun buildBook(lines: List<Line>): Book {
    val positions = LinkedHashMap<Long, PositionInfo>()
    val moves = LinkedHashMap<Edge, EdgeInfo>()
    val openings = mutableListOf<NamedOpening>()
    // Shortest first: when two names reach the same position, the more basic line keeps it.
    for (line in lines.sortedBy { it.pgn.length }) {
        val sans = line.pgn.split(' ').filterNot { MOVE_NUMBER.matches(it) }
        val played = MoveList().apply { loadFromSan(line.pgn) }
        require(played.size == sans.size) { "cannot replay ${line.name}: ${line.pgn}" }
        val board = Board()
        var key = positionKey(board.fen)
        var position = positions.getOrPut(key) { PositionInfo(board.fen) }
        val seen = mutableSetOf<Edge>()
        played.forEachIndexed { index, move ->
            val edge = Edge(key, move.toString())
            if (seen.add(edge)) moves.getOrPut(edge) { EdgeInfo(sans[index]) }.lines++
            require(board.doMove(move, true)) { "illegal move ${sans[index]} in ${line.name}" }
            key = positionKey(board.fen)
            position = positions.getOrPut(key) { PositionInfo(board.fen) }
        }
        if (position.line == null) position.line = line
        openings += NamedOpening(line, key)
    }
    return Book(positions, moves, openings)
}
