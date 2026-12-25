package com.crowleysimon.calendar

import android.view.KeyEvent
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.robots.CalendarNavigatorRobot
import com.crowleysimon.calendar.testing.robots.CalendarPermissions
import com.crowleysimon.calendar.testing.robots.CalendarFlowHarness
import com.crowleysimon.calendar.ui.nav.Navigator
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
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

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }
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
        home.awaitText("Team Standup")
    }

    @Test
    fun agendaLoadsEventsAndOpensDetailAndEditSeries() {
        home.assertTextDisplayed("Team Standup", substring = true)
        home.assertTextDisplayed("Public Holiday", substring = true)

        val detail = home.selectEvent("Team Standup")
        detail.awaitText("Room 4B")
        navigation.assertDetail()
        detail.assertLocation("Room 4B")
        detail.assertTextDisplayed("Weekly")

        // Call opens Edit exactly once; repeated downs on a held key do not.
        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_CALL, repeats = 3)
        robot.editor.awaitText("Editing entire series")
        navigation.assertEdit()
        robot.editor.assertTextDisplayed("Editing entire series", substring = true)
    }

    @Test
    fun readOnlyEventHidesEditOnCall() {
        val detail = home.selectEvent("Public Holiday")
        detail.awaitText("Read-only calendar")
        navigation.assertDetail()
        detail.assertReadOnly()

        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_CALL, repeats = 0)
        navigation.assertDetail()

        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_STAR, repeats = 0)
        // Star must not open a blank ActionsScreen for a read-only calendar.
        navigation.assertDetail()
    }

    @Test
    fun starActionsOpensSettingsAndLicencesAndBackReturnsToHome() {
        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_STAR, repeats = 0)
        navigation.assertActions()
        val settings = robot.actions.openSettingsWithClick()
        settings.waitForIdle()
        navigation.assertSettings()
        val licences = settings.openLicencesWithClick()
        licences.waitForIdle()
        navigation.assertLicences()
        licences.assertTextDisplayed("family-ui")

        robot.backOnUiThread()
        navigation.assertSettings()
        robot.backOnUiThread()
        navigation.assertHome()
    }

    @Test
    fun heldCallOnHomePushesEditExactlyOnce() {
        home.waitForIdle()
        // This legacy stream dispatches each DOWN and UP on the Compose UI thread.
        robot.holdKeyOnUiThread(KeyEvent.KEYCODE_CALL, repeats = 4)
        navigation.assertEdit()
        // Popping once returns straight to Home (proving Call did not push 5 Edit screens).
        assertTrue(navigator.pop())
        navigation.assertHome()
    }
}
