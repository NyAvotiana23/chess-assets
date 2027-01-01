package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class InputFieldTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `a late echo does not undo typing, another value replaces the text`() {
        val value = mutableStateOf("")
        rule.setContent { InputField(value.value, {}, "Name") }
        val field = rule.onNode(hasSetTextAction())
        field.performTextInput("N")
        field.performTextInput("a")
        value.value = "N"
        rule.waitForIdle()
        field.assertTextContains("Na")

        value.value = "Bob"
        rule.waitForIdle()
        field.assertTextContains("Bob")
    }
}
