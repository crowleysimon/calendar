package com.crowleysimon.calendar.testing.robots

import androidx.compose.ui.input.key.Key
import com.crowleysimon.calendar.ui.components.DpadTimePickerCard
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.time.LocalTime

/** Domain controls for the focused hour/minute picker. */
class TimePickerRobot(mechanics: ScreenTestHarness) : CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun render(initialTime: LocalTime, onConfirm: (LocalTime) -> Unit) {
        setContent {
            CalendarTheme {
                DpadTimePickerCard(
                    initialTime = initialTime,
                    onConfirm = onConfirm,
                    onCancel = {},
                )
            }
        }
    }

    fun awaitInitialFocus() = waitForIdle()

    fun moveToNextUnit() = pressKey(Key.DirectionRight)

    fun moveToPreviousUnit() = pressKey(Key.DirectionLeft)

    fun incrementFocusedUnit() = pressKey(Key.DirectionUp)

    fun decrementFocusedUnit() = pressKey(Key.DirectionDown)

    fun confirmTime() = pressKey(Key.DirectionCenter)

    fun settleTimeChange() = waitForIdle()
}
