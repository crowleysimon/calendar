package com.crowleysimon.calendar.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarTextFieldFocusTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun refocusAfterBlurDoesNotSelectAllTextAgain() {
        val fieldFocus = FocusRequester()
        val otherFocus = FocusRequester()
        val value = mutableStateOf(TextFieldValue("Existing text"))

        rule.setContent {
            CalendarTheme {
                Column {
                    CalendarTextField(
                        value = value.value,
                        onValueChange = { value.value = it },
                        placeholder = "Title",
                        focusRequester = fieldFocus,
                    )
                    BasicTextField(
                        value = "Other",
                        onValueChange = {},
                        modifier = Modifier.focusRequester(otherFocus),
                    )
                }
            }
        }

        // Initial focus selects the seeded text.
        rule.runOnUiThread { fieldFocus.requestFocus() }
        rule.waitForIdle()
        assertEquals(TextRange(0, "Existing text".length), value.value.selection)

        // Leaving collapses the selection to the end.
        rule.runOnUiThread { otherFocus.requestFocus() }
        rule.waitForIdle()

        // Returning must not select the entire value again.
        rule.runOnUiThread { fieldFocus.requestFocus() }
        rule.waitForIdle()
        assertEquals(TextRange("Existing text".length), value.value.selection)
    }
}
