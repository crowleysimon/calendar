package com.crowleysimon.calendar

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.testing.pressBack
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.testing.robots.CalendarAppRobot
import com.crowleysimon.calendar.testing.robots.CalendarNavigatorRobot
import com.crowleysimon.calendar.testing.robots.ReminderDeepLinkRobot
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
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
    val robot = CalendarAppRobot()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var navigator: Navigator

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }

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
        robot.awaitText("Team Standup")
    }

    @Test
    fun searchKeypadFlowMatchesLocationOpensDetailAndClearsQueryOnBack() {
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Search")
        robot.pressKey(KeyEvent.KEYCODE_1)
        robot.awaitText("Type to search events")
        navigation.assertSearch()

        // Query with no match shows empty-results state.
        robot.search.type("UnmatchedQuery")
        robot.awaitText("No matching events")

        // Replace with location match ("Room 4B") -> Team Standup appears.
        robot.search.replace("Room 4B")
        robot.awaitText("Team Standup")

        // Move focus from text field to results list via Down, then OK opens Detail.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        robot.awaitText("Morning sync")
        navigation.assertDetail()

        // Back to Search, then Back to Home clears search state.
        robot.pressBack()
        navigation.assertSearch()
        robot.pressBack()
        navigation.assertHome()
        robot.awaitText("Team Standup")

        // Re-opening Search confirms previous query was cleared.
        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Jump to date")
        robot.pressKey(KeyEvent.KEYCODE_1)
        navigation.assertSearch()
        robot.awaitText("Type to search events")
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
    val robot = ReminderDeepLinkRobot()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var navigator: Navigator

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }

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

    @Test
    fun reminderNotificationIntentOpensDetailDirectlyAndBackReturnsToHome() {
        robot.launchReminder(standup) { detail ->
            detail.awaitText("Room 4B")
            navigation.assertDetail()
            detail.assertTextDisplayed("Morning sync")

            // Single Back returns straight to Home.
            detail.pressBack()
            robot.awaitText("Team Standup")
            navigation.assertHome()
        }
    }

    @Test
    fun reminderIntentForMissingEventShowsNotFoundDetailScreen() {
        robot.launchMissingReminder(eventId = 9999L) { detail ->
            detail.awaitText("This event may have been deleted.")
            navigation.assertDetail()

            detail.pressBack()
            robot.awaitText("Team Standup")
            navigation.assertHome()
        }
    }
}
