package io.github.nyavotiana23.chessassets.smoke

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nyavotiana23.chessassets.AppTest
import io.github.nyavotiana23.chessassets.R
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The shortest path through each main feature (ARCHITECTURE §10); the e2e package has the full journeys. */
@RunWith(AndroidJUnit4::class)
class SmokeTest : AppTest() {
    @Test
    fun swissRoundGivesStandings() {
        createTournament("Smoke Open", R.string.t_sys_swiss)
        addPlayers(mapOf("Ann" to 2000, "Bob" to 1900, "Cid" to 1800, "Dee" to 1700))
        tap(R.string.t_tab_rounds)
        tap(R.string.t_pair_round, 1)
        // The Dutch system pairs the top half with the bottom half. White is the upper name of a card, and wins.
        val games = listOf("Ann" to "Cid", "Bob" to "Dee").map { (a, b) ->
            val card = hasText(a, substring = true) and hasText(b, substring = true)
            await(card)
            val (white, black) = if (top(a) < top(b)) a to b else b to a
            tap(card)
            // Only the open sheet has this button; the cards also show results.
            val sheet = hasText(string(R.string.t_start_clock))
            await(sheet)
            tap(hasTextExactly("1-0"))
            awaitGone(sheet)
            white to black
        }

        tap(R.string.t_tab_standings)
        await(hasText("Ann", substring = true))
        assertTrue(games.maxOf { top(it.first) } < games.minOf { top(it.second) }, "the winners must lead: $games")
    }

    @Test
    fun theBotReplies() {
        openFromHome(R.string.home_bot)
        tap(R.string.play_start)
        move("e2", "e4")
        // The reply is announced as "black pawn, e7 to e5".
        val blackMove = SemanticsMatcher("a move of Black is announced") { node ->
            val black = listOf(R.string.board_piece_black_pawn, R.string.board_piece_black_knight).map { string(it) }
            hasContentDescription(string(R.string.board_move, "", "", "").trim(' ', ','), substring = true).matches(node) &&
                black.any { hasContentDescription(it, substring = true).matches(node) }
        }
        await(blackMove)
    }

    @Test
    fun theClockRunsAndPauses() {
        openFromHome(R.string.home_clock)
        // The picker is open on the first start.
        tap(hasText("3+2"))
        val black = string(R.string.clock_half, string(R.string.clock_black), "3:00")
        await(hasContentDescription(black))
        // A running clock asks for a new frame forever, so the test drives the frames itself.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription(black).performClick()
        rule.mainClock.advanceTimeByFrame()
        // The clock measures real time.
        Thread.sleep(1_500)
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithContentDescription(string(R.string.clock_pause)).performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.autoAdvance = true
        rule.onNodeWithContentDescription(string(R.string.clock_resume)).assertIsDisplayed()
        rule.onNodeWithContentDescription(black).assertIsDisplayed()
        // At least a second is gone; a slow machine may take more.
        val white = string(R.string.clock_half, string(R.string.clock_white), "2:").substringBefore("2:") + "2:"
        rule.onNode(hasContentDescription(white, substring = true)).assertIsDisplayed()
    }

    @Test
    fun anOpeningGoesToAnalysis() {
        openFromHome(R.string.home_openings)
        await(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput("Najdorf")
        tap(hasText("Najdorf Variation", substring = true))
        tap(R.string.openings_analyse)
        awaitText(R.string.analysis_title)
        awaitPiece("a6", R.string.board_piece_black_pawn)
    }
}
