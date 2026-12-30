package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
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
class CalendarFlowTest {
    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.ALL)

    val robot = rule.robot

    @Inject lateinit var repository: FakeCalendarRepository
    @Inject lateinit var reminderScheduler: FakeReminderScheduler
    @Inject lateinit var navigator: Navigator

    private val home by lazy { robot.home }

    @Before
    fun setUp() {
        rule.hilt.inject()
        reminderScheduler.reset()
        val personal = CalendarTestFixtures.personalCalendar()
        val holidays = CalendarTestFixtures.holidaysCalendar(id = 2L)
        repository.seed(
            calendars = listOf(personal, holidays),
            events = listOf(
                CalendarTestFixtures.timedEvent(
                    eventId = 10L,
                    calendar = personal,
                    title = "Team Standup",
                    location = "Room 4B",
                    description = "Morning sync",
                    rrule = "FREQ=WEEKLY",
                ),
                CalendarTestFixtures.allDayEvent(
                    eventId = 11L,
                    calendar = holidays,
                    title = "Public Holiday",
                    startDate = CalendarTestFixtures.today.plusDays(1),
                ),
            ),
        )
        robot.awaitText("Team Standup")
    }

    @Test
    fun agendaLoadsEventsAndOpensDetailAndEditSeries() {
        home.assertEventDisplayed("Team Standup")
        home.assertEventDisplayed("Public Holiday")

        val detail = home.selectEvent("Team Standup")
        robot.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)
        detail.assertLocation("Room 4B")
        robot.composeRule.onNodeWithText("Weekly").assertIsDisplayed()

        // Call opens Edit exactly once; repeated downs on a held key do not.
        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_CALL, repeats = 3)
        robot.awaitText("Editing entire series")
        assertTrue(navigator.current is Screen.Edit)
        robot.composeRule.onNodeWithText("Editing entire series", substring = true).assertIsDisplayed()
    }

    @Test
    fun readOnlyEventHidesEditOnCall() {
        val detail = home.selectEvent("Public Holiday")
        robot.awaitText("Read-only calendar")
        assertTrue(navigator.current is Screen.Detail)
        detail.assertReadOnly()

        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_CALL, repeats = 0)
        assertTrue(navigator.current is Screen.Detail)

        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_STAR, repeats = 0)
        // Star must not open a blank ActionsScreen for a read-only calendar.
        assertTrue(navigator.current is Screen.Detail)
    }

    @Test
    fun starActionsOpensSettingsAndLicencesAndBackReturnsToHome() {
        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_STAR, repeats = 0)
        assertTrue(navigator.current is Screen.Actions)
        val settings = robot.actions.openSettingsWithClick()
        robot.waitForIdle()
        assertEquals(Screen.Settings, navigator.current)
        settings.openLicencesWithClick()
        robot.waitForIdle()
        assertEquals(Screen.Licences, navigator.current)
        robot.composeRule.onNodeWithText("family-ui").assertIsDisplayed()

        robot.backOnUiThread()
        assertEquals(Screen.Settings, navigator.current)
        robot.backOnUiThread()
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun heldCallOnHomePushesEditExactlyOnce() {
        robot.waitForIdle()
        // This legacy stream dispatches each DOWN and UP on the Compose UI thread.
        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_CALL, repeats = 4)
        assertTrue(navigator.current is Screen.Edit)
        // Popping once returns straight to Home (proving Call did not push 5 Edit screens).
        assertTrue(navigator.pop())
        assertEquals(Screen.Home, navigator.current)
    }
}
