package io.github.nyavotiana23.chessassets.core.chess

@JvmInline
value class NodeId(val value: Int)

/**
 * One position of a [GameTree] and the move that led to it. The root has no move.
 * [children] are the continuations; the first one is the main line.
 */
data class GameNode(
    val id: NodeId,
    val parent: NodeId?,
    val move: Move?,
    val san: String?,
    val position: Position,
    val comment: String? = null,
    /** Numeric annotation glyphs (PGN $1 = !, $2 = ?, $4 = ??, $6 = ?!). */
    val nags: List<Int> = emptyList(),
    /** Evaluation from White's point of view. */
    val eval: EngineScore? = null,
    val children: List<NodeId> = emptyList(),
)

data class TreeEdit(val tree: GameTree, val node: NodeId)

/** An immutable move tree: a main line and variations. Every edit returns a new tree. */
data class GameTree(val nodes: Map<NodeId, GameNode>, val rootId: NodeId) {
    val root: GameNode get() = node(rootId)

    fun node(id: NodeId): GameNode = requireNotNull(nodes[id]) { "unknown node ${id.value}" }

    /** The main line from the root, root included. */
    fun mainLine(): List<GameNode> = generateSequence(root) { n -> n.children.firstOrNull()?.let(::node) }.toList()

    /** The nodes from the root to [id], both included. */
    fun pathTo(id: NodeId): List<GameNode> = generateSequence(node(id)) { n -> n.parent?.let(::node) }.toList().asReversed()

    /** Plays [move] after [parent]. An existing child with the same move is reused. */
    fun addMove(parent: NodeId, move: Move): TreeEdit {
        val from = node(parent)
        from.children.firstOrNull { node(it).move == move }?.let { return TreeEdit(this, it) }
        val id = NodeId(nodes.keys.maxOf { it.value } + 1)
        val child = GameNode(id, parent, move, Rules.san(from.position, move), Rules.play(from.position, move))
        val updated = nodes + (id to child) + (parent to from.copy(children = from.children + id))
        return TreeEdit(copy(nodes = updated), id)
    }

    /** Makes the variation containing [id] the main continuation at its nearest branching point. */
    fun promoteVariation(id: NodeId): GameTree {
        var current = node(id)
        while (true) {
            val parent = current.parent?.let(::node) ?: return this
            if (parent.children.first() != current.id) {
                val children = listOf(current.id) + (parent.children - current.id)
                return copy(nodes = nodes + (parent.id to parent.copy(children = children)))
            }
            current = parent
        }
    }

    /** Removes [id] and everything after it. The root cannot be removed. */
    fun deleteVariation(id: NodeId): GameTree {
        val target = node(id)
        val parent = node(requireNotNull(target.parent) { "the root cannot be deleted" })
        val removed = mutableSetOf<NodeId>()
        val queue = ArrayDeque(listOf(id))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            removed += next
            queue += node(next).children
        }
        val updated = (nodes - removed) + (parent.id to parent.copy(children = parent.children - id))
        return copy(nodes = updated)
    }

    fun update(id: NodeId, transform: (GameNode) -> GameNode): GameTree = copy(nodes = nodes + (id to transform(node(id))))

    companion object {
        fun start(position: Position = Position.START): GameTree {
            val rootId = NodeId(0)
            return GameTree(mapOf(rootId to GameNode(rootId, null, null, null, position)), rootId)
        }
    }
}
