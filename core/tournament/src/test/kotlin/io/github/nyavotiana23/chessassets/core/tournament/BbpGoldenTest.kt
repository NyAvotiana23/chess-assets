package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Score
import java.io.File
import kotlin.random.Random
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Runs the real bbpPairings; skipped unless scripts/build-native-bbp.sh host has been run on Linux. */
class BbpGoldenTest {
    @TempDir
    lateinit var work: File

    private val binary = repositoryFile("native/out/host/bbpPairings")

    private fun engine(): DutchPairingEngine {
        assumeTrue(binary.canExecute() && System.getProperty("os.name") == "Linux", "no host bbpPairings binary")
        return ProcessDutchPairingEngine(binary, work)
    }

    @Test
    fun referenceFiles() = runBlocking {
        val engine = engine()
        val inputs = repositoryFile("testdata/trf").listFiles { file -> file.extension == "trf" }.orEmpty()
        assertTrue(inputs.size >= 3)
        for (input in inputs) {
            val expected = File(input.parentFile, "${input.nameWithoutExtension}.pairs").readText().trim()
            assertEquals(expected, engine.pair(input.readText()).trim().replace("\r", ""), input.name)
        }
    }

    /** Every option at once: Baku, byes, forfeits, a withdrawal, a late entry and 3-1-0 scoring. */
    @Test
    fun wholeSwissTournamentsAreAcceptedAndNeverRepeatAGame() = runBlocking {
        val engine = engine()
        val scorings = listOf(
            io.github.nyavotiana23.chessassets.core.model.Scoring(),
            io.github.nyavotiana23.chessassets.core.model.Scoring(win = Score(6), draw = Score(2), requestedBye = Score(3)),
        )
        for ((system, scoring) in listOf(PairingSystemId.SWISS_DUTCH, PairingSystemId.SWISS_BAKU).zip(scorings)) {
            val random = Random(7)
            val config = TournamentConfig(system = system, rounds = 7, scoring = scoring)
            val table = Table(config, (1..25).map { player("p$it", 2400 - 30 * it) }, engine)
            table.ok(TournamentCommand.RequestBye(table.state.seeding[3], 1))
            repeat(7) { index ->
                table.ok(TournamentCommand.PairNextRound)
                table.state.rounds.last().boards.forEach {
                    val result = if (random.nextInt(10) == 0) GameResult.WHITE_FORFEIT_WIN else GameResult.entries[random.nextInt(3)]
                    table.ok(TournamentCommand.RecordResult(index + 1, it.number, result))
                }
                if (index == 1) table.ok(TournamentCommand.Withdraw(table.state.seeding[0], 3))
                if (index == 2) table.ok(TournamentCommand.AddLateEntry(player("late", 2000), Score.HALF))
            }
            val played = table.state.history().values.flatMap { entries ->
                entries.filter { it.kind == EntryKind.GAME }.groupingBy { it.opponent }.eachCount().values
            }
            assertTrue(played.all { it == 1 })
        }
    }

    @Test
    fun twoHundredPlayersPairInUnderTwoSeconds() = runBlocking {
        val engine = engine()
        val random = Random(3)
        val table = Table(TournamentConfig(rounds = 9), (1..200).map { player("p$it", 2600 - 7 * it) }, engine)
        val times = (1..9).map { round ->
            val time = measureTimeMillis { table.ok(TournamentCommand.PairNextRound) }
            table.state.rounds.last().boards.forEach {
                table.ok(TournamentCommand.RecordResult(round, it.number, GameResult.entries[random.nextInt(3)]))
            }
            time
        }
        println("200-player pairing times (ms): $times")
        assertTrue(times.max() < 2_000, "$times")
    }
}
