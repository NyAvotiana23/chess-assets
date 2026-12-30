package io.github.nyavotiana23.chessassets.engine

import io.github.nyavotiana23.chessassets.core.chess.EngineError
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One long-lived engine process: started on first use, stopped after [idleTimeout] without a search. */
internal class StockfishProcess(
    private val spawn: () -> Process,
    private val scope: CoroutineScope,
    private val idleTimeout: Duration = 60.seconds,
) {
    private class Running(val process: Process, val client: UciClient)

    private val startMutex = Mutex()

    // Guarded by `this`.
    private var running: Running? = null
    private var users = 0
    private var idleJob: Job? = null
    private var closeWhenIdle = false

    suspend fun <T> use(block: suspend (UciClient) -> T): T {
        synchronized(this) {
            users++
            closeWhenIdle = false
            idleJob?.cancel()
        }
        try {
            val client = client()
            try {
                return block(client)
            } finally {
                if (!client.alive) discard(client)
            }
        } finally {
            release()
        }
    }

    /** Frees the process now, or right after the current search; an infinite analysis is stopped. */
    @Synchronized
    fun trim() {
        if (users == 0) {
            close()
        } else {
            closeWhenIdle = true
            running?.client?.stop(onlyInfinite = true)
        }
    }

    @Synchronized
    fun close() {
        idleJob?.cancel()
        running?.let {
            it.client.quit()
            it.process.destroy()
        }
        running = null
    }

    private suspend fun client(): UciClient = startMutex.withLock {
        synchronized(this) { running }?.let {
            if (it.client.alive) return it.client
            discard(it.client)
        }
        val process = try {
            spawn()
        } catch (e: IOException) {
            throw EngineError.NotAvailable("Cannot start the engine: ${e.message}", e)
        }
        val started = Running(process, UciClient(process.inputStream, process.outputStream))
        var ready = false
        try {
            started.client.handshake()
            ready = true
        } finally {
            if (!ready) process.destroy()
        }
        synchronized(this) { running = started }
        started.client
    }

    @Synchronized
    private fun discard(client: UciClient) {
        if (running?.client === client) close()
    }

    @Synchronized
    private fun release() {
        if (--users > 0) return
        if (closeWhenIdle) {
            close()
        } else {
            idleJob = scope.launch {
                delay(idleTimeout)
                synchronized(this@StockfishProcess) { if (users == 0) close() }
            }
        }
    }
}
