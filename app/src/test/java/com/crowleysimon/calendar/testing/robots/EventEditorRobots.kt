package com.crowleysimon.calendar.testing.robots

import androidx.compose.ui.input.key.Key
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.screens.edit.EditRoute
import com.crowleysimon.calendar.ui.screens.edit.EditScreen
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Owns isolated event-editor rows, date/time pickers, hints and save shortcuts. */
class EventEditorScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {

    fun render(
        eventId: Long?,
        existing: EventDetail?,
        initialDate: LocalDate,
        writableCalendars: List<DeviceCalendar>,
        preferredCalendarId: Long?,
        defaultReminderMinutes: Int,
        zone: ZoneId,
        controller: AppController,
        onSave: (EventDraft) -> Unit = {},
    ) {
        setContent {
            CalendarTheme {
                EditScreen(
                    eventId = eventId,
                    loaded = true,
                    existing = existing,
                    initialDate = initialDate,
                    writableCalendars = writableCalendars,
                    preferredCalendarId = preferredCalendarId,
                    defaultReminderMinutes = defaultReminderMinutes,
                    zone = zone,
                    controller = controller,
                    onSave = onSave,
                    onCancel = {},
                )
            }
        }
    }

    fun assertMissingEvent() = assertTextDisplayed("This event may have been deleted.")

    fun focusRemindersSummary() {
        repeat(8) { pressKey(Key.DirectionDown) }
        waitForIdle()
    }

    fun assertMultipleRemindersPreserved() = assertTextDisplayed("2 reminders (keep)")

    fun assertTimeRangeDisplayed(start: LocalTime, end: LocalTime) {
        assertTextDisplayed(start.toString())
        assertTextDisplayed(end.toString())
    }

    fun assertTimeDisplayed(time: LocalTime) = assertTextDisplayed(time.toString())

    fun assertDateAbsent(text: String) = assertTextAbsent(text)

    fun saveWithCall(controller: AppController) {
        runOnUiThread {
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        waitForIdle()
    }

    fun openEndTimePicker() {
        clickText("End time")
        waitForIdle()
    }

    fun chooseEarlierTimeWithDpad() {
        pressKey(Key.DirectionDown)
        pressKey(Key.DirectionDown)
        pressKey(Key.DirectionCenter)
        waitForIdle()
    }

    fun assertClampedEndTime(end: LocalTime, rejectedTime: LocalTime) {
        assertTextDisplayed(end.toString())
        assertTextAbsent(rejectedTime.toString())
    }

    fun assertTitleHasNoChangeHint() {
        assertTagAbsent("hint-←→")
        assertTextAbsent("Change")
    }

    fun moveFocusDownAndSettle() {
        pressKey(Key.DirectionDown)
        waitForIdle()
    }

    fun moveFocusDown(rows: Int) {
        repeat(rows) { pressKey(Key.DirectionDown) }
        waitForIdle()
    }

    fun assertAllDayOffWithChangeHint() {
        assertTextDisplayed("Off")
        assertTagDisplayed("hint-←→")
        assertTextDisplayed("Change")
    }

    fun changeFocusedValueWithHorizontalHint() {
        clickTag("hint-←→")
        waitForIdle()
    }

    fun assertAllDayOn() = assertTextDisplayed("On")

    fun assertHorizontalChangeHintAbsent() = assertTagAbsent("hint-←→")

    fun assertDoesNotRepeatWithChangeHint() {
        assertTextDisplayed("Does not repeat")
        assertTagDisplayed("hint-←→")
    }

    fun assertDailyRepeat() = assertTextDisplayed("Daily")
}

/** Owns new-event route defaults and their exact rendered date cardinalities. */
class EventEditorRouteRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {

    fun renderNewEvent(initialDate: LocalDate, viewModel: CalendarViewModel, navigator: Navigator) {
        setContent {
            CalendarTheme {
                EditRoute(
                    eventId = null,
                    initialDateEpochDay = initialDate.toEpochDay(),
                    viewModel = viewModel,
                    navigator = navigator,
                    controller = AppController(navigator),
                )
            }
        }
    }

    fun awaitEditorDefaults() {
        awaitText("Start time", substring = false, timeoutMillis = 5_000L)
        waitForIdle()
    }

    fun assertTimeRangeDisplayed(start: LocalTime, end: LocalTime) {
        assertTextDisplayed(start.toString())
        assertTextDisplayed(end.toString())
    }

    fun assertTimeAbsent(time: LocalTime) = assertTextAbsent(time.toString())

    fun assertDateDisplayed(date: LocalDate) =
        assertTextDisplayed(CalendarTimeRules.formatShortDate(date))

    fun assertDateAbsent(date: LocalDate) = assertTextAbsent(CalendarTimeRules.formatShortDate(date))

    fun assertDateShownExactlyOncePerDateRow(date: LocalDate) {
        val count = textCount(CalendarTimeRules.formatShortDate(date))
        assertEquals(2, count)
    }

}
