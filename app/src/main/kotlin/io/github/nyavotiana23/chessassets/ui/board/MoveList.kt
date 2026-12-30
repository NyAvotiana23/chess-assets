package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.core.chess.GameNode
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType

private val NAG_TEXT = mapOf(1 to "!", 2 to "?", 3 to "!!", 4 to "??", 5 to "!?", 6 to "?!")

/** A move of the list with the position it was played from. */
data class ListedMove(val node: GameNode, val number: Int, val side: Side) {
    /** "12." before White's moves, "12…" before Black's. */
    val numberText: String get() = if (side == Side.WHITE) "$number." else "$number…"
}

private fun GameTree.listed(node: GameNode): ListedMove {
    val before = node(requireNotNull(node.parent)).position
    return ListedMove(node, before.fullmoveNumber, before.sideToMove)
}

/** A row of the two-column table: a main line move pair, or a variation indented by [VariationRow.depth]. */
sealed interface MoveRow {
    data class Main(val number: Int, val white: ListedMove?, val black: ListedMove?) : MoveRow

    data class VariationRow(val depth: Int, val moves: List<ListedMove>) : MoveRow
}

/** Lays [tree] out as table rows; a variation follows the move it replaces. */
fun moveRows(tree: GameTree): List<MoveRow> {
    val rows = mutableListOf<MoveRow>()

    fun variation(first: NodeId, depth: Int) {
        var line = mutableListOf<ListedMove>()
        var node: GameNode? = tree.node(first)
        var siblings = emptyList<NodeId>()
        while (node != null) {
            line += tree.listed(node)
            if (siblings.isNotEmpty()) {
                rows += MoveRow.VariationRow(depth, line)
                line = mutableListOf()
                siblings.forEach { variation(it, depth + 1) }
            }
            siblings = node.children.drop(1)
            node = node.children.firstOrNull()?.let(tree::node)
        }
        if (line.isNotEmpty()) rows += MoveRow.VariationRow(depth, line)
    }

    var parent = tree.root
    var pair: MoveRow.Main? = null
    while (parent.children.isNotEmpty()) {
        val move = tree.listed(tree.node(parent.children.first()))
        pair = if (move.side == Side.WHITE) {
            MoveRow.Main(move.number, move, null)
        } else {
            pair?.copy(black = move)
                ?: MoveRow.Main(move.number, null, move)
        }
        val others = parent.children.drop(1)
        if (move.side == Side.BLACK || others.isNotEmpty() || move.node.children.isEmpty()) {
            rows += pair
            others.forEach { variation(it, 1) }
            pair = null
        }
        parent = move.node
    }
    return rows
}

@Composable
private fun MoveText(
    move: ListedMove,
    current: NodeId,
    showNumber: Boolean,
    onSelect: (NodeId) -> Unit,
    modifier: Modifier = Modifier,
    marked: Set<NodeId> = emptySet(),
) {
    val isCurrent = move.node.id == current
    val colors = ChessAssetsTheme.colors
    val nag = move.node.nags.firstOrNull { it in NAG_TEXT }
    val color: Color = when {
        isCurrent -> MaterialTheme.colorScheme.onPrimary
        nag == 4 -> colors.danger
        nag == 2 -> colors.warning
        nag == 6 -> colors.info
        else -> colors.text
    }
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrent) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable { onSelect(move.node.id) }
            .semantics { selected = isCurrent }
            .heightIn(min = 40.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val number = if (showNumber) move.numberText + " " else ""
        val mark = if (move.node.id in marked) " ★" else ""
        Text(number + move.node.san + NAG_TEXT[nag].orEmpty() + mark, color = color, style = ChessAssetsType.monoMove)
    }
}

/** Phones: one horizontal line through the current move (variation included), scrolled to it. */
@Composable
fun MoveStrip(
    tree: GameTree,
    current: NodeId,
    onSelect: (NodeId) -> Unit,
    modifier: Modifier = Modifier,
    marked: Set<NodeId> = emptySet(),
) {
    val node = tree.node(current)
    val rest = generateSequence(node) { n -> n.children.firstOrNull()?.let(tree::node) }.drop(1)
    val moves = (tree.pathTo(current).drop(1) + rest).map { tree.listed(it) }
    val state = rememberLazyListState()
    val index = moves.indexOfFirst { it.node.id == current }
    LaunchedEffect(current) { state.animateScrollToItem(maxOf(0, index - 2)) }
    LazyRow(modifier.fillMaxWidth().heightIn(min = 40.dp), state) {
        itemsIndexed(moves, key = { _, move -> move.node.id.value }) { i, move ->
            MoveText(move, current, move.side == Side.WHITE || i == 0, onSelect, marked = marked)
        }
    }
}

/** Tablets and landscape: White and Black columns, variations indented. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoveTable(
    tree: GameTree,
    current: NodeId,
    onSelect: (NodeId) -> Unit,
    modifier: Modifier = Modifier,
    marked: Set<NodeId> = emptySet(),
) {
    val rows = moveRows(tree)
    val state = rememberLazyListState()
    LaunchedEffect(current) {
        val index = rows.indexOfFirst { row ->
            when (row) {
                is MoveRow.Main -> row.white?.node?.id == current || row.black?.node?.id == current
                is MoveRow.VariationRow -> row.moves.any { it.node.id == current }
            }
        }
        if (index >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == index }) state.animateScrollToItem(index)
    }
    LazyColumn(modifier, state) {
        itemsIndexed(rows) { _, row ->
            when (row) {
                is MoveRow.Main -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${row.number}.", Modifier.width(40.dp), ChessAssetsTheme.colors.textMuted, style = ChessAssetsType.monoMove)
                    for (move in listOf(row.white, row.black)) {
                        Box(Modifier.weight(1f)) { if (move != null) MoveText(move, current, false, onSelect, marked = marked) }
                    }
                }
                is MoveRow.VariationRow -> FlowRow(Modifier.fillMaxWidth().padding(start = (24 + row.depth * 16).dp)) {
                    row.moves.forEachIndexed { i, move ->
                        MoveText(move, current, move.side == Side.WHITE || i == 0, onSelect, marked = marked)
                    }
                }
            }
        }
    }
}
