package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.lifecycle.SavedStateHandle
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.DomainError
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentConfig
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import io.github.nyavotiana23.chessassets.core.tournament.replay
import io.github.nyavotiana23.chessassets.feature.clock.ClockAction
import io.github.nyavotiana23.chessassets.feature.clock.ClockStore
import io.github.nyavotiana23.chessassets.feature.clock.ClockViewModel
import io.github.nyavotiana23.chessassets.feature.local.FakeSettings
import io.github.nyavotiana23.chessassets.feature.local.FakeTime
import io.github.nyavotiana23.chessassets.feature.local.FakeTimeControls
import io.github.nyavotiana23.chessassets.sync.GuestRole
import io.github.nyavotiana23.chessassets.sync.SyncRole
import io.github.nyavotiana23.chessassets.sync.SyncState
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private class MemoryRepository : TournamentRepository {
    private val logs = MutableStateFlow(emptyMap<TournamentId, List<TournamentEvent>>())

    override fun observeAll(): Flow<List<TournamentSummary>> = logs.map { all ->
        all.map { (id, events) ->
            val state = replay(id, events)
            TournamentSummary(
                id,
                state.config.name,
                state.config.system,
                state.status,
                state.rounds.size,
                state.config.rounds,
                state.players.size,
                false,
                events.last().at,
            )
        }
    }

    override fun observe(id: TournamentId) = logs.map { all -> all[id]?.let { replay(id, it) } }

    override suspend fun append(id: TournamentId, events: List<TournamentEvent>) {
        logs.value = logs.value + (id to logs.value[id].orEmpty() + events)
    }

    override suspend fun events(id: TournamentId, afterSeq: Long) = logs.value[id].orEmpty().filter { it.seq > afterSeq }

    override suspend fun delete(id: TournamentId) {
        logs.value = logs.value - id
    }

    override suspend fun setArchived(id: TournamentId, archived: Boolean) = Unit
}

/** Pairs neighbours in starting order: enough to drive the screens. */
private class NeighbourEngine : DutchPairingEngine {
    override suspend fun pair(trf: String): String {
        val players = trf.lines().count { it.startsWith("001") }
        val pairs = (1..players).chunked(2).map { "${it[0]} ${it.getOrElse(1) { 0 }}" }
        return (listOf(pairs.size.toString()) + pairs).joinToString("\n")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TournamentViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = MemoryRepository()
    private val sync = MutableStateFlow(SyncState())
    private val proposed = mutableListOf<Pair<GameSlot, GameResult>>()
    private val service = TournamentService(repository, NeighbourEngine(), { 1_000 })
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun player(name: String, rating: Int) = Player(PlayerId(name), name, "", Gender.OTHER, rating)

    private suspend fun TestScope.detail(rounds: Int = 3, players: Int = 4): Pair<DetailViewModel, MutableList<DetailEffect>> {
        val id = service.create(TournamentConfig(name = "Club", rounds = rounds))
        val model = DetailViewModel(
            service,
            StandingsCalculator(),
            repository,
            dispatchers,
            SavedStateHandle(mapOf("id" to id.value)),
            sync,
        ) { game, result -> proposed.add(game to result) }
        val effects = mutableListOf<DetailEffect>()
        backgroundScope.launch { model.state.collect {} }
        backgroundScope.launch { model.effects.collect { effects += it } }
        listOf("Ann" to 2000, "Bob" to 1900, "Cid" to 1800, "Dee" to 1700).take(players).forEach { (name, rating) ->
            model.onAction(DetailAction.SavePlayer(player(name, rating), isNew = true))
        }
        return model to effects
    }

    private val DetailViewModel.tournament get() = assertNotNull(state.value.tournament)

    private fun DetailViewModel.pair() = onAction(DetailAction.Execute(TournamentCommand.PairNextRound))

    @Test
    fun `swiss round one gives the right standings`() = runTest(dispatcher) {
        val (model, _) = detail()
        model.pair()
        assertEquals(2, model.tournament.rounds.single().boards.size)

        model.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.WHITE_WINS))
        model.onAction(DetailAction.RecordResult(GameSlot(1, 2), GameResult.DRAW))

