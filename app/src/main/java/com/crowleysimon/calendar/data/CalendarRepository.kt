package com.crowleysimon.calendar.data

import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface CalendarRepository {
    /** Process-lifetime observer owned by the reminder coordinator, not the UI. */
    fun observeCalendarChanges(): Flow<Unit> = observeCalendars().map { }

    fun observeCalendars(): Flow<List<DeviceCalendar>>
    fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>>
    suspend fun getEventDetail(
        eventId: Long,
        instanceStartMillis: Long,
        instanceEndMillis: Long,
    ): EventDetail?

    suspend fun searchInstances(
        query: String,
        startMillis: Long,
        endMillis: Long,
        hiddenCalendarIds: Set<Long>,
    ): List<EventInstance>

    suspend fun createEvent(draft: EventDraft): Long
    suspend fun updateEvent(eventId: Long, draft: EventDraft)
    suspend fun deleteEvent(eventId: Long)
    suspend fun getUpcomingReminders(
        fromMillis: Long,
        toMillis: Long,
        hiddenCalendarIds: Set<Long>,
        zone: ZoneId,
    ): List<ScheduledReminder>
}
