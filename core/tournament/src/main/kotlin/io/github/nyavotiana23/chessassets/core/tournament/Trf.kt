package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Scoring
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.model.Title
import java.util.Locale

/*
 * TRF16 / TRF-2026 with the JaVaFo extensions (XXR, XXC, XXA) and bbpPairings' point system lines (BBx).
 * Player line columns (from 1): 5-8 starting rank, 10 sex, 11-13 title, 15-47 name, 49-52 rating,
 * 58-68 FIDE ID, 70-79 birth date, 81-84 points, 86-89 rank, then 10 columns per round from 92.
 */
private const val NAME_WIDTH = 33
private const val ROUNDS_START = 91
private const val ROUND_WIDTH = 10

object TrfWriter {
    /** TRF-2026, for export. */
    fun write(state: TournamentState): String = write(state, pairingRound = null)

    /** With [pairingRound], the input of bbpPairings to pair that round. */
    internal fun write(state: TournamentState, pairingRound: Int?): String {
        val config = state.config
        val history = state.history()
        val order = state.seeding
        val number = order.withIndex().associate { it.value to it.index + 1 }
        val ranks = StandingsCalculator().standings(state).associate { it.player.id to it.rank }
        val nextRound = pairingRound ?: (state.rounds.size + 1)
        val lines = mutableListOf<String>()

        lines += "012 ${clean(config.name)}"
        config.location?.let { lines += "022 ${clean(it)}" }
        config.startDate?.let { lines += "042 ${clean(it)}" }
        config.endDate?.let { lines += "052 ${clean(it)}" }
        lines += "062 ${order.size}"
        lines += "072 ${state.players.values.count { it.rating != null }}"
        lines += "092 Individual ${systemName(config.system)}"
        config.arbiter?.let { lines += "102 ${clean(it)}" }
        config.timeControlName?.let { lines += "122 ${clean(it)}" }

        val virtual = mutableMapOf<PlayerId, List<Score>>()
        order.forEachIndexed { index, id ->
            val entries = history.getValue(id)
            val codes = entries.map { code(state, it, number) }.toMutableList()
            val total = Score(entries.sumOf { it.points.halfPoints })
            // bbpPairings recomputes scores from the codes and rejects a file that disagrees.
            val coded = Score(entries.sumOf { codedPoints(state, it).halfPoints })
            if (pairingRound != null) {
                val absent = (state.withdrawals[id] ?: Int.MAX_VALUE) <= pairingRound ||
                    id in state.requestedByes[pairingRound].orEmpty()
                if (absent) codes += "0000 - Z"
            } else if (nextRound <= config.rounds) {
                // Announced absences of the next round, so that an import can carry on.
                if ((state.withdrawals[id] ?: Int.MAX_VALUE) <= nextRound) {
                    codes += "0000 - Z"
                } else if (id in state.requestedByes[nextRound].orEmpty()) {
                    codes += "0000 - H"
                }
            }
            val missing = if (pairingRound != null) total - coded else Score.ZERO
            virtual[id] = virtualPoints(state, index, nextRound, missing)
            val points = if (pairingRound != null) coded else total
            val line = playerLine(state.players.getValue(id), index + 1, points, ranks.getValue(id))
            lines += (line + codes.joinToString("") { "  $it" }).trimEnd()
        }

        lines += "XXR ${maxOf(config.rounds, state.rounds.size)}"
        lines += "XXC ${if (state.initialColor == Side.WHITE) "white1" else "black1"}"
        val scoring = config.scoring
        if (scoring != Scoring()) {
            lines += "BBW ${points(scoring.win)}"
            lines += "BBD ${points(scoring.draw)}"
            lines += "BBL ${points(scoring.loss)}"
            lines += "BBF ${points(scoring.loss)}"
            lines += "BBZ ${points(Score.ZERO)}"
            lines += "BBU ${points(scoring.pairingBye)}"
        }
        order.forEachIndexed { index, id ->
            val values = virtual.getValue(id)
            if (values.any { it != Score.ZERO }) {
                lines += String.format(Locale.ROOT, "XXA %4d ", index + 1) + values.joinToString(" ") { points(it) }
            }
        }
        return lines.joinToString("\n", postfix = "\n")
    }

