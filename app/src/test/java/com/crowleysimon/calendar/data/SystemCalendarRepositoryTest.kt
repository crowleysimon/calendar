package com.crowleysimon.calendar.data

import android.content.ContentProvider
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SystemCalendarRepositoryTest {
    private lateinit var provider: FakeCalendarContentProvider
    private lateinit var repo: SystemCalendarRepository

    @Before
    fun setUp() {
        provider = Robolectric.setupContentProvider(
            FakeCalendarContentProvider::class.java,
            CalendarContract.AUTHORITY,
        )
        repo = SystemCalendarRepository(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun readsCalendarsAndCreatesUpdatesDeletesEventWhilePreservingUntouchedRemindersAndRrule() = runTest {
        val calendars = repo.observeCalendars().first()
        assertEquals(1, calendars.size)
        assertEquals("Personal", calendars.single().displayName)
        assertTrue(calendars.single().isWritable)

        val zone = ZoneId.of("Australia/Brisbane")
        val draft = EventDraft(
            calendarId = 1L,
            title = "Dentist",
            location = "Queen St",
            description = "Checkup",
            allDay = false,
            startDate = LocalDate.of(2026, 12, 12),
            startTime = LocalTime.of(14, 0),
            endDate = LocalDate.of(2026, 12, 12),
            endTime = LocalTime.of(15, 0),
            timeZone = zone,
            recurrence = RecurrenceOption.CUSTOM,
            existingRawRrule = "FREQ=WEEKLY;INTERVAL=2;BYDAY=SA",
            reminder = ReminderSelection.Minutes(15),
        )

        val id = repo.createEvent(draft)
        // Simulate a second synced reminder on the event.
        provider.addReminder(id, 60)

        val beforeUpdate = repo.getEventDetail(id, 1000L, 2000L)
        assertNotNull(beforeUpdate)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=SA", beforeUpdate!!.rrule)
        assertEquals(listOf(15, 60), beforeUpdate.reminders.map { it.minutesBefore })

        // Update title only with ReminderSelection.Unchanged & CUSTOM recurrence.
        repo.updateEvent(
            id,
            draft.copy(title = "Dentist Follow-up", reminder = ReminderSelection.Unchanged),
        )
        val afterUpdate = repo.getEventDetail(id, 1000L, 2000L)!!
        assertEquals("Dentist Follow-up", afterUpdate.title)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=SA", afterUpdate.rrule)
        assertEquals(listOf(15, 60), afterUpdate.reminders.map { it.minutesBefore })

        // Explicitly changing reminder replaces previous rows.
        repo.updateEvent(id, draft.copy(reminder = ReminderSelection.Minutes(30)))
        assertEquals(listOf(30), repo.getEventDetail(id, 1000L, 2000L)!!.reminders.map { it.minutesBefore })

        repo.deleteEvent(id)
        assertNull(repo.getEventDetail(id, 1000L, 2000L))
    }

    @Test
    fun recurringTimedAndAllDayEventsPreserveDurationOnReload() = runTest {
        val zone = ZoneId.of("Australia/Brisbane")
        val timedRecurring = EventDraft(
            calendarId = 1L,
            title = "Workshop",
            location = "",
            description = "",
            allDay = false,
            startDate = LocalDate.of(2026, 12, 12),
            startTime = LocalTime.of(10, 0),
            endDate = LocalDate.of(2026, 12, 12),
            endTime = LocalTime.of(12, 0),
            timeZone = zone,
            recurrence = RecurrenceOption.WEEKLY,
            reminder = ReminderSelection.None,
        )
        val timedId = repo.createEvent(timedRecurring)
        val timedDetail = repo.getEventDetail(timedId, 0L, 0L)!!
        assertEquals(2L * 3_600_000L, timedDetail.masterEndMillis - timedDetail.masterStartMillis)

        val allDayRecurring = EventDraft(
            calendarId = 1L,
            title = "Retreat",
            location = "",
            description = "",
            allDay = true,
            startDate = LocalDate.of(2026, 12, 12),
            startTime = LocalTime.of(9, 0),
            endDate = LocalDate.of(2026, 12, 14),
            endTime = LocalTime.of(10, 0),
            timeZone = zone,
            recurrence = RecurrenceOption.YEARLY,
            reminder = ReminderSelection.None,
        )
        val allDayId = repo.createEvent(allDayRecurring)
        val allDayDetail = repo.getEventDetail(allDayId, 0L, 0L)!!
        assertEquals(3L * 86_400_000L, allDayDetail.masterEndMillis - allDayDetail.masterStartMillis)
    }

    @Test
    fun timedEventPreservesNonLocalTimeZoneAndAllDayStaysUtc() = runTest {
        val nyZone = ZoneId.of("America/New_York")
        val nyDate = LocalDate.of(2026, 12, 13)
        val nyDraft = EventDraft(
            calendarId = 1L,
            title = "NYC Call",
            location = "",
            description = "",
            allDay = false,
            startDate = nyDate,
            startTime = LocalTime.of(9, 0),
            endDate = nyDate,
            endTime = LocalTime.of(10, 0),
            timeZone = nyZone,
            recurrence = RecurrenceOption.NONE,
            reminder = ReminderSelection.None,
        )
        val timedId = repo.createEvent(nyDraft)
        val reloaded = repo.getEventDetail(timedId, 0L, 0L)!!
        assertEquals("America/New_York", reloaded.timeZoneId)
        assertEquals(
            CalendarTimeRules.timedMillis(nyDate, LocalTime.of(9, 0), nyZone),
            reloaded.masterStartMillis,
        )

        repo.updateEvent(timedId, nyDraft.copy(title = "NYC Call Updated"))
        val afterUpdate = repo.getEventDetail(timedId, 0L, 0L)!!
        assertEquals("America/New_York", afterUpdate.timeZoneId)
        assertEquals(
            CalendarTimeRules.timedMillis(nyDate, LocalTime.of(9, 0), nyZone),
            afterUpdate.masterStartMillis,
        )

        val allDayId = repo.createEvent(nyDraft.copy(title = "Holiday", allDay = true))
        val allDayDetail = repo.getEventDetail(allDayId, 0L, 0L)!!
        assertEquals("Z", allDayDetail.timeZoneId)
    }

    class FakeCalendarContentProvider : ContentProvider() {
        companion object {
            var zeroUpdates = false
            var zeroDeletes = false
            var nullReminderInsert = false
            var failNextBatch: Throwable? = null
            var uidLookupFailure: Throwable? = null

            fun resetFlags() {
                zeroUpdates = false
                zeroDeletes = false
                nullReminderInsert = false
                failNextBatch = null
                uidLookupFailure = null
            }
        }
        private var nextEventId = 10L
        private val events = linkedMapOf<Long, ContentValues>()
        private val reminders = linkedMapOf<Long, MutableList<Pair<Int, Int>>>()

        fun addReminder(eventId: Long, minutes: Int) {
            reminders.getOrPut(eventId) { mutableListOf() }.add(minutes to CalendarContract.Reminders.METHOD_ALERT)
        }

        fun eventCount(): Int = events.size
        fun forgetEvent(eventId: Long) { events.remove(eventId) }

        override fun onCreate(): Boolean {
            resetFlags()
            return true
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? {
            val path = uri.path.orEmpty()
            return when {
                path.startsWith("/calendars") -> {
                    MatrixCursor(projection!!).apply {
                        addRow(
                            arrayOf<Any?>(
                                1L,
                                "Personal",
                                "user@example.com",
                                "com.google",
                                0xFFC63434.toInt(),
                                CalendarContract.Calendars.CAL_ACCESS_OWNER,
                                1,
                                1,
                            ),
                        )
                    }
                }

                path == "/events" && selection == "${CalendarContract.Events.UID_2445} = ?" -> {
                    uidLookupFailure?.let { throw it }
                    val uid = selectionArgs!!.single()
                    MatrixCursor(projection!!).apply {
                        events.filterValues { it.getAsString(CalendarContract.Events.UID_2445) == uid }
                            .keys.forEach { addRow(arrayOf<Any?>(it)) }
                    }
                }

                path.startsWith("/events/") -> {
                    val id = ContentUris.parseId(uri)
                    val row = events[id] ?: return MatrixCursor(projection!!)
                    if (projection!![0] == CalendarContract.Events.CALENDAR_ID) {
                        return MatrixCursor(projection).apply { addRow(projection.map { row.get(it) }.toTypedArray()) }
                    }
                    MatrixCursor(projection!!).apply {
                        addRow(
                            arrayOf<Any?>(
                                id,
                                row.getAsLong(CalendarContract.Events.CALENDAR_ID),
                                row.getAsString(CalendarContract.Events.TITLE),
                                row.getAsString(CalendarContract.Events.EVENT_LOCATION),
                                row.getAsString(CalendarContract.Events.DESCRIPTION),
                                row.getAsLong(CalendarContract.Events.DTSTART),
                                row.getAsLong(CalendarContract.Events.DTEND),
                                row.getAsInteger(CalendarContract.Events.ALL_DAY),
                                row.getAsString(CalendarContract.Events.EVENT_TIMEZONE),
                                row.getAsString(CalendarContract.Events.RRULE),
                                row.getAsString(CalendarContract.Events.DURATION),
                            ),
                        )
                    }
                }

                path.startsWith("/reminders") -> {
                    val eventId = selectionArgs?.firstOrNull()?.toLongOrNull()
                    MatrixCursor(projection!!).apply {
                        reminders[eventId].orEmpty().sortedBy { it.first }.forEach { (min, method) ->
                            addRow(arrayOf<Any?>(min, method))
                        }
                    }
                }

                else -> MatrixCursor(projection ?: emptyArray())
            }
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            val path = uri.path.orEmpty()
            val cv = ContentValues(values)
            return when {
                path.startsWith("/events") -> {
                    val id = nextEventId++
        events[id] = ContentValues(values)
                    ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
                }

                path.startsWith("/reminders") -> {
                    if (nullReminderInsert) {
                        nullReminderInsert = false
                        return null
                    }
                    val eventId = cv.getAsLong(CalendarContract.Reminders.EVENT_ID)
                    val minutes = cv.getAsInteger(CalendarContract.Reminders.MINUTES)
                    val method = cv.getAsInteger(CalendarContract.Reminders.METHOD)
                    reminders.getOrPut(eventId) { mutableListOf() }.add(minutes to method)
                    ContentUris.withAppendedId(CalendarContract.Reminders.CONTENT_URI, eventId)
                }

                else -> null
            }
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            if (zeroUpdates) {
                zeroUpdates = false
                return 0
            }
            val id = ContentUris.parseId(uri)
            if (id !in events) return 0
            events[id] = ContentValues(values)
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            if (zeroDeletes) return 0
            val path = uri.path.orEmpty()
            return when {
                path.startsWith("/events/") -> {
                    val id = ContentUris.parseId(uri)
                    reminders.remove(id)
                    if (events.remove(id) != null) 1 else 0
                }

                path.startsWith("/reminders") -> {
                    val eventId = selectionArgs?.firstOrNull()?.toLongOrNull()
                    if (eventId != null) reminders.remove(eventId)?.size ?: 0 else 0
                }

                else -> 0
            }
        }

        override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> {
            failNextBatch?.let {
                failNextBatch = null
                throw it
            }
            val results = ArrayList<ContentProviderResult>()
            operations.forEachIndexed { index, operation ->
                results += operation.apply(this, results.toTypedArray(), index)
            }
            return results.toTypedArray()
        }

        override fun getType(uri: Uri): String? = null
    }
}
