package io.github.nyavotiana23.chessassets.engine

import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** A scripted UCI engine on pipes. [onGo] returns the lines to print for a `go` command. */
class FakeEngine(private val onGo: FakeEngine.(String) -> List<String>) : Process() {
    private val commandsIn = PipedInputStream(1 shl 16)
    private val commandsOut = PipedOutputStream(commandsIn)
    private val repliesIn = PipedInputStream(1 shl 16)
    private val repliesOut = PipedOutputStream(repliesIn)
    val commands = CopyOnWriteArrayList<String>()

    @Volatile
    var destroyed = false

    init {
        thread(isDaemon = true) {
            runCatching {
                commandsIn.bufferedReader().forEachLine { command ->
                    commands += command
                    when {
                        command == "uci" -> reply("id name Fake", "uciok")
                        command == "isready" -> reply("readyok")
                        command == "stop" -> reply("bestmove e2e4 ponder e7e5")
                        command == "quit" -> crash()
                        command.startsWith("go") -> reply(*onGo(command).toTypedArray())
                    }
                }
            }
        }
    }

    @Synchronized
    fun reply(vararg lines: String) {
        lines.forEach { repliesOut.write("$it\n".toByteArray()) }
        repliesOut.flush()
    }

    fun crash() = repliesOut.close()

    override fun getInputStream(): InputStream = repliesIn

    override fun getOutputStream(): OutputStream = commandsOut

    override fun getErrorStream(): InputStream = InputStream.nullInputStream()

    override fun waitFor(): Int = 0

    override fun exitValue(): Int = 0

    override fun destroy() {
        destroyed = true
        repliesOut.close()
    }
}
