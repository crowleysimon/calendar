package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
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
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarCalendarsAndVisibilityFlowTest {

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
    private val personal = CalendarTestFixtures.personalCalendar(id = 1L, isPrimary = true)
    private val work = CalendarTestFixtures.workCalendar(id = 2L)
    private val holidays = CalendarTestFixtures.holidaysCalendar(id = 3L)

    @Before
    fun setUp() {
        rule.hilt.inject()
        reminderScheduler.reset()
        repository.seed(
            calendars = listOf(personal, work, holidays),
            events = listOf(
                CalendarTestFixtures.timedEvent(
                    eventId = 10L,
                    calendar = personal,
                    title = "Team Standup",
                    date = today,
                    startTime = LocalTime.of(9, 0),
                    endTime = LocalTime.of(9, 30),
                ),
                CalendarTestFixtures.timedEvent(
                    eventId = 11L,
                    calendar = work,
                    title = "Project Review",
                    date = today,
                    startTime = LocalTime.of(14, 0),
                    endTime = LocalTime.of(15, 0),
                ),
                CalendarTestFixtures.allDayEvent(
                    eventId = 12L,
                    calendar = holidays,
                    title = "Public Holiday",
                    startDate = today.plusDays(1),
                ),
            ),
        )
        robot.awaitText("Team Standup")
        robot.awaitText("Project Review")
    }

    private fun openCalendars() {
        val actions = robot.home.openActions()
        robot.awaitText("Calendars")
        actions.openCalendars()
        robot.awaitText("Visible · Default")
        assertEquals(Screen.Calendars, navigator.current)
    }

    @Test
    fun hidingCalendarFiltersHomeAndSearchAndReschedulesReminders() {
        openCalendars()

        // Order by account: user@example.com -> 1: Personal, 2: Holidays; work@example.com -> 3: Work.
        // Press digit 3 to toggle Work visibility to Hidden.
        val beforeReschedule = reminderScheduler.rescheduleCount
        robot.calendars.toggleVisibility(3)
        robot.awaitText("Hidden")
        robot.waitUntil(AWAIT_TIMEOUT_MS) {
            reminderScheduler.rescheduleCount > beforeReschedule
        }

        // Back to Home: Work event is filtered out, Personal event remains.
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)
        robot.awaitTextGone("Project Review")
        robot.home.assertEventDisplayed("Team Standup")

        // Search must also exclude events from hidden calendars.
        val actions = robot.home.openActions()
        robot.awaitText("Search")
        val search = actions.openSearch()
        robot.awaitText("Type to search events")
        search.type("Project")
        robot.awaitText("No matching events")

        // Return to Home, re-enable Work, and verify Project Review returns.
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)
        openCalendars()
        robot.calendars.toggleVisibility(3)
        robot.awaitTextGone("Hidden")

        robot.pressBack()
        robot.awaitText("Project Review")
    }

    @Test
    fun starOnWritableCalendarSetsDefaultUsedByNewEvent() {
        openCalendars()

        // Initial selection is Personal (row 1). Move down twice (skipping account header) to Work.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Holidays
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Work

        // Held Star sets Work as default idempotently.
        robot.calendars.setDefault()
        robot.calendars.awaitDefault("Work")

        // Back to Home, then press Call -> New event defaults to Work calendar.
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)
        robot.home.createEvent()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        // Scroll/check Calendar row shows "Work".
        robot.composeRule.onNodeWithText("Work").assertIsDisplayed()
    }

    @Test
    fun starOnReadOnlyCalendarDoesNotSetDefault() {
        openCalendars()

        // Move focus from Personal to Holidays (read-only).
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_STAR)

        // Holidays must remain Read-only without Default, and Personal stays Default.
        robot.calendars.assertReadOnly()
        robot.composeRule.onNodeWithText("Visible · Default").assertIsDisplayed()
        assertTrue(
            robot.composeRule.onAllNodesWithText("Default · Read-only", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun hidingDefaultCalendarUsesVisibleFallbackForNewEvents() {
        openCalendars()

        // Personal is the initial default; hide it with its numbered shortcut.
        robot.calendars.toggleVisibility(1)
        robot.awaitText("Hidden")
        robot.calendars.awaitDefault("Work")
        assertTrue(
            "Hidden calendars must not remain marked as Default",
            robot.composeRule.onAllNodesWithText("Hidden · Default", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        // Pressing Call on Home creates a new event in the visible fallback (Work).
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)
        val editor = robot.home.createEvent()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)
        robot.composeRule.onNodeWithText("Work").assertIsDisplayed()

        editor.enterTitle("Fallback Event")
        editor.focusNextRow()
        editor.save()
        robot.awaitText("Fallback Event")
        assertEquals(Screen.Home, navigator.current)

        val saved = runBlocking { repository.getEventDetail(100L, 0L, 0L) }
        assertNotNull("New event must be persisted", saved)
        assertEquals(work.id, saved!!.calendarId)
    }

    @Test
    fun emptyCalendarsListShowsEmptyState() {
        repository.seed(calendars = emptyList(), events = emptyList())
        robot.awaitText("No upcoming events")

        val actions = robot.home.openActions()
        robot.awaitText("Calendars")
        actions.openCalendars()
        robot.awaitText("No calendars found")
        robot.composeRule.onNodeWithText("Add a calendar account in device settings").assertIsDisplayed()
    }

    @Test
    fun hidingOnlyWritableCalendarHidesCreateHintAndBlocksCall() {
        repository.seed(
            calendars = listOf(personal),
            events = listOf(
                CalendarTestFixtures.timedEvent(
                    eventId = 10L,
                    calendar = personal,
                    title = "Team Standup",
                    date = today,
                    startTime = LocalTime.of(9, 0),
                    endTime = LocalTime.of(9, 30),
                ),
            ),
        )
        robot.awaitText("Team Standup")

        openCalendars()
        robot.calendars.toggleVisibility(1)
        robot.awaitText("Hidden")
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)

        robot.awaitText("No upcoming events")
        robot.home.assertCreateHintHidden()
        robot.composeRule.onNodeWithText("Press Call", substring = true).assertDoesNotExist()

        robot.pressKey(KeyEvent.KEYCODE_CALL)
        assertEquals(Screen.Home, navigator.current)
        robot.composeRule.onNodeWithText("No visible writable calendar found on this device.")
            .assertDoesNotExist()
    }
}
