package com.crowleysimon.calendar.data

import android.provider.CalendarContract
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.data.SystemCalendarRepositoryTest.FakeCalendarContentProvider
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.ui.CalendarViewModel
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarWriteFailureTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var repository: SystemCalendarRepository
    private lateinit var provider: FakeCalendarContentProvider

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        provider = org.robolectric.Robolectric.setupContentProvider(FakeCalendarContentProvider::class.java, CalendarContract.AUTHORITY)
        FakeCalendarContentProvider.zeroUpdates = false
        FakeCalendarContentProvider.zeroDeletes = false
        FakeCalendarContentProvider.nullReminderInsert = false
        FakeCalendarContentProvider.failNextBatch = null
        FakeCalendarContentProvider.uidLookupFailure = null
        repository = SystemCalendarRepository(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() {
        FakeCalendarContentProvider.resetFlags()
        Dispatchers.resetMain()
    }

    private fun draft(title: String = "Dentist") = EventDraft(
        calendarId = 1L, title = title, location = "", description = "", allDay = false,
        startDate = LocalDate.of(2026, 12, 12), startTime = LocalTime.of(10, 0),
        endDate = LocalDate.of(2026, 12, 12), endTime = LocalTime.of(11, 0),
        timeZone = ZoneId.of("UTC"), recurrence = RecurrenceOption.NONE,
        existingRawRrule = null, reminder = ReminderSelection.Minutes(15),
    )

    private suspend fun createEvent() = repository.createEvent(draft())

    @Test
    fun zeroRowUpdateIsNotReportedAsSuccessful() = runTest {
        val id = createEvent()
        FakeCalendarContentProvider.zeroUpdates = true
        val error = assertThrows(CalendarWriteException::class.java) {
            kotlinx.coroutines.runBlocking { repository.updateEvent(id, draft("Lost")) }
        }
        assertEquals(CalendarWriteFailure.PARTIAL_RECOVERED, error.failure)
        assertEquals("Dentist", repository.getEventDetail(id, 0, 0)!!.title)
    }

    @Test
    fun zeroRowCompensationDeleteIsNotReportedAsRecovered() = runTest {
        val id = createEvent()
        FakeCalendarContentProvider.zeroDeletes = true
        val error = assertThrows(CalendarWriteException::class.java) {
            kotlinx.coroutines.runBlocking { repository.updateEvent(id, draft("Changed")) }
        }
        assertEquals(CalendarWriteFailure.PARTIAL_UNRECOVERED, error.failure)
        assertEquals("Dentist", repository.getEventDetail(id, 0, 0)!!.title)
        assertEquals(listOf(15), repository.getEventDetail(id, 0, 0)!!.reminders.map { it.minutesBefore })
    }

    @Test
    fun zeroRowDeleteForMissingEventIsNotFound() = runTest {
        val id = createEvent()
        provider.forgetEvent(id)
        FakeCalendarContentProvider.zeroDeletes = true
        val error = assertThrows(CalendarWriteException::class.java) {
            kotlinx.coroutines.runBlocking { repository.deleteEvent(id) }
        }
        assertEquals(CalendarWriteFailure.NOT_FOUND, error.failure)
        assertNull(repository.getEventDetail(id, 0, 0))
    }

    @Test
    fun failedReminderReplacementRestoresProviderSnapshots() = runTest {
        val id = createEvent()
        FakeCalendarContentProvider.nullReminderInsert = true
        val error = assertThrows(CalendarWriteException::class.java) {
            kotlinx.coroutines.runBlocking {
                repository.updateEvent(id, draft("Updated").copy(reminder = ReminderSelection.Minutes(5)))
            }
        }
        assertEquals(CalendarWriteFailure.PARTIAL_RECOVERED, error.failure)
        val restored = repository.getEventDetail(id, 0, 0)!!
        assertEquals("Dentist", restored.title)
        assertEquals(listOf(15), restored.reminders.map { it.minutesBefore })
    }

    @Test
    fun failedCreateReminderCompensatesByDeletingCreatedEvent() = runTest {
        FakeCalendarContentProvider.nullReminderInsert = true
        val error = assertThrows(CalendarWriteException::class.java) {
            kotlinx.coroutines.runBlocking { createEvent() }
        }
        assertEquals(CalendarWriteFailure.PARTIAL_RECOVERED, error.failure)
        assertEquals(0, provider.eventCount())
    }

    @Test
    fun failedCreateBatchAndUidLookupPreserveTypedFailureForSave() = runTest {
        val batchFailure = IllegalStateException("Batch failed")
        val lookupFailure = SecurityException("Compensation lookup denied")
        FakeCalendarContentProvider.failNextBatch = batchFailure
        FakeCalendarContentProvider.uidLookupFailure = lookupFailure
        val settings = SettingsStore(PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempFolder.root, "${UUID.randomUUID()}.preferences_pb")
        })
        val viewModel = CalendarViewModel(
            repository,
            settings,
            FakeReminderScheduler(),
            Clock.fixed(Instant.ofEpochMilli(1_700_000_000_000L), ZoneId.of("UTC")),
            SavedStateHandle(),
        )

        val result = viewModel.saveEvent(null, draft())

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as CalendarWriteException
        assertEquals(CalendarWriteFailure.PARTIAL_UNRECOVERED, error.failure)
        assertSame(batchFailure, error.cause)
        assertEquals(listOf<Throwable>(lookupFailure), error.cause!!.suppressed.toList())
    }
}
