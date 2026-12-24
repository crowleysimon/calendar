package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.awaitTextGone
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
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.awaitText("Team Standup")
        composeRule.awaitText("Project Review")
    }

    private fun openCalendars() {
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Calendars")
        composeRule.pressKey(KeyEvent.KEYCODE_2)
        composeRule.awaitText("Visible · Default")
        assertEquals(Screen.Calendars, navigator.current)
    }

    @Test
    fun hidingCalendarFiltersHomeAndSearchAndReschedulesReminders() {
        openCalendars()

        // Order by account: user@example.com -> 1: Personal, 2: Holidays; work@example.com -> 3: Work.
        // Press digit 3 to toggle Work visibility to Hidden.
        val beforeReschedule = reminderScheduler.rescheduleCount
        composeRule.pressKey(KeyEvent.KEYCODE_3)
        composeRule.awaitText("Hidden")
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) {
            reminderScheduler.rescheduleCount > beforeReschedule
        }

        // Back to Home: Work event is filtered out, Personal event remains.
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        composeRule.awaitTextGone("Project Review")
        composeRule.onNodeWithText("Team Standup", substring = true).assertIsDisplayed()

        // Search must also exclude events from hidden calendars.
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Search")
        composeRule.pressKey(KeyEvent.KEYCODE_1)
        composeRule.awaitText("Type to search events")
        composeRule.onNode(hasSetTextAction()).performTextInput("Project")
        composeRule.awaitText("No matching events")

        // Return to Home, re-enable Work, and verify Project Review returns.
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        openCalendars()
        composeRule.pressKey(KeyEvent.KEYCODE_3)
        composeRule.awaitTextGone("Hidden")

        composeRule.pressBack()
        composeRule.awaitText("Project Review")
    }

    @Test
    fun starOnWritableCalendarSetsDefaultUsedByNewEvent() {
        openCalendars()

        // Initial selection is Personal (row 1). Move down twice (skipping account header) to Work.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Holidays
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Work

        // Held Star sets Work as default idempotently.
        composeRule.dispatchKeyStream(held(KeyEvent.KEYCODE_STAR, repeats = 3))
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasText("Work") and hasText("Visible · Default"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Back to Home, then press Call -> New event defaults to Work calendar.
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        // Scroll/check Calendar row shows "Work".
        composeRule.onNodeWithText("Work").assertIsDisplayed()
    }

    @Test
    fun starOnReadOnlyCalendarDoesNotSetDefault() {
        openCalendars()

        // Move focus from Personal to Holidays (read-only).
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)

        // Holidays must remain Read-only without Default, and Personal stays Default.
        composeRule.onNodeWithText("Visible · Read-only").assertIsDisplayed()
        composeRule.onNodeWithText("Visible · Default").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Default · Read-only", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun hidingDefaultCalendarUsesVisibleFallbackForNewEvents() {
        openCalendars()

        // Personal is the initial default; hide it with its numbered shortcut.
        composeRule.pressKey(KeyEvent.KEYCODE_1)
        composeRule.awaitText("Hidden")
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasText("Work") and hasText("Visible · Default"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "Hidden calendars must not remain marked as Default",
            composeRule.onAllNodesWithText("Hidden · Default", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        // Pressing Call on Home creates a new event in the visible fallback (Work).
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)
        composeRule.onNodeWithText("Work").assertIsDisplayed()

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Fallback Event")
        composeRule.waitForIdle()
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("Fallback Event")
        assertEquals(Screen.Home, navigator.current)

        val saved = runBlocking { repository.getEventDetail(100L, 0L, 0L) }
        assertNotNull("New event must be persisted", saved)
        assertEquals(work.id, saved!!.calendarId)
    }

    @Test
    fun emptyCalendarsListShowsEmptyState() {
        repository.seed(calendars = emptyList(), events = emptyList())
        composeRule.awaitText("No upcoming events")

        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Calendars")
        composeRule.pressKey(KeyEvent.KEYCODE_2)
        composeRule.awaitText("No calendars found")
        composeRule.onNodeWithText("Add a calendar account in device settings").assertIsDisplayed()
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
        composeRule.awaitText("Team Standup")

        openCalendars()
        composeRule.pressKey(KeyEvent.KEYCODE_1)
        composeRule.awaitText("Hidden")
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)

        composeRule.awaitText("No upcoming events")
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        composeRule.onNodeWithText("New").assertDoesNotExist()
        composeRule.onNodeWithText("Press Call", substring = true).assertDoesNotExist()

        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        assertEquals(Screen.Home, navigator.current)
        composeRule.onNodeWithText("No visible writable calendar found on this device.").assertDoesNotExist()
    }
}
