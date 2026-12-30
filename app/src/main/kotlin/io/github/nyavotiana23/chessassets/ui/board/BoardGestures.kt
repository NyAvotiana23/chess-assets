package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.MoveInput

/** Tap, drag of a movable piece, and long-press arrows. */
internal suspend fun PointerInputScope.boardGestures(
    geometry: BoardGeometry,
    state: () -> BoardUiState,
    input: () -> MoveInput,
    onTap: (Square) -> Unit,
    onArrow: (Square, Square) -> Unit,
    onDragStart: (Square) -> Unit,
    onDrag: (Square, Offset) -> Unit,
    onDrop: (Square, Offset) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val from = geometry.squareAt(down.position) ?: return@awaitEachGesture
    val draggable = input() != MoveInput.TAP && canPick(state(), from)
    if (draggable) down.consume()

    val first = if (state().canDrawArrows) {
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitUpOrSlop(down) }
    } else {
        awaitUpOrSlop(down)
    }
    when {
        // Long press: an arrow to wherever the finger lifts, a circle when it stays.
        first == null -> geometry.squareAt(follow(down.id, down) {})?.let { onArrow(from, it) }
        first.changedToUp() -> {
            first.consume()
            onTap(from)
        }
        // Moving without a movable piece is a scroll, not ours.
        draggable -> {
            // A free board has no selection: a tap there would place or erase a piece.
            if (state().interaction != BoardInteraction.FREE) onDragStart(from)
            onDrop(from, follow(down.id, first) { onDrag(from, it) })
        }
    }
}

/** Waits for the pointer to lift or to leave the touch slop. */
private suspend fun AwaitPointerEventScope.awaitUpOrSlop(down: PointerInputChange): PointerInputChange {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change != null && (change.changedToUp() || (change.position - down.position).getDistance() > viewConfiguration.touchSlop)) {
            return change
        }
    }
}

/** Consumes the pointer until it lifts, reporting its positions; returns the last one. */
private suspend fun AwaitPointerEventScope.follow(id: PointerId, first: PointerInputChange, onMove: (Offset) -> Unit): Offset {
    var change = first
    while (!change.changedToUp()) {
        change.consume()
        onMove(change.position)
        change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
    }
    change.consume()
    return change.position
}
