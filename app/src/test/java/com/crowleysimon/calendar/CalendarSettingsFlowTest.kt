package com.crowleysimon.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.robots.CalendarFlowHarness
import com.crowleysimon.calendar.testing.robots.CalendarPermissions
import com.crowleysimon.calendar.testing.robots.SettingsRobot
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
class CalendarSettingsFlowTest {

    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.ALL)

    val robot = rule.robot

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var navigator: Navigator

    @Before
    fun setUp() {
        rule.hilt.inject()
        val personal = CalendarTestFixtures.personalCalendar()
        repository.seed(
            calendars = listOf(personal),
            events = listOf(
                CalendarTestFixtures.timedEvent(
                    eventId = 10L,
                    calendar = personal,
                    title = "Team Standup",
                ),
            ),
        )
        robot.awaitText("Team Standup")
    }

    private fun openSettings(): SettingsRobot {
        val actions = robot.home.openActions()
        robot.awaitText("Settings")
        val settings = actions.openSettings()
        robot.awaitText("Default view")
        assertEquals(Screen.Settings, navigator.current)
        return settings
    }

    @Test
    fun changingDefaultViewCyclesAndPersistsInDataStore() {
        val settings = openSettings()

        // Default view is focused (row 0): Agenda -> Day -> Month via D-pad Right.
        robot.composeRule.onNodeWithText("Agenda").assertIsDisplayed()

        settings.cycleRight()
        robot.awaitText("Day")

        settings.cycleRight()
        robot.awaitText("Month")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.defaultTab.first() } }
        assertEquals(HomeTab.MONTH, persisted)
    }

    @Test
    fun changingDefaultReminderAppliesToNewEvents() {
        val settings = openSettings()

        // Row 1 is Default reminder (starts at 10 min before); Right cycles to 30 min before.
        settings.moveToSetting(1)
        settings.cycleRight()
        robot.awaitText("30 min before")

        val persisted = runBlocking {
            withContext(Dispatchers.IO) { settingsStore.defaultReminderMinutes.first() }
        }
        assertEquals(30, persisted)

        // Back to Home, open New event -> Reminder field picks up the new default (30 min before).
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)
        robot.home.createEvent()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)
        robot.awaitText("30 min before")
    }

    @Test
    fun changingWeekStartDayPersistsAndUpdatesMonthView() {
        val settings = openSettings()

        // Digit 3 activates row 3 ("Week starts on"): toggles Monday -> Sunday.
        robot.composeRule.onNodeWithText("Monday").assertIsDisplayed()

        settings.selectSetting(3)
        robot.awaitText("Sunday")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.weekStartDay.first() } }
        assertEquals(DayOfWeek.SUNDAY, persisted)

        // Return to Home and navigate to Month tab to confirm it renders cleanly with Sunday start.
        robot.pressBack()
        assertEquals(Screen.Home, navigator.current)
        robot.home.showDay()
        robot.awaitText("< Sat 12 Dec >")
        robot.home.showMonth()
        robot.awaitText("< December 2026 >")
    }

    @Test
    fun changingHintBarStyleCyclesLeftAndRightAndPersists() {
        val settings = openSettings()

        // Move down to row 3 ("Hint bar"): Full -> Compact -> Off -> Compact.
        settings.moveToSetting(3)
        robot.composeRule.onNodeWithText("Full").assertIsDisplayed()

        settings.cycleRight()
        robot.awaitText("Compact")

        settings.cycleRight()
        robot.awaitText("Off")

        settings.cycleLeft()
        robot.awaitText("Compact")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.hintBarStyle.first() } }
        assertEquals(HintBarStyle.COMPACT, persisted)
    }

    @Test
    fun licencesShortcutOpensLicencesAndBackReturnsToSettingsThenHome() {
        val settings = openSettings()

        // Digit 6 activates "Open-source licences".
        settings.openLicences()
        robot.awaitText("family-ui")
        assertEquals(Screen.Licences, navigator.current)

        robot.pressBack()
        robot.awaitText("Default view")
        assertEquals(Screen.Settings, navigator.current)

        robot.pressBack()
        robot.awaitText("Team Standup")
        assertEquals(Screen.Home, navigator.current)
    }
}
