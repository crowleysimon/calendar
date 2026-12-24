package com.crowleysimon.calendar

import android.Manifest
import android.app.Application
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.TestAppModule
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalDate
import java.time.LocalTime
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
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class CalendarFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
    }

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val zone = TestAppModule.FIXED_ZONE
    private val today = LocalDate.of(2026, 12, 12)

    @Before
    fun setUp() {
        hiltRule.inject()
        reminderScheduler.reset()
        repository.seed(
            calendars = listOf(
                DeviceCalendar(
                    id = 1L,
                    displayName = "Personal",
                    accountName = "user@example.com",
                    accountType = "com.google",
                    color = 0xFFC63434.toInt(),
                    isVisibleInProvider = true,
                    isWritable = true,
                    isPrimary = true,
                ),
                DeviceCalendar(
                    id = 2L,
                    displayName = "Holidays",
                    accountName = "user@example.com",
                    accountType = "com.google",
                    color = 0xFF2E7D32.toInt(),
                    isVisibleInProvider = true,
                    isWritable = false,
                    isPrimary = false,
                ),
            ),
            events = listOf(
                EventDetail(
                    eventId = 10L,
                    calendarId = 1L,
                    calendarName = "Personal",
                    calendarColor = 0xFFC63434.toInt(),
                    isWritable = true,
                    title = "Team Standup",
                    location = "Room 4B",
                    description = "Morning sync",
                    masterStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
                    masterEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
                    instanceStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
                    instanceEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
                    allDay = false,
                    timeZoneId = zone.id,
                    rrule = "FREQ=WEEKLY",
                    reminders = listOf(EventReminder(10)),
                ),
                EventDetail(
                    eventId = 11L,
                    calendarId = 2L,
                    calendarName = "Holidays",
                    calendarColor = 0xFF2E7D32.toInt(),
                    isWritable = false,
                    title = "Public Holiday",
                    location = "",
                    description = "",
                    masterStartMillis = CalendarTimeRules.allDayStartMillis(today.plusDays(1)),
                    masterEndMillis = CalendarTimeRules.allDayEndMillis(today.plusDays(1)),
                    instanceStartMillis = CalendarTimeRules.allDayStartMillis(today.plusDays(1)),
                    instanceEndMillis = CalendarTimeRules.allDayEndMillis(today.plusDays(1)),
                    allDay = true,
                    timeZoneId = "UTC",
                    rrule = null,
                    reminders = emptyList(),
                ),
            ),
        )
        composeRule.awaitText("Team Standup")
    }

    /**
     * Builds a realistic held-key event stream: DOWN(0), DOWN(1), ..., UP(last)
     * with no UP between repeats.
     */
    private fun held(keyCode: Int, repeats: Int): List<KeyEvent> = buildList {
        for (r in 0..repeats) {
            add(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, r))
        }
        add(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun dispatchStream(events: List<KeyEvent>) {
        events.forEach { ev ->
            composeRule.runOnUiThread {
                composeRule.activity.dispatchKeyEvent(ev)
            }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun agendaLoadsEventsAndOpensDetailAndEditSeries() {
        composeRule.onNodeWithText("Team Standup", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Public Holiday", substring = true).assertIsDisplayed()

        composeRule.onNodeWithText("Team Standup", substring = true).performClick()
        composeRule.awaitText("Room 4B")
        assertTrue(navigator.current is Screen.Detail)
        composeRule.onNodeWithText("Room 4B").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly").assertIsDisplayed()

        // Held Call key opens Edit once (repeatCount > 0 ignored).
        dispatchStream(held(KeyEvent.KEYCODE_CALL, repeats = 3))
        composeRule.awaitText("Editing entire series")
        assertTrue(navigator.current is Screen.Edit)
        composeRule.onNodeWithText("Editing entire series", substring = true).assertIsDisplayed()
    }

    @Test
    fun readOnlyEventHidesEditOnCall() {
        composeRule.onNodeWithText("Public Holiday", substring = true).performClick()
        composeRule.awaitText("Read-only calendar")
        assertTrue(navigator.current is Screen.Detail)
        composeRule.onNodeWithText("Read-only calendar", substring = true).assertIsDisplayed()

        dispatchStream(held(KeyEvent.KEYCODE_CALL, repeats = 0))
        // Still on Detail — Call must not open Edit for a read-only calendar.
        assertTrue(navigator.current is Screen.Detail)

        dispatchStream(held(KeyEvent.KEYCODE_STAR, repeats = 0))
        // Star must not open a blank ActionsScreen for a read-only calendar.
        assertTrue(navigator.current is Screen.Detail)
    }

    @Test
    fun starActionsOpensSettingsAndLicencesAndBackReturnsToHome() {
        composeRule.waitForIdle()
        dispatchStream(held(KeyEvent.KEYCODE_STAR, repeats = 0))
        assertTrue(navigator.current is Screen.Actions)
        composeRule.onNodeWithText("Settings", substring = true).performClick()
        composeRule.waitForIdle()
        assertEquals(Screen.Settings, navigator.current)

        composeRule.onNodeWithText("Open-source licences", substring = true).performClick()
        composeRule.waitForIdle()
        assertEquals(Screen.Licences, navigator.current)
        composeRule.onNodeWithText("family-ui").assertIsDisplayed()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(Screen.Settings, navigator.current)

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun heldCallOnHomePushesEditExactlyOnce() {
        composeRule.waitForIdle()
        dispatchStream(held(KeyEvent.KEYCODE_CALL, repeats = 4))
        assertTrue(navigator.current is Screen.Edit)
        // Popping once returns straight to Home (proving Call did not push 5 Edit screens).
        assertTrue(navigator.pop())
        assertEquals(Screen.Home, navigator.current)
    }
}
