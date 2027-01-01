package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.nyavotiana23.chessassets.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A one-line text field for a [value] kept in a view model. It shows its own text: a value that comes back through
 * a flow is late, and writing it into the field would reorder the letters of fast typing.
 */
@Composable
fun InputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    var text by rememberSaveable { mutableStateOf(value) }
    val sent = remember { mutableListOf<String>() }
    LaunchedEffect(value) {
        val echo = sent.indexOf(value)
        if (echo >= 0) {
            sent.subList(0, echo + 1).clear()
        } else {
            sent.clear()
            text = value
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            if (it != text) sent += it
            text = it
            onValueChange(it)
        },
        label = { Text(label) },
        leadingIcon = leadingIcon,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        modifier = modifier.fillMaxWidth(),
    )
}

/** A short exclusive choice. */
@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.heightIn(min = Sizes.touchTarget),
            ) { Text(label(option)) }
        }
    }
}

/** Minus / value / plus; holding a button repeats. */
@Composable
fun StepperField(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    range: IntRange = 0..Int.MAX_VALUE,
    step: Int = 1,
    format: (Int) -> String = Int::toString,
) {
    Row(modifier, Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
        RepeatingButton(Icons.Rounded.Remove, stringResource(R.string.action_decrease), value > range.first) {
            onValueChange((value - step).coerceIn(range.first, range.last))
        }
        Text(
            text = format(value),
            style = ChessAssetsType.titleM,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = Spacing.xxl),
        )
        RepeatingButton(Icons.Rounded.Add, stringResource(R.string.action_increase), value < range.last) {
            onValueChange((value.toLong() + step).coerceIn(range.first.toLong(), range.last.toLong()).toInt())
        }
    }
}

private const val REPEAT_DELAY_MS = 400L
private const val REPEAT_INTERVAL_MS = 80L

@Composable
private fun RepeatingButton(icon: ImageVector, description: String, enabled: Boolean, onStep: () -> Unit) {
    val currentStep by rememberUpdatedState(onStep)
    val currentEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    Surface(
        shape = MaterialTheme.shapes.small,
        color = ChessAssetsTheme.colors.surfaceRaised,
        modifier = Modifier
            .size(Sizes.touchTarget)
            .alpha(if (enabled) 1f else 0.38f)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (!enabled) disabled()
                onClick {
                    if (currentEnabled) currentStep()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val repeat = scope.launch {
                        var wait = REPEAT_DELAY_MS
                        while (currentEnabled) {
                            currentStep()
                            delay(wait)
                            wait = REPEAT_INTERVAL_MS
                        }
                    }
                    waitForUpOrCancellation()
                    repeat.cancel()
                }
            },
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(Spacing.l))
    }
}
