package io.github.nyavotiana23.chessassets.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.CastlingRights
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PositionValidator
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.chess.ValidationError
import io.github.nyavotiana23.chessassets.core.model.Side
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a tap on a square does. */
sealed interface EditorTool {
    data class Place(val piece: Piece) : EditorTool

    data object Eraser : EditorTool
}

data class EditorUiState(
    val pieces: Map<Square, Piece> = Position.START.pieces(),
    val sideToMove: Side = Side.WHITE,
    val castling: CastlingRights = Position.START.castling,
    val enPassant: String = "",
    val tool: EditorTool? = null,
    val flipped: Boolean = false,
    /** The last FEN typed or pasted could not be read. */
    val fenError: Boolean = false,
) {
    val position: Position = Position.of(pieces, sideToMove, castling, Square.parse(enPassant))
    val errors: List<ValidationError> = PositionValidator.validate(position)

    /** Text in the en passant field that is not a square. */
    val enPassantUnreadable: Boolean get() = enPassant.isNotEmpty() && Square.parse(enPassant) == null
    val valid: Boolean get() = errors.isEmpty() && !enPassantUnreadable
}

sealed interface EditorAction {
    data class SelectTool(val tool: EditorTool) : EditorAction

    data class Tap(val square: Square) : EditorAction

    data class Place(val piece: Piece, val square: Square) : EditorAction

    data class MovePiece(val from: Square, val to: Square) : EditorAction

    data class Remove(val square: Square) : EditorAction

    data object Clear : EditorAction

    data object Initial : EditorAction

    data object Flip : EditorAction

    data class SideToMove(val side: Side) : EditorAction

    data class Castling(val side: Side, val kingSide: Boolean, val allowed: Boolean) : EditorAction

    data class EnPassant(val text: String) : EditorAction

    data class SetFen(val text: String) : EditorAction

    data class SaveFavourite(val label: String) : EditorAction
}

@HiltViewModel
class EditorViewModel @Inject constructor(private val repertoire: RepertoireRepository, private val saved: SavedStateHandle) :
    ViewModel() {
    private val mutableState = MutableStateFlow(initial())
    val state: StateFlow<EditorUiState> = mutableState.asStateFlow()

    private val savedChannel = Channel<Unit>(Channel.BUFFERED)

    /** One event per saved favourite. */
    val favouriteSaved = savedChannel.receiveAsFlow()

    private fun initial(): EditorUiState {
        val kept = saved.get<String>(KEPT)
        val state = fromFen(kept ?: saved.get<String>("fen").orEmpty()) ?: EditorUiState()
        // A half typed en passant square is not part of the FEN.
        return state.copy(enPassant = saved[KEPT_EN_PASSANT] ?: state.enPassant, flipped = saved[KEPT_FLIPPED] ?: false)
    }

    private fun fromFen(fen: String): EditorUiState? {
        val position = Position.parse(fen) ?: return null
        return EditorUiState(position.pieces(), position.sideToMove, position.castling, position.enPassant?.name.orEmpty())
    }

    fun onAction(action: EditorAction) {
        if (action is EditorAction.SaveFavourite) {
            save(action.label)
            return
        }
        mutableState.update { reduce(it, action) }
        saved[KEPT] = state.value.position.fen
        saved[KEPT_EN_PASSANT] = state.value.enPassant
        saved[KEPT_FLIPPED] = state.value.flipped
    }

    private fun reduce(state: EditorUiState, action: EditorAction): EditorUiState {
        val next = state.copy(fenError = false)
        return when (action) {
            is EditorAction.SelectTool -> next.copy(tool = action.tool.takeIf { it != state.tool })
            is EditorAction.Tap -> when (val tool = state.tool) {
                is EditorTool.Place -> next.copy(pieces = state.pieces + (action.square to tool.piece))
                EditorTool.Eraser -> next.copy(pieces = state.pieces - action.square)
                null -> next
            }
            is EditorAction.Place -> next.copy(pieces = state.pieces + (action.square to action.piece))
            is EditorAction.MovePiece -> {
                val piece = state.pieces[action.from] ?: return next
                next.copy(pieces = state.pieces - action.from + (action.to to piece))
            }
            is EditorAction.Remove -> next.copy(pieces = state.pieces - action.square)
            EditorAction.Clear -> next.copy(pieces = emptyMap(), castling = CastlingRights(), enPassant = "")
            EditorAction.Initial -> EditorUiState(tool = state.tool, flipped = state.flipped)
            EditorAction.Flip -> next.copy(flipped = !state.flipped)
            is EditorAction.SideToMove -> next.copy(sideToMove = action.side, enPassant = "")
            is EditorAction.Castling -> next.copy(castling = state.castling.with(action))
            is EditorAction.EnPassant -> next.copy(enPassant = action.text.trim().lowercase().take(2))
            is EditorAction.SetFen ->
                fromFen(action.text)?.copy(tool = state.tool, flipped = state.flipped) ?: state.copy(fenError = true)
            is EditorAction.SaveFavourite -> next
        }
    }

    private fun CastlingRights.with(change: EditorAction.Castling): CastlingRights = when {
        change.side == Side.WHITE && change.kingSide -> copy(whiteKingSide = change.allowed)
        change.side == Side.WHITE -> copy(whiteQueenSide = change.allowed)
        change.kingSide -> copy(blackKingSide = change.allowed)
        else -> copy(blackQueenSide = change.allowed)
    }

    private fun save(label: String) {
        val current = state.value
        if (!current.valid) return
        viewModelScope.launch {
            repertoire.save(RepertoireEntry(current.position.fen, label.trim(), System.currentTimeMillis()))
            savedChannel.send(Unit)
        }
    }

    private companion object {
        const val KEPT = "keptFen"
        const val KEPT_EN_PASSANT = "keptEnPassant"
        const val KEPT_FLIPPED = "keptFlipped"
    }
}