    private fun systemName(system: PairingSystemId) = when (system) {
        PairingSystemId.SWISS_DUTCH -> "Swiss System (Dutch)"
        PairingSystemId.SWISS_BAKU -> "Swiss System (Dutch, Baku acceleration)"
        PairingSystemId.ROUND_ROBIN -> "Round Robin"
        PairingSystemId.DOUBLE_ROUND_ROBIN -> "Double Round Robin"
        PairingSystemId.KNOCKOUT -> "Knockout"
    }

    /** Baku virtual points (C.04.7) of each round up to [nextRound], plus [missing] for that round. */
    private fun virtualPoints(state: TournamentState, index: Int, nextRound: Int, missing: Score): List<Score> {
        val config = state.config
        val starters = state.seeding.size - state.lateEntries.size
        val groupA = config.system == PairingSystemId.SWISS_BAKU && index < 2 * ((starters + 3) / 4)
        val last = minOf(nextRound, maxOf(config.rounds, state.rounds.size))
        return (1..last).map { round ->
            val baku = when {
                !groupA || round > config.acceleratedRounds -> Score.ZERO
                round <= (config.acceleratedRounds + 1) / 2 -> config.scoring.win
                else -> config.scoring.draw
            }
            if (round == nextRound && missing > Score.ZERO) baku + missing else baku
        }
    }

    private fun code(state: TournamentState, entry: RoundEntry, number: Map<PlayerId, Int>): String {
        val result = when (entry.kind) {
            EntryKind.GAME -> when (entry.points) {
                state.config.scoring.win -> '1'
                state.config.scoring.draw -> '='
                else -> '0'
            }
            EntryKind.FORFEIT_WIN -> '+'
            EntryKind.FORFEIT_LOSS -> '-'
            EntryKind.PENDING -> ' '
            else -> return "0000 - ${byeCode(state, entry)}"
        }
        val colour = if (entry.color == Side.WHITE) 'w' else 'b'
        return String.format(Locale.ROOT, "%4d %c %c", number.getValue(entry.opponent!!), colour, result)
    }

    private fun byeCode(state: TournamentState, entry: RoundEntry): Char {
        val scoring = state.config.scoring
        return when {
            entry.kind == EntryKind.PAIRING_BYE && entry.points == scoring.pairingBye -> 'U'
            entry.points == Score.ZERO -> 'Z'
            entry.points == scoring.draw -> 'H'
            entry.points >= scoring.win -> 'F'
            else -> 'Z'
        }
    }

    /** What bbpPairings adds up for [entry] as written by [code]. */
    private fun codedPoints(state: TournamentState, entry: RoundEntry): Score {
        val scoring = state.config.scoring
        return when (entry.kind) {
            EntryKind.GAME -> entry.points
            EntryKind.FORFEIT_WIN -> scoring.win
            EntryKind.FORFEIT_LOSS -> scoring.loss
            EntryKind.PENDING -> Score.ZERO
            else -> when (byeCode(state, entry)) {
                'U' -> scoring.pairingBye
                'H' -> scoring.draw
                'F' -> scoring.win
                else -> Score.ZERO
            }
        }
    }

    private fun points(score: Score): String = String.format(Locale.ROOT, "%4.1f", score.toPoints())

    private fun clean(text: String): String = text.filter { !it.isSurrogate() && !it.isISOControl() }

    private fun playerLine(player: Player, number: Int, points: Score, rank: Int): String {
        val sex = when (player.gender) {
            Gender.MALE -> "m"
            Gender.FEMALE -> "w"
            Gender.OTHER -> " "
        }
        val name = clean(if (player.firstName.isBlank()) player.lastName else "${player.lastName}, ${player.firstName}")
            .take(NAME_WIDTH).padEnd(NAME_WIDTH)
        val birth = player.birthYear?.let { "$it/00/00" }.orEmpty().padEnd(10)
        return String.format(
            Locale.ROOT,
            "001 %4d %s%3s %s %4d     %11s %s %s %4d",
            number,
            sex,
            player.title?.name.orEmpty(),
            name,
            player.rating ?: 0,
            player.fideId?.toString().orEmpty(),
            birth,
            points(points),
            rank,
        )
    }
}

