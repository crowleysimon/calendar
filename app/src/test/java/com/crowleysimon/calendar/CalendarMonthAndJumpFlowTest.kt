package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.dispatchKeyStream
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.testing.held
import com.crowleysimon.calendar.testing.pressBack
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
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
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.awaitText("Team Standup")
    }

    @Test
    fun monthGridNavigationStepsMonthsMovesDaysAndOpensDayViaKeypad() {
        // Agenda -> Day -> Tabs -> Month
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< Sat 12 Dec >")

        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< December 2026 >")

        // Down from Tabs focuses Month header (< December 2026 >); Right steps a whole month.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< January 2027 >")

        // Left steps back to December 2026.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.awaitText("< December 2026 >")

        // Down focuses the 7-column grid; Right moves selection from Sat 12 Dec to Sun 13 Dec.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Sun 13 Dec · 1 event")
        composeRule.onNodeWithText("Public Holiday", substring = true).assertIsDisplayed()

        // Held OK on Month grid opens Day tab cleanly once (does not double-open Detail).
        composeRule.dispatchKeyStream(held(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 3))
        composeRule.awaitText("< Sun 13 Dec >")
        assertEquals(Screen.Home, navigator.current)
        composeRule.onNodeWithText("Public Holiday", substring = true).assertIsDisplayed()
    }

    @Test
    fun jumpToDateViaActionsPickerSwitchesToTargetDateAndTodayActionResets() {
        // Open Actions via *, then Jump to date via shortcut 3.
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Jump to date")
        assertTrue(navigator.current is Screen.Actions)
        // On today, "Jump to today" is not shown in Actions.
        assertTrue(
            composeRule.onAllNodesWithText("Jump to today", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        composeRule.pressKey(KeyEvent.KEYCODE_3)
        composeRule.awaitText("Confirm")

        // Default focused unit is Day (12); press Up twice -> 14 Dec, then OK confirms.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.awaitText("< Mon 14 Dec >")
        assertEquals(Screen.Home, navigator.current)
        composeRule.onNodeWithText("Dentist Appointment", substring = true).assertIsDisplayed()

        // Now selectedDate != today -> Actions offers "Jump to today" as item 5.
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Jump to today")

        composeRule.pressKey(KeyEvent.KEYCODE_5)
        composeRule.awaitText("< Sat 12 Dec >")
        assertEquals(Screen.Home, navigator.current)
        composeRule.onNodeWithText("Team Standup", substring = true).assertIsDisplayed()
    }

    @Test
    fun jumpToDatePickerBackReturnsToActionsWithoutChangingDate() {
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< Sat 12 Dec >")

        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Jump to date")
        composeRule.pressKey(KeyEvent.KEYCODE_3)
        composeRule.awaitText("Confirm")

        // Adjust day forward, then press Back -> returns to Actions list, not Home.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressBack()
        composeRule.awaitText("Calendars")
        assertTrue(navigator.current is Screen.Actions)

        // Back again returns to Home still on Sat 12 Dec.
        composeRule.pressBack()
        composeRule.awaitText("< Sat 12 Dec >")
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun emptyStatesAcrossAgendaDayAndMonthShowHelpfulPrompts() {
        repository.seed(calendars = listOf(personal), events = emptyList())
        composeRule.awaitText("No upcoming events")
        composeRule.onNodeWithText("Press Call to create an event").assertIsDisplayed()

        // Right switches to Day tab empty state.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< Sat 12 Dec >")
        composeRule.onNodeWithText("No events").assertIsDisplayed()
        composeRule.onNodeWithText("Press Call to add an event").assertIsDisplayed()

        // Up focuses Tabs, Right switches to Month tab empty preview.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< December 2026 >")
        composeRule.onNodeWithText("Sat 12 Dec · No events").assertIsDisplayed()
    }
}
