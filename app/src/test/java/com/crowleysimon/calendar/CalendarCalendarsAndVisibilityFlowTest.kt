package com.crowleysimon.calendar

import android.view.KeyEvent
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.awaitTextGone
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
    private val personal = CalendarTestFixtures.personalCalendar(id = 1L, isPrimary = true)
    private val work = CalendarTestFixtures.workCalendar(id = 2L)
    private val holidays = CalendarTestFixtures.holidaysCalendar(id = 3L)

    @Before
    fun setUp() {
        hiltRule.inject()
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
        actions.awaitText("Calendars")
        actions.openCalendars()
        robot.calendars.awaitText("Visible · Default")
        navigation.assertCalendars()
    }

    @Test
    fun hidingCalendarFiltersHomeAndSearchAndReschedulesReminders() {
        openCalendars()

        // Order by account: user@example.com -> 1: Personal, 2: Holidays; work@example.com -> 3: Work.
        // Press digit 3 to toggle Work visibility to Hidden.
        val beforeReschedule = reminderScheduler.rescheduleCount
        robot.pressKey(KeyEvent.KEYCODE_3)
        robot.awaitText("Hidden")
        robot.waitUntil(AWAIT_TIMEOUT_MS) {
            reminderScheduler.rescheduleCount > beforeReschedule
        }

        // Back to Home: Work event is filtered out, Personal event remains.
        robot.pressBack()
        navigation.assertHome()
        robot.awaitTextGone("Project Review")
        robot.home.assertTextDisplayed("Team Standup", substring = true)

        // Search must also exclude events from hidden calendars.
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Search")
        robot.pressKey(KeyEvent.KEYCODE_1)
        robot.awaitText("Type to search events")
        robot.search.enterText("Project")
        robot.awaitText("No matching events")

        // Return to Home, re-enable Work, and verify Project Review returns.
        robot.pressBack()
        navigation.assertHome()
        openCalendars()
        robot.pressKey(KeyEvent.KEYCODE_3)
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
        navigation.assertHome()
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()

        // Scroll/check Calendar row shows "Work".
        robot.editor.assertTextDisplayed("Work")
    }

    @Test
    fun starOnReadOnlyCalendarDoesNotSetDefault() {
        openCalendars()

        // Move focus from Personal to Holidays (read-only).
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_STAR)

        // Holidays must remain Read-only without Default, and Personal stays Default.
        robot.calendars.assertReadOnly()
        robot.calendars.assertTextDisplayed("Visible · Default")
        assertTrue(!robot.calendars.textExists("Default · Read-only", substring = true))
    }

    @Test
    fun hidingDefaultCalendarUsesVisibleFallbackForNewEvents() {
        openCalendars()

        // Personal is the initial default; hide it with its numbered shortcut.
        robot.pressKey(KeyEvent.KEYCODE_1)
        robot.awaitText("Hidden")
        robot.calendars.awaitDefault("Work")
        assertTrue(
            "Hidden calendars must not remain marked as Default",
            !robot.calendars.textExists("Hidden · Default", substring = true),
        )

        // Pressing Call on Home creates a new event in the visible fallback (Work).
        robot.pressBack()
        navigation.assertHome()
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()
        robot.editor.assertTextDisplayed("Work")

        robot.editor.enterText("Fallback Event", fieldIndex = 0)
        robot.waitForIdle()
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("Fallback Event")
        navigation.assertHome()

        val saved = runBlocking { repository.getEventDetail(100L, 0L, 0L) }
        assertNotNull("New event must be persisted", saved)
        assertEquals(work.id, saved!!.calendarId)
    }

    @Test
    fun emptyCalendarsListShowsEmptyState() {
        repository.seed(calendars = emptyList(), events = emptyList())
        robot.awaitText("No upcoming events")

        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Calendars")
        robot.pressKey(KeyEvent.KEYCODE_2)
        robot.awaitText("No calendars found")
        robot.calendars.assertTextDisplayed("Add a calendar account in device settings")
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
        robot.pressKey(KeyEvent.KEYCODE_1)
        robot.awaitText("Hidden")
        robot.pressBack()
        navigation.assertHome()

        robot.awaitText("No upcoming events")
        robot.home.assertTagAbsent("hint-Call")
        robot.home.assertTextAbsent("New")
        robot.home.assertTextAbsent("Press Call", substring = true)

        robot.pressKey(KeyEvent.KEYCODE_CALL)
        navigation.assertHome()
        robot.home.assertTextAbsent("No visible writable calendar found on this device.")
    }
}
