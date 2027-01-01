package io.github.nyavotiana23.chessassets.feature.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.BuildConfig
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.AnimationSpeed
import io.github.nyavotiana23.chessassets.core.model.AppLanguage
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.ClockSettings
import io.github.nyavotiana23.chessassets.core.model.EngineSettings
import io.github.nyavotiana23.chessassets.core.model.GameplaySettings
import io.github.nyavotiana23.chessassets.core.model.ImportMode
import io.github.nyavotiana23.chessassets.core.model.MoveInput
import io.github.nyavotiana23.chessassets.core.model.OrientationMode
import io.github.nyavotiana23.chessassets.core.model.ReviewThresholds
import io.github.nyavotiana23.chessassets.core.model.SoundSettings
import io.github.nyavotiana23.chessassets.core.model.ThemeMode
import io.github.nyavotiana23.chessassets.defaultEngineThreads
import io.github.nyavotiana23.chessassets.engine.maxHashMb
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.StepperField
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import java.time.LocalDate

private const val SOURCE_URL = "https://github.com/NyAvotiana23/chess-assets"

private fun apply(language: AppLanguage) {
    val tags = language.tag?.let(LocaleListCompat::forLanguageTags) ?: LocaleListCompat.getEmptyLocaleList()
    AppCompatDelegate.setApplicationLocales(tags)
}

@Composable
fun SettingsScreenRoute(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsEffect.Message -> snackbar.showSnackbar(resources.getString(effect.text))
                is SettingsEffect.ApplyLanguage -> apply(effect.language)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        SettingsScreen(state, viewModel::onAction, onBack)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

private enum class Section(val title: Int) {
    BOARD(R.string.settings_board),
    GAMEPLAY(R.string.settings_gameplay),
    SOUND(R.string.settings_sound),
    ENGINE(R.string.settings_engine),
    APP(R.string.settings_app),
    DATA(R.string.settings_data),
    ABOUT(R.string.settings_about),
}

@Composable
fun SettingsScreen(state: SettingsUiState, onAction: (SettingsAction) -> Unit, onBack: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.BOARD) }
    var license by rememberSaveable { mutableStateOf<String?>(null) }
    license?.let { asset ->
        LicenseScreen(asset) { license = null }
        return
    }
    ScreenScaffold(stringResource(R.string.home_settings), onBack) {
        PrimaryScrollableTabRow(section.ordinal, edgePadding = 0.dp) {
            Section.entries.forEach { entry ->
                Tab(entry == section, { section = entry }, text = { Text(stringResource(entry.title)) })
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val sampleHeight = maxHeight * 0.4f
            val options: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.l)) {
                    when (section) {
                        Section.BOARD -> BoardOptions(state.settings, onAction)
                        Section.GAMEPLAY -> Gameplay(state.settings, onAction)
                        Section.SOUND -> Sound(state.settings, onAction)
                        Section.ENGINE -> {
                            Engine(state.settings.engine, onAction)
                            ReviewOptions(state.settings.review, onAction)
                        }
                        Section.APP -> AppOptions(state.settings, onAction)
                        Section.DATA -> Data(state, onAction)
                        Section.ABOUT -> About { license = it }
                    }
                }
            }
            // The sample board stays in view while the options below it scroll.
            when {
                section != Section.BOARD -> options(Modifier.fillMaxSize())
                wide -> Row(Modifier.fillMaxSize()) {
                    SampleBoard(state.settings, Modifier.weight(1f).padding(Spacing.xs))
                    options(Modifier.weight(1f))
                }
                else -> Column(Modifier.fillMaxSize()) {
                    SampleBoard(
                        state.settings,
                        Modifier.align(Alignment.CenterHorizontally).sizeIn(maxHeight = sampleHeight).padding(Spacing.xs),
                    )
                    options(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun Toggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTarget)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked, null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(options: List<T>, selected: T, label: (T) -> Int, onSelect: (T) -> Unit) {
    FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        options.forEach { option ->
            FilterChip(option == selected, { onSelect(option) }, { Text(stringResource(label(option))) })
        }
    }
}

@Composable
fun ActionRow(label: Int, onClick: () -> Unit) {
    TextButton(stringResource(label), onClick, Modifier.padding(horizontal = Spacing.xs))
}

@Composable
private fun Stepper(label: Int, value: Int, range: IntRange, step: Int = 1, format: (Int) -> String = Int::toString, set: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xxs), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        StepperField(value.coerceIn(range), set, range = range, step = step, format = format)
    }
}

