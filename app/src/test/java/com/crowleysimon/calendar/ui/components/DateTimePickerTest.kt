package com.crowleysimon.calendar.ui.components

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class DateTimePickerTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun directionRightStaysOnMinuteAndStepsByOneMinute() {
        var confirmed: LocalTime? = null

        rule.setContent {
            CalendarTheme {
                DpadTimePickerCard(
                    initialTime = LocalTime.of(12, 12),
                    onConfirm = { confirmed = it },
                    onCancel = {},
                )
            }
        }

        rule.waitForIdle()
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()

        assertEquals(LocalTime.of(12, 13), confirmed)
    }

    @Test
    fun directionLeftSelectsHourAndAdjustsHour() {
        var confirmed: LocalTime? = null

        rule.setContent {
            CalendarTheme {
                DpadTimePickerCard(
                    initialTime = LocalTime.of(12, 12),
                    onConfirm = { confirmed = it },
                    onCancel = {},
                )
            }
        }

        rule.waitForIdle()
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()

        assertEquals(LocalTime.of(13, 12), confirmed)
    }
}
