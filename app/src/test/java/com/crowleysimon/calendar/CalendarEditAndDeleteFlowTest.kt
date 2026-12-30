package com.crowleysimon.calendar

import android.Manifest
import android.app.Application
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.awaitText("Team Standup")
    }

    private fun press(keyCode: Int) {
        composeRule.runOnUiThread {
            composeRule.activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0))
            composeRule.activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0))
        }
        composeRule.waitForIdle()
    }

    @Test
    fun creatingNewEventSavesAndReschedulesReminders() {
        press(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Doctor Visit")
        composeRule.waitForIdle()

        // Leave Title IME focus, then Call saves the event and pops back to Home.
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("Doctor Visit")
        assertEquals(Screen.Home, navigator.current)
        composeRule.onNodeWithText("Doctor Visit", substring = true).assertIsDisplayed()
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }

    @Test
    fun editingExistingEventSavesChangesAndReschedulesReminders() {
        // Open the seeded recurring event, then its Edit screen.
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)
        press(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("Edit event")
        assertTrue(navigator.current is Screen.Edit)

        // Title is the first row; OK focuses it with the existing title selected.
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Team Standup Updated")
        composeRule.waitForIdle()

        // Leave the title field, then Call saves the existing event instead of creating one.
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("Team Standup Updated")

        assertTrue("Editing must return to Detail", navigator.current is Screen.Detail)
        composeRule.onNodeWithText("Team Standup Updated", substring = true).assertIsDisplayed()

        val persisted = runBlocking { repository.getEventDetail(10L, 0L, 0L) }
        assertNotNull("Saving an edit must update the existing event, not create one", persisted)
        assertEquals("Team Standup Updated", persisted!!.title)
        // An unchanged reminder and recurrence must survive the update.
        assertEquals(listOf(10), persisted.reminders.map { it.minutesBefore })
        assertEquals("FREQ=WEEKLY", persisted.rrule)
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }

    @Test
    fun closingDatePickerOnNewEventRestoresDpadFocus() {
        press(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        // Open Start date picker and cancel it -> DpadList must regain focus.
        composeRule.onNodeWithText("Start date", substring = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel", substring = true).performClick()
        composeRule.waitForIdle()

        // The list container must own focus; no text field may hold IME focus.
        composeRule.onNodeWithText("Next").assertDoesNotExist()

        // D-pad Down must move the list selection off the title row...
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText("All-day", substring = true).assertIsSelected()

        // ...and OK must activate the selected row, toggling all-day on.
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.onNodeWithText("On", substring = true).assertIsDisplayed()
    }

    @Test
    fun deletingRecurringEventShowsSeriesConfirmationAndRemovesEvent() {
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)

        press(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Delete event")
        assertTrue(navigator.current is Screen.Actions)
        composeRule.onNodeWithText("Delete event", substring = true).performClick()
        composeRule.awaitText("Delete entire recurring series?")

        composeRule.onNodeWithText("Delete entire recurring series?", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()

        // Confirm Delete removes the event and returns to Home.
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.awaitTextGone("Team Standup")
        assertEquals(Screen.Home, navigator.current)
        assertTrue(composeRule.onAllNodesWithText("Team Standup", substring = true).fetchSemanticsNodes().isEmpty())
    }
}
