package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import java.util.UUID

/** CSV player import and standings export (PRD F2.9, F2.31). */
object Csv {
    /**
     * Columns: last name, first name, gender, Elo, club, FIDE ID; separated by commas or semicolons.
     * A first line naming the columns is skipped.
     * @throws IllegalArgumentException naming the bad line.
     */
    fun readPlayers(text: String): List<Player> {
        val lines = text.removePrefix("\uFEFF").lines().withIndex().filter { it.value.isNotBlank() }
        val first = lines.firstOrNull()?.value ?: return emptyList()
        val separator = if (first.count { it == ';' } > first.count { it == ',' }) ';' else ','
        val header = split(first, separator).getOrNull(0)?.lowercase() in setOf("last name", "lastname", "last_name", "name", "nom")
        return lines.drop(if (header) 1 else 0).map { (index, line) ->
            val cells = split(line, separator)
            fun cell(i: Int) = cells.getOrNull(i)?.takeIf { it.isNotEmpty() }
            fun number(i: Int) = cell(i)?.let { requireNotNull(it.toLongOrNull()) { "Line ${index + 1}: '$it' is not a number" } }
            val lastName = requireNotNull(cell(0)) { "Line ${index + 1}: the last name is missing" }
            val rating = number(3)
            require(rating == null || rating in 0..MAX_RATING) { "Line ${index + 1}: impossible rating $rating" }
            Player(
                id = PlayerId(UUID.randomUUID().toString()),
                lastName = lastName,
                firstName = cell(1).orEmpty(),
                gender = when (cell(2)?.lowercase()?.firstOrNull()) {
                    'm', 'h' -> Gender.MALE
                    'f', 'w' -> Gender.FEMALE
                    else -> Gender.OTHER
                },
                rating = rating?.toInt()?.takeIf { it > 0 },
                club = cell(4),
                fideId = number(5),
            )
        }
    }

    /** Header plus one line per player, tiebreaks in the order of [codes]. */
    fun writeStandings(standings: List<Standing>, codes: List<TiebreakCode>): String {
        val header = listOf("Rank", "Last name", "First name", "Rating", "Club", "Points") + codes.map { it.code } + "Games"
        val rows = standings.map { row ->
            listOf(
                row.rankLabel,
                row.player.lastName,
                row.player.firstName,
                row.player.rating?.toString().orEmpty(),
                row.player.club.orEmpty(),
                number(row.points.toPoints()),
            ) + row.tiebreaks.map { number(it.value) } + row.gamesPlayed.toString()
        }
        return (listOf(header) + rows).joinToString("\r\n", postfix = "\r\n") { cells -> cells.joinToString(",", transform = ::escape) }
    }

    private const val MAX_RATING = 4000L

    private fun number(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private fun escape(cell: String): String {
        // A leading =, +, - or @ would be run as a formula by spreadsheets.
        val safe = if (cell.firstOrNull() in listOf('=', '+', '@') || (cell.startsWith("-") && cell.length > 1)) "'$cell" else cell
        return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }

    private fun split(line: String, separator: Char): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && line.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }
                c == '"' -> quoted = !quoted
                c == separator && !quoted -> {
                    cells += cell.toString().trim()
                    cell.clear()
                }
                else -> cell.append(c)
            }
            i++
        }
        cells += cell.toString().trim()
        return cells
    }
}
