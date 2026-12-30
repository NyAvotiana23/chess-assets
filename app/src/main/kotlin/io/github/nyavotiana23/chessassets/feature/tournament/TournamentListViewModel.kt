package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ListTab { ACTIVE, FINISHED, ARCHIVED }

data class ListUiState(
    val loading: Boolean = true,
    val tab: ListTab = ListTab.ACTIVE,
    val query: String = "",
    val items: List<TournamentSummary> = emptyList(),
)

sealed interface ListAction {
    data class SelectTab(val tab: ListTab) : ListAction

    data class Search(val query: String) : ListAction

    data class Duplicate(val id: TournamentId) : ListAction

    data class Archive(val id: TournamentId, val archived: Boolean) : ListAction

    data class Delete(val id: TournamentId) : ListAction

    data class ImportTrf(val text: String) : ListAction
}

sealed interface ListEffect {
    data class Open(val id: String) : ListEffect

    data class ImportFailed(val reason: String) : ListEffect
}

@HiltViewModel
class TournamentListViewModel @Inject constructor(private val repository: TournamentRepository, private val service: TournamentService) :
    ViewModel() {
    private val filter = MutableStateFlow(ListTab.ACTIVE to "")
    private val effectChannel = Channel<ListEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    val state = combine(repository.observeAll(), filter) { all, (tab, query) ->
        val items = all.filter {
            val inTab = when (tab) {
                ListTab.ARCHIVED -> it.archived
                ListTab.ACTIVE -> !it.archived && it.status != TournamentStatus.FINISHED
                ListTab.FINISHED -> !it.archived && it.status == TournamentStatus.FINISHED
            }
            inTab && it.name.contains(query.trim(), ignoreCase = true)
        }
        ListUiState(loading = false, tab = tab, query = query, items = items.sortedByDescending { it.updatedAt })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListUiState())

    fun onAction(action: ListAction) {
        when (action) {
            is ListAction.SelectTab -> filter.update { action.tab to it.second }
            is ListAction.Search -> filter.update { it.first to action.query }
            is ListAction.Duplicate -> viewModelScope.launch { effectChannel.send(ListEffect.Open(service.duplicate(action.id).value)) }
            is ListAction.Archive -> viewModelScope.launch { repository.setArchived(action.id, action.archived) }
            is ListAction.Delete -> viewModelScope.launch { repository.delete(action.id) }
            is ListAction.ImportTrf -> viewModelScope.launch {
                // A broken file can fail in many ways; all of them mean "cannot be read".
                runCatching { service.importTrf(action.text) }
                    .onSuccess { effectChannel.send(ListEffect.Open(it.value)) }
                    .onFailure { effectChannel.send(ListEffect.ImportFailed(it.message.orEmpty())) }
            }
        }
    }
}
