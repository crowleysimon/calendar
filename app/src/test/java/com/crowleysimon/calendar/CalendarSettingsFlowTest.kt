package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.testing.pressBack
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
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
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var navigator: Navigator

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
        composeRule.awaitText("Team Standup")
    }

    private fun openSettings() {
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Settings")
        composeRule.pressKey(KeyEvent.KEYCODE_4)
        composeRule.awaitText("Default view")
        assertEquals(Screen.Settings, navigator.current)
    }

    @Test
    fun changingDefaultViewCyclesAndPersistsInDataStore() {
        openSettings()

        // Default view is focused (row 0): Agenda -> Day -> Month via D-pad Right.
        composeRule.onNodeWithText("Agenda").assertIsDisplayed()
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Day")

        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Month")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.defaultTab.first() } }
        assertEquals(HomeTab.MONTH, persisted)
    }

    @Test
    fun changingDefaultReminderAppliesToNewEvents() {
        openSettings()

        // Row 1 is Default reminder (starts at 10 min before); Right cycles to 30 min before.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("30 min before")

        val persisted = runBlocking {
            withContext(Dispatchers.IO) { settingsStore.defaultReminderMinutes.first() }
        }
        assertEquals(30, persisted)

        // Back to Home, open New event -> Reminder field picks up the new default (30 min before).
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)
        composeRule.awaitText("30 min before")
    }

    @Test
    fun changingWeekStartDayPersistsAndUpdatesMonthView() {
        openSettings()

        // Digit 3 activates row 3 ("Week starts on"): toggles Monday -> Sunday.
        composeRule.onNodeWithText("Monday").assertIsDisplayed()
        composeRule.pressKey(KeyEvent.KEYCODE_3)
        composeRule.awaitText("Sunday")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.weekStartDay.first() } }
        assertEquals(DayOfWeek.SUNDAY, persisted)

        // Return to Home and navigate to Month tab to confirm it renders cleanly with Sunday start.
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< Sat 12 Dec >")
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("< December 2026 >")
    }

    @Test
    fun changingHintBarStyleCyclesLeftAndRightAndPersists() {
        openSettings()

        // Move down to row 3 ("Hint bar"): Full -> Compact -> Off -> Compact.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText("Full").assertIsDisplayed()

        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Compact")

        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Off")

        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.awaitText("Compact")

        val persisted = runBlocking { withContext(Dispatchers.IO) { settingsStore.hintBarStyle.first() } }
        assertEquals(HintBarStyle.COMPACT, persisted)
    }

    @Test
    fun licencesShortcutOpensLicencesAndBackReturnsToSettingsThenHome() {
        openSettings()

        // Digit 6 activates "Open-source licences".
        composeRule.pressKey(KeyEvent.KEYCODE_6)
        composeRule.awaitText("family-ui")
        assertEquals(Screen.Licences, navigator.current)

        composeRule.pressBack()
        composeRule.awaitText("Default view")
        assertEquals(Screen.Settings, navigator.current)

        composeRule.pressBack()
        composeRule.awaitText("Team Standup")
        assertEquals(Screen.Home, navigator.current)
    }
}
