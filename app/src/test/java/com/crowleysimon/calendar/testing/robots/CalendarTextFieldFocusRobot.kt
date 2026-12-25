package com.crowleysimon.calendar.testing.robots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.crowleysimon.calendar.ui.components.CalendarTextField
import com.crowleysimon.calendar.ui.theme.CalendarTheme

/** Owns the two-field focus fixture used to verify selection across blur and refocus. */
class CalendarTextFieldFocusRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    private val fieldFocus = FocusRequester()
    private val otherFocus = FocusRequester()
    private val value = mutableStateOf(TextFieldValue(""))

    val selection: TextRange get() = value.value.selection

    fun render(initialText: String) {
        value.value = TextFieldValue(initialText)
        setContent {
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
    }

    fun focusCalendarField() = requestFocus(fieldFocus)

    fun focusOtherField() = requestFocus(otherFocus)

    private fun requestFocus(target: FocusRequester) {
        runOnUiThread { target.requestFocus() }
        waitForIdle()
    }
}
