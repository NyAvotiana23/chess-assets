package io.github.nyavotiana23.chessassets.feature

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.chess.ValidationError
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.editor.EditorAction
import io.github.nyavotiana23.chessassets.feature.editor.EditorViewModel
import io.github.nyavotiana23.chessassets.feature.library.LibraryAction
import io.github.nyavotiana23.chessassets.feature.library.LibraryFilter
import io.github.nyavotiana23.chessassets.feature.library.LibraryViewModel
import io.github.nyavotiana23.chessassets.feature.library.ResultFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class EditorViewModelTest : ViewModelTest() {
    @Test
    fun `validates the position and saves only a legal one`() = runTest(main) {
        val repertoire = FakeRepertoire()
        val vm = EditorViewModel(repertoire, SavedStateHandle())
        assertTrue(vm.state.value.valid)

        vm.onAction(EditorAction.Remove(requireNotNull(Square.parse("e1"))))
        assertTrue(ValidationError.MissingKing(Side.WHITE) in vm.state.value.errors)
        vm.onAction(EditorAction.SaveFavourite("broken"))
        assertEquals(0, repertoire.entries.size)

        vm.onAction(EditorAction.Initial)
        vm.onAction(EditorAction.EnPassant("z9"))
        assertFalse(vm.state.value.valid)

        vm.onAction(EditorAction.SetFen("4k3/8/8/8/8/8/8/4K3 b - - 0 1"))
        assertTrue(vm.state.value.valid)
        vm.onAction(EditorAction.SaveFavourite("kings"))
        assertEquals("4k3/8/8/8/8/8/8/4K3 b - - 0 1", repertoire.entries.single().fen)

        vm.onAction(EditorAction.SetFen("nonsense"))
        assertTrue(vm.state.value.fenError)
    }
}

class LibraryViewModelTest : ViewModelTest() {
    private fun game(id: String, white: String, result: GameResult?, source: GameSource) =
        SavedGame(GameId(id), "1. e4 *", white, "Other", result, source, createdAt = 1)

    @Test
    fun `filters by player, source and result`() = runTest(main) {
        val games = FakeGames(
            game("1", "Alice", GameResult.WHITE_WINS, GameSource.BOT),
            game("2", "Bob", null, GameSource.IMPORT),
        )
        val vm = LibraryViewModel(games, FakeBook(), dispatchers)
        vm.state.test {
            fun ids() = expectMostRecentItem().rows.map { it.game.id.value }
            assertEquals(listOf("1", "2"), ids())
            vm.onAction(LibraryAction.Filter(LibraryFilter(query = "ali")))
            assertEquals(listOf("1"), ids())
            vm.onAction(LibraryAction.Filter(LibraryFilter(source = GameSource.IMPORT)))
            assertEquals(listOf("2"), ids())
            vm.onAction(LibraryAction.Filter(LibraryFilter(result = ResultFilter.WHITE_WINS)))
            assertEquals(listOf("1"), ids())
            vm.onAction(LibraryAction.Delete(GameId("1")))
            assertEquals(emptyList(), ids())
        }
    }
}
