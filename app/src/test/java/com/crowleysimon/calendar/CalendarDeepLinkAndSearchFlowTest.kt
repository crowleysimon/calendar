package com.crowleysimon.calendar

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.reminders.ReminderIntentExtras
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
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
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarSearchFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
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
        description = "Morning sync",
    )

    @Before
    fun setUp() {
        hiltRule.inject()
        repository.seed(
            calendars = listOf(personal),
            events = listOf(standup),
        )
        composeRule.awaitText("Team Standup")
    }

    @Test
    fun searchKeypadFlowMatchesLocationOpensDetailAndClearsQueryOnBack() {
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Search")
        composeRule.pressKey(KeyEvent.KEYCODE_1)
        composeRule.awaitText("Type to search events")
        assertEquals(Screen.Search, navigator.current)

        // Query with no match shows empty-results state.
        composeRule.onNode(hasSetTextAction()).performTextInput("UnmatchedQuery")
        composeRule.awaitText("No matching events")

        // Replace with location match ("Room 4B") -> Team Standup appears.
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Room 4B")
        composeRule.awaitText("Team Standup")

        // Move focus from text field to results list via Down, then OK opens Detail.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Morning sync")
        assertTrue(navigator.current is Screen.Detail)

        // Back to Search, then Back to Home clears search state.
        composeRule.pressBack()
        assertEquals(Screen.Search, navigator.current)
        composeRule.pressBack()
        assertEquals(Screen.Home, navigator.current)
        composeRule.awaitText("Team Standup")

        // Re-opening Search confirms previous query was cleared.
        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Jump to date")
        composeRule.pressKey(KeyEvent.KEYCODE_1)
        assertEquals(Screen.Search, navigator.current)
        composeRule.awaitText("Type to search events")
    }
}

@HiltAndroidTest
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarReminderDeepLinkFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
    val composeRule = createEmptyComposeRule()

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
        description = "Morning sync",
    )

    @Before
    fun setUp() {
        hiltRule.inject()
        repository.seed(
            calendars = listOf(personal),
            events = listOf(standup),
        )
    }

    private fun awaitText(text: String) {
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun reminderNotificationIntentOpensDetailDirectlyAndBackReturnsToHome() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val reminderIntent = Intent(app, MainActivity::class.java).apply {
            putExtra(ReminderIntentExtras.EXTRA_EVENT_ID, standup.eventId)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, standup.instanceStartMillis)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, standup.instanceEndMillis)
        }

        ActivityScenario.launch<MainActivity>(reminderIntent).use { scenario ->
            awaitText("Room 4B")
            assertTrue(navigator.current is Screen.Detail)
            composeRule.onNodeWithText("Morning sync").assertIsDisplayed()

            // Single Back returns straight to Home.
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            awaitText("Team Standup")
            assertEquals(Screen.Home, navigator.current)
        }
    }

    @Test
    fun reminderIntentForMissingEventShowsNotFoundDetailScreen() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val missingIntent = Intent(app, MainActivity::class.java).apply {
            putExtra(ReminderIntentExtras.EXTRA_EVENT_ID, 9999L)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, 0L)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, 0L)
        }

        ActivityScenario.launch<MainActivity>(missingIntent).use { scenario ->
            awaitText("This event may have been deleted.")
            assertTrue(navigator.current is Screen.Detail)

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            awaitText("Team Standup")
            assertEquals(Screen.Home, navigator.current)
        }
    }
}
