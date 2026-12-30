package io.github.nyavotiana23.chessassets.tools.openingbuilder

import java.io.File
import java.net.URI
import java.time.Instant

private const val REPOSITORY = "lichess-org/chess-openings"
private const val DEFAULT_OUTPUT = "data/src/main/assets/openings.db"
private val FILES = listOf("a.tsv", "b.tsv", "c.tsv", "d.tsv", "e.tsv")

/**
 * Builds `openings.db` from the CC0 opening names of [REPOSITORY] (ARCHITECTURE §6.5).
 *
 * Usage: `./gradlew :tools:opening-builder:run --args="[output.db] [dir with a.tsv..e.tsv]"`.
 * Without a directory the files are downloaded from the latest commit of the repository.
 */
fun main(args: Array<String>) {
    val output = File(args.getOrNull(0) ?: DEFAULT_OUTPUT)
    val directory = args.getOrNull(1)?.let(::File)
    val commit = if (directory == null) latestCommit() else "local"
    val lines = FILES.flatMap { name ->
        parseTsv(directory?.resolve(name)?.readText() ?: download("https://raw.githubusercontent.com/$REPOSITORY/$commit/$name"))
    }
    val build = Instant.now().toString()
    val meta = mapOf("source" to "https://github.com/$REPOSITORY (CC0)", "commit" to commit, "build" to build)
    val stats = writeDatabase(output, buildBook(lines), meta)
    File("${output.path}.build").writeText("$build\n")
    println("${output.path}: ${output.length()} bytes, $stats, commit $commit")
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