private fun OrientationMode.label(): Int = when (this) {
    OrientationMode.FIXED_WHITE -> R.string.play_orientation_white
    OrientationMode.FIXED_BLACK -> R.string.play_orientation_black
    OrientationMode.AUTO_FLIP -> R.string.play_orientation_auto
    OrientationMode.TABLE -> R.string.play_orientation_table
}

@Composable
private fun Gameplay(settings: AppSettings, onAction: (SettingsAction) -> Unit) {
    val game = settings.gameplay
    fun change(transform: (GameplaySettings) -> GameplaySettings) =
        onAction(SettingsAction.Update { it.copy(gameplay = transform(it.gameplay)) })
    fun clock(transform: (ClockSettings) -> ClockSettings) = onAction(SettingsAction.Update { it.copy(clock = transform(it.clock)) })
    SectionHeader(stringResource(R.string.play_orientation))
    Choice(OrientationMode.entries, game.orientation, { it.label() }) { mode -> change { it.copy(orientation = mode) } }
    SectionHeader(stringResource(R.string.settings_move_input))
    Choice(MoveInput.entries, game.moveInput, {
        when (it) {
            MoveInput.DRAG -> R.string.settings_drag
            MoveInput.TAP -> R.string.settings_tap
            MoveInput.BOTH -> R.string.settings_both
        }
    }) { input -> change { it.copy(moveInput = input) } }
    SectionHeader(stringResource(R.string.settings_animation))
    Choice(AnimationSpeed.entries, game.animationSpeed, {
        when (it) {
            AnimationSpeed.OFF -> R.string.settings_off
            AnimationSpeed.FAST -> R.string.settings_fast
            AnimationSpeed.NORMAL -> R.string.settings_normal
            AnimationSpeed.SLOW -> R.string.settings_slow
        }
    }) { speed -> change { it.copy(animationSpeed = speed) } }
    Toggle(R.string.settings_auto_queen, game.autoQueen) { on -> change { it.copy(autoQueen = on) } }
    Toggle(R.string.settings_confirm_moves, game.moveConfirmation) { on -> change { it.copy(moveConfirmation = on) } }
    Toggle(R.string.settings_premoves, game.premoves) { on -> change { it.copy(premoves = on) } }
    Toggle(R.string.settings_confirm_takeback, game.confirmTakeback) { on -> change { it.copy(confirmTakeback = on) } }
    SectionHeader(stringResource(R.string.home_clock))
    Stepper(R.string.settings_low_time, (settings.clock.lowTimeThresholdMs / 1000).toInt(), 0..300, 5) { s ->
        clock { it.copy(lowTimeThresholdMs = s * 1000L) }
    }
    Stepper(R.string.settings_tenths, (settings.clock.tenthsThresholdMs / 1000).toInt(), 0..60, 5) { s ->
        clock { it.copy(tenthsThresholdMs = s * 1000L) }
    }
}

@Composable
private fun Sound(settings: AppSettings, onAction: (SettingsAction) -> Unit) {
    val sound = settings.sound
    val clock = settings.clock
    fun change(transform: (SoundSettings) -> SoundSettings) = onAction(SettingsAction.Update { it.copy(sound = transform(it.sound)) })
    fun clockChange(transform: (ClockSettings) -> ClockSettings) = onAction(SettingsAction.Update { it.copy(clock = transform(it.clock)) })
    Toggle(R.string.settings_sound_move, sound.move) { on -> change { it.copy(move = on) } }
    Toggle(R.string.settings_sound_capture, sound.capture) { on -> change { it.copy(capture = on) } }
    Toggle(R.string.settings_sound_check, sound.check) { on -> change { it.copy(check = on) } }
    Toggle(R.string.settings_sound_castle, sound.castle) { on -> change { it.copy(castle = on) } }
    Toggle(R.string.settings_sound_end, sound.gameEnd) { on -> change { it.copy(gameEnd = on) } }
    Toggle(R.string.settings_sound_clock, sound.clock) { on -> change { it.copy(clock = on) } }
    Toggle(R.string.settings_sound_press, clock.pressSound) { on -> clockChange { it.copy(pressSound = on) } }
    Toggle(R.string.settings_sound_low_time, clock.lowTimeSound) { on -> clockChange { it.copy(lowTimeSound = on) } }
    Toggle(R.string.settings_sound_flag, clock.flagSound) { on -> clockChange { it.copy(flagSound = on) } }
    VolumeSlider(sound, onAction)
    Toggle(R.string.settings_vibration, sound.vibration) { on -> change { it.copy(vibration = on) } }
    Toggle(R.string.settings_clock_vibration, clock.vibration) { on -> clockChange { it.copy(vibration = on) } }
}

