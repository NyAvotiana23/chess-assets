package io.github.nyavotiana23.chessassets.feature.tournament

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.tournament.Csv
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.TrfWriter
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Overlay { NONE, CROSS, PROGRESS, AUDIT }

@Composable
fun MoreTab(state: DetailUiState, onAction: (DetailAction) -> Unit, onSettings: () -> Unit, onSync: () -> Unit) {
    val tournament = state.tournament ?: return
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var message by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    val config = tournament.config
    val name = safeFileName(config.name)
    val knockout = config.system == PairingSystemId.KNOCKOUT

    fun attempt(action: suspend () -> Unit) {
        scope.launch {
            runCatching { action() }.onFailure { message = R.string.t_export_failed }
        }
    }

    suspend fun write(uri: Uri, text: () -> String) = withContext(Dispatchers.IO) {
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text().toByteArray()) }
    }

    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            attempt {
                // The same ranking the Standings tab shows for all players.
                write(uri) { Csv.writeStandings(StandingsCalculator().standings(tournament), config.tiebreaks) }
                message = R.string.t_exported
            }
        }
    }
    val trf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            attempt {
                write(uri) { TrfWriter.write(tournament) }
                message = R.string.t_exported
            }
        }
    }

    fun standingsExport(): Pair<String, Table> {
        val table = resources.standingsTable(tournament, StandingsCalculator().standings(tournament))
        return resources.getString(R.string.t_standings_after, config.name, tournament.rounds.size) to table
    }

    fun pairingsExport(): Pair<String, Table> =
        resources.getString(R.string.t_pairings_of, config.name, state.round) to resources.pairingsTable(tournament, state.round)

    fun shareExport(data: () -> Pair<String, Table>, suffix: String, pdf: Boolean) = attempt {
        val (title, table) = data()
        val uri = withContext(Dispatchers.IO) {
            exportFile(context, "$name-$suffix.${if (pdf) "pdf" else "png"}") {
                if (pdf) writePdf(title, table, it) else writePng(title, table, it)
            }
        }
        share(context, uri, if (pdf) "application/pdf" else "image/png")
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        @Composable
        fun item(label: Int, onClick: () -> Unit) {
            Text(
                stringResource(label),
                Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = Sizes.touchTarget).padding(Spacing.m),
                style = ChessAssetsType.body,
            )
            HorizontalDivider()
        }
        message?.let { Text(stringResource(it), Modifier.padding(Spacing.m), style = ChessAssetsType.bodyS) }
        if (tournament.rounds.isNotEmpty()) {
            if (config.system.isRoundRobin) item(R.string.t_cross_table) { overlay = Overlay.CROSS }
            if (config.system.isSwiss) item(R.string.t_progress_table) { overlay = Overlay.PROGRESS }
        }
        item(R.string.t_audit) { overlay = Overlay.AUDIT }
        item(R.string.t_export_csv) { csv.launch("$name-standings.csv") }
        if (!knockout) item(R.string.t_export_trf) { trf.launch("$name.trf") }
        item(R.string.t_share_standings_png) { shareExport(::standingsExport, "standings", pdf = false) }
        item(R.string.t_share_standings_pdf) { shareExport(::standingsExport, "standings", pdf = true) }
        if (tournament.rounds.isNotEmpty()) {
            item(R.string.t_share_pairings_png) { shareExport(::pairingsExport, "round-${state.round}", pdf = false) }
            item(R.string.t_share_pairings_pdf) { shareExport(::pairingsExport, "round-${state.round}", pdf = true) }
        }
        item(R.string.t_sync, onSync)
        item(R.string.t_edit_title, onSettings)
        if (tournament.status == TournamentStatus.RUNNING) item(R.string.t_finish) { confirmFinish = true }
    }

    if (confirmFinish) {
        ConfirmDialog(
            stringResource(R.string.t_finish),
            stringResource(R.string.t_finish_text),
            {
                confirmFinish = false
                onAction(DetailAction.Execute(TournamentCommand.Finish))
            },
            { confirmFinish = false },
        )
    }
    if (overlay != Overlay.NONE) FullScreen(overlay, tournament) { overlay = Overlay.NONE }
}

@Composable
private fun FullScreen(overlay: Overlay, tournament: TournamentState, onClose: () -> Unit) {
    val resources = LocalResources.current
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(onBack = onClose)
        Surface(Modifier.fillMaxSize()) {
            val title = when (overlay) {
                Overlay.CROSS -> R.string.t_cross_table
                Overlay.PROGRESS -> R.string.t_progress_table
                else -> R.string.t_audit
            }
            ScreenScaffold(stringResource(title), onClose) {
                when (overlay) {
                    Overlay.CROSS -> DataTable(resources.crossTableData(tournament))
                    Overlay.PROGRESS -> DataTable(resources.progressTableData(tournament))
                    else -> {
                        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        LazyColumn {
                            items(tournament.auditLog.asReversed()) { event ->
                                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs)) {
                                    Text(resources.eventText(event, tournament), style = ChessAssetsType.body)
                                    Text(format.format(Date(event.at)), style = ChessAssetsType.bodyS)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}
