package io.github.nyavotiana23.chessassets.tools.openingbuilder

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveConversionException
import com.github.bhlangonijr.chesslib.move.MoveList
import java.io.BufferedReader
import java.io.File
import java.util.zip.ZipInputStream

private const val MIN_RATING = 2200
private const val MAX_PLIES = 40
private const val CHUNK = 20_000
private val TAG = Regex("""\[(\w+) "(.*)"]""")
private val COMMENT = Regex("""\{[^}]*}""")
private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")

/** What the tree needs from one PGN game: its first [MAX_PLIES] moves in SAN. */
internal class RawGame(val sans: List<String>, val result: String, val rating: Int)

/** A replayed game: move `i` goes from position `keys[i]` to `keys[i + 1]`. */
private class Replay(val raw: RawGame, val keys: LongArray, val moves: List<String>)

/**
 * Adds the opening tree of the PGN [files] (`.pgn`, or `.zip` of PGN) to [book]: rated Rapid and Classical games between
 * players of 2200 or more, up to ply 40, keeping the positions reached in at least [minGames] games (PRD F5.1).
 * Returns the number of games used.
 */
fun addGames(book: Book, files: List<File>, minGames: Int = 30): Int {
    val games = files.flatMap { file ->
        file.pgnReader().use { reader ->
            readGames(reader).chunked(CHUNK).flatMap { it.parallelStream().map(::replay).toList().filterNotNull() }.toList()
        }.also { println("${file.name}: ${it.size} games") }
    }
    val frequent = frequentKeys(games, minGames)
    for (game in games) {
        val seen = mutableSetOf<Edge>()
        game.moves.forEachIndexed { ply, uci ->
            val edge = Edge(game.keys[ply], uci)
            if (game.keys[ply + 1] !in frequent || !seen.add(edge)) return@forEachIndexed
            // A transposition can make a move popular from a position that is not.
            for (reached in ply..ply + 1) {
                book.positions.getOrPut(game.keys[reached]) { PositionInfo(fenAfter(game.raw.sans.take(reached))) }
            }
            book.moves.getOrPut(edge) { EdgeInfo(game.raw.sans[ply]) }.count(game.raw)
        }
    }
    return games.size
}

private fun EdgeInfo.count(game: RawGame) {
    when (game.result) {
        "1-0" -> white++
        "0-1" -> black++
        else -> draws++
    }
    ratingSum += game.rating
}

/** Positions reached in at least [minGames] games. Sorting a flat array avoids boxing tens of millions of keys. */
private fun frequentKeys(games: List<Replay>, minGames: Int): Set<Long> {
    val all = LongArray(games.sumOf { it.keys.size })
    var end = 0
    for (game in games) {
        // A repetition is still one game.
        for (key in game.keys.distinct()) all[end++] = key
    }
    all.sort(0, end)
    val frequent = HashSet<Long>()
    for (i in minGames - 1 until end) if (all[i] == all[i - minGames + 1]) frequent += all[i]
    return frequent
}

private fun replay(game: RawGame): Replay? {
    val played = try {
        MoveList().apply { loadFromSan(game.sans.joinToString(" ")) }
    } catch (_: MoveConversionException) {
        return null
    }
    val board = Board()
    val keys = LongArray(played.size + 1)
    keys[0] = positionKey(board.fen)
    played.forEachIndexed { index, move ->
        board.doMove(move)
        keys[index + 1] = positionKey(board.fen)
    }
    // Interned: a few thousand distinct moves are shared by millions of entries.
    return Replay(game, keys, played.map { it.toString().intern() })
}

private fun fenAfter(sans: List<String>): String {
    val board = Board()
    if (sans.isNotEmpty()) MoveList().apply { loadFromSan(sans.joinToString(" ")) }.forEach { board.doMove(it) }
    return board.fen
}

/** The games of a Lichess PGN export that belong in the tree; the others are skipped without being parsed. */
internal fun readGames(reader: BufferedReader): Sequence<RawGame> = sequence {
    var tags = mutableMapOf<String, String>()
    val text = StringBuilder()
    for (line in reader.lineSequence() + "[") {
        if (line.startsWith("[")) {
            if (text.isNotEmpty()) {
                rawGame(tags, text.toString())?.let { yield(it) }
                tags = mutableMapOf()
                text.clear()
            }
            TAG.matchEntire(line)?.let { tags[it.groupValues[1]] = it.groupValues[2] }
        } else if (line.isNotBlank()) {
            text.append(line).append(' ')
        }
    }
}

private fun rawGame(tags: Map<String, String>, text: String): RawGame? {
    val event = tags["Event"].orEmpty()
    val slow = "Rapid" in event || "Classical" in event
    val white = tags["WhiteElo"]?.toIntOrNull() ?: 0
    val black = tags["BlackElo"]?.toIntOrNull() ?: 0
    val result = tags["Result"]
    if (!slow || event.startsWith("Casual") || minOf(white, black) < MIN_RATING) return null
    if (result == null || result == "*") return null
    val sans = text.replace(COMMENT, " ").splitToSequence(' ')
        .filterNot { it.isEmpty() || it in RESULTS || it[0].isDigit() }
        .map { it.trimEnd('?', '!').intern() }.take(MAX_PLIES).toList()
    return if (sans.isEmpty()) null else RawGame(sans, result, (white + black) / 2)
}

private fun File.pgnReader(): BufferedReader = if (extension == "zip") {
    ZipInputStream(inputStream().buffered()).apply { requireNotNull(nextEntry) { "$name is empty" } }.bufferedReader()
} else {
    bufferedReader()
}
