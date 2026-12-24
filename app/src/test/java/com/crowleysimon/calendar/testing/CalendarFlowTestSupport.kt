package com.crowleysimon.calendar.testing

import android.Manifest
import android.app.Application
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.calendar.MainActivity
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventReminder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.rules.ExternalResource
import org.robolectric.Shadows

typealias CalendarComposeRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

const val AWAIT_TIMEOUT_MS = 5_000L

fun grantAllCalendarPermissionsRule(): ExternalResource = object : ExternalResource() {
    override fun before() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }
}

/**
 * Builds a realistic held-key event stream: DOWN(0), DOWN(1), ..., UP(last)
 * with no UP between repeats.
 */
fun held(keyCode: Int, repeats: Int): List<KeyEvent> = buildList {
    for (r in 0..repeats) {
        add(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, r))
    }
    add(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0))
}

fun CalendarComposeRule.dispatchKeyStream(events: List<KeyEvent>) {
    events.forEach { ev ->
        activityRule.scenario.onActivity { activity ->
            activity.dispatchKeyEvent(ev)
        }
        waitForIdle()
    }
}

fun CalendarComposeRule.pressKey(keyCode: Int) {
    dispatchKeyStream(held(keyCode, repeats = 0))
}

fun CalendarComposeRule.pressBack() {
    activityRule.scenario.onActivity { activity ->
        activity.onBackPressedDispatcher.onBackPressed()
    }
    waitForIdle()
}

fun CalendarComposeRule.awaitText(
    text: String,
    substring: Boolean = true,
    timeoutMs: Long = AWAIT_TIMEOUT_MS,
) {
    waitUntil(timeoutMs) {
        onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    }
}

fun CalendarComposeRule.awaitTextGone(
    text: String,
    substring: Boolean = true,
    timeoutMs: Long = AWAIT_TIMEOUT_MS,
) {
    waitUntil(timeoutMs) {
        onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isEmpty()
    }
}

object CalendarTestFixtures {
    val zone: ZoneId = TestAppModule.FIXED_ZONE
    val today: LocalDate = LocalDate.of(2026, 12, 12)

    fun personalCalendar(id: Long = 1L, isPrimary: Boolean = true) = DeviceCalendar(
        id = id,
        displayName = "Personal",
        accountName = "user@example.com",
        accountType = "com.google",
        color = 0xFFC63434.toInt(),
        isVisibleInProvider = true,
        isWritable = true,
        isPrimary = isPrimary,
    )

    fun workCalendar(id: Long = 2L) = DeviceCalendar(
        id = id,
        displayName = "Work",
        accountName = "work@example.com",
        accountType = "com.google",
        color = 0xFF1565C0.toInt(),
        isVisibleInProvider = true,
        isWritable = true,
        isPrimary = false,
    )

    fun holidaysCalendar(id: Long = 3L) = DeviceCalendar(
        id = id,
        displayName = "Holidays",
        accountName = "user@example.com",
        accountType = "com.google",
        color = 0xFF2E7D32.toInt(),
        isVisibleInProvider = true,
        isWritable = false,
        isPrimary = false,
    )

    fun timedEvent(
        eventId: Long,
        calendar: DeviceCalendar,
        title: String,
        date: LocalDate = today,
        startTime: LocalTime = LocalTime.of(9, 30),
        endTime: LocalTime = LocalTime.of(10, 0),
        location: String = "",
        description: String = "",
        rrule: String? = null,
        reminders: List<EventReminder> = listOf(EventReminder(10)),
    ): EventDetail {
        val start = CalendarTimeRules.timedMillis(date, startTime, zone)
        val end = CalendarTimeRules.timedMillis(date, endTime, zone)
        return EventDetail(
            eventId = eventId,
            calendarId = calendar.id,
            calendarName = calendar.displayName,
            calendarColor = calendar.color,
            isWritable = calendar.isWritable,
            title = title,
            location = location,
            description = description,
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = false,
            timeZoneId = zone.id,
            rrule = rrule,
            reminders = reminders,
        )
    }

    fun allDayEvent(
        eventId: Long,
        calendar: DeviceCalendar,
        title: String,
        startDate: LocalDate,
        endDateInclusive: LocalDate = startDate,
        location: String = "",
        description: String = "",
        rrule: String? = null,
        reminders: List<EventReminder> = emptyList(),
    ): EventDetail {
        val start = CalendarTimeRules.allDayStartMillis(startDate)
        val end = CalendarTimeRules.allDayEndMillis(endDateInclusive)
        return EventDetail(
            eventId = eventId,
            calendarId = calendar.id,
            calendarName = calendar.displayName,
            calendarColor = calendar.color,
            isWritable = calendar.isWritable,
            title = title,
            location = location,
            description = description,
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = true,
            timeZoneId = "UTC",
            rrule = rrule,
            reminders = reminders,
        )
    }
}
