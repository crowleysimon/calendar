package com.crowleysimon.calendar

import android.view.KeyEvent
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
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
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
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
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
    val robot = CalendarAppRobot()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var navigator: Navigator

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }

    @Before
    fun setUp() {
        hiltRule.inject()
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

    private fun openSettings() {
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Settings")
        robot.pressKey(KeyEvent.KEYCODE_4)
        robot.awaitText("Default view")
        navigation.assertSettings()
    }

    @Test
    fun changingDefaultViewCyclesAndPersistsInDataStore() {
        openSettings()

        // Default view is focused (row 0): Agenda -> Day -> Month via D-pad Right.
        robot.settings.assertTextDisplayed("Agenda")

        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Day")

        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Month")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.defaultTab.first() } }
        assertEquals(HomeTab.MONTH, persisted)
    }

    @Test
    fun changingDefaultReminderAppliesToNewEvents() {
        openSettings()

        // Row 1 is Default reminder (starts at 10 min before); Right cycles to 30 min before.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("30 min before")

        val persisted = runBlocking {
            withContext(Dispatchers.IO) { settingsStore.defaultReminderMinutes.first() }
        }
        assertEquals(30, persisted)

        // Back to Home, open New event -> Reminder field picks up the new default (30 min before).
        robot.pressBack()
        navigation.assertHome()
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()
        robot.awaitText("30 min before")
    }

    @Test
    fun changingWeekStartDayPersistsAndUpdatesMonthView() {
        openSettings()

        // Digit 3 activates row 3 ("Week starts on"): toggles Monday -> Sunday.
        robot.settings.assertTextDisplayed("Monday")

        robot.pressKey(KeyEvent.KEYCODE_3)
        robot.awaitText("Sunday")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.weekStartDay.first() } }
        assertEquals(DayOfWeek.SUNDAY, persisted)

        // Return to Home and navigate to Month tab to confirm it renders cleanly with Sunday start.
        robot.pressBack()
        navigation.assertHome()
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< Sat 12 Dec >")
        robot.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("< December 2026 >")
    }

    @Test
    fun changingHintBarStyleCyclesLeftAndRightAndPersists() {
        openSettings()

        // Move down to row 3 ("Hint bar"): Full -> Compact -> Off -> Compact.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.settings.assertTextDisplayed("Full")


        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Compact")

        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Off")

        robot.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
        robot.awaitText("Compact")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.hintBarStyle.first() } }
        assertEquals(HintBarStyle.COMPACT, persisted)
    }

    @Test
    fun licencesShortcutOpensLicencesAndBackReturnsToSettingsThenHome() {
        openSettings()

        // Digit 6 activates "Open-source licences".
        robot.pressKey(KeyEvent.KEYCODE_6)
        robot.awaitText("family-ui")
        navigation.assertLicences()

        robot.pressBack()
        robot.awaitText("Default view")
        navigation.assertSettings()

        robot.pressBack()
        robot.awaitText("Team Standup")
        navigation.assertHome()
    }
}
