package com.crowleysimon.calendar.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val color: Int,
    val isVisibleInProvider: Boolean,
    val isWritable: Boolean,
    val isPrimary: Boolean = false,
)

data class EventInstance(
    val eventId: Long,
    val calendarId: Long,
    val calendarColor: Int,
    val calendarName: String,
    val title: String,
    val location: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val isRecurring: Boolean,
    val isWritable: Boolean,
)

data class DayEventItem(
    val instance: EventInstance,
    val date: LocalDate,
    val dayIndex: Int,
    val totalDays: Int,
    val startsOnThisDay: Boolean,
    val endsOnThisDay: Boolean,
) {
    val isMultiDay: Boolean get() = totalDays > 1
}

data class EventReminder(
    val minutesBefore: Int,
    val method: Int = 1, // CalendarContract.Reminders.METHOD_ALERT
)

data class EventDetail(
    val eventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val calendarColor: Int,
    val isWritable: Boolean,
    val title: String,
    val location: String,
    val description: String,
    val masterStartMillis: Long,
    val masterEndMillis: Long,
    val instanceStartMillis: Long,
    val instanceEndMillis: Long,
    val allDay: Boolean,
    val timeZoneId: String,
    val rrule: String?,
    val reminders: List<EventReminder>,
) {
    val isRecurring: Boolean get() = !rrule.isNullOrBlank()
}

enum class RecurrenceOption {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
    CUSTOM,
}

sealed interface ReminderSelection {
    data object Unchanged : ReminderSelection
    data object None : ReminderSelection
    data class Minutes(val minutesBefore: Int) : ReminderSelection
}

data class EventDraft(
    val calendarId: Long,
    val title: String,
    val location: String,
    val description: String,
    val allDay: Boolean,
    val startDate: LocalDate,
    val startTime: LocalTime,
    val endDate: LocalDate,
    val endTime: LocalTime,
    val timeZone: ZoneId,
    val recurrence: RecurrenceOption,
    val existingRawRrule: String? = null,
    val reminder: ReminderSelection,
)

data class ScheduledReminder(
    val eventId: Long,
    val instanceStartMillis: Long,
    val instanceEndMillis: Long,
    val triggerAtMillis: Long,
    val title: String,
    val location: String,
    val allDay: Boolean,
    val calendarColor: Int,
)
