package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nyavotiana23.chessassets.core.chess.GameNode
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.Side

/**
 * The state behind a board screen: the game tree, the node shown, selection, premove and move confirmation.
 * Backed by Compose state, so composables recompose on change; a ViewModel may own it.
 * The tree's positions must be playable.
 */
@Stable
class BoardController(game: GameTree = GameTree.start()) {
    var tree by mutableStateOf(game)
        private set
    var currentId by mutableStateOf(game.rootId)
        private set
    var selected by mutableStateOf<Square?>(null)
        private set
    var premove by mutableStateOf<Move?>(null)
        private set

    /** A move waiting for [confirm] when move confirmation is on. */
    var pending by mutableStateOf<Move?>(null)
        private set

    /** Ask for confirmation before playing a board move (GameplaySettings.moveConfirmation). */
    var confirmMoves = false

    /** The side allowed to premove out of turn (bot games with GameplaySettings.premoves), or null. */
    var premoveSide: Side? = null

    val node: GameNode get() = tree.node(currentId)
    val position: Position get() = node.position

    /** The positions up to the one shown, for [Rules.outcome] and [Rules.claimableDraw]. */
    val history: List<Position> get() = tree.pathTo(currentId).map { it.position }

    /** The moves up to the one shown, in UCI, for the engine. */
    val uciMoves: List<String> get() = tree.pathTo(currentId).mapNotNull { it.move?.uci }

    val atEnd: Boolean get() = node.children.isEmpty()

    fun boardState(
        orientation: Side = Side.WHITE,
        interaction: BoardInteraction = BoardInteraction.SIDE_TO_MOVE,
        arrows: List<BoardArrow> = emptyList(),
        rotatedSide: Side? = null,
        canDrawArrows: Boolean = false,
    ): BoardUiState {
        val shown = position
        val from = selected
        return BoardUiState(
            position = shown,
            orientation = orientation,
            lastMove = node.move,
            selected = from,
            legalMoves = if (from == null) emptyList() else Rules.legalMoves(shown).filter { it.from == from },
            checkSquare = if (Rules.isCheck(shown)) kingSquare(shown) else null,
            premove = pending ?: premove,
            arrows = arrows,
            rotatedSide = rotatedSide,
            interaction = interaction,
            canDrawArrows = canDrawArrows,
        )
    }

    /** Applies a board intent. Returns the move when one was played, null otherwise. */
    fun onIntent(intent: BoardIntent): Move? = when (intent) {
        is BoardIntent.Tap -> {
            select(intent.square)
            null
        }
        is BoardIntent.MovePiece -> move(intent.move)
        is BoardIntent.DrawArrow, is BoardIntent.DropOff -> null
    }

    private fun select(square: Square) {
        premove = null
        pending = null
        val piece = position.pieceAt(square)
        val own = piece != null && piece.side == (premoveSide ?: position.sideToMove)
        selected = if (own && selected != square) square else null
    }

    private fun move(move: Move): Move? {
        val piece = position.pieceAt(move.from) ?: return null
        selected = null
        return when {
            piece.side != position.sideToMove -> {
                if (piece.side == premoveSide) premove = move
                null
            }
            move !in Rules.legalMoves(position) -> null
            confirmMoves -> {
                pending = move
                null
            }
            else -> move.takeIf { play(it) }
        }
    }

    fun confirm(): Move? = pending?.takeIf { play(it) }

    fun cancel() {
        pending = null
        premove = null
        selected = null
    }

    /** Plays [move] (a user move, an engine or a network move) after the node shown. False when illegal. */
    fun play(move: Move): Boolean {
        if (move !in Rules.legalMoves(position)) return false
        val edit = tree.addMove(currentId, move)
        tree = edit.tree
        currentId = edit.node
        selected = null
        pending = null
        return true
    }

    /** Plays the premove if it is now legal; call after the opponent's move. */
    fun playPremove(): Move? {
        val move = premove ?: return null
        premove = null
        val piece: Piece = position.pieceAt(move.from) ?: return null
        val full = if (move.promotion == null && isPromotion(piece, move.to)) move.copy(promotion = PieceType.QUEEN) else move
        return full.takeIf { play(it) }
    }

    fun goTo(id: NodeId) {
        currentId = id
        cancel()
    }

    fun toStart() = goTo(tree.rootId)

    fun back() = node.parent?.let(::goTo) ?: Unit

    fun forward() = node.children.firstOrNull()?.let(::goTo) ?: Unit

    /** To the end of the line being shown. */
    fun toEnd() = goTo(generateSequence(node) { n -> n.children.firstOrNull()?.let(tree::node) }.last().id)

    /** Removes the last [plies] moves of the line up to the one shown (takeback). */
    fun takeback(plies: Int = 1) {
        val path = tree.pathTo(currentId)
        val count = minOf(plies, path.size - 1)
        if (count <= 0) return
        val first = path[path.size - count]
        tree = tree.deleteVariation(first.id)
        goTo(requireNotNull(first.parent))
    }

    /** Replaces the tree with an edited one (promote, delete, review annotations) or another game. */
    fun load(game: GameTree, at: NodeId = game.rootId) {
        tree = game
        goTo(if (at in game.nodes) at else game.rootId)
    }

    private fun kingSquare(shown: Position): Square? =
        shown.pieces().entries.firstOrNull { it.value == Piece(shown.sideToMove, PieceType.KING) }?.key
}
