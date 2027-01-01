package io.github.nyavotiana23.chessassets.e2e

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.isSelected
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nyavotiana23.chessassets.AppTest
import io.github.nyavotiana23.chessassets.R
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** A tournament from its creation to its archive of finished ones (PRD F2). */
@RunWith(AndroidJUnit4::class)
class TournamentJourneyTest : AppTest() {
    /** By strength: the first of two players always wins. */
    private val ratings = mapOf("Ann" to 2000, "Bob" to 1900, "Cid" to 1800, "Dee" to 1700)

    /** Enters the win of [winner] when the two meet in the round shown. */
    private fun win(winner: String, loser: String): Boolean {
        val card = hasText(winner, substring = true) and hasText(loser, substring = true) and hasClickAction()
        if (rule.onAllNodes(card).fetchSemanticsNodes().isEmpty()) return false
        tap(card)
        // Only the open sheet has this button.
        val sheet = hasText(string(R.string.t_start_clock))
        await(sheet)
        val isWhite = rule.onAllNodes(hasText("$winner – $loser")).fetchSemanticsNodes().isNotEmpty()
        tap(hasTextExactly(if (isWhite) "1-0" else "0-1"))
        awaitGone(sheet)
        return true
    }

    @Test
    fun aRoundRobinIsPlayedToTheEnd() {
        createTournament("Club Cup", R.string.t_sys_rr)
        addPlayers(ratings)
        tap(R.string.t_tab_rounds)
        tap(R.string.t_start)

        val names = ratings.keys.toList()
        for (round in 1..3) {
            tap(hasText("R$round"))
            await(hasText("R$round") and isSelected())
            val games = names.flatMapIndexed { i, winner -> names.drop(i + 1).map { winner to it } }.count { (a, b) -> win(a, b) }
            assertEquals(2, games, "boards in round $round")
            // The results are in the database, not only on the screen.
            recreate()
        }
        tap(R.string.t_finish)
        tap(R.string.action_ok)
        awaitText(R.string.t_finished)

        tap(R.string.t_tab_standings)
        await(hasText("Ann", substring = true))
        assertEquals(names, names.sortedBy { top(it) }, "the stronger players lead")
        back()

        tap(R.string.t_tab_finished)
        await(hasText("Club Cup"))
    }
}