@Composable
fun VolumeSlider(sound: SoundSettings, onAction: (SettingsAction) -> Unit) {
    val label = stringResource(R.string.settings_volume)
    var volume by remember(sound.volume) { mutableFloatStateOf(sound.volume) }
    Text(label, Modifier.padding(horizontal = Spacing.m))
    Slider(
        value = volume,
        onValueChange = { volume = it },
        onValueChangeFinished = { onAction(SettingsAction.Update { it.copy(sound = it.sound.copy(volume = volume)) }) },
        modifier = Modifier.padding(horizontal = Spacing.m).semantics { contentDescription = label },
    )
}

private val HASH_SIZES = listOf(16, 32, 64, 128, 256, 512, 1024)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Engine(engine: EngineSettings, onAction: (SettingsAction) -> Unit) {
    fun change(transform: (EngineSettings) -> EngineSettings) = onAction(SettingsAction.Update { it.copy(engine = transform(it.engine)) })
    val context = LocalContext.current
    val cores = remember { Runtime.getRuntime().availableProcessors() }
    val maxHash = remember { maxHashMb(context) }
    Stepper(R.string.settings_threads, engine.threads ?: defaultEngineThreads(), 1..cores) { n -> change { it.copy(threads = n) } }
    if (engine.threads != null) ActionRow(R.string.settings_threads_auto) { change { it.copy(threads = null) } }
    SectionHeader(stringResource(R.string.settings_hash))
    FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        HASH_SIZES.filter { it <= maxHash }.forEach { size ->
            FilterChip(engine.hashMb == size, { change { it.copy(hashMb = size) } }, { Text("$size MB") })
        }
    }
    Stepper(R.string.settings_bot_time, (engine.botTimePerMoveMs / 500).toInt(), 1..60, format = { "${it / 2.0} s" }) { n ->
        change { it.copy(botTimePerMoveMs = n * 500L) }
    }
    Stepper(R.string.settings_multipv, engine.multiPv, 1..5) { n -> change { it.copy(multiPv = n) } }
    Stepper(R.string.settings_review_time, (engine.reviewTimePerMoveMs / 500).toInt(), 1..60, format = { "${it / 2.0} s" }) { n ->
        change { it.copy(reviewTimePerMoveMs = n * 500L) }
    }
}

/** The drops in winning chances that mark a move (PRD F6.4), kept in order: inaccuracy < mistake < blunder. */
@Composable
private fun ReviewOptions(review: ReviewThresholds, onAction: (SettingsAction) -> Unit) {
    fun change(transform: (ReviewThresholds) -> ReviewThresholds) =
        onAction(SettingsAction.Update { it.copy(review = transform(it.review)) })
    val percent = { value: Int -> "$value %" }
    SectionHeader(stringResource(R.string.settings_review))
    Text(stringResource(R.string.settings_review_hint), Modifier.padding(horizontal = Spacing.m), ChessAssetsTheme.colors.textMuted)
    Stepper(R.string.settings_inaccuracy, review.inaccuracy, 1 until review.mistake, format = percent) { n ->
        change { it.copy(inaccuracy = n) }
    }
    Stepper(R.string.settings_mistake, review.mistake, review.inaccuracy + 1 until review.blunder, format = percent) { n ->
        change { it.copy(mistake = n) }
    }
    Stepper(R.string.settings_blunder, review.blunder, review.mistake + 1..50, format = percent) { n -> change { it.copy(blunder = n) } }
}

