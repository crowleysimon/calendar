package com.crowleysimon.calendar.testing

import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.data.EventSearch
import com.crowleysimon.calendar.data.RecurrenceRules
import com.crowleysimon.calendar.data.ReminderSelection
import com.crowleysimon.calendar.data.ScheduledReminder
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

@Singleton
open class FakeCalendarRepository @Inject constructor() : CalendarRepository {
    private var nextId = 100L

    private val calendarsFlow = MutableStateFlow<List<DeviceCalendar>>(emptyList())
    private val detailsFlow = MutableStateFlow<Map<Long, EventDetail>>(emptyMap())

    fun seed(calendars: List<DeviceCalendar>, events: List<EventDetail> = emptyList()) {
        calendarsFlow.value = calendars
        detailsFlow.value = events.associateBy { it.eventId }
    }

    var observeCalendarChangesOverride: (() -> Flow<Unit>)? = null
    override fun observeCalendarChanges(): Flow<Unit> = observeCalendarChangesOverride?.invoke()
        ?: merge(calendarsFlow.map { }, detailsFlow.map { })

    fun clear() {
        calendarsFlow.value = emptyList()
        detailsFlow.value = emptyMap()
    }

    override fun observeCalendars(): Flow<List<DeviceCalendar>> = calendarsFlow

    override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> =
        detailsFlow.map { map ->
            map.values
                .filter { it.instanceEndMillis >= startMillis && it.instanceStartMillis <= endMillis }
                .map { it.toInstance() }
                .sortedBy { it.startMillis }
        }

    override suspend fun getEventDetail(
        eventId: Long,
        instanceStartMillis: Long,
        instanceEndMillis: Long,
    ): EventDetail? = detailsFlow.value[eventId]

    override suspend fun searchInstances(
        query: String,
        startMillis: Long,
        endMillis: Long,
        hiddenCalendarIds: Set<Long>,
    ): List<EventInstance> {
        val visible = detailsFlow.value.values
            .filterNot { it.calendarId in hiddenCalendarIds }
            .map { it.toInstance() }
        return EventSearch.filter(visible, query)
    }

    override suspend fun createEvent(draft: EventDraft): Long {
        val id = nextId++
        val detail = draft.toDetail(id, existingReminders = emptyList())
        detailsFlow.value = detailsFlow.value + (id to detail)
        return id
    }

    override suspend fun updateEvent(eventId: Long, draft: EventDraft) {
        val prev = detailsFlow.value[eventId] ?: return
        val updated = draft.toDetail(eventId, existingReminders = prev.reminders)
        detailsFlow.value = detailsFlow.value + (eventId to updated)
    }

    override suspend fun deleteEvent(eventId: Long) {
        detailsFlow.value = detailsFlow.value - eventId
    }

    override suspend fun getUpcomingReminders(
        fromMillis: Long,
        toMillis: Long,
        hiddenCalendarIds: Set<Long>,
        zone: ZoneId,
    ): List<ScheduledReminder> = emptyList()

    private fun EventDetail.toInstance() = EventInstance(
        eventId = eventId,
        calendarId = calendarId,
        calendarColor = calendarColor,
        calendarName = calendarName,
        title = title,
        location = location,
        description = description,
        startMillis = instanceStartMillis,
        endMillis = instanceEndMillis,
        allDay = allDay,
        isRecurring = isRecurring,
        isWritable = isWritable,
    )

    private fun EventDraft.toDetail(id: Long, existingReminders: List<EventReminder>): EventDetail {
        val cal = calendarsFlow.value.firstOrNull { it.id == calendarId }
        val start = if (allDay) {
            CalendarTimeRules.allDayStartMillis(startDate)
        } else {
            CalendarTimeRules.timedMillis(startDate, startTime, timeZone)
        }
        val end = if (allDay) {
            CalendarTimeRules.allDayEndMillis(endDate)
        } else {
            CalendarTimeRules.timedMillis(endDate, endTime, timeZone)
        }
        val reminders = when (val sel = reminder) {
            ReminderSelection.Unchanged -> existingReminders
            ReminderSelection.None -> emptyList()
            is ReminderSelection.Minutes -> listOf(EventReminder(sel.minutesBefore))
        }
        return EventDetail(
            eventId = id,
            calendarId = calendarId,
            calendarName = cal?.displayName ?: "Personal",
            calendarColor = cal?.color ?: 0xFFC63434.toInt(),
            isWritable = cal?.isWritable ?: true,
            title = title,
            location = location,
            description = description,
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = allDay,
            timeZoneId = if (allDay) ZoneOffset.UTC.id else timeZone.id,
            rrule = RecurrenceRules.toRrule(recurrence, existingRawRrule),
            reminders = reminders,
        )
    }
}
