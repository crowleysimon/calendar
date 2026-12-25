package com.crowleysimon.calendar

import android.Manifest
import android.app.Application
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.TestAppModule
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.awaitTextGone
import com.crowleysimon.calendar.testing.robots.CalendarAppRobot
import com.crowleysimon.calendar.testing.robots.CalendarNavigatorRobot
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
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
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class CalendarEditAndDeleteFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
    }

    @get:Rule(order = 2)
    val robot = CalendarAppRobot()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }

    private val zone = TestAppModule.FIXED_ZONE
    private val today = LocalDate.of(2026, 12, 12)

    @Before
    fun setUp() {
        hiltRule.inject()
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
        robot.pressKeyPair(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()

        robot.editor.enterText("Doctor Visit", fieldIndex = 0)
        robot.waitForIdle()

        // Leave Title IME focus, then Call saves the event and pops back to Home.
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKeyPair(KeyEvent.KEYCODE_CALL)
        robot.awaitText("Doctor Visit")
        navigation.assertHome()
        robot.editor.assertTextDisplayed("Doctor Visit", substring = true)
        robot.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }

    @Test
    fun editingExistingEventSavesChangesAndReschedulesReminders() {
        // Open the seeded recurring event, then its Edit screen.
        robot.pressKeyPair(KeyEvent.KEYCODE_1)
        robot.awaitText("Room 4B")
        navigation.assertDetail()
        robot.pressKeyPair(KeyEvent.KEYCODE_CALL)
        robot.awaitText("Edit event")
        navigation.assertEdit()

        // Title is the first row; OK focuses it with the existing title selected.
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_CENTER)
        robot.editor.replaceText("Team Standup Updated", fieldIndex = 0)
        robot.waitForIdle()

        // Leave the title field, then Call saves the existing event instead of creating one.
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKeyPair(KeyEvent.KEYCODE_CALL)
        robot.awaitText("Team Standup Updated")

        assertTrue("Editing must return to Detail", navigator.current is Screen.Detail)
        robot.detail.assertTextDisplayed("Team Standup Updated", substring = true)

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
        robot.pressKeyPair(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()

        // Open Start date picker and cancel it -> DpadList must regain focus.
        robot.editor.clickText("Start date", substring = true)
        robot.waitForIdle()
        robot.editor.clickText("Cancel", substring = true)
        robot.waitForIdle()

        // The list container must own focus; no text field may hold IME focus.
        robot.editor.assertTextAbsent("Next")

        // D-pad Down must move the list selection off the title row...
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.editor.assertTextSelected("All-day", substring = true)

        // ...and OK must activate the selected row, toggling all-day on.
        robot.pressKeyPair(KeyEvent.KEYCODE_DPAD_CENTER)
        robot.editor.assertTextDisplayed("On", substring = true)
    }

    @Test
    fun deletingRecurringEventShowsSeriesConfirmationAndRemovesEvent() {
        robot.pressKeyPair(KeyEvent.KEYCODE_1)
        robot.awaitText("Room 4B")
        navigation.assertDetail()

        robot.pressKeyPair(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Delete event")
        navigation.assertActions()
        robot.actions.openDeleteConfirmation()
        robot.awaitText("Delete entire recurring series?")

        robot.actions.deleteConfirmation().assertVisible(recurring = true)
        robot.actions.deleteConfirmation().assertTextDisplayed("Cancel")

        // Confirm Delete removes the event and returns to Home.
        robot.actions.deleteConfirmation().clickText("Delete")
        robot.awaitTextGone("Team Standup")
        navigation.assertHome()
        assertTrue(!robot.home.textExists("Team Standup", substring = true))
    }
}