/**
 * A tournament read from a TRF file; [players] are in starting rank order. [requestedByes] (half point
 * byes) and [withdrawals] (zero point byes) are the absences already announced for later rounds.
 */
data class TrfImport(
    val config: TournamentConfig,
    val players: List<Player>,
    val rounds: List<Round>,
    val initialColor: Side = Side.WHITE,
    val requestedByes: Map<Int, Set<PlayerId>> = emptyMap(),
    val withdrawals: Map<PlayerId, Int> = emptyMap(),
)

object TrfReader {
    private class Cell(val opponent: Int, val colour: Char, val result: Char)

    private class Line(val number: Int, val player: Player, val cells: List<Cell>)

    /** @throws IllegalArgumentException when the file cannot be read. */
    fun read(text: String): TrfImport {
        val records = text.split('\n', '\r').filter { it.length >= 3 }.groupBy({ it.substring(0, 3) }, { it })
        val players = records["001"].orEmpty().map(::playerLine).sortedBy { it.number }
        require(players.isNotEmpty()) { "No player (001) line in the file" }
        require(players.map { it.number } == (1..players.size).toList()) { "Starting ranks must run from 1 to ${players.size}" }

        fun field(code: String) = records[code]?.first()?.drop(4)?.trim()?.takeIf { it.isNotEmpty() }
        fun score(code: String, default: Score) = field(code)?.toDoubleOrNull()?.let(Score::fromPoints) ?: default

        val win = score("BBW", Score.ONE)
        val draw = score("BBD", Score.HALF)
        val scoring = Scoring(win = win, draw = draw, loss = score("BBL", Score.ZERO), pairingBye = score("BBU", win))

        val columns = players.maxOf { it.cells.size }
        val rounds = mutableListOf<Round>()
        val requested = mutableMapOf<Int, Set<PlayerId>>()
        val withdrawals = mutableMapOf<PlayerId, Int>()
        for (index in 0 until columns) {
            val round = round(index, players, scoring)
            if (round.boards.isNotEmpty() || round.byes.any { it.kind == ByeKind.PAIRING_ALLOCATED }) {
                require(rounds.size == index) { "Round ${rounds.size + 1} has no pairing" }
                rounds += round
            } else {
                val half = round.byes.filter { it.points == draw }.map { it.player }.toSet()
                if (half.isNotEmpty()) requested[index + 1] = half
                players.filter { it.cells.getOrNull(index)?.result == 'Z' }.forEach { withdrawals.putIfAbsent(it.player.id, index + 1) }
            }
        }

        val type = listOfNotNull(field("092"), field("192")).joinToString(" ").lowercase().replace('_', ' ')
        val announced = (records["XXR"] ?: records["142"])?.first()?.drop(3)?.trim()?.toIntOrNull()
        val expected = announced ?: maxOf(rounds.size, suggestedSwissRounds(players.size))
        val fullRoundRobin = players.size - 1 + players.size % 2
        val system = when {
            "round" in type && "robin" in type && "double" in type && rounds.size == 2 * fullRoundRobin ->
                PairingSystemId.DOUBLE_ROUND_ROBIN
            "round" in type && "robin" in type && rounds.size == fullRoundRobin -> PairingSystemId.ROUND_ROBIN
            "baku" in type || "XXA" in records -> PairingSystemId.SWISS_BAKU
            else -> PairingSystemId.SWISS_DUTCH
        }
        val config = TournamentConfig(
            name = field("012") ?: "Imported tournament",
            location = field("022"),
            startDate = field("042")?.replace('/', '-'),
            endDate = field("052")?.replace('/', '-'),
            arbiter = field("102"),
            timeControlName = field("122"),
            system = system,
            rounds = maxOf(expected, rounds.size),
            scoring = scoring,
        )
        val colour = if (records["XXC"]?.any { "black1" in it } == true) Side.BLACK else Side.WHITE
        return TrfImport(config, players.map { it.player }, rounds, colour, requested, withdrawals)
    }