        val standings = model.state.value.standings
        assertEquals(Score.ONE, standings.first().points)
        assertEquals(listOf(2, 1, 1, 0), standings.map { it.points.halfPoints })
    }

    @Test
    fun `pairing with open boards says which round is incomplete`() = runTest(dispatcher) {
        val (model, effects) = detail()
        model.pair()
        model.pair()
        val failed = assertIs<DetailEffect.Failed>(effects.last())
        assertIs<DomainError.RoundIncomplete>(failed.error)
    }

    @Test
    fun `correcting a result after a later round asks first`() = runTest(dispatcher) {
        val (model, _) = detail()
        model.pair()
        model.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.WHITE_WINS))
        model.onAction(DetailAction.RecordResult(GameSlot(1, 2), GameResult.DRAW))
        model.pair()

        model.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.BLACK_WINS))
        assertIs<Prompt.Correction>(model.state.value.prompt)
        assertEquals(GameResult.WHITE_WINS, model.tournament.rounds[0].boards[0].result)

        model.onAction(DetailAction.ConfirmPrompt)
        assertNull(model.state.value.prompt)
        assertEquals(GameResult.BLACK_WINS, model.tournament.rounds[0].boards[0].result)
    }

    @Test
    fun `a forfeit offers the withdrawal from the next round`() = runTest(dispatcher) {
        val (model, _) = detail()
        model.pair()
        model.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.WHITE_FORFEIT_WIN))

        val prompt = assertIs<Prompt.Withdraw>(model.state.value.prompt)
        assertEquals(2, prompt.fromRound)
        model.onAction(DetailAction.ConfirmPrompt)
        assertEquals(mapOf(prompt.players.single() to 2), model.tournament.withdrawals)
    }

    @Test
    fun `a duplicate name is added only after confirmation`() = runTest(dispatcher) {
        val (model, _) = detail(players = 1)
        model.onAction(DetailAction.SavePlayer(player("Ann", 2000).copy(id = PlayerId("other")), isNew = true))
        assertIs<Prompt.Duplicate>(model.state.value.prompt)
        assertEquals(1, model.tournament.players.size)
        model.onAction(DetailAction.ConfirmPrompt)
        assertEquals(2, model.tournament.players.size)
    }

    @Test
    fun `csv import skips players already entered`() = runTest(dispatcher) {
        val (model, effects) = detail(players = 1)
        model.onAction(DetailAction.ImportPlayers("Ann;;f\nEve;Zoe;f;1500"))
        assertEquals(DetailEffect.Imported(added = 1, skipped = 1), effects.last())
        model.onAction(DetailAction.ImportPlayers("Fay;;f;abc"))
        assertIs<DetailEffect.ImportFailed>(effects.last())
    }

    @Test
    fun `a guest cannot write and a deputy proposes results`() = runTest(dispatcher) {
        val (model, _) = detail()
        model.pair()
        sync.value = SyncState(role = SyncRole.GUEST, tournamentId = model.id, guestRole = GuestRole.VIEWER)
        assertTrue(model.state.value.readOnly)
        model.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.DRAW))
        model.onAction(DetailAction.Execute(TournamentCommand.UnpairLastRound))
        assertEquals(emptyList(), proposed)
        assertEquals(1, model.tournament.rounds.size)

        sync.value = sync.value.copy(guestRole = GuestRole.DEPUTY, awaiting = setOf(GameSlot(1, 1)))
        model.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.DRAW))
        assertEquals(listOf(GameSlot(1, 1) to GameResult.DRAW), proposed)
        assertNull(model.tournament.rounds[0].boards[0].result)
        assertTrue(model.state.value.awaitingHost(GameSlot(1, 1)))
    }

    @Test
    fun `a forfeit from the clock offers the withdrawal`() = runTest(dispatcher) {
        val (model, _) = detail()
        model.pair()
        val store = object : ClockStore {
            override fun load(key: String): String? = null

            override fun save(key: String, value: String?) = Unit
        }
        val handle = SavedStateHandle(mapOf("tournamentId" to model.id.value, "round" to 1, "board" to 1))
        val clock = ClockViewModel(handle, FakeSettings(), FakeTimeControls(), FakeTime(), store, service)
        clock.onAction(ClockAction.Record(GameResult.BLACK_FORFEIT_WIN))
        assertEquals(1, clock.state.value.absent.size)
        clock.onAction(ClockAction.Withdraw(true))
        assertEquals(listOf(2), model.tournament.withdrawals.values.toList())
    }

    @Test
    fun `the wizard does not leave a step with a problem`() = runTest(dispatcher) {
        val timeControls = object : TimeControlRepository {
            override fun observe() = flowOf(emptyList<SavedTimeControl>())
            override suspend fun save(control: SavedTimeControl) = Unit
            override suspend fun delete(id: String) = Unit
            override suspend fun reorder(ids: List<String>) = Unit
        }
        val model = WizardViewModel(service, repository, timeControls, SavedStateHandle())
        val effects = mutableListOf<WizardEffect>()
        backgroundScope.launch { model.effects.collect { effects += it } }

        model.onAction(WizardAction.Next)
        assertEquals(WizardStep.GENERAL, model.state.value.step)
        model.onAction(WizardAction.Submit)
        assertEquals(emptyList(), effects)

        model.onAction(WizardAction.Update(model.state.value.config.copy(name = "Open ")))
        model.onAction(WizardAction.Next)
        assertEquals(WizardStep.SYSTEM, model.state.value.step)

        // Changing the system brings its default tiebreaks.
        model.onAction(WizardAction.Update(model.state.value.config.copy(system = PairingSystemId.ROUND_ROBIN)))
        assertEquals("DE", model.state.value.config.tiebreaks.first().code)

        model.onAction(WizardAction.Submit)
        val created = assertIs<WizardEffect.Created>(effects.single())
        assertEquals("Open", repository.observe(TournamentId(created.id)).first()?.config?.name)
    }

    @Test
    fun `the list separates active and finished tournaments and searches names`() = runTest(dispatcher) {
        val (detail, _) = detail()
        detail.pair()
        detail.onAction(DetailAction.RecordResult(GameSlot(1, 1), GameResult.DRAW))
        detail.onAction(DetailAction.RecordResult(GameSlot(1, 2), GameResult.DRAW))
        service.create(TournamentConfig(name = "Spring"))
        val list = TournamentListViewModel(repository, service)
        backgroundScope.launch { list.state.collect {} }
        assertEquals(2, list.state.value.items.size)

        list.onAction(ListAction.Search("spr"))
        assertEquals("Spring", list.state.value.items.single().name)

        list.onAction(ListAction.Search(""))
        detail.onAction(DetailAction.Execute(TournamentCommand.Finish))
        assertEquals(TournamentStatus.FINISHED, detail.tournament.status)
        list.onAction(ListAction.SelectTab(ListTab.FINISHED))
        assertEquals("Club", list.state.value.items.single().name)
    }
}
