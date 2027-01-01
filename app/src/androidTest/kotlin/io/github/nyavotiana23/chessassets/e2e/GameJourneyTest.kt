package io.github.nyavotiana23.chessassets.e2e

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nyavotiana23.chessassets.AppTest
import io.github.nyavotiana23.chessassets.R
import org.junit.Test
import org.junit.runner.RunWith

/** A game from its first move to the library and the engine (PRD F6 to F9). */
@RunWith(AndroidJUnit4::class)
class GameJourneyTest : AppTest() {
    /** Opens the editor on [fen], which the next screen starts from. */
    private fun setUpPosition(fen: String) {
        openFromHome(R.string.home_editor)
        val field = hasText("FEN") and hasSetTextAction()
        await(field)
        rule.onNode(field).performTextReplacement(fen)
        tap(R.string.editor_apply)
    }

    @Test
    fun aFinishedGameIsFiledAndOpensInAnalysis() {
        playFoolsMate()
        awaitText(R.string.play_reason_checkmate)
        back()

        openFromHome(R.string.home_library)
        tap(hasText("Ann – Bob  0-1"))
        awaitText(R.string.analysis_title)
        tap(R.string.analysis_last)
        awaitPiece("h4", R.string.board_piece_black_queen)
        tap(R.string.analysis_engine)
        awaitText(R.string.analysis_game_over)
    }

    @Test
    fun anUnfinishedGameSurvivesARestartAndContinuesFromHome() {
        openFromHome(R.string.home_play)
        startLocalGame()
        move("e2", "e4")
        awaitPiece("e4", R.string.board_piece_white_pawn)

        recreate()
        awaitPiece("e4", R.string.board_piece_white_pawn)
        move("e7", "e5")
        awaitPiece("e5", R.string.board_piece_black_pawn)
        back()

        openFromHome(string(R.string.home_continue, "Ann – Bob"))
        awaitPiece("e5", R.string.board_piece_black_pawn)
        move("g1", "f3")
        awaitPiece("f3", R.string.board_piece_white_knight)
    }

    @Test
    fun anUnderpromotionFromAnEditedPositionEndsInADraw() {
        setUpPosition("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        tap(R.string.editor_play_local)
        startLocalGame()
        move("a7", "a8")
        tap(hasContentDescription(string(R.string.board_promote_to, string(R.string.board_piece_white_knight))))
        awaitPiece("a8", R.string.board_piece_white_knight)
        // A knight alone cannot mate.
        awaitText(R.string.play_draw)
        awaitText(R.string.play_reason_material)
    }

    @Test
    fun theBotPunishesABlunderWithMate() {
        setUpPosition("rnbqkbnr/pppp1ppp/8/4p3/8/5P2/PPPPP1PP/RNBQKBNR w KQkq - 0 2")
        tap(R.string.editor_play_bot)
        tap(R.string.play_start)
        move("g2", "g4")
        awaitText(R.string.play_black_wins)
        awaitText(R.string.play_reason_checkmate)
        awaitPiece("h4", R.string.board_piece_black_queen)
    }

    @Test
    fun theEngineFindsMateInOne() {
        setUpPosition("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")
        tap(R.string.editor_analyse)
        tap(R.string.analysis_engine)
        await(hasText("M1"))
        await(hasText("1. Ra8#"))
    }

    @Test
    fun anImportedGameIsReviewedSavedAndManagedInTheLibrary() {
        openFromHome(R.string.home_library)
        tap(R.string.library_import)
        tap(R.string.action_more)
        tap(R.string.analysis_paste_pgn)
        await(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput("[White \"Ann\"]\n[Black \"Bob\"]\n[Result \"0-1\"]\n\n1. f3 e5 2. g4 Qh4# 0-1")
        tap(R.string.action_ok)
        tap(R.string.analysis_review)
        await(hasText("g4??", substring = true))
        tap(R.string.action_more)
        tap(R.string.analysis_save)
        awaitText(R.string.analysis_saved)
        back()

        val imported = hasText("Ann – Bob  0-1")
        await(imported)
        type(R.string.library_search, "Zoe")
        awaitText(R.string.library_no_match)
        rule.onNode(hasSetTextAction()).performTextReplacement("bob")
        await(imported)

        tap(R.string.action_more)
        tap(R.string.library_rename)
        val white = hasText(string(R.string.library_white)) and hasSetTextAction()
        await(white)
        rule.onNode(white).performTextReplacement("Eve")
        tap(R.string.action_save)
        await(hasText("Eve – Bob  0-1"))

        tap(R.string.action_more)
        tap(R.string.action_delete)
        awaitText(R.string.library_delete_question)
        tap(R.string.action_delete)
        awaitText(R.string.library_empty)
    }
}
