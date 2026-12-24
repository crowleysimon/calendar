package com.crowleysimon.calendar.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Singleton
class SystemCalendarRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : CalendarRepository {

    private val resolver get() = context.contentResolver

    override fun observeCalendarChanges(): Flow<Unit> = calendarChangeTicks()

    override fun observeCalendars(): Flow<List<DeviceCalendar>> = flow {
        emit(queryCalendars())
        emitAll(calendarChangeTicks().mapLatest { queryCalendars() })
    }.catch { error -> if (error is SecurityException) emit(emptyList()) else throw error }
        .flowOn(Dispatchers.IO)

    override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> = flow {
        emit(queryInstances(startMillis, endMillis))
        emitAll(calendarChangeTicks().mapLatest { queryInstances(startMillis, endMillis) })
    }.catch { error -> if (error is SecurityException) emit(emptyList()) else throw error }
        .flowOn(Dispatchers.IO)

    override suspend fun getEventDetail(
        eventId: Long,
        instanceStartMillis: Long,
        instanceEndMillis: Long,
    ): EventDetail? = withContext(Dispatchers.IO) {
        val calendarsById = queryCalendars().associateBy { it.id }
        val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val detail = try {
            resolver.query(eventUri, EVENT_PROJECTION, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val calendarId = cursor.getLong(1)
                val calendar = calendarsById[calendarId]
                val allDay = cursor.getInt(7) != 0
                val rrule = cursor.getString(9)?.takeIf { it.isNotBlank() }
                val durationStr = cursor.getString(10)?.takeIf { it.isNotBlank() }
                val masterStart = cursor.getLong(5)
                val masterEndRaw = if (cursor.isNull(6)) 0L else cursor.getLong(6)
                val durationMillis = CalendarTimeRules.parseIsoDurationMillis(durationStr)
                val masterEnd = when {
                    masterEndRaw > 0L -> masterEndRaw
                    durationMillis != null -> masterStart + durationMillis
                    instanceEndMillis > instanceStartMillis ->
                        masterStart + (instanceEndMillis - instanceStartMillis)

                    allDay -> masterStart + 86_400_000L
                    else -> masterStart + 3_600_000L
                }
                val resolvedInstanceStart = if (rrule == null || instanceStartMillis <= 0L) {
                    masterStart
                } else {
                    instanceStartMillis
                }
                val resolvedInstanceEnd = when {
                    rrule == null || instanceStartMillis <= 0L -> masterEnd
                    durationMillis != null -> resolvedInstanceStart + durationMillis
                    instanceEndMillis > resolvedInstanceStart -> instanceEndMillis
                    else -> resolvedInstanceStart + (masterEnd - masterStart)
                }
                EventDetail(
                    eventId = cursor.getLong(0),
                    calendarId = calendarId,
                    calendarName = calendar?.displayName.orEmpty(),
                    calendarColor = calendar?.color ?: DEFAULT_CALENDAR_COLOR,
                    isWritable = calendar?.isWritable ?: false,
                    title = cursor.getString(2).orEmpty(),
                    location = cursor.getString(3).orEmpty(),
                    description = cursor.getString(4).orEmpty(),
                    masterStartMillis = masterStart,
                    masterEndMillis = masterEnd,
                    instanceStartMillis = resolvedInstanceStart,
                    instanceEndMillis = resolvedInstanceEnd,
                    allDay = allDay,
                    timeZoneId = CalendarTimeRules.resolveZoneId(cursor.getString(8)).id,
                    rrule = rrule,
                    reminders = queryReminders(eventId),
                )
            }
        } catch (_: SecurityException) {
            null
        }
        detail
    }

    override suspend fun searchInstances(
        query: String,
        startMillis: Long,
        endMillis: Long,
        hiddenCalendarIds: Set<Long>,
    ): List<EventInstance> = withContext(Dispatchers.IO) {
        val all = queryInstances(startMillis, endMillis)
            .filterNot { it.calendarId in hiddenCalendarIds }
        EventSearch.filter(all, query)
    }

