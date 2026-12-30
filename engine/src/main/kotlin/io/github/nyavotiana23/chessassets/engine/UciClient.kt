package io.github.nyavotiana23.chessassets.engine

import io.github.nyavotiana23.chessassets.core.chess.EngineError
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface UciEvent {
    data class Info(val depth: Int, val multipv: Int, val score: EngineScore, val nodes: Long, val nps: Long, val pv: List<String>) :
        UciEvent

    /** [move] is null when the position has no legal move. */
    data class BestMove(val move: String?, val ponder: String?) : UciEvent
}

/** An `info` line carrying an exact score and a PV, or null. Score bounds are ignored. */
internal fun parseInfo(line: String): UciEvent.Info? {
    val tokens = line.split(' ').filter { it.isNotEmpty() }
    if (tokens.firstOrNull() != "info" || tokens.getOrNull(1) == "string") return null
    if ("lowerbound" in tokens || "upperbound" in tokens) return null
    val pvAt = tokens.indexOf("pv")
    val scoreAt = tokens.indexOf("score")
    if (pvAt < 0 || scoreAt < 0) return null
    fun number(name: String) = tokens.indexOf(name).takeIf { it >= 0 }?.let { tokens.getOrNull(it + 1)?.toLongOrNull() }
    val value = tokens.getOrNull(scoreAt + 2)?.toIntOrNull() ?: return null
    val score = when (tokens[scoreAt + 1]) {
        "cp" -> EngineScore.Cp(value)
        "mate" -> EngineScore.Mate(value)
        else -> return null
    }
    return UciEvent.Info(
        depth = number("depth")?.toInt() ?: 0,
        multipv = number("multipv")?.toInt() ?: 1,
        score = score,
        nodes = number("nodes") ?: 0,
        nps = number("nps") ?: 0,
        pv = tokens.drop(pvAt + 1),
    )
}

/** UCI over a pair of streams. One search at a time: a new [search] stops the running one. */
internal class UciClient(input: InputStream, private val output: OutputStream) {
    private val lines = Channel<String>(Channel.UNLIMITED)
    private val mutex = Mutex()
    private val applied = mutableMapOf<String, String>()

    // The three fields below and all writes are guarded by this lock, so "stop" can come from any thread.
    private val lock = Any()
    private var latest = 0
    private var searching = false
    private var infinite = false

    /** False once the engine stopped answering; the process must then be replaced. */
    @Volatile
    var alive = true
        private set

    init {
        thread(isDaemon = true, name = "uci-reader") {
            try {
                input.bufferedReader().forEachLine { lines.trySend(it) }
            } catch (_: IOException) {
                // Same as end of stream.
            }
            alive = false
            lines.close()
        }
    }

    suspend fun handshake() = mutex.withLock {
        send("uci")
        await("uciok", HANDSHAKE_TIMEOUT)
        send("ucinewgame")
        sync()
    }

    /** Ends the running search early; it still reports its best move. */
    fun stop(onlyInfinite: Boolean = false) = synchronized(lock) {
        if (searching && (infinite || !onlyInfinite)) send("stop")
    }

    fun quit() {
        alive = false
        try {
            send("quit")
        } catch (_: EngineError) {
            // Already gone.
        }
    }

    /**
     * Sends [options] that changed, then [position] and [go]. Emits the infos and ends with a
     * [UciEvent.BestMove]. Cancelling the collection stops the search.
     */
    fun search(position: String, go: String, options: Map<String, String>): Flow<UciEvent> = flow {
        val ticket = synchronized(lock) {
            stop()
            ++latest
        }
        mutex.withLock {
            apply(options)
            send(position)
            synchronized(lock) {
                send(go)
                searching = true
                infinite = go == "go infinite"
                if (ticket != latest) send("stop") // superseded while still setting up
            }
            try {
                while (true) {
                    val line = next()
                    if (line.startsWith("bestmove")) {
                        synchronized(lock) { searching = false }
                        emit(parseBestMove(line))
                        break
                    }
                    parseInfo(line)?.let { emit(it) }
                }
            } finally {
                withContext(NonCancellable) { abort() }
            }
        }
    }

    private suspend fun abort() {
        if (!synchronized(lock) { searching }) return
        try {
            stop()
            await("bestmove", STOP_TIMEOUT)
        } catch (_: EngineError) {
            alive = false
        } finally {
            synchronized(lock) { searching = false }
        }
    }

    private suspend fun apply(options: Map<String, String>) {
        val changed = options.filter { (name, value) -> applied[name] != value }
        if (changed.isEmpty()) return
        changed.forEach { (name, value) -> send("setoption name $name value $value") }
        sync()
        applied.putAll(changed)
    }

    private suspend fun sync() {
        send("isready")
        await("readyok", HANDSHAKE_TIMEOUT)
    }

    private suspend fun await(prefix: String, timeout: Duration) {
        withTimeoutOrNull(timeout) {
            while (!next().startsWith(prefix)) Unit
        } ?: run {
            alive = false
            throw EngineError.Timeout("Engine did not send $prefix within $timeout")
        }
    }

    private suspend fun next(): String = lines.receiveCatching().getOrNull() ?: throw EngineError.Crashed("Engine process ended")

    private fun send(command: String) = synchronized(lock) {
        try {
            output.write("$command\n".toByteArray())
            output.flush()
        } catch (e: IOException) {
            alive = false
            throw EngineError.Crashed("Cannot write to the engine", e)
        }
    }

    private fun parseBestMove(line: String): UciEvent.BestMove {
        val tokens = line.split(' ')
        val move = tokens.getOrNull(1)?.takeIf { it != "(none)" }
        return UciEvent.BestMove(move, tokens.indexOf("ponder").takeIf { it >= 0 }?.let { tokens.getOrNull(it + 1) })
    }

    private companion object {
        val HANDSHAKE_TIMEOUT = 30.seconds
        val STOP_TIMEOUT = 5.seconds
    }
}
