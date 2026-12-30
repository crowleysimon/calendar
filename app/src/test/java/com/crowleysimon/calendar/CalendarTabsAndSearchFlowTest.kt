package com.crowleysimon.calendar

import android.Manifest
import android.app.Application
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.TestAppModule
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import org.junit.Assert.assertEquals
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
class CalendarTabsAndSearchFlowTest {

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
                DeviceCalendar(2L, "Holidays", "user@example.com", "com.google", 0xFF2E7D32.toInt(), true, false, false),
            ),
            events = listOf(
                EventDetail(
                    eventId = 10L, calendarId = 1L, calendarName = "Personal", calendarColor = 0xFFC63434.toInt(),
                    isWritable = true, title = "Team Standup", location = "Room 4B", description = "Morning sync",
                    masterStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
                    masterEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
                    instanceStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
                    instanceEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
                    allDay = false, timeZoneId = zone.id, rrule = null, reminders = listOf(EventReminder(10)),
                ),
                EventDetail(
                    eventId = 11L, calendarId = 2L, calendarName = "Holidays", calendarColor = 0xFF2E7D32.toInt(),
                    isWritable = false, title = "Public Holiday", location = "", description = "",
                    masterStartMillis = CalendarTimeRules.allDayStartMillis(today.plusDays(1)),
                    masterEndMillis = CalendarTimeRules.allDayEndMillis(today.plusDays(1)),
                    instanceStartMillis = CalendarTimeRules.allDayStartMillis(today.plusDays(1)),
                    instanceEndMillis = CalendarTimeRules.allDayEndMillis(today.plusDays(1)),
                    allDay = true, timeZoneId = "UTC", rrule = null, reminders = emptyList(),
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
    fun tabsSwitchBetweenAgendaDayAndMonthAndPoundResetsToToday() {
        composeRule.onNodeWithText("Team Standup", substring = true).assertIsDisplayed()

        // Agenda -> Day
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.onNodeWithText("< Sat 12 Dec >").assertIsDisplayed()

        // Step day forward -> Sun 13 Dec shows Public Holiday
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.onNodeWithText("< Sun 13 Dec >").assertIsDisplayed()
        composeRule.onNodeWithText("Public Holiday", substring = true).assertIsDisplayed()

        // # resets back to today (Sat 12 Dec)
        press(KeyEvent.KEYCODE_POUND)
        composeRule.onNodeWithText("< Sat 12 Dec >").assertIsDisplayed()

        // Up focuses HomeTabs, Right switches to Month
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(
            composeRule.onAllNodesWithText("December 2026", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun agendaNewEventSeedsFromTodayAfterSteppingDay() {
        // Agenda -> Day, then step to tomorrow (Sun 13 Dec).
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.onNodeWithText("< Sat 12 Dec >").assertIsDisplayed()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.onNodeWithText("< Sun 13 Dec >").assertIsDisplayed()

        // Up to tabs, then Left back to Agenda, whose header and list are anchored to today.
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.onNodeWithText("Today · Sat 12 Dec").assertIsDisplayed()

        // Call opens New event seeded from today, not the hidden tomorrow selection.
        press(KeyEvent.KEYCODE_CALL)
        assertTrue(navigator.current is Screen.Edit)
        composeRule.waitForIdle()
        assertTrue(
            "New event from Agenda must start on today",
            composeRule.onAllNodesWithText("Sat 12 Dec").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "New event from Agenda must not start on the hidden selected date",
            composeRule.onAllNodesWithText("Sun 13 Dec").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun actionsMenuOpensSearchAndCalendarsAndFindsMatchingEvent() {
        press(KeyEvent.KEYCODE_STAR)
        assertTrue(navigator.current is Screen.Actions)
        composeRule.onNodeWithText("Search", substring = true).performClick()
        composeRule.waitForIdle()
        assertEquals(Screen.Search, navigator.current)

        composeRule.onNode(hasSetTextAction()).performTextInput("Standup")
        composeRule.awaitText("Team Standup")
        composeRule.onNodeWithText("Team Standup", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Team Standup", substring = true).performClick()
        composeRule.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)
    }

    @Test
    fun activityRecreationPreservesDetailScreen() {
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)

        composeRule.activityRule.scenario.recreate()
        composeRule.awaitText("Room 4B")
        composeRule.onNodeWithText("Room 4B").assertIsDisplayed()
    }
}
