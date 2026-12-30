package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

/** Three rounds with five players, a forfeit, two pairing byes and a requested bye; values computed by hand. */
class TiebreakTest {
    private val players = listOf(
        player("A", 2000),
        player("B", 1900, Gender.FEMALE, birthYear = 2015),
        player("C", 1800),
        player("D", 1700, Gender.FEMALE),
        player("E"),
    )

    private fun game(n: Int, white: String, black: String, result: GameResult) = Board(n, PlayerId(white), PlayerId(black), result)

    private fun bye(id: String, kind: ByeKind, halfPoints: Int) = Bye(PlayerId(id), kind, Score(halfPoints))

    private val state: TournamentState = run {
        val rounds = listOf(
            Round(
                1,
                listOf(game(1, "A", "C", GameResult.WHITE_WINS), game(2, "B", "D", GameResult.DRAW)),
                listOf(bye("E", ByeKind.PAIRING_ALLOCATED, 2)),
            ),
            Round(
                2,
                listOf(game(1, "E", "A", GameResult.BLACK_WINS), game(2, "D", "C", GameResult.WHITE_FORFEIT_WIN)),
                listOf(bye("B", ByeKind.REQUESTED, 1)),
            ),
            Round(
                3,
                listOf(game(1, "A", "B", GameResult.DRAW), game(2, "C", "E", GameResult.WHITE_WINS)),
                listOf(bye("D", ByeKind.PAIRING_ALLOCATED, 2)),
            ),
        )
        val events = buildList {
            add(TournamentEvent.TournamentCreated(1, 0, TournamentConfig(rounds = 3, startDate = "2026-05-01")))
            players.forEach { add(TournamentEvent.PlayerAdded(size + 1L, 0, it)) }
            add(TournamentEvent.TournamentStarted(size + 1L, 0))
            rounds.forEach { add(TournamentEvent.RoundPaired(size + 1L, 0, it)) }
        }
        replay(TournamentId("t"), events)
    }

    /** Values of A, B, C, D, E. */
    private fun values(code: TiebreakCode): List<Double> {
        val computed = tiebreakFor(code).compute(TiebreakContext(state))
        return players.map { computed.getValue(it.id).value }
    }

    @Test
    fun everyTiebreak() {
        val expected = mapOf(
            TiebreakCode.BUCHHOLZ to listOf(3.5, 6.5, 4.5, 4.0, 4.5),
            TiebreakCode.BUCHHOLZ_CUT_1 to listOf(2.5, 5.0, 3.5, 3.0, 3.5),
            TiebreakCode.BUCHHOLZ_CUT_2 to listOf(1.5, 2.5, 2.5, 1.5, 2.5),
            TiebreakCode.MEDIAN_BUCHHOLZ to listOf(1.0, 2.5, 1.0, 1.5, 1.0),
            TiebreakCode.SONNEBORN_BERGER to listOf(2.75, 3.25, 1.0, 3.25, 1.0),
            TiebreakCode.KOYA to listOf(0.5, 1.0, 0.0, 0.5, 0.0),
            TiebreakCode.WINS to listOf(2.0, 0.0, 1.0, 2.0, 1.0),
            TiebreakCode.GAMES_WON to listOf(2.0, 0.0, 1.0, 0.0, 0.0),
            TiebreakCode.GAMES_WITH_BLACK to listOf(1.0, 1.0, 1.0, 1.0, 1.0),
            TiebreakCode.WINS_WITH_BLACK to listOf(1.0, 0.0, 0.0, 0.0, 0.0),
            TiebreakCode.AVERAGE_OPPONENT_RATING to listOf(1850.0, 1850.0, 2000.0, 1900.0, 1900.0),
            TiebreakCode.PERFORMANCE_RATING to listOf(2043.0, 1850.0, 1200.0, 1900.0, 1100.0),
            TiebreakCode.PROGRESSIVE to listOf(5.5, 3.0, 1.0, 4.5, 3.0),
        )
        expected.forEach { (code, value) -> assertEquals(value, values(code), code.code) }
    }

    @Test
    fun standingsAfterAnyRoundWithSharedRanks() {
        val calculator = StandingsCalculator()

        val final = calculator.standings(state)
        assertEquals(listOf("D", "A", "B", "C", "E"), final.map { it.player.lastName })
        assertEquals(listOf("1", "2", "3", "4", "5"), final.map { it.rankLabel })

        val first = calculator.standings(state, throughRound = 1)
        assertEquals(setOf("A", "E"), first.take(2).map { it.player.lastName }.toSet())
        assertEquals(Score.ONE, first[0].points)
    }

    @Test
    fun categoriesCardsAndTables() {
        val calculator = StandingsCalculator()

        assertEquals(listOf("D", "B"), calculator.category(state, PlayerCategory.Women).map { it.player.lastName })
        assertEquals(listOf("B"), calculator.category(state, PlayerCategory.Junior(12)).map { it.player.lastName })
        assertEquals(listOf("E"), calculator.category(state, PlayerCategory.Unrated).map { it.player.lastName })
        assertEquals(listOf("1", "2"), calculator.category(state, PlayerCategory.RatingBracket(1750, 1950)).map { it.rankLabel })

        val card = calculator.playerCard(state, PlayerId("A"))
        assertEquals(listOf(2, 4, 5), card.lines.map { it.runningScore.halfPoints })
        assertEquals(2043, card.performanceRating)

        val cross = calculator.crossTable(state)
        val d = cross.rows.indexOfFirst { it.player.lastName == "D" }
        val c = cross.rows.indexOfFirst { it.player.lastName == "C" }
        assertEquals(EntryKind.FORFEIT_WIN, cross.cells[d][c].single().kind)
        assertEquals(3, calculator.progressTable(state).first().rounds.size)
        assertEquals(5, suggestedSwissRounds(16))
        assertEquals(7, suggestedSwissRounds(64))
    }
}
