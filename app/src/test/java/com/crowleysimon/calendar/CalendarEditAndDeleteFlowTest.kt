package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.TestAppModule
import com.crowleysimon.calendar.testing.robots.CalendarFlowHarness
import com.crowleysimon.calendar.testing.robots.CalendarPermissions
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class CalendarEditAndDeleteFlowTest {

    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.ALL)

    val robot = rule.robot

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val zone = TestAppModule.FIXED_ZONE
    private val today = LocalDate.of(2026, 12, 12)

    @Before
    fun setUp() {
        rule.hilt.inject()
        reminderScheduler.reset()
        repository.seed(
            calendars = listOf(
                DeviceCalendar(1L, "Personal", "user@example.com", "com.google", 0xFFC63434.toInt(), true, true, true),
            ),
            events = listOf(
                EventDetail(
                    eventId = 10L, calendarId = 1L, calendarName = "Personal", calendarColor = 0xFFC63434.toInt(),
                    isWritable = true, title = "Team Standup", location = "Room 4B", description = "Morning sync",
                    masterStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
                    masterEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
                    instanceStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
                    instanceEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
                    allDay = false, timeZoneId = zone.id, rrule = "FREQ=WEEKLY", reminders = listOf(EventReminder(10)),
                ),
            ),
        )
        robot.awaitText("Team Standup")
    }

    @Test
    fun creatingNewEventSavesAndReschedulesReminders() {
        val editor = robot.home.createEventWithKeyPair()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        editor.enterTitle("Doctor Visit")

        // Leave Title IME focus, then Call saves the event and pops back to Home.
        editor.focusNextRowWithKeyPair()
        editor.saveWithKeyPair()
        robot.awaitText("Doctor Visit")
        assertEquals(Screen.Home, navigator.current)
        robot.home.assertEventDisplayed("Doctor Visit")
        robot.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }

    @Test
    fun editingExistingEventSavesChangesAndReschedulesReminders() {
        // Open the seeded recurring event, then its Edit screen.
        val detail = robot.home.openFirstEvent()
        robot.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)
        val editor = detail.openEditorWithKeyPair()
        robot.awaitText("Edit event")
        assertTrue(navigator.current is Screen.Edit)

        // Title is the first row; OK focuses it with the existing title selected.
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_CENTER)
        editor.replaceTitle("Team Standup Updated")

        // Leave the title field, then Call saves the existing event instead of creating one.
        editor.focusNextRowWithKeyPair()
        editor.saveWithKeyPair()
        robot.awaitText("Team Standup Updated")

        assertTrue("Editing must return to Detail", navigator.current is Screen.Detail)
        robot.composeRule.onNodeWithText("Team Standup Updated", substring = true).assertIsDisplayed()

        val persisted = runBlocking { repository.getEventDetail(10L, 0L, 0L) }
        assertNotNull("Saving an edit must update the existing event, not create one", persisted)
        assertEquals("Team Standup Updated", persisted!!.title)
        // An unchanged reminder and recurrence must survive the update.
        assertEquals(listOf(10), persisted.reminders.map { it.minutesBefore })
        assertEquals("FREQ=WEEKLY", persisted.rrule)
        robot.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }

    @Test
    fun closingDatePickerOnNewEventRestoresDpadFocus() {
        val editor = robot.home.createEventWithKeyPair()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        // Open Start date picker and cancel it -> DpadList must regain focus.
        editor.openAndCancelStartDatePicker()

        // The list container must own focus; no text field may hold IME focus.
        robot.composeRule.onNodeWithText("Next").assertDoesNotExist()

        // D-pad Down must move the list selection off the title row...
        editor.focusNextRowWithKeyPair()
        robot.composeRule.onNodeWithText("All-day", substring = true).assertIsSelected()

        // ...and OK must activate the selected row, toggling all-day on.
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_CENTER)
        robot.composeRule.onNodeWithText("On", substring = true).assertIsDisplayed()
    }

    @Test
    fun deletingRecurringEventShowsSeriesConfirmationAndRemovesEvent() {
        val detail = robot.home.openFirstEvent()
        robot.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)

        val actions = detail.openActionsWithKeyPair()
        robot.awaitText("Delete event")
        assertTrue(navigator.current is Screen.Actions)
        val deleteDialog = actions.openDeleteConfirmation()
        robot.awaitText("Delete entire recurring series?")

        deleteDialog.assertVisible(recurring = true)
        robot.composeRule.onNodeWithText("Cancel").assertIsDisplayed()

        // Confirm Delete removes the event and returns to Home.
        deleteDialog.confirm()
        robot.awaitTextGone("Team Standup")
        assertEquals(Screen.Home, navigator.current)
        robot.home.assertEventAbsent("Team Standup")
    }
}