    override suspend fun createEvent(draft: EventDraft): Long = withContext(Dispatchers.IO) {
        var createdEventId: Long? = null
        // UID_2445 lets us identify an insert if a non-atomic provider throws before returning a URI.
        val uid = UUID.randomUUID().toString()
        try {
            val batch = arrayListOf(ContentProviderOperation.newInsert(CalendarContract.Events.CONTENT_URI)
                .withValues(draftToContentValues(draft).apply { put(CalendarContract.Events.UID_2445, uid) }).build())
            if (draft.reminder is ReminderSelection.Minutes) {
                batch += ContentProviderOperation.newInsert(CalendarContract.Reminders.CONTENT_URI)
                    .withValueBackReference(CalendarContract.Reminders.EVENT_ID, 0)
                    .withValue(CalendarContract.Reminders.MINUTES, draft.reminder.minutesBefore)
                    .withValue(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                    .build()
            }
            val results = resolver.applyBatch(CalendarContract.AUTHORITY, batch)
            require(results.size == batch.size) { "Provider returned an incomplete create result" }
            createdEventId = ContentUris.parseId(results[0].uri ?: error("Provider returned no new event URI"))
            if (draft.reminder is ReminderSelection.Minutes) require(results[1].uri != null) { "Reminder insert returned no URI" }
            createdEventId
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            val insertedId = if (createdEventId != null) createdEventId else try {
                findEventByUid(uid)
            } catch (lookupError: Throwable) {
                error.addSuppressed(lookupError)
                null
            }
            val recovered = if (insertedId == null) false else try {
                resolver.delete(eventUri(insertedId), null, null) == 1
            } catch (compensationError: Throwable) {
                error.addSuppressed(compensationError)
                false
            }
            // A provider batch is not assumed atomic; even a missing result may hide a partial create.
            throw writeFailure(error, partial = true, recovered = recovered)
        }
    }

    override suspend fun updateEvent(eventId: Long, draft: EventDraft): Unit = withContext(Dispatchers.IO) {
        val backup = try { readWriteBackup(eventId) } catch (error: Throwable) {
            throw writeFailure(error)
        } ?: throw CalendarWriteException(CalendarWriteFailure.NOT_FOUND, "Event $eventId no longer exists")
        try {
            val operations = arrayListOf(ContentProviderOperation.newUpdate(eventUri(eventId))
                .withValues(draftToContentValues(draft)).withExpectedCount(1).build())
            if (draft.reminder !is ReminderSelection.Unchanged) {
                val deletion = ContentProviderOperation.newDelete(CalendarContract.Reminders.CONTENT_URI)
                    .withSelection(REMINDER_EVENT_SELECTION, arrayOf(eventId.toString()))
                if (backup.reminders.isNotEmpty()) deletion.withExpectedCount(backup.reminders.size)
                operations += deletion.build()
                if (draft.reminder is ReminderSelection.Minutes) {
                    operations += ContentProviderOperation.newInsert(CalendarContract.Reminders.CONTENT_URI)
                        .withValues(reminderValues(eventId, draft.reminder.minutesBefore)).build()
                }
            }
            val results = resolver.applyBatch(CalendarContract.AUTHORITY, operations)
            require(results.size == operations.size && results[0].count == 1) {
                "Provider did not update exactly one event"
            }
            operations.drop(1).zip(results.drop(1)).forEach { (operation, result) ->
                // A delete when no old reminders existed is a valid no-op. Batches with
                // expected non-zero counts reject a zero count before returning here.
                require(!operation.isInsert || result.uri != null) { "Reminder insert returned no URI" }
            }
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            var recoveryError: Throwable? = null
            val recovered = try {
                val updateCount = resolver.update(eventUri(eventId), backup.values, null, null)
                check(updateCount == 1) { "Unable to restore the previous event" }
                val remainingReminders = queryReminders(eventId).size
                val deleted = resolver.delete(CalendarContract.Reminders.CONTENT_URI, REMINDER_EVENT_SELECTION, arrayOf(eventId.toString()))
                check(deleted == remainingReminders) { "Unable to clear partial reminder rows" }
                backup.reminders.forEach { reminder ->
                    check(resolver.insert(CalendarContract.Reminders.CONTENT_URI, reminderValues(eventId, reminder)) != null)
                }
                check(queryReminders(eventId) == backup.reminders) { "Unable to verify restored reminders" }
                true
            } catch (restoreError: Throwable) {
                recoveryError = restoreError
                false
            }
            recoveryError?.let(error::addSuppressed)
            throw writeFailure(error, partial = true, recovered = recovered)
        }
    }

    override suspend fun deleteEvent(eventId: Long): Unit = withContext(Dispatchers.IO) {
        try {
            val operation = ContentProviderOperation.newDelete(eventUri(eventId)).withExpectedCount(1).build()
            val results = resolver.applyBatch(CalendarContract.AUTHORITY, arrayListOf(operation))
            require(results.singleOrNull()?.count == 1) { "Delete did not affect one event" }
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            val missing = try { readWriteBackup(eventId) == null } catch (_: SecurityException) { false }
            throw writeFailure(error, notFound = missing)
        }
    }

    private fun writeFailure(
        error: Throwable,
        partial: Boolean = false,
        recovered: Boolean = false,
        notFound: Boolean = false,
    ): CalendarWriteException = if (error is CalendarWriteException) error else CalendarWriteException(
        failure = when {
            partial && recovered -> CalendarWriteFailure.PARTIAL_RECOVERED
            partial -> CalendarWriteFailure.PARTIAL_UNRECOVERED
            notFound -> CalendarWriteFailure.NOT_FOUND
            error is SecurityException -> CalendarWriteFailure.DENIED
            else -> CalendarWriteFailure.PROVIDER
        },
        message = if (partial && recovered) "The write failed; the previous event was restored" else error.message.orEmpty(),
        cause = error,
    )

    private fun findEventByUid(uid: String): Long? = resolver.query(
        CalendarContract.Events.CONTENT_URI, arrayOf(CalendarContract.Events._ID),
        "${CalendarContract.Events.UID_2445} = ?", arrayOf(uid), null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    private fun eventUri(eventId: Long) = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
    private fun reminderValues(eventId: Long, minutes: Int) = ContentValues().apply {
        put(CalendarContract.Reminders.EVENT_ID, eventId)
        put(CalendarContract.Reminders.MINUTES, minutes)
        put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
    }
    private fun reminderValues(eventId: Long, reminder: EventReminder) = reminderValues(eventId, reminder.minutesBefore).apply {
        put(CalendarContract.Reminders.METHOD, reminder.method)
    }

    private data class WriteBackup(val values: ContentValues, val reminders: List<EventReminder>)

    private fun readWriteBackup(eventId: Long): WriteBackup? {
        resolver.query(eventUri(eventId), EVENT_WRITE_PROJECTION, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val values = ContentValues().apply {
                EVENT_WRITE_PROJECTION.forEachIndexed { index, name -> copyColumn(cursor, index, name) }
            }
            return WriteBackup(values, queryReminders(eventId))
        }
        return null
    }

    private fun ContentValues.copyColumn(cursor: Cursor, index: Int, name: String) {
        if (cursor.isNull(index)) putNull(name) else put(name, cursor.getString(index))
    }


    override suspend fun getUpcomingReminders(
        fromMillis: Long,
        toMillis: Long,
        hiddenCalendarIds: Set<Long>,
        zone: ZoneId,
    ): List<ScheduledReminder> = withContext(Dispatchers.IO) {
        // Look slightly past toMillis so reminders with lead times up to 2 days before
        // an event starting just after toMillis are still captured.
        val queryEnd = toMillis + 3L * 24L * 60L * 60L * 1000L
        val instances = queryInstances(fromMillis, queryEnd)
            .filterNot { it.calendarId in hiddenCalendarIds }
        val remindersByEvent = mutableMapOf<Long, List<EventReminder>>()
        val result = mutableListOf<ScheduledReminder>()
        for (instance in instances) {
            val reminders = remindersByEvent.getOrPut(instance.eventId) {
                queryReminders(instance.eventId)
            }
            for (reminder in reminders) {
                val isLocalAlert = reminder.method == CalendarContract.Reminders.METHOD_ALERT ||
                    reminder.method == CalendarContract.Reminders.METHOD_DEFAULT
                if (!isLocalAlert || reminder.minutesBefore < 0) continue
                val triggerAt = if (instance.allDay) {
                    CalendarTimeRules.allDayReminderTriggerMillis(
                        startMillisUtc = instance.startMillis,
                        minutesBefore = reminder.minutesBefore,
                        zone = zone,
                    )
                } else {
                    CalendarTimeRules.timedReminderTriggerMillis(
                        startMillis = instance.startMillis,
                        minutesBefore = reminder.minutesBefore,
                    )
                }
                if (triggerAt in fromMillis..toMillis) {
                    result.add(
                        ScheduledReminder(
                            eventId = instance.eventId,
                            instanceStartMillis = instance.startMillis,
                            instanceEndMillis = instance.endMillis,
                            triggerAtMillis = triggerAt,
                            title = instance.title,
                            location = instance.location,
                            allDay = instance.allDay,
                            calendarColor = instance.calendarColor,
                        ),
                    )
                }
            }
        }
        result.sortedWith(compareBy<ScheduledReminder>({ it.triggerAtMillis }, { it.eventId }))
    }

    private fun calendarChangeTicks(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = try {
            resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
            true
        } catch (_: SecurityException) {
            false
        }
        awaitClose {
            if (registered) {
                resolver.unregisterContentObserver(observer)
            }
        }
    }.debounce(OBSERVER_DEBOUNCE_MS)

    private fun queryCalendars(): List<DeviceCalendar> = try {
        val list = mutableListOf<DeviceCalendar>()
        resolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            CALENDAR_PROJECTION,
            null,
            null,
            "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val accessLevel = cursor.getInt(5)
                val writable = accessLevel >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                list.add(
                    DeviceCalendar(
                        id = cursor.getLong(0),
                        displayName = cursor.getString(1).orEmpty(),
                        accountName = cursor.getString(2).orEmpty(),
                        accountType = cursor.getString(3).orEmpty(),
                        color = cursor.getInt(4),
                        isVisibleInProvider = cursor.getInt(6) != 0,
                        isWritable = writable,
                        isPrimary = cursor.getInt(7) != 0,
                    ),
                )
            }
        }
        list
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun queryInstances(startMillis: Long, endMillis: Long): List<EventInstance> = try {
        val calendarsById = queryCalendars().associateBy { it.id }
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMillis)
        ContentUris.appendId(builder, endMillis)
        val list = mutableListOf<EventInstance>()
        resolver.query(
            builder.build(),
            INSTANCE_PROJECTION,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val calendarId = cursor.getLong(1)
                val cal = calendarsById[calendarId]
                val color = if (!cursor.isNull(9)) cursor.getInt(9) else (cal?.color ?: DEFAULT_CALENDAR_COLOR)
                list.add(
                    EventInstance(
                        eventId = cursor.getLong(0),
                        calendarId = calendarId,
                        calendarColor = color,
                        calendarName = cal?.displayName.orEmpty(),
                        title = cursor.getString(2).orEmpty(),
                        location = cursor.getString(3).orEmpty(),
                        description = cursor.getString(4).orEmpty(),
                        startMillis = cursor.getLong(5),
                        endMillis = cursor.getLong(6),
                        allDay = cursor.getInt(7) != 0,
                        isRecurring = !cursor.getString(8).isNullOrBlank(),
                        isWritable = cal?.isWritable ?: false,
                    ),
                )
            }
        }
        list
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun queryReminders(eventId: Long): List<EventReminder> = try {
        val list = mutableListOf<EventReminder>()
        resolver.query(
            CalendarContract.Reminders.CONTENT_URI,
            REMINDER_PROJECTION,
            "${CalendarContract.Reminders.EVENT_ID} = ?",
            arrayOf(eventId.toString()),
            "${CalendarContract.Reminders.MINUTES} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    EventReminder(
                        minutesBefore = cursor.getInt(0),
                        method = cursor.getInt(1),
                    ),
                )
            }
        }
        list
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun draftToContentValues(draft: EventDraft): ContentValues {
        val startMillis = if (draft.allDay) {
            CalendarTimeRules.allDayStartMillis(draft.startDate)
        } else {
            CalendarTimeRules.timedMillis(draft.startDate, draft.startTime, draft.timeZone)
        }
        val endMillis = if (draft.allDay) {
            CalendarTimeRules.allDayEndMillis(draft.endDate)
        } else {
            val rawEnd = CalendarTimeRules.timedMillis(draft.endDate, draft.endTime, draft.timeZone)
            if (rawEnd <= startMillis) startMillis + 3_600_000L else rawEnd
        }
        val rrule = RecurrenceRules.toRrule(draft.recurrence, draft.existingRawRrule)
        val tzId = if (draft.allDay) ZoneOffset.UTC.id else draft.timeZone.id

        return ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, draft.calendarId)
            put(CalendarContract.Events.TITLE, draft.title.trim())
            put(CalendarContract.Events.EVENT_LOCATION, draft.location.trim())
            put(CalendarContract.Events.DESCRIPTION, draft.description.trim())
            put(CalendarContract.Events.ALL_DAY, if (draft.allDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, tzId)
            put(CalendarContract.Events.DTSTART, startMillis)
            if (rrule != null) {
                put(CalendarContract.Events.RRULE, rrule)
                putNull(CalendarContract.Events.DTEND)
                val durationValue = if (draft.allDay) {
                    CalendarTimeRules.formatAllDayRruleDuration(draft.startDate, draft.endDate)
                } else {
                    val durationSeconds = ((endMillis - startMillis) / 1000L).coerceAtLeast(60L)
                    "PT${durationSeconds}S"
                }
                put(CalendarContract.Events.DURATION, durationValue)
            } else {
                putNull(CalendarContract.Events.RRULE)
                putNull(CalendarContract.Events.DURATION)
                put(CalendarContract.Events.DTEND, endMillis)
            }
        }
    }


    private companion object {
        const val OBSERVER_DEBOUNCE_MS = 250L
        const val DEFAULT_CALENDAR_COLOR = 0xFFC63434.toInt()
        const val REMINDER_EVENT_SELECTION = "${CalendarContract.Reminders.EVENT_ID} = ?"
        val EVENT_WRITE_PROJECTION = arrayOf(
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_TIMEZONE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.RRULE,
            CalendarContract.Events.DURATION,
        )

        val CALENDAR_PROJECTION = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.IS_PRIMARY,
        )

        val INSTANCE_PROJECTION = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.RRULE,
            CalendarContract.Instances.DISPLAY_COLOR,
        )

        val EVENT_PROJECTION = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_TIMEZONE,
            CalendarContract.Events.RRULE,
            CalendarContract.Events.DURATION,
        )

        val REMINDER_PROJECTION = arrayOf(
            CalendarContract.Reminders.MINUTES,
            CalendarContract.Reminders.METHOD,
        )
    }
}
