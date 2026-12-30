package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Side
import java.util.Locale
import kotlin.math.roundToInt

/**
 * A parsed game. A non-standard start position is carried by the root of [tree] (PGN SetUp/FEN tags).
 * [result] is null for an unfinished game ("*"). [warnings] lists what could not be read.
 */
data class PgnGame(
    val tags: Map<String, String> = emptyMap(),
    val tree: GameTree = GameTree.start(),
    val result: GameResult? = null,
    val warnings: List<String> = emptyList(),
)

object Pgn {
    /** Parses every game of [text], with variations, comments, NAGs and `[%eval]`. Never throws on bad input. */
    fun parseAll(text: String): List<PgnGame> = PgnReader(text).readAll()

    /** Writes one game; [includeEvals] adds `{[%eval 0.35]}` comments. */
    fun write(game: PgnGame, includeEvals: Boolean = false): String = PgnWriter(game, includeEvals).write()
}

/** NAG number of each move suffix. */
private val SUFFIX_NAGS = mapOf("!" to 1, "?" to 2, "!!" to 3, "??" to 4, "!?" to 5, "?!" to 6)
private val NAG_SUFFIXES = SUFFIX_NAGS.entries.associate { it.value to it.key }

// Android's regex engine (ICU) wants every literal brace and bracket escaped.
private val EVAL = Regex("""\[%eval\s+(#?)(-?\d+(?:\.\d+)?|-?\.\d+)(?:,\d+)?\s*\]""")

private val TOKEN = Regex(
    listOf(
        // Unrolled so that a huge tag value cannot overflow the regex stack.
        """(?<tag>\[\s*[A-Za-z0-9_]+\s+"[^"\\\r\n]*+(?:\\.[^"\\\r\n]*+)*+"\s*\])""",
        """(?<comment>\{[^\}]*\}?)""",
        """(?<line>(?:;|^%)[^\r\n]*)""",
        """(?<open>\()""",
        """(?<close>\))""",
        """(?<nag>\$\d+)""",
        """(?<result>1-0|0-1|1/2-1/2|\*)""",
        """(?<enpassant>e\.p\.)""",
        """(?<number>\d+\s*\.+|\.+)""",
        """(?<suffix>[!?]+)""",
        """(?<word>[^\s\{\}\(\)\[\];$!?.*]+)""",
    ).joinToString("|"),
    RegexOption.MULTILINE,
)

private val TAG = Regex("""\[\s*([A-Za-z0-9_]+)\s+"(.*)"\s*\]""")

private fun resultOf(text: String): GameResult? = when (text) {
    "1-0" -> GameResult.WHITE_WINS
    "0-1" -> GameResult.BLACK_WINS
    "1/2-1/2" -> GameResult.DRAW
    else -> null
}

private fun resultText(result: GameResult?): String = when (result) {
    GameResult.WHITE_WINS, GameResult.WHITE_FORFEIT_WIN -> "1-0"
    GameResult.BLACK_WINS, GameResult.BLACK_FORFEIT_WIN -> "0-1"
    GameResult.DRAW -> "1/2-1/2"
    GameResult.DOUBLE_FORFEIT, null -> "*"
}

private class PgnReader(private val text: String) {
    private val games = mutableListOf<PgnGame>()
    private var tags = linkedMapOf<String, String>()
    private var tree: GameTree? = null
    private var result: GameResult? = null
    private val warnings = mutableListOf<String>()

    private var current = NodeId(0)
    private val stack = ArrayDeque<NodeId>()

    /** Depth of a variation being ignored after an unreadable move; 0 = reading. */
    private var skip = 0

    /** Comment found right after "(", kept for the first move of the variation. */
    private var pending: String? = null
    private var atVariationStart = false

    fun readAll(): List<PgnGame> {
        for (match in TOKEN.findAll(text.removePrefix("\uFEFF"))) read(match)
        finish()
        return games
    }

    private fun read(match: MatchResult) {
        val value = match.value
        val groups = match.groups
        when {
            groups["tag"] != null -> tag(value)
            groups["comment"] != null -> comment(value.removePrefix("{").removeSuffix("}"))
            groups["open"] != null -> open()
            groups["close"] != null -> close()
            groups["nag"] != null -> value.drop(1).toIntOrNull()?.let(::nag)
            groups["result"] != null -> if (stack.isEmpty() && skip <= 1) {
                game()
                result = resultOf(value)
                finish()
            }
            groups["suffix"] != null -> SUFFIX_NAGS[value]?.let(::nag)
            groups["word"] != null -> move(value)
        }
    }

    private fun tag(value: String) {
        if (tree != null) finish()
        val match = TAG.matchEntire(value) ?: return
        tags[match.groupValues[1]] = match.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
    }

    /** The tree of the game being read, created at its first movetext token. */
    private fun game(): GameTree {
        tree?.let { return it }
        val fen = tags["FEN"]
        var start = Position.START
        if (fen != null) {
            when (val parsed = Rules.fromFen(fen)) {
                is FenResult.Ok -> start = parsed.position
                else -> {
                    warnings += "Invalid start position: $fen"
                    // Its moves cannot be replayed.
                    skip = 1
                }
            }
        }
        return GameTree.start(start).also {
            tree = it
            current = it.rootId
        }
    }

