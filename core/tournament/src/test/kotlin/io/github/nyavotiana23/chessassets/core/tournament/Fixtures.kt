package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

fun player(name: String, rating: Int? = null, gender: Gender = Gender.MALE, birthYear: Int? = null) =
    Player(PlayerId(name), name, "", gender, rating, birthYear = birthYear)

class MemoryRepository : TournamentRepository {
    private val logs = mutableMapOf<TournamentId, List<TournamentEvent>>()

    override fun observeAll(): Flow<List<TournamentSummary>> = emptyFlow()

    override fun observe(id: TournamentId): Flow<TournamentState?> = emptyFlow()

    override suspend fun append(id: TournamentId, events: List<TournamentEvent>) {
        var last = logs[id]?.last()?.seq ?: 0
        events.forEach { check(it.seq == ++last) }
        logs[id] = logs[id].orEmpty() + events
    }

    override suspend fun events(id: TournamentId, afterSeq: Long) = logs[id].orEmpty().filter { it.seq > afterSeq }

    override suspend fun delete(id: TournamentId) {
        logs.remove(id)
    }

    override suspend fun setArchived(id: TournamentId, archived: Boolean) = Unit
}

/** Pairs the present players in starting rank order: 1-2, 3-4, ... and gives the last one the bye. */
class NeighbourEngine : DutchPairingEngine {
    override suspend fun pair(trf: String): String {
        val lines = trf.lines().filter { it.startsWith("001") }
        val columns = lines.map { (it.length - 89) / 10 }
        val present = lines.indices.filter { columns[it] == columns.min() }.map { it + 1 }
        val pairs = present.chunked(2).map { "${it[0]} ${it.getOrElse(1) { 0 }}" }
        return (listOf(pairs.size.toString()) + pairs).joinToString("\n")
    }
}

/** A service with a test tournament that tests drive by commands. */
class Table(
    config: TournamentConfig,
    players: List<Player> = emptyList(),
    engine: DutchPairingEngine = NeighbourEngine(),
    val repository: MemoryRepository = MemoryRepository(),
) {
    val service = TournamentService(repository, engine, { 1_000 }, Random(1))
    var id = TournamentId("")
    lateinit var state: TournamentState

    init {
        kotlinx.coroutines.runBlocking {
            id = service.create(config)
            state = replay(id, repository.events(id))
            players.forEach { ok(TournamentCommand.AddPlayer(it)) }
        }
    }

    suspend fun run(command: TournamentCommand) = service.execute(id, command).also {
        if (it is CommandResult.Success) state = it.state
    }

    suspend fun ok(command: TournamentCommand): CommandResult.Success {
        val result = run(command)
        return result as? CommandResult.Success ?: error("$command refused: $result")
    }

    suspend fun error(command: TournamentCommand): DomainError =
        (run(command) as? CommandResult.Failure)?.error ?: error("$command was accepted")

    /** Gives every open board of the last round a result. */
    suspend fun finishRound(result: GameResult = GameResult.WHITE_WINS) {
        val round = state.rounds.last()
        round.boards.filter { it.result == null }.forEach { ok(TournamentCommand.RecordResult(round.number, it.number, result)) }
    }
}

fun repositoryFile(path: String): File = File("../..", path)
