package com.crowleysimon.calendar.ui.components

import androidx.compose.ui.text.TextRange
import com.crowleysimon.calendar.testing.robots.CalendarTextFieldFocusRobot
import com.crowleysimon.calendar.testing.robots.ScreenTestHarness
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarTextFieldFocusTest {
    @get:Rule
    val rule = ScreenTestHarness()

    private val field = CalendarTextFieldFocusRobot(rule)

    @Test
    fun refocusAfterBlurDoesNotSelectAllTextAgain() {
        field.render("Existing text")

        // Initial focus selects the seeded text.
        field.focusCalendarField()
        assertEquals(TextRange(0, "Existing text".length), field.selection)

        // Leaving collapses the selection to the end.
        field.focusOtherField()

        // Returning must not select the entire value again.
        field.focusCalendarField()
        assertEquals(TextRange("Existing text".length), field.selection)
    }
}
