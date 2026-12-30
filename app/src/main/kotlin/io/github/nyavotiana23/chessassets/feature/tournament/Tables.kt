package io.github.nyavotiana23.chessassets.feature.tournament

import android.content.res.Resources
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.tournament.CardLine
import io.github.nyavotiana23.chessassets.core.tournament.EntryKind
import io.github.nyavotiana23.chessassets.core.tournament.Standing
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.history
import io.github.nyavotiana23.chessassets.ui.designsystem.notation
import java.util.Locale

private const val RANK = 44
private const val NAME = 150
private const val NUMBER = 52
private const val CELL = 56

fun tiebreakText(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.getDefault(), "%.2f", value).trimEnd('0')

val Player.titledName: String get() = listOfNotNull(title?.name, fullName).joinToString(" ")

fun Resources.standingsTable(state: TournamentState, standings: List<Standing>): Table {
    val codes = if (state.knockoutMatches.isEmpty()) state.config.tiebreaks else emptyList()
    val headers = listOf(
        getString(R.string.t_col_rank),
        getString(R.string.t_col_name),
        getString(R.string.t_col_rating),
        getString(R.string.t_col_points),
    ) + codes.map { it.code } + getString(R.string.t_col_games)
    val rows = standings.map { row ->
        listOf(row.rankLabel, row.player.titledName, row.player.rating?.toString().orEmpty(), row.points.display()) +
            row.tiebreaks.map { tiebreakText(it.value) } + row.gamesPlayed.toString()
    }
    return Table(headers, rows, listOf(RANK, NAME, NUMBER, NUMBER) + codes.map { CELL } + NUMBER)
}

fun Resources.pairingsTable(state: TournamentState, roundNumber: Int): Table {
    val round = state.rounds.getOrNull(roundNumber - 1)
    val history = state.history(roundNumber - 1)
    fun label(id: PlayerId): String {
        val player = state.players.getValue(id)
        val points = Score(history.getValue(id).sumOf { it.points.halfPoints })
        return "${player.titledName} (${player.rating ?: "-"}, ${points.display()})"
    }
    val headers = listOf(R.string.t_col_board, R.string.t_col_white, R.string.t_col_result, R.string.t_col_black).map(::getString)
    val boards = round?.boards.orEmpty().map {
        listOf(it.number.toString(), label(it.white), it.result?.notation.orEmpty(), label(it.black))
    }
    val byes = round?.byes.orEmpty().map { listOf("", label(it.player), it.points.display(), getString(it.kind.title)) }
    return Table(headers, boards + byes, listOf(RANK, NAME + CELL, CELL, NAME + CELL))
}

/** Row i against column j, one entry per meeting (PRD F2.29). */
fun Resources.crossTableData(state: TournamentState, calculator: StandingsCalculator = StandingsCalculator()): Table {
    val table = calculator.crossTable(state)
    val headers = listOf(getString(R.string.t_col_no), getString(R.string.t_col_name)) +
        table.rows.indices.map { (it + 1).toString() } + getString(R.string.t_col_points)
    val rows = table.rows.mapIndexed { i, row ->
        listOf((i + 1).toString(), row.player.titledName) + table.cells[i].mapIndexed { j, meetings ->
            if (i == j) "×" else meetings.joinToString(" ") { if (it.kind == EntryKind.PENDING) "·" else it.points.display() }
        } + row.points.display()
    }
    return Table(headers, rows, listOf(RANK, NAME) + table.rows.map { RANK } + NUMBER)
}

/** One column per round: colour, opponent's position in this table, points. */
fun Resources.progressTableData(state: TournamentState, calculator: StandingsCalculator = StandingsCalculator()): Table {
    val table = calculator.progressTable(state)
    val position = table.withIndex().associate { it.value.standing.player.id to it.index + 1 }
    fun cell(line: CardLine): String {
        val opponent = line.opponent ?: return if (line.kind == EntryKind.ABSENT) "–" else "bye ${line.points.display()}"
        val colour = line.color?.name?.first()?.toString().orEmpty()
        val points = if (line.kind == EntryKind.PENDING) "·" else line.points.display()
        return "$colour${position[opponent.id]} $points"
    }
    val headers = listOf(getString(R.string.t_col_no), getString(R.string.t_col_name)) +
        (1..state.rounds.size).map { getString(R.string.t_col_round, it) } + getString(R.string.t_col_points)
    val rows = table.mapIndexed { i, row ->
        listOf((i + 1).toString(), row.standing.player.titledName) + row.rounds.map(::cell) + row.standing.points.display()
    }
    return Table(headers, rows, listOf(RANK, NAME) + (1..state.rounds.size).map { CELL } + NUMBER)
}
