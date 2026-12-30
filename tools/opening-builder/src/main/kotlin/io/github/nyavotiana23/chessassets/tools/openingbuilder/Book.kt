package io.github.nyavotiana23.chessassets.tools.openingbuilder

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveList

/** One row of the TSV files. */
data class Line(val eco: String, val name: String, val pgn: String)

data class NamedOpening(val line: Line, val key: Long)

data class Edge(val key: Long, val uci: String)

data class EdgeInfo(val san: String, var lines: Int)

/** [positions] maps every position of every line to its name, null when the position is not named. */
data class Book(val positions: Map<Long, Line?>, val moves: Map<Edge, EdgeInfo>, val openings: List<NamedOpening>)

private val MOVE_NUMBER = Regex("\\d+\\.+")

/**
 * The position key of a FEN: the only place this tool computes one. It must stay the scheme of
 * `core.chess.PositionKey`: chesslib's Zobrist key of the FEN with the move clocks set to "0 0".
 */
fun positionKey(fen: String): Long {
    val board = Board()
    board.loadFromFen(fen.split(' ').take(4).joinToString(" ") + " 0 0")
    return board.zobristKey
}

/** Columns: eco, name, pgn; the first line is the header. */
fun parseTsv(text: String): List<Line> = text.lineSequence().drop(1).filter { it.isNotBlank() }.map { row ->
    val (eco, name, pgn) = row.split('\t')
    Line(eco, name, pgn.trim())
}.toList()

fun buildBook(lines: List<Line>): Book {
    val positions = LinkedHashMap<Long, Line?>()
    val moves = LinkedHashMap<Edge, EdgeInfo>()
    val openings = mutableListOf<NamedOpening>()
    // Shortest first: when two names reach the same position, the more basic line keeps it.
    for (line in lines.sortedBy { it.pgn.length }) {
        val sans = line.pgn.split(' ').filterNot { MOVE_NUMBER.matches(it) }
        val played = MoveList().apply { loadFromSan(line.pgn) }
        require(played.size == sans.size) { "cannot replay ${line.name}: ${line.pgn}" }
        val board = Board()
        var key = positionKey(board.fen)
        positions.putIfAbsent(key, null)
        val seen = mutableSetOf<Edge>()
        played.forEachIndexed { index, move ->
            val edge = Edge(key, move.toString())
            if (seen.add(edge)) moves.getOrPut(edge) { EdgeInfo(sans[index], 0) }.lines++
            require(board.doMove(move, true)) { "illegal move ${sans[index]} in ${line.name}" }
            key = positionKey(board.fen)
            positions.putIfAbsent(key, null)
        }
        if (positions[key] == null) positions[key] = line
        openings += NamedOpening(line, key)
    }
    return Book(positions, moves, openings)
}
