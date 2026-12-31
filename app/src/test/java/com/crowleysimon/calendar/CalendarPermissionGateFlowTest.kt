package com.crowleysimon.calendar

import android.Manifest
import android.app.Application
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.robots.CalendarFlowHarness
import com.crowleysimon.calendar.testing.robots.CalendarPermissions
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarPermissionGateFlowTest {

    // Intentionally starts without READ_CALENDAR / WRITE_CALENDAR.
    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.DENIED)

    val robot = rule.robot

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var navigator: Navigator

    private val personal = CalendarTestFixtures.personalCalendar()
    private val standup = CalendarTestFixtures.timedEvent(
        eventId = 10L,
        calendar = personal,
        title = "Team Standup",
        location = "Room 4B",
    )

    @Before
    fun setUp() {
        rule.hilt.inject()
        repository.seed(
            calendars = listOf(personal),
            events = listOf(standup),
        )
    }

    @Test
    fun missingReadPermissionShowsPermissionGateAndGrantingLoadsHome() {
        robot.awaitText("Calendar access")
        robot.composeRule.onNodeWithText("Grant permission", substring = true).assertIsDisplayed()

        // Hardware shortcuts must be inert while gated on PermissionScreen.
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        assertEquals(Screen.Home, navigator.current)
        robot.composeRule.onNodeWithText("Calendar access").assertIsDisplayed()

        // Grant permissions and recreate Activity -> transitions straight into Home.
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        robot.recreateActivity()
        robot.awaitText("Team Standup")
    }
}

@HiltAndroidTest
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarReadOnlyPermissionFlowTest {

    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.READ_ONLY)

    val robot = rule.robot

    @Inject
    lateinit var repository: FakeCalendarRepository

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
                    location = "Room 4B",
                ),
            ),
        )
        robot.awaitText("Team Standup")
    }

    @Test
    fun readOnlyCalendarPermissionBlocksCreateEditAndDetailActions() {
        // New-event hint is hidden and Call does not open Edit.
        assertTrue(
            robot.composeRule.onAllNodesWithText("New", substring = false)
                .fetchSemanticsNodes().isEmpty(),
        )
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        assertEquals(Screen.Home, navigator.current)

        // Open Detail via shortcut 1; Call and Star must not open Edit or Actions without WRITE_CALENDAR.
        robot.home.openFirstEvent()
        robot.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)

        robot.pressKey(KeyEvent.KEYCODE_CALL)
        assertTrue(navigator.current is Screen.Detail)
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        assertTrue(navigator.current is Screen.Detail)
    }

    @Test
    fun readOnlySettingsShowsCalendarAccessAndOpensSystemSettings() {
        val actions = robot.home.openActions()
        robot.awaitText("Settings")
        val settings = actions.openSettings()
        robot.awaitText("Default view")

        robot.awaitText("Calendar access")
        robot.composeRule.onNodeWithText("Read-only").assertIsDisplayed()

        // Digit 7 activates the Calendar access row and opens app details settings.
        settings.selectSetting(7)
        val started = Shadows.shadowOf(robot.activity).nextStartedActivity
        assertNotNull("App-details settings intent must be started", started)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started?.action)
        assertEquals("package", started?.data?.scheme)
        assertEquals(robot.activity.packageName, started?.data?.schemeSpecificPart)
    }
}
