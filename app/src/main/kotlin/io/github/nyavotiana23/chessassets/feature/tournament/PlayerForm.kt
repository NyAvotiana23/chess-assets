package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Title
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.isPaired
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import java.util.UUID

private const val MAX_RATING = 4000
private val years = 1900..2100

/** The add / edit form, over the whole screen. For a new player it stays open after saving (PRD F2.8). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerForm(
    tournament: TournamentState,
    player: Player?,
    savedPlayers: Int,
    snackbar: SnackbarHostState,
    onAction: (DetailAction) -> Unit,
    onClose: () -> Unit,
) {
    val isNew = player == null
    val late = isNew && tournament.isPaired
    var lastName by rememberSaveable { mutableStateOf(player?.lastName.orEmpty()) }
    var firstName by rememberSaveable { mutableStateOf(player?.firstName.orEmpty()) }
    var gender by rememberSaveable { mutableStateOf(player?.gender ?: Gender.MALE) }
    var rating by rememberSaveable { mutableStateOf(player?.rating?.toString().orEmpty()) }
    var club by rememberSaveable { mutableStateOf(player?.club.orEmpty()) }
    var fideId by rememberSaveable { mutableStateOf(player?.fideId?.toString().orEmpty()) }
    var title by rememberSaveable { mutableStateOf(player?.title) }
    var birthYear by rememberSaveable { mutableStateOf(player?.birthYear?.toString().orEmpty()) }
    var details by rememberSaveable { mutableStateOf(false) }
    var missedHalfPoints by rememberSaveable { mutableStateOf(0) }
    var choosingTitle by rememberSaveable { mutableStateOf(false) }
    var closeAfterSave by rememberSaveable { mutableStateOf(false) }
    var seen by remember { mutableIntStateOf(savedPlayers) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { if (isNew) focus.requestFocus() }
    LaunchedEffect(savedPlayers) {
        if (savedPlayers == seen) return@LaunchedEffect
        seen = savedPlayers
        if (closeAfterSave || !isNew) {
            // The list shows the player; the message would only cover its buttons.
            snackbar.currentSnackbarData?.dismiss()
            onClose()
        } else {
            lastName = ""
            firstName = ""
            rating = ""
            fideId = ""
            title = null
            birthYear = ""
            gender = Gender.MALE
            focus.requestFocus()
        }
    }

    val ratingValue = rating.toIntOrNull()
    val ratingError = rating.isNotEmpty() && (ratingValue == null || ratingValue !in 1..MAX_RATING)
    val fideError = fideId.isNotEmpty() && fideId.toLongOrNull() == null
    val yearError = birthYear.isNotEmpty() && birthYear.toIntOrNull()?.let { it in years } != true
    val valid = lastName.isNotBlank() && !ratingError && !fideError && !yearError

    fun submit(close: Boolean) {
        if (!valid) return
        closeAfterSave = close
        val saved = Player(
            id = player?.id ?: PlayerId(UUID.randomUUID().toString()),
            lastName = lastName.trim(),
            firstName = firstName.trim(),
            gender = gender,
            rating = ratingValue,
            title = title,
            club = club.trim().ifEmpty { null },
            fideId = fideId.toLongOrNull(),
            birthYear = birthYear.toIntOrNull(),
        )
        onAction(DetailAction.SavePlayer(saved, isNew, Score(missedHalfPoints).takeIf { late }))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (isNew) R.string.t_new_player else R.string.t_edit_player),
                        style = ChessAssetsType.titleL,
                    )
                },
                navigationIcon = { IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.m),
                Arrangement.spacedBy(Spacing.xs),
            ) {
                Field(lastName, { lastName = it }, R.string.t_last_name, Modifier.focusRequester(focus))
                Field(firstName, { firstName = it }, R.string.t_first_name)
                Text(stringResource(R.string.t_gender), style = ChessAssetsType.bodyS)
                SegmentedControl(Gender.entries, gender, label = { stringResource(it.title) }, onSelect = { gender = it })
                Field(
                    rating,
                    { rating = it },
                    R.string.t_rating,
                    keyboard = KeyboardType.Number,
                    error = R.string.t_err_rating.takeIf { ratingError },
                    onDone = { submit(close = !isNew) },
                )
                if (late) {
                    Text(stringResource(R.string.t_missed_points), style = ChessAssetsType.bodyS)
                    val win = tournament.config.scoring.win.halfPoints
                    SegmentedControl(
                        listOf(0, tournament.config.scoring.draw.halfPoints, win).distinct(),
                        missedHalfPoints,
                        label = { Score(it).display() },
                        onSelect = { missedHalfPoints = it },
                    )
                }
                TextButton(stringResource(R.string.t_more_details), { details = !details })
                if (details) {
                    Field(club, { club = it }, R.string.t_club)
                    Field(
                        fideId,
                        { fideId = it },
                        R.string.t_fide_id,
                        keyboard = KeyboardType.Number,
                        error = R.string.t_err_number.takeIf { fideError },
                    )
                    Field(
                        birthYear,
                        { birthYear = it },
                        R.string.t_birth_year,
                        keyboard = KeyboardType.Number,
                        error = R.string.t_err_number.takeIf { yearError },
                    )
                    SecondaryButton(
                        stringResource(
                            R.string.label_value,
                            stringResource(R.string.t_title_field),
                            title?.name ?: stringResource(R.string.t_none),
                        ),
                        { choosingTitle = true },
                    )
                }
            }
            SaveButtons(isNew, lastName.isBlank(), valid) { submit(it) }
        }
    }
    if (choosingTitle) {
        ChoiceDialog(
            stringResource(R.string.t_title_field),
            listOf<Title?>(null) + Title.entries,
            label = { it?.name ?: stringResource(R.string.t_none) },
            onPick = {
                title = it
                choosingTitle = false
            },
            onDismiss = { choosingTitle = false },
        )
    }
}

@Composable
private fun SaveButtons(isNew: Boolean, noName: Boolean, valid: Boolean, onSave: (close: Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs), Arrangement.spacedBy(Spacing.xxs)) {
        val full = Modifier.fillMaxWidth()
        if (noName) Text(stringResource(R.string.t_err_last_name), style = ChessAssetsType.bodyS)
        if (isNew) {
            PrimaryButton(stringResource(R.string.t_save_add), { onSave(false) }, full, valid)
            SecondaryButton(stringResource(R.string.action_save), { onSave(true) }, full, valid)
        } else {
            PrimaryButton(stringResource(R.string.action_save), { onSave(true) }, full, valid)
        }
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    error: Int? = null,
    onDone: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            keyboardType = keyboard,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.fillMaxWidth(),
    )
}
