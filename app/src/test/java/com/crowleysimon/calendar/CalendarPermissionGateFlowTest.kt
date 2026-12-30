package com.crowleysimon.calendar

import android.Manifest
import android.app.Application
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarPermissionGateFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    // Intentionally starts without READ_CALENDAR / WRITE_CALENDAR.
    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        hiltRule.inject()
        repository.seed(
            calendars = listOf(personal),
            events = listOf(standup),
        )
    }

    @Test
    fun missingReadPermissionShowsPermissionGateAndGrantingLoadsHome() {
        composeRule.awaitText("Calendar access")
        composeRule.onNodeWithText("Grant permission").assertIsDisplayed()

        // Hardware shortcuts must be inert while gated on PermissionScreen.
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        assertEquals(Screen.Home, navigator.current)
        composeRule.onNodeWithText("Calendar access").assertIsDisplayed()

        // Grant permissions and recreate Activity -> transitions straight into Home.
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        composeRule.activityRule.scenario.recreate()
        composeRule.awaitText("Team Standup")
    }
}

@HiltAndroidTest
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarReadOnlyPermissionFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val readOnlyPermissionRule = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        }
    }

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var repository: FakeCalendarRepository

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
                    location = "Room 4B",
                ),
            ),
        )
        composeRule.awaitText("Team Standup")
    }

    @Test
    fun readOnlyCalendarPermissionBlocksCreateEditAndDetailActions() {
        // New-event hint is hidden and Call does not open Edit.
        assertTrue(
            composeRule.onAllNodesWithText("New", substring = false)
                .fetchSemanticsNodes().isEmpty(),
        )
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        assertEquals(Screen.Home, navigator.current)

        // Open Detail via OK; Call and Star must not open Edit or Actions without WRITE_CALENDAR.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)

        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        assertTrue(navigator.current is Screen.Detail)
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        assertTrue(navigator.current is Screen.Detail)
    }

    @Test
    fun readOnlySettingsShowsCalendarAccessAndOpensSystemSettings() {
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Settings")
        composeRule.pressKey(KeyEvent.KEYCODE_4)
        composeRule.awaitText("Default view")

        composeRule.awaitText("Calendar access")
        composeRule.onNodeWithText("Read-only").assertIsDisplayed()

        // Digit 7 activates the Calendar access row and opens app details settings.
        composeRule.pressKey(KeyEvent.KEYCODE_7)
        val started = Shadows.shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started?.action)
        assertEquals("package", started?.data?.scheme)
        assertEquals(composeRule.activity.packageName, started?.data?.schemeSpecificPart)
    }
}
