package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.PlayerId
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** FIDE Dutch (and Baku accelerated) pairing through bbpPairings. */
class SwissDutchPairing(private val engine: DutchPairingEngine, override val id: PairingSystemId = PairingSystemId.SWISS_DUTCH) :
    PairingSystem {
    override suspend fun pair(state: TournamentState): PairingOutcome = try {
        val number = state.rounds.size + 1
        val output = engine.pair(TrfWriter.write(state, number))
        PairingOutcome.Paired(listOf(parseRound(state, number, output)))
    } catch (e: PairingError) {
        PairingOutcome.Failed(DomainError.PairingFailed(e.message.orEmpty()))
    }

    /** bbpPairings' `-p` output: the number of pairs, then "white black" starting ranks; 0 is the bye. */
    private fun parseRound(state: TournamentState, number: Int, output: String): Round {
        val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val count = lines.firstOrNull()?.toIntOrNull()
        if (count == null || count != lines.size - 1) throw PairingError("Unreadable pairing output: $output")

        fun player(text: String): PlayerId = text.toIntOrNull()?.let { state.seeding.getOrNull(it - 1) }
            ?: throw PairingError("Unknown player '$text' in pairing output")

        val boards = mutableListOf<Board>()
        val byes = mutableListOf<Bye>()
        for (line in lines.drop(1)) {
            val parts = line.split(' ')
            if (parts.size != 2) throw PairingError("Unreadable pairing line: $line")
            if (parts[1] == "0") {
                byes += Bye(player(parts[0]), ByeKind.PAIRING_ALLOCATED, state.config.scoring.pairingBye)
            } else {
                boards += Board(boards.size + 1, player(parts[0]), player(parts[1]))
            }
        }
        state.requestedByes[number].orEmpty()
            .filter { (state.withdrawals[it] ?: Int.MAX_VALUE) > number }
            .forEach { byes += Bye(it, ByeKind.REQUESTED, state.config.scoring.requestedBye) }
        return Round(number, boards, byes)
    }
}

/**
 * Runs a bbpPairings binary: the app's native library on a phone, a host build in tests.
 * Temporary files go to [workDir] and are deleted.
 */
class ProcessDutchPairingEngine(
    private val executable: File,
    private val workDir: File,
    private val timeoutSeconds: Long = 10,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DutchPairingEngine {
    override suspend fun pair(trf: String): String = runInterruptible(dispatcher) { run(trf) }

    private fun run(trf: String): String {
        val files = mutableListOf<File>()
        fun temp(suffix: String) = File.createTempFile("bbp", suffix, workDir).also(files::add)
        var process: Process? = null
        try {
            val input = temp(".trf").apply { writeText(trf) }
            val output = temp(".out")
            val errors = temp(".err")
            // Output goes to files: an unread pipe could block the process.
            process = ProcessBuilder(executable.path, "--dutch", input.absolutePath, "-p", output.absolutePath)
                .redirectErrorStream(true)
                .redirectOutput(errors)
                .start()
            await(process, errors)
            return output.readText()
        } catch (e: IOException) {
            throw PairingError("Cannot run bbpPairings: ${e.message}", e)
        } finally {
            process?.destroy()
            files.forEach { it.delete() }
        }
    }

    private fun await(process: Process, errors: File) {
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) throw PairingError("Pairing took more than $timeoutSeconds s")
        val exit = process.exitValue()
        if (exit != 0) throw PairingError("bbpPairings failed ($exit): ${errors.readText().trim()}")
    }
}
