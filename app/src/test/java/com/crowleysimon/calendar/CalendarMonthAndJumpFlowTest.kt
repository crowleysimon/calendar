package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.robots.CalendarFlowHarness
import com.crowleysimon.calendar.testing.robots.CalendarPermissions
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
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
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarMonthAndJumpFlowTest {

    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.ALL)

    val robot = rule.robot

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val today = CalendarTestFixtures.today
    private val personal = CalendarTestFixtures.personalCalendar()
    private val holidays = CalendarTestFixtures.holidaysCalendar()

    @Before
    fun setUp() {
        rule.hilt.inject()
        reminderScheduler.reset()
        repository.seed(
            calendars = listOf(personal, holidays),
            events = listOf(
                CalendarTestFixtures.timedEvent(
                    eventId = 10L,
                    calendar = personal,
                    title = "Team Standup",
                    date = today,
                    startTime = LocalTime.of(9, 30),
                    endTime = LocalTime.of(10, 0),
                ),
                CalendarTestFixtures.allDayEvent(
                    eventId = 11L,
                    calendar = holidays,
                    title = "Public Holiday",
                    startDate = today.plusDays(1),
                ),
                CalendarTestFixtures.timedEvent(
                    eventId = 12L,
                    calendar = personal,
                    title = "Dentist Appointment",
                    date = today.plusDays(2),
                    startTime = LocalTime.of(14, 0),
                    endTime = LocalTime.of(15, 0),
                ),
            ),
        )
        robot.awaitText("Team Standup")
    }

    @Test
    fun monthGridNavigationStepsMonthsMovesDaysAndOpensDayViaKeypad() {
        // Agenda -> Day -> Tabs -> Month
        robot.home.showDay()
        robot.awaitText("< Sat 12 Dec >")

        robot.home.showMonth()
        robot.awaitText("< December 2026 >")

        // Down from Tabs focuses Month header (< December 2026 >); Right steps a whole month.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< January 2027 >")

        // Left steps back to December 2026.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
        robot.awaitText("< December 2026 >")

        // Down focuses the 7-column grid; Right moves selection from Sat 12 Dec to Sun 13 Dec.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Sun 13 Dec · 1 event")
        robot.home.assertEventDisplayed("Public Holiday")

        // Held OK on Month grid opens Day tab cleanly once (does not double-open Detail).
        robot.holdKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 3)
        robot.awaitText("< Sun 13 Dec >")
        assertEquals(Screen.Home, navigator.current)
        robot.home.assertEventDisplayed("Public Holiday")
    }

    @Test
    fun jumpToDateViaActionsPickerSwitchesToTargetDateAndTodayActionResets() {
        // Open Actions via *, then Jump to date via shortcut 3.
        val actions = robot.home.openActions()
        robot.awaitText("Jump to date")
        assertTrue(navigator.current is Screen.Actions)
        // On today, "Jump to today" is not shown in Actions.
        assertTrue(
            robot.composeRule.onAllNodesWithText("Jump to today", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        actions.openJumpPicker()
        robot.awaitText("Confirm")

        // Default focused unit is Day (12); press Up twice -> 14 Dec, then OK confirms.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

        robot.awaitText("< Mon 14 Dec >")
        assertEquals(Screen.Home, navigator.current)
        robot.home.assertEventDisplayed("Dentist Appointment")

        // Now selectedDate != today -> Actions offers "Jump to today" as item 5.
        robot.home.openActions()
        robot.awaitText("Jump to today")

        robot.pressKey(KeyEvent.KEYCODE_5)
        robot.awaitText("< Sat 12 Dec >")
        assertEquals(Screen.Home, navigator.current)
        robot.home.assertEventDisplayed("Team Standup")
    }

    @Test
    fun jumpToDatePickerBackReturnsToActionsWithoutChangingDate() {
        robot.home.showDay()
        robot.awaitText("< Sat 12 Dec >")

        val actions = robot.home.openActions()
        robot.awaitText("Jump to date")
        actions.openJumpPicker()
        robot.awaitText("Confirm")

        // Adjust day forward, then press Back -> returns to Actions list, not Home.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressBack()
        robot.awaitText("Calendars")
        assertTrue(navigator.current is Screen.Actions)

        // Back again returns to Home still on Sat 12 Dec.
        robot.pressBack()
        robot.awaitText("< Sat 12 Dec >")
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun emptyStatesAcrossAgendaDayAndMonthShowHelpfulPrompts() {
        repository.seed(calendars = listOf(personal), events = emptyList())
        robot.awaitText("No upcoming events")
        robot.composeRule.onNodeWithText("Press Call to create an event").assertIsDisplayed()

        // Right switches to Day tab empty state.
        robot.home.showDay()
        robot.awaitText("< Sat 12 Dec >")
        robot.composeRule.onNodeWithText("No events").assertIsDisplayed()
        robot.composeRule.onNodeWithText("Press Call to add an event").assertIsDisplayed()

        // Up focuses Tabs, Right switches to Month tab empty preview.
        robot.home.showMonth()
        robot.awaitText("< December 2026 >")
        robot.composeRule.onNodeWithText("Sat 12 Dec · No events").assertIsDisplayed()
    }
}
