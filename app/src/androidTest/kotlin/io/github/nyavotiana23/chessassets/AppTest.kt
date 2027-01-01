package io.github.nyavotiana23.chessassets

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description

const val TIMEOUT_MS = 30_000L

/**
 * Drives the installed app as a user does, with the real engines and databases (ARCHITECTURE §10).
 * Every wait is on something the user sees, never on a delay. The orchestrator gives each test an app without data.
 */
@OptIn(ExperimentalTestApi::class)
abstract class AppTest {
    @get:Rule(order = 0)
    val rule = createAndroidComposeRule<MainActivity>()

    /** Inside [rule], so the app is still on the screen when a test fails. */
    @get:Rule(order = 1)
    val screenshotOnFailure = object : TestWatcher() {
        override fun failed(e: Throwable, description: Description) {
            // A failed screenshot must not hide the failure of the test.
            runCatching { takeScreenshot().writeToTestStorage("${description.testClass.simpleName}-${description.methodName}") }
        }
    }

    protected fun string(@StringRes id: Int, vararg args: Any): String = rule.activity.getString(id, *args)

    protected fun await(matcher: SemanticsMatcher) = rule.waitUntilAtLeastOneExists(matcher, TIMEOUT_MS)

    protected fun awaitText(@StringRes id: Int, vararg args: Any) = await(hasText(string(id, *args)))

    protected fun awaitGone(matcher: SemanticsMatcher) = rule.waitUntilDoesNotExist(matcher, TIMEOUT_MS)

    /** Waits for an enabled control, scrolls to it when it is in a scrolling panel, and clicks it. */
    protected fun tap(control: SemanticsMatcher) {
        val matcher = control and hasClickAction() and isEnabled()
        await(matcher)
        val node = rule.onAllNodes(matcher).onFirst()
        if (hasAnyAncestor(hasScrollAction()).matches(node.fetchSemanticsNode())) node.performScrollTo()
        node.performClick()
    }

    protected fun tap(@StringRes id: Int, vararg args: Any) {
        val label = string(id, *args)
        tap((hasText(label) or hasContentDescription(label)) and !hasSetTextAction())
    }

    protected fun type(@StringRes label: Int, text: String) {
        awaitText(label)
        rule.onNodeWithText(string(label)).performTextInput(text)
    }

    /** Opens a tile or a "Continue" row of the home screen, which may be below the fold. */
    protected fun openFromHome(label: String) {
        await(hasScrollToIndexAction())
        // The "Continue" rows arrive with the database.
        rule.waitUntil("\"$label\" is on the home screen", TIMEOUT_MS) {
            runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label)) }.isSuccess
        }
        tap(hasText(label))
    }

    protected fun openFromHome(@StringRes id: Int) = openFromHome(string(id))

    protected fun back() = tap(R.string.action_back)

    /** As Android does on a rotation, or when it takes back the memory of the app: only saved state is left. */
    protected fun recreate() {
        rule.activityRule.scenario.recreate()
    }

    /** A square is described as "e4, white pawn"; the announcement of a move starts with the piece. */
    private fun square(name: String) = SemanticsMatcher("square $name") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith("$name, ") }
    }

    protected fun move(from: String, to: String) {
        tap(square(from))
        tap(square(to))
    }

    protected fun awaitPiece(square: String, @StringRes piece: Int) =
        await(hasContentDescription(string(R.string.board_square_piece, square, string(piece))))

    /** Starts a game between Ann and Bob without a clock. */
    protected fun startLocalGame() {
        type(R.string.play_white_name, "Ann")
        type(R.string.play_black_name, "Bob")
        tap(R.string.play_start)
    }

    /** Leaves the finished game "Ann – Bob 0-1" on the screen. */
    protected fun playFoolsMate() {
        openFromHome(R.string.home_play)
        startLocalGame()
        listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4").forEach { (from, to) -> move(from, to) }
        awaitText(R.string.play_black_wins)
    }

    /** Creates a tournament with the default settings and leaves its "Players" tab open. */
    protected fun createTournament(name: String, @StringRes system: Int) {
        openFromHome(R.string.home_tournament)
        tap(R.string.t_new)
        type(R.string.t_name, name)
        tap(R.string.t_next)
        tap(system)
        while (rule.onAllNodes(hasText(string(R.string.t_create))).fetchSemanticsNodes().isEmpty()) tap(R.string.t_next)
        tap(R.string.t_create)
    }

    protected fun addPlayers(ratings: Map<String, Int>) {
        tap(R.string.t_add_player)
        ratings.entries.forEachIndexed { index, (name, rating) ->
            // The form is empty again once the player before is saved.
            awaitText(R.string.t_err_last_name)
            type(R.string.t_last_name, name)
            rule.onNodeWithText(string(R.string.t_rating)).performScrollTo().performTextInput("$rating")
            tap(if (index < ratings.size - 1) R.string.t_save_add else R.string.action_save)
        }
        awaitGone(hasText(string(R.string.t_new_player)))
    }

    /** The height of a player's name on the screen, to compare ranks. */
    protected fun top(name: String) =
        rule.onAllNodes(hasText(name, substring = true), useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot().top
}
