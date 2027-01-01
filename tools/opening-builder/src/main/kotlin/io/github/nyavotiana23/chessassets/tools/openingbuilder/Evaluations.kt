package io.github.nyavotiana23.chessassets.tools.openingbuilder

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Enough to rank opening moves; every two plies more take about three times as long. */
private const val DEPTH = 15

/**
 * Evaluates every position of [book] with a UCI engine, one single-threaded process of [command] per core.
 * The Lichess evaluation database holds the same kind of data, but is a 22 GB download for a few megabytes of use.
 */
fun evaluate(book: Book, command: List<String>, depth: Int = DEPTH) {
    val queue = ConcurrentLinkedQueue(book.positions.values)
    val done = AtomicInteger()
    val workers = List(Runtime.getRuntime().availableProcessors()) {
        thread {
            val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start()
            process.outputWriter().use { output ->
                val input = process.inputReader()
                while (true) {
                    val position = queue.poll() ?: break
                    output.write("position fen ${position.fen}\ngo depth $depth\n")
                    output.flush()
                    position.eval = readEval(generateSequence(input::readLine), blackToMove = " b " in position.fen)
                    done.incrementAndGet().let { if (it % 1000 == 0) println("$it / ${book.positions.size} evaluated") }
                }
                output.write("quit\n")
            }
        }
    }
    workers.forEach { it.join() }
    check(done.get() == book.positions.size) { "the engine stopped after ${done.get()} positions" }
}

/** The last score before `bestmove`, turned to White's point of view. */
internal fun readEval(lines: Sequence<String>, blackToMove: Boolean): Eval? {
    var last: Eval? = null
    for (line in lines) {
        if (line.startsWith("bestmove")) return last
        val words = line.split(' ')
        val score = words.indexOf("score")
        if (score < 0 || "lowerbound" in words || "upperbound" in words) continue
        val value = words[score + 2].toInt() * if (blackToMove) -1 else 1
        val depth = words[words.indexOf("depth") + 1].toInt()
        last = if (words[score + 1] == "mate") Eval(null, value, depth) else Eval(value, null, depth)
    }
    error("the engine stopped")
}
