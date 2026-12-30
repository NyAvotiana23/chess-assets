package io.github.nyavotiana23.chessassets.feature.openings

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.Opening
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [results] are shown when there is a [query] or a [family]; otherwise the [repertoire]. */
data class OpeningsUiState(
    val query: String = "",
    val family: Char? = null,
    val results: List<Opening> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val repertoire: List<RepertoireEntry> = emptyList(),
) {
    val browsing: Boolean get() = query.isNotBlank() || family != null
}

sealed interface OpeningsAction {
    data class Query(val text: String) : OpeningsAction

    /** Selecting the family shown closes it. */
    data class Family(val letter: Char) : OpeningsAction

    data class Remove(val fen: String) : OpeningsAction
}

@HiltViewModel
class OpeningsViewModel @Inject constructor(private val book: OpeningBook, private val repertoire: RepertoireRepository) : ViewModel() {
    private val browse = MutableStateFlow(OpeningsUiState())
    private var job: Job? = null

    val state = combine(browse, repertoire.observeAll()) { state, saved -> state.copy(repertoire = saved) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), OpeningsUiState())

    fun onAction(action: OpeningsAction) {
        when (action) {
            is OpeningsAction.Query -> {
                browse.update { it.copy(query = action.text, family = null) }
                load()
            }
            is OpeningsAction.Family -> {
                browse.update { it.copy(query = "", family = action.letter.takeIf { letter -> letter != it.family }) }
                load()
            }
            is OpeningsAction.Remove -> viewModelScope.launch { repertoire.delete(action.fen) }
        }
    }

    private fun load() {
        job?.cancel()
        val wanted = browse.value
        browse.update { it.copy(loading = wanted.browsing, error = false, results = emptyList()) }
        if (!wanted.browsing) return
        job = viewModelScope.launch {
            try {
                val results = wanted.family?.let { book.family(it) } ?: book.search(wanted.query)
                browse.update { it.copy(results = results, loading = false) }
            } catch (e: SQLiteException) {
                fail(e)
            } catch (e: IOException) {
                fail(e)
            }
        }
    }

    private fun fail(e: Exception) {
        Log.e("Openings", "cannot read the opening database", e)
        browse.update { it.copy(loading = false, error = true) }
    }

    private companion object {
        const val STOP_MILLIS = 5000L
    }
}
