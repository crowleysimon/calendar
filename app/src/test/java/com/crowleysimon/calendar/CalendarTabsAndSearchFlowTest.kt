package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventReminder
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
import org.junit.Assert.assertEquals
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
class CalendarTabsAndSearchFlowTest {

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
        robot.awaitText("Team Standup")
    }

    private fun press(keyCode: Int) = robot.pressKeyPair(keyCode)

    @Test
    fun tabsSwitchBetweenAgendaDayAndMonthAndPoundResetsToToday() {
        robot.home.assertEventDisplayed("Team Standup")

        // Agenda -> Day
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.composeRule.onNodeWithText("< Sat 12 Dec >").assertIsDisplayed()

        // Step day forward -> Sun 13 Dec shows Public Holiday
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.composeRule.onNodeWithText("< Sun 13 Dec >").assertIsDisplayed()
        robot.home.assertEventDisplayed("Public Holiday")

        // # resets back to today (Sat 12 Dec)
        press(KeyEvent.KEYCODE_POUND)
        robot.composeRule.onNodeWithText("< Sat 12 Dec >").assertIsDisplayed()

        // Up focuses HomeTabs, Right switches to Month
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(
            robot.composeRule.onAllNodesWithText("December 2026", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun agendaNewEventSeedsFromTodayAfterSteppingDay() {
        // Agenda -> Day, then step to tomorrow (Sun 13 Dec).
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.composeRule.onNodeWithText("< Sat 12 Dec >").assertIsDisplayed()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.composeRule.onNodeWithText("< Sun 13 Dec >").assertIsDisplayed()

        // Up to tabs, then Left back to Agenda, whose header and list are anchored to today.
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        robot.composeRule.onNodeWithText("Today · Sat 12 Dec").assertIsDisplayed()

        // Call opens New event seeded from today, not the hidden tomorrow selection.
        press(KeyEvent.KEYCODE_CALL)
        assertTrue(navigator.current is Screen.Edit)
        robot.waitForIdle()
        assertTrue(
            "New event from Agenda must start on today",
            robot.composeRule.onAllNodesWithText("Sat 12 Dec").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "New event from Agenda must not start on the hidden selected date",
            robot.composeRule.onAllNodesWithText("Sun 13 Dec").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun actionsMenuOpensSearchAndCalendarsAndFindsMatchingEvent() {
        val actions = robot.home.openActionsWithKeyPair()
        assertTrue(navigator.current is Screen.Actions)
        val search = actions.openSearchWithClick()
        robot.waitForIdle()
        assertEquals(Screen.Search, navigator.current)

        search.type("Standup")
        robot.awaitText("Team Standup")
        robot.composeRule.onNodeWithText("Team Standup", substring = true).assertIsDisplayed()
        search.selectResult("Team Standup")
        robot.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)
    }

    @Test
    fun activityRecreationPreservesDetailScreen() {
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        robot.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)

        robot.recreateActivity()
        robot.awaitText("Room 4B")
        robot.detail.assertLocation("Room 4B")
    }
}
