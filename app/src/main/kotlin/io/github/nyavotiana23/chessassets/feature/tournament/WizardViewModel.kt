package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.CommandResult
import io.github.nyavotiana23.chessassets.core.tournament.DomainError
import io.github.nyavotiana23.chessassets.core.tournament.TiebreakCode
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentConfig
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.isPaired
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The eight steps of PRD F2.A. */
enum class WizardStep(@param:StringRes val title: Int) {
    GENERAL(R.string.t_step_general),
    SYSTEM(R.string.t_step_system),
    ROUNDS(R.string.t_step_rounds),
    TIME(R.string.t_step_time),
    SCORING(R.string.t_step_scoring),
    TIEBREAKS(R.string.t_step_tiebreaks),
    OPTIONS(R.string.t_step_options),
    SUMMARY(R.string.t_step_summary),
}

/** What must be corrected before leaving [step], or null. */
@StringRes
fun stepError(step: WizardStep, config: TournamentConfig): Int? = when (step) {
    WizardStep.GENERAL -> when {
        config.name.isBlank() -> R.string.t_err_name
        config.startDate != null && config.endDate != null && config.endDate!! < config.startDate!! -> R.string.t_err_dates
        else -> null
    }
    WizardStep.SCORING -> {
        val scoring = config.scoring
        R.string.t_err_scoring.takeIf { scoring.win <= scoring.loss || scoring.draw < scoring.loss || scoring.draw > scoring.win }
    }
    else -> null
}

data class WizardUiState(
    val loading: Boolean = true,
    val step: WizardStep = WizardStep.GENERAL,
    val config: TournamentConfig = TournamentConfig(),
    val editing: Boolean = false,
    /** Round 1 is paired: only metadata, tiebreaks and Swiss rounds can change. */
    val locked: Boolean = false,
    val savedControls: List<SavedTimeControl> = emptyList(),
    val saving: Boolean = false,
) {
    val error: Int? get() = stepError(step, config)
}

sealed interface WizardAction {
    data class Update(val config: TournamentConfig) : WizardAction

    data object Next : WizardAction

    data object Back : WizardAction

    data object Submit : WizardAction
}

sealed interface WizardEffect {
    data object Close : WizardEffect

    data class Created(val id: String) : WizardEffect

    data class Failed(val error: DomainError) : WizardEffect
}

@HiltViewModel
class WizardViewModel @Inject constructor(
    private val service: TournamentService,
    repository: TournamentRepository,
    timeControls: TimeControlRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val editId = savedState.get<String>("editId")?.let(::TournamentId)
    private val mutable = MutableStateFlow(WizardUiState(editing = editId != null, loading = editId != null))
    val state = mutable.asStateFlow()
    private val effectChannel = Channel<WizardEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch { timeControls.observe().collect { saved -> mutable.update { it.copy(savedControls = saved) } } }
        if (editId != null) {
            viewModelScope.launch {
                val tournament = repository.observe(editId).filterNotNull().first()
                mutable.update { it.copy(loading = false, config = tournament.config, locked = tournament.isPaired) }
            }
        }
    }

    fun onAction(action: WizardAction) {
        val current = mutable.value
        when (action) {
            is WizardAction.Update -> mutable.update { it.copy(config = withSystemDefaults(it.config, action.config)) }
            WizardAction.Next -> if (current.error == null) {
                mutable.update { it.copy(step = WizardStep.entries[(it.step.ordinal + 1).coerceAtMost(WizardStep.entries.lastIndex)]) }
            }
            WizardAction.Back -> if (current.step == WizardStep.GENERAL) {
                viewModelScope.launch { effectChannel.send(WizardEffect.Close) }
            } else {
                mutable.update { it.copy(step = WizardStep.entries[it.step.ordinal - 1]) }
            }
            WizardAction.Submit -> submit(current)
        }
    }

    private fun withSystemDefaults(old: TournamentConfig, new: TournamentConfig): TournamentConfig =
        if (old.system == new.system) new else new.copy(tiebreaks = TiebreakCode.defaultsFor(new.system))

    private fun submit(current: WizardUiState) {
        if (current.saving || WizardStep.entries.any { stepError(it, current.config) != null }) return
        mutable.update { it.copy(saving = true) }
        val config = current.config.copy(name = current.config.name.trim())
        viewModelScope.launch {
            if (editId == null) {
                effectChannel.send(WizardEffect.Created(service.create(config).value))
            } else {
                when (val result = service.execute(editId, TournamentCommand.ChangeSettings(config))) {
                    is CommandResult.Success -> effectChannel.send(WizardEffect.Close)
                    is CommandResult.Failure -> {
                        mutable.update { it.copy(saving = false) }
                        effectChannel.send(WizardEffect.Failed(result.error))
                    }
                }
            }
        }
    }
}