    private fun playerLine(line: String): Line {
        val padded = line.padEnd(ROUNDS_START)
        fun column(from: Int, to: Int) = padded.substring(from - 1, to).trim()
        val number = requireNotNull(column(5, 8).toIntOrNull()) { "Bad starting rank: $line" }
        val name = column(15, 47)
        require(name.isNotEmpty()) { "Player $number has no name" }
        val player = Player(
            id = PlayerId("p$number"),
            lastName = name.substringBefore(',').trim().ifEmpty { name },
            firstName = name.substringAfter(',', "").trim(),
            gender = when (column(10, 10).lowercase()) {
                "m" -> Gender.MALE
                "w", "f" -> Gender.FEMALE
                else -> Gender.OTHER
            },
            rating = column(49, 52).toIntOrNull()?.takeIf { it > 0 },
            title = Title.entries.find { it.name.equals(column(11, 13), ignoreCase = true) },
            fideId = column(58, 68).toLongOrNull()?.takeIf { it > 0 },
            birthYear = column(70, 73).toIntOrNull()?.takeIf { it > 0 },
        )
        val cells = line.drop(ROUNDS_START).chunked(ROUND_WIDTH).map { chunk ->
            val cell = chunk.padEnd(ROUND_WIDTH)
            val opponent = cell.substring(0, 4).trim()
            val value = if (opponent.isEmpty()) 0 else requireNotNull(opponent.toIntOrNull()) { "Bad opponent for player $number" }
            Cell(value, cell[5].lowercaseChar(), cell[7].uppercaseChar())
        }
        return Line(number, player, cells)
    }

    private fun round(index: Int, players: List<Line>, scoring: Scoring): Round {
        val boards = mutableListOf<Board>()
        val byes = mutableListOf<Bye>()
        val seen = mutableSetOf<Int>()
        for (line in players) {
            // The opponent of an earlier line is already on a board.
            val cell = line.cells.getOrNull(index).takeIf { line.number !in seen } ?: continue
            if (cell.opponent == 0) {
                bye(line.player.id, cell.result, scoring)?.let(byes::add)
            } else {
                boards += board(boards.size + 1, index, line, cell, players).also { seen += cell.opponent }
            }
        }
        return Round(index + 1, boards, byes)
    }

    /** null for a zero point bye, which is the same as not being paired. */
    private fun bye(player: PlayerId, result: Char, scoring: Scoring): Bye? = when (result) {
        'U' -> Bye(player, ByeKind.PAIRING_ALLOCATED, scoring.pairingBye)
        'F', '+' -> Bye(player, ByeKind.REQUESTED, scoring.win)
        'H', '=' -> Bye(player, ByeKind.REQUESTED, scoring.draw)
        else -> null
    }

    private fun board(number: Int, index: Int, line: Line, cell: Cell, players: List<Line>): Board {
        val opponent = requireNotNull(players.getOrNull(cell.opponent - 1)) { "Unknown opponent ${cell.opponent}" }
        val other = opponent.cells.getOrNull(index)
        require(other != null && other.opponent == line.number && opponent.number != line.number) {
            "Round ${index + 1}: players ${line.number} and ${opponent.number} do not match"
        }
        val whiteFirst = cell.colour == 'w' || (cell.colour != 'b' && other.colour != 'w')
        val (white, black) = if (whiteFirst) line to opponent else opponent to line
        val (whiteCell, blackCell) = if (whiteFirst) cell to other else other to cell
        val result = result(whiteCell.result, blackCell.result, index + 1)
        return Board(number, white.player.id, black.player.id, result)
    }

    private fun result(white: Char, black: Char, round: Int): GameResult? = when {
        white == ' ' && black == ' ' -> null
        white in "1W" && black in "0L" -> GameResult.WHITE_WINS
        white in "0L" && black in "1W" -> GameResult.BLACK_WINS
        white in "=D" && black in "=D" -> GameResult.DRAW
        white == '+' && black == '-' -> GameResult.WHITE_FORFEIT_WIN
        white == '-' && black == '+' -> GameResult.BLACK_FORFEIT_WIN
        white == '-' && black == '-' -> GameResult.DOUBLE_FORFEIT
        else -> throw IllegalArgumentException("Round $round: unsupported result '$white' / '$black'")
    }
}
