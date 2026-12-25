package com.crowleysimon.calendar.ui.components

import com.crowleysimon.calendar.testing.robots.ScreenTestHarness
import com.crowleysimon.calendar.testing.robots.TimePickerRobot
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DateTimePickerTest {
    @get:Rule
    val rule = ScreenTestHarness()

    private val timePicker = TimePickerRobot(rule)

    @Test
    fun directionRightStaysOnMinuteAndStepsByOneMinute() {
        var confirmed: LocalTime? = null

        timePicker.render(initialTime = LocalTime.of(12, 12), onConfirm = { confirmed = it })

        timePicker.awaitInitialFocus()
        timePicker.moveToNextUnit()
        timePicker.moveToNextUnit()
        timePicker.incrementFocusedUnit()
        timePicker.confirmTime()
        timePicker.settleTimeChange()

        assertEquals(LocalTime.of(12, 13), confirmed)
    }

    @Test
    fun directionLeftSelectsHourAndAdjustsHour() {
        var confirmed: LocalTime? = null

        timePicker.render(initialTime = LocalTime.of(12, 12), onConfirm = { confirmed = it })

        timePicker.awaitInitialFocus()
        timePicker.moveToNextUnit()
        timePicker.moveToPreviousUnit()
        timePicker.moveToPreviousUnit()
        timePicker.incrementFocusedUnit()
        timePicker.confirmTime()
        timePicker.settleTimeChange()

        assertEquals(LocalTime.of(13, 12), confirmed)
    }
}