    private fun move(word: String) {
        val tree = game()
        // Move numbers without a dot and en passant marks carry no information.
        if (skip > 0 || word.all { it.isDigit() }) return
        val move = Rules.parseSan(tree.node(current).position, word)
        if (move == null) {
            warnings += "Unreadable move: $word"
            skip = 1
            return
        }
        val edit = tree.addMove(current, move)
        current = edit.node
        this.tree = pending?.let { edit.tree.withComment(current, it) } ?: edit.tree
        pending = null
        atVariationStart = false
    }

    private fun comment(body: String) {
        val tree = game()
        if (skip > 0) return
        var eval: EngineScore? = null
        EVAL.find(body)?.let { found ->
            val (mate, number) = found.destructured
            eval = if (mate.isEmpty()) {
                EngineScore.Cp((number.toDouble() * 100).roundToInt())
            } else {
                number.toIntOrNull()?.let(EngineScore::Mate)
            }
        }
        val words = body.replace(EVAL, "").replace(Regex("\\s+"), " ").trim().ifEmpty { null }
        if (atVariationStart) {
            pending = listOfNotNull(pending, words).joinToString(" ").ifEmpty { null }
            return
        }
        var updated = tree
        eval?.let { score -> updated = updated.update(current) { it.copy(eval = score) } }
        words?.let { updated = updated.withComment(current, it) }
        this.tree = updated
    }

    private fun open() {
        val tree = game()
        if (skip > 0) {
            skip++
            return
        }
        val parent = tree.node(current).parent
        if (parent == null || atVariationStart) {
            warnings += "Variation before any move"
            skip = 2
            return
        }
        stack.addLast(current)
        current = parent
        atVariationStart = true
    }

    private fun close() {
        if (skip > 1) {
            skip--
            return
        }
        skip = 0
        pending = null
        atVariationStart = false
        stack.removeLastOrNull()?.let { current = it }
    }

    private fun nag(nag: Int) {
        val tree = tree ?: return
        if (skip > 0 || atVariationStart || current == tree.rootId) return
        this.tree = tree.update(current) { if (nag in it.nags) it else it.copy(nags = it.nags + nag) }
    }

    private fun GameTree.withComment(id: NodeId, words: String): GameTree =
        update(id) { it.copy(comment = listOfNotNull(it.comment, words).joinToString(" ")) }

    private fun finish() {
        if (tree == null && tags.isEmpty()) return
        val built = game()
        val outcome = result ?: tags["Result"]?.let(::resultOf)
        games += PgnGame(tags, built, outcome, warnings.toList())
        tags = linkedMapOf()
        tree = null
        result = null
        warnings.clear()
        stack.clear()
        skip = 0
        pending = null
        atVariationStart = false
    }
}

private class PgnWriter(private val game: PgnGame, private val includeEvals: Boolean) {
    private val tree = game.tree
    private val tokens = mutableListOf<String>()

    fun write(): String {
        val result = resultText(game.result)
        val roster = linkedMapOf(
            "Event" to "?",
            "Site" to "?",
            "Date" to "????.??.??",
            "Round" to "?",
            "White" to "?",
            "Black" to "?",
            "Result" to result,
        )
        val tags = LinkedHashMap(roster)
        tags.putAll(game.tags)
        tags["Result"] = result
        if (tree.root.position != Position.START) {
            tags["SetUp"] = "1"
            tags["FEN"] = tree.root.position.fen
        }
        val header = tags.entries.joinToString("") { (name, value) ->
            "[$name \"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\"]\n"
        }
        annotation(tree.root)
        line(tree.root, true)
        tokens += result
        return header + "\n" + wrap() + "\n"
    }

    /** Writes the continuations of [start], iteratively along the main line. */
    private fun line(start: GameNode, numberFirst: Boolean) {
        var node = start
        var needNumber = numberFirst
        while (node.children.isNotEmpty()) {
            val main = tree.node(node.children.first())
            var interrupted = move(node, main, needNumber)
            for (id in node.children.drop(1)) {
                val variation = tree.node(id)
                tokens += "("
                val annotated = move(node, variation, true)
                line(variation, annotated)
                tokens += ")"
                interrupted = true
            }
            needNumber = interrupted
            node = main
        }
    }

    /** Returns true when a comment follows the move, so the next one repeats its number. */
    private fun move(from: GameNode, node: GameNode, needNumber: Boolean): Boolean {
        val position = from.position
        when {
            position.sideToMove == Side.WHITE -> tokens += "${position.fullmoveNumber}."
            needNumber -> tokens += "${position.fullmoveNumber}..."
        }
        val suffix = node.nags.firstNotNullOfOrNull { NAG_SUFFIXES[it] }.orEmpty()
        tokens += requireNotNull(node.san) + suffix
        node.nags.filter { it !in NAG_SUFFIXES }.forEach { tokens += "\$$it" }
        return annotation(node)
    }

    private fun annotation(node: GameNode): Boolean {
        val eval = node.eval?.takeIf { includeEvals }?.let {
            when (it) {
                is EngineScore.Cp -> String.format(Locale.ROOT, "[%%eval %.2f]", it.value / 100.0)
                is EngineScore.Mate -> "[%eval #${it.moves}]"
            }
        }
        val parts = listOfNotNull(eval, node.comment?.replace('}', ')'))
        if (parts.isEmpty()) return false
        tokens += "{" + parts.joinToString(" ") + "}"
        return true
    }

    private fun wrap(): String {
        val out = StringBuilder()
        var width = 0
        for (token in tokens) {
            if (width > 0 && width + token.length + 1 > 80) {
                out.append('\n')
                width = 0
            } else if (width > 0) {
                out.append(' ')
                width++
            }
            out.append(token)
            width += token.length
        }
        return out.toString()
    }
}
