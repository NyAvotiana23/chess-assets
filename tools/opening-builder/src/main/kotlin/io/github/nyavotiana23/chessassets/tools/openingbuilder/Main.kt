package io.github.nyavotiana23.chessassets.tools.openingbuilder

import java.io.File
import java.net.URI
import java.time.Instant

private const val REPOSITORY = "lichess-org/chess-openings"
private const val SOURCES = "https://github.com/$REPOSITORY and https://database.lichess.org through https://database.nikonoel.fr (CC0)"
private const val DEFAULT_OUTPUT = "data/src/main/assets/openings.db"
private val FILES = listOf("a.tsv", "b.tsv", "c.tsv", "d.tsv", "e.tsv")

/**
 * Builds `openings.db` (ARCHITECTURE §6.5) from the CC0 opening names of [REPOSITORY], and optionally:
 * - `--games <dir>`: PGN files (or zips of them) of Lichess games, for the tree and its statistics;
 * - `--engine <command>`: a UCI engine, to evaluate every position;
 * - `--names <dir>`: local `a.tsv`..`e.tsv` instead of the latest commit;
 * - `--output <file>`.
 *
 * Usage: `./gradlew :tools:opening-builder:run --args="--games dumps --engine native/out/host/stockfish"`.
 */
fun main(args: Array<String>) {
    val options = args.toList().chunked(2).associate { (name, value) -> name to value }
    val unknown = options.keys - setOf("--output", "--names", "--games", "--engine")
    require(unknown.isEmpty()) { "unknown option $unknown" }
    val output = File(options["--output"] ?: DEFAULT_OUTPUT)
    val names = options["--names"]?.let(::File)
    val commit = if (names == null) latestCommit() else "local"
    val book = buildBook(
        FILES.flatMap { name ->
            parseTsv(names?.resolve(name)?.readText() ?: download("https://raw.githubusercontent.com/$REPOSITORY/$commit/$name"))
        },
    )
    val games = options["--games"]?.let { directory ->
        val files = File(directory).walk().filter { it.extension in setOf("pgn", "zip") }.sorted().toList()
        require(files.isNotEmpty()) { "no PGN in $directory" }
        addGames(book, files)
    } ?: 0
    options["--engine"]?.let { evaluate(book, it.split(' ')) }
    val build = Instant.now().toString()
    val meta = mapOf("source" to SOURCES, "commit" to commit, "games" to "$games", "build" to build)
    val stats = writeDatabase(output, book, meta)
    File("${output.path}.build").writeText("$build\n")
    println("${output.path}: ${output.length()} bytes, $stats, $games games, commit $commit")
}

private fun latestCommit(): String {
    val json = download("https://api.github.com/repos/$REPOSITORY/commits/master")
    return requireNotNull(Regex("\"sha\"\\s*:\\s*\"([0-9a-f]{40})\"").find(json)) { "no commit sha in GitHub answer" }.groupValues[1]
}

private fun download(url: String): String {
    val connection = URI(url).toURL().openConnection()
    connection.setRequestProperty("User-Agent", "opening-builder")
    connection.connectTimeout = 30_000
    connection.readTimeout = 30_000
    return connection.getInputStream().use { it.readBytes().decodeToString() }
}
