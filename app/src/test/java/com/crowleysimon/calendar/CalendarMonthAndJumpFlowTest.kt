package com.crowleysimon.calendar

import android.view.KeyEvent
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.testing.pressBack
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.testing.robots.CalendarAppRobot
import com.crowleysimon.calendar.testing.robots.CalendarNavigatorRobot
import com.crowleysimon.calendar.ui.nav.Navigator
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalTime
import javax.inject.Inject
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
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
    val robot = CalendarAppRobot()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }

    private val today = CalendarTestFixtures.today
    private val personal = CalendarTestFixtures.personalCalendar()
    private val holidays = CalendarTestFixtures.holidaysCalendar()

    @Before
    fun setUp() {
        hiltRule.inject()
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
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< Sat 12 Dec >")

        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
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
        robot.home.assertTextDisplayed("Public Holiday", substring = true)

        // Held OK on Month grid opens Day tab cleanly once (does not double-open Detail).
        robot.home.holdKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 3)
        robot.awaitText("< Sun 13 Dec >")
        navigation.assertHome()
        robot.home.assertTextDisplayed("Public Holiday", substring = true)
    }

    @Test
    fun jumpToDateViaActionsPickerSwitchesToTargetDateAndTodayActionResets() {
        // Open Actions via *, then Jump to date via shortcut 3.
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Jump to date")
        navigation.assertActions()
        // On today, "Jump to today" is not shown in Actions.
        assertTrue(!robot.actions.textExists("Jump to today", substring = true))

        robot.pressKey(KeyEvent.KEYCODE_3)
        robot.awaitText("Confirm")

        // Default focused unit is Day (12); press Up twice -> 14 Dec, then OK confirms.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

        robot.awaitText("< Mon 14 Dec >")
        navigation.assertHome()
        robot.home.assertTextDisplayed("Dentist Appointment", substring = true)

        // Now selectedDate != today -> Actions offers "Jump to today" as item 5.
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Jump to today")

        robot.pressKey(KeyEvent.KEYCODE_5)
        robot.awaitText("< Sat 12 Dec >")
        navigation.assertHome()
        robot.home.assertTextDisplayed("Team Standup", substring = true)
    }

    @Test
    fun jumpToDatePickerBackReturnsToActionsWithoutChangingDate() {
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< Sat 12 Dec >")

        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Jump to date")
        robot.pressKey(KeyEvent.KEYCODE_3)
        robot.awaitText("Confirm")

        // Adjust day forward, then press Back -> returns to Actions list, not Home.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressBack()
        robot.awaitText("Calendars")
        navigation.assertActions()

        // Back again returns to Home still on Sat 12 Dec.
        robot.pressBack()
        robot.awaitText("< Sat 12 Dec >")
        navigation.assertHome()
    }

    @Test
    fun emptyStatesAcrossAgendaDayAndMonthShowHelpfulPrompts() {
        repository.seed(calendars = listOf(personal), events = emptyList())
        robot.awaitText("No upcoming events")
        robot.home.assertTextDisplayed("Press Call to create an event")

        // Right switches to Day tab empty state.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< Sat 12 Dec >")
        robot.home.assertTextDisplayed("No events")
        robot.home.assertTextDisplayed("Press Call to add an event")

        // Up focuses Tabs, Right switches to Month tab empty preview.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< December 2026 >")
        robot.home.assertTextDisplayed("Sat 12 Dec · No events")
    }
}