@Composable
private fun AppOptions(settings: AppSettings, onAction: (SettingsAction) -> Unit) {
    // What Android applies, which the system settings can also change.
    val tag = AppCompatDelegate.getApplicationLocales()[0]?.language
    val language = AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.SYSTEM
    SectionHeader(stringResource(R.string.settings_language))
    Choice(AppLanguage.entries, language, {
        when (it) {
            AppLanguage.SYSTEM -> R.string.settings_system
            AppLanguage.FR -> R.string.settings_french
            AppLanguage.EN -> R.string.settings_english
        }
    }) { chosen ->
        onAction(SettingsAction.Update { it.copy(language = chosen) })
        apply(chosen)
    }
    SectionHeader(stringResource(R.string.settings_theme))
    Choice(ThemeMode.entries, settings.theme, {
        when (it) {
            ThemeMode.SYSTEM -> R.string.settings_system
            ThemeMode.LIGHT -> R.string.settings_light
            ThemeMode.DARK -> R.string.settings_dark
        }
    }) { mode -> onAction(SettingsAction.Update { it.copy(theme = mode) }) }
    Toggle(R.string.settings_keep_screen_on, settings.keepScreenOn) { on -> onAction(SettingsAction.Update { it.copy(keepScreenOn = on) }) }
}

@Composable
private fun Data(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) onAction(SettingsAction.Export { resolver.openOutputStream(uri, "wt") })
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAction(SettingsAction.ImportPicked { resolver.openInputStream(uri) })
    }
    Column(Modifier.padding(Spacing.m), Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(R.string.settings_data_hint), color = ChessAssetsTheme.colors.textMuted)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        PrimaryButton(
            stringResource(R.string.settings_export),
            { export.launch("chess-assets-${LocalDate.now()}.zip") },
            Modifier.fillMaxWidth(),
            !state.busy,
        )
        // Some file providers do not label a zip as one.
        SecondaryButton(
            stringResource(R.string.settings_import),
            { import.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
            Modifier.fillMaxWidth(),
            !state.busy,
        )
    }
    if (state.confirmImport) {
        AlertDialog(
            onDismissRequest = { onAction(SettingsAction.CancelImport) },
            title = { Text(stringResource(R.string.settings_import_title)) },
            text = { Text(stringResource(R.string.settings_import_text)) },
            confirmButton = {
                Row {
                    TextButton(stringResource(R.string.settings_merge), { onAction(SettingsAction.Import(ImportMode.MERGE)) })
                    TextButton(stringResource(R.string.settings_replace), { onAction(SettingsAction.Import(ImportMode.REPLACE)) })
                }
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { onAction(SettingsAction.CancelImport) }) },
        )
    }
}

@Composable
private fun About(onLicense: (String) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.padding(Spacing.m), Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(R.string.app_name), style = ChessAssetsType.titleL)
        Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
        Text(stringResource(R.string.settings_gpl))
        Text(stringResource(R.string.settings_credits))
        SecondaryButton(stringResource(R.string.settings_source), {
            // No browser is possible on a locked-down device; the address is shown below in any case.
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, SOURCE_URL.toUri())) }
        })
        Text(SOURCE_URL, style = ChessAssetsType.bodyS)
        SecondaryButton(stringResource(R.string.settings_notices), { onLicense("licenses/THIRD_PARTY_NOTICES.md") })
        SecondaryButton(stringResource(R.string.settings_license), { onLicense("licenses/GPL-3.0.txt") })
        SecondaryButton(stringResource(R.string.settings_font_license), { onLicense("licenses/Inter-OFL.txt") })
    }
}

private val LINK = Regex("""\[([^\]]+)\]\(([^)]+)\)""")
private val TABLE_RULE = Regex("""[|\-: ]+""")

/** The few Markdown marks of the notices, turned into plain text. */
fun plainText(markdown: String): List<String> = markdown.lines()
    .filterNot { it.startsWith("```") || (it.startsWith("|") && TABLE_RULE.matches(it)) }
    .map { line ->
        val text = LINK.replace(line) { "${it.groupValues[1]} (${it.groupValues[2]})" }.replace("`", "").trimStart('#', ' ')
        if (text.startsWith("|")) text.trim('|', ' ').replace(Regex("""\s*\|\s*"""), " · ").trimEnd(' ', '·') else text
    }

@Composable
private fun LicenseScreen(asset: String, onBack: () -> Unit) {
    val assets = LocalContext.current.assets
    val lines = remember(asset) { plainText(assets.open(asset).bufferedReader().use { it.readText() }) }
    BackHandler(onBack = onBack)
    ScreenScaffold(stringResource(R.string.settings_about), onBack) {
        // One item per line: the GPL is too long for a single text.
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = Spacing.m)) {
            items(lines) { Text(it, style = ChessAssetsType.bodyS) }
        }
    }
}
