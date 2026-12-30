package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentConfig
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.knockoutBracket
import io.github.nyavotiana23.chessassets.core.tournament.replay
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import java.io.ByteArrayOutputStream
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Smoke test: every screen composes with real data. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TournamentScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val players = listOf("Ann", "Bob", "Cid").mapIndexed { i, name ->
        Player(PlayerId(name), name, "", Gender.FEMALE, 2000 - i, club = "Club")
    }

    private fun tournament(system: PairingSystemId): TournamentState {
        val id = TournamentId("t")
        val events = mutableListOf<TournamentEvent>(
            TournamentEvent.TournamentCreated(1, 0, TournamentConfig(name = "Open", system = system)),
        )
        players.forEach { events += TournamentEvent.PlayerAdded(events.size + 1L, 0, it) }
        val bracket = if (system == PairingSystemId.KNOCKOUT) {
            knockoutBracket(players.map { it.id }, TournamentConfig().knockout)
        } else {
            emptyList()
        }
        events += TournamentEvent.TournamentStarted(events.size + 1L, 0, knockoutMatches = bracket)
        if (bracket.isEmpty()) {
            val round = io.github.nyavotiana23.chessassets.core.tournament.Round(
                1,
                listOf(io.github.nyavotiana23.chessassets.core.tournament.Board(1, players[0].id, players[1].id)),
            )
            events += TournamentEvent.RoundPaired(events.size + 1L, 0, round)
            events += TournamentEvent.ResultRecorded(events.size + 1L, 0, 1, 1, GameResult.DRAW)
        }
        return replay(id, events)
    }

    @Test
    fun `every tab of every system composes`() {
        var tab by mutableStateOf(DetailTab.PLAYERS)
        var state by mutableStateOf(tournament(PairingSystemId.SWISS_DUTCH))
        var shown by mutableStateOf(0)
        compose.setContent {
            ChessAssetsTheme {
                androidx.compose.runtime.key(shown) {
                    val ui = DetailUiState(false, state, standings = StandingsCalculator().standings(state))
                    DetailScreen(ui, {}, {}, {}, { _, _, _, _ -> }, {}, initialTab = tab)
                }
            }
        }
        for (system in listOf(PairingSystemId.SWISS_DUTCH, PairingSystemId.ROUND_ROBIN, PairingSystemId.KNOCKOUT)) {
            for (next in DetailTab.entries) {
                state = tournament(system)
                tab = next
                shown++
                compose.onNodeWithText("Open").assertExists()
            }
        }
    }

    @Test
    fun `every wizard step composes`() {
        var step by mutableStateOf(WizardStep.GENERAL)
        var config by mutableStateOf(TournamentConfig(name = "Open", expectedPlayers = 16))
        compose.setContent {
            ChessAssetsTheme { WizardScreen(WizardUiState(false, step, config), {}, {}, {}) }
        }
        for (system in PairingSystemId.entries) {
            for (next in WizardStep.entries) {
                config = config.copy(system = system)
                step = next
                compose.onAllNodesWithText("Step ${next.ordinal + 1} of 8")[0].assertExists()
            }
        }
    }

    @Test
    fun `exports and tables are built from a tournament`() {
        val resources = ApplicationProvider.getApplicationContext<android.app.Application>().resources
        val state = tournament(PairingSystemId.ROUND_ROBIN)
        val tables = listOf(
            resources.standingsTable(state, StandingsCalculator().standings(state)),
            resources.pairingsTable(state, 1),
            resources.crossTableData(state),
            resources.progressTableData(state),
        )
        for (table in tables) {
            assertTrue(table.rows.all { it.size == table.headers.size && table.widths.size == it.size })
            val image = ByteArrayOutputStream()
            writePng("Open", table, image)
            assertTrue(image.size() > 0)
        }
    }
}
