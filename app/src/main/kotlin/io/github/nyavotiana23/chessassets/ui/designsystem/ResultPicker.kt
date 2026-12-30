package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.GameResult

/** The score sheet notation of a result. */
val GameResult.notation: String
    get() = when (this) {
        GameResult.WHITE_WINS -> "1-0"
        GameResult.DRAW -> "½-½"
        GameResult.BLACK_WINS -> "0-1"
        GameResult.WHITE_FORFEIT_WIN -> "+/-"
        GameResult.BLACK_FORFEIT_WIN -> "-/+"
        GameResult.DOUBLE_FORFEIT -> "-/-"
    }

private val played = listOf(GameResult.WHITE_WINS, GameResult.DRAW, GameResult.BLACK_WINS)
private val forfeits = listOf(GameResult.WHITE_FORFEIT_WIN, GameResult.BLACK_FORFEIT_WIN, GameResult.DOUBLE_FORFEIT)

/** One tap per result; forfeits are behind "More". */
@Composable
fun ResultPicker(onResult: (GameResult) -> Unit, modifier: Modifier = Modifier) {
    var more by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.s), Alignment.CenterHorizontally) {
        ResultRow(played, onResult)
        if (more) ResultRow(forfeits, onResult) else TextButton(stringResource(R.string.action_more), { more = true })
    }
}

@Composable
private fun ResultRow(results: List<GameResult>, onResult: (GameResult) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.xs)) {
        results.forEach { result ->
            OutlinedButton(
                onClick = { onResult(result) },
                modifier = Modifier.weight(1f).height(Sizes.resultButton),
                shape = MaterialTheme.shapes.small,
            ) { Text(result.notation, style = ChessAssetsType.titleM) }
        }
    }
}
