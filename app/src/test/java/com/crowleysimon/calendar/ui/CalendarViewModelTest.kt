package com.crowleysimon.calendar.ui

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.data.ScheduledReminder
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val zone = ZoneId.of("Australia/Brisbane")
    private val clock = Clock.fixed(Instant.parse("2026-12-11T23:00:00Z"), zone)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createStore(scope: kotlinx.coroutines.CoroutineScope) = SettingsStore(
        PreferenceDataStoreFactory.create(scope = scope) {
            File(tempFolder.root, "vm-${UUID.randomUUID()}.preferences_pb")
        },
    )

    @Test
    fun reschedulesRemindersOnInitialization() = runTest(testDispatcher) {
        val repo = object : CalendarRepository {
            override fun observeCalendars(): Flow<List<DeviceCalendar>> = flowOf(emptyList())
            override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> =
                flowOf(emptyList())
            override suspend fun getEventDetail(eventId: Long, instanceStartMillis: Long, instanceEndMillis: Long): EventDetail? = null
            override suspend fun searchInstances(query: String, startMillis: Long, endMillis: Long, hiddenCalendarIds: Set<Long>): List<EventInstance> = emptyList()
            override suspend fun createEvent(draft: EventDraft): Long = 1L
            override suspend fun updateEvent(eventId: Long, draft: EventDraft) = Unit
            override suspend fun deleteEvent(eventId: Long) = Unit
            override suspend fun getUpcomingReminders(fromMillis: Long, toMillis: Long, hiddenCalendarIds: Set<Long>, zone: ZoneId): List<ScheduledReminder> = emptyList()
        }
        val scheduler = FakeReminderScheduler()

        CalendarViewModel(repo, createStore(backgroundScope), scheduler, clock, SavedStateHandle())
        advanceUntilIdle()

        assertEquals(1, scheduler.rescheduleCount)
    }

    @Test
    fun notificationRestorationExplicitlyReconcilesPersistedClaims() = runTest(testDispatcher) {
        val scheduler = FakeReminderScheduler()
        val vm = CalendarViewModel(
            com.crowleysimon.calendar.testing.FakeCalendarRepository(),
            createStore(backgroundScope),
            scheduler,
            clock,
            SavedStateHandle(),
        )

        vm.restorePendingReminderNotifications()
        advanceUntilIdle()

        assertEquals(1, scheduler.restorationCount)
        assertEquals(1, scheduler.rescheduleCount)
    }

    @Test
    fun staleSearchQueryDoesNotOverwriteNewerOrClearedSearch() = runTest(testDispatcher) {
        val firstDeferred = CompletableDeferred<List<EventInstance>>()
        val secondDeferred = CompletableDeferred<List<EventInstance>>()
        val repo = object : CalendarRepository {
            override fun observeCalendars(): Flow<List<DeviceCalendar>> = flowOf(emptyList())
            override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> =
                flowOf(emptyList())
            override suspend fun getEventDetail(eventId: Long, instanceStartMillis: Long, instanceEndMillis: Long): EventDetail? = null
            override suspend fun searchInstances(query: String, startMillis: Long, endMillis: Long, hiddenCalendarIds: Set<Long>): List<EventInstance> =
                if (query == "a") firstDeferred.await() else secondDeferred.await()
            override suspend fun createEvent(draft: EventDraft): Long = 1L
            override suspend fun updateEvent(eventId: Long, draft: EventDraft) = Unit
            override suspend fun deleteEvent(eventId: Long) = Unit
            override suspend fun getUpcomingReminders(fromMillis: Long, toMillis: Long, hiddenCalendarIds: Set<Long>, zone: ZoneId): List<ScheduledReminder> = emptyList()
        }

        val vm = CalendarViewModel(repo, createStore(backgroundScope), FakeReminderScheduler(), clock, SavedStateHandle())
        val staleResult = EventInstance(1L, 1L, 0, "P", "Alpha", "", "", 100L, 200L, false, false, true)
        val freshResult = EventInstance(2L, 1L, 0, "P", "Abacus", "", "", 100L, 200L, false, false, true)

        vm.updateSearchQuery("a")
        vm.updateSearchQuery("ab")
        secondDeferred.complete(listOf(freshResult))
        advanceUntilIdle()
        assertEquals(listOf(2L), vm.searchResults.value.map { it.eventId })

        firstDeferred.complete(listOf(staleResult))
        advanceUntilIdle()
        assertEquals(listOf(2L), vm.searchResults.value.map { it.eventId })

        vm.clearSearch()
        assertEquals("", vm.searchQuery.value)
        assertEquals(emptyList<EventInstance>(), vm.searchResults.value)
    }

    @Test
    fun respectsProviderHiddenCalendarsUntilUserOverrides() = runTest(testDispatcher) {
        val today = LocalDate.of(2026, 12, 12)
        val hiddenCal = DeviceCalendar(2L, "Birthdays", "u", "g", 0, isVisibleInProvider = false, isWritable = false)
        val event = EventInstance(
            eventId = 9L,
            calendarId = 2L,
            calendarColor = 0,
            calendarName = "Birthdays",
            title = "Alex Birthday",
            location = "",
            description = "",
            startMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 0), zone),
            endMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
            allDay = false,
            isRecurring = false,
            isWritable = false,
        )
        val repo = object : CalendarRepository {
            override fun observeCalendars(): Flow<List<DeviceCalendar>> = flowOf(listOf(hiddenCal))
            override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> =
                flowOf(listOf(event))
            override suspend fun getEventDetail(eventId: Long, instanceStartMillis: Long, instanceEndMillis: Long): EventDetail? = null
            override suspend fun searchInstances(query: String, startMillis: Long, endMillis: Long, hiddenCalendarIds: Set<Long>): List<EventInstance> = emptyList()
            override suspend fun createEvent(draft: EventDraft): Long = 1L
            override suspend fun updateEvent(eventId: Long, draft: EventDraft) = Unit
            override suspend fun deleteEvent(eventId: Long) = Unit
            override suspend fun getUpcomingReminders(fromMillis: Long, toMillis: Long, hiddenCalendarIds: Set<Long>, zone: ZoneId): List<ScheduledReminder> = emptyList()
        }

        val vm = CalendarViewModel(repo, createStore(backgroundScope), FakeReminderScheduler(), clock, SavedStateHandle())
        val initial = vm.uiState.first { it.calendars.isNotEmpty() }
        assertEquals(setOf(2L), initial.hiddenCalendarIds)
        assertEquals(emptyList<Pair<LocalDate, List<*>>>(), initial.agendaDays)

        vm.toggleCalendarVisibility(2L)
        val afterToggle = vm.uiState.first { it.calendars.isNotEmpty() && it.hiddenCalendarIds.isEmpty() }
        assertEquals(1, afterToggle.agendaDays.size)
    }

    @Test
    fun savedStateHandleRestoresSelectedDateAndActiveTab() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val repo = object : CalendarRepository {
            override fun observeCalendars(): Flow<List<DeviceCalendar>> = flowOf(emptyList())
            override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> =
                flowOf(emptyList())
            override suspend fun getEventDetail(eventId: Long, instanceStartMillis: Long, instanceEndMillis: Long): EventDetail? = null
            override suspend fun searchInstances(query: String, startMillis: Long, endMillis: Long, hiddenCalendarIds: Set<Long>): List<EventInstance> = emptyList()
            override suspend fun createEvent(draft: EventDraft): Long = 1L
            override suspend fun updateEvent(eventId: Long, draft: EventDraft) = Unit
            override suspend fun deleteEvent(eventId: Long) = Unit
            override suspend fun getUpcomingReminders(fromMillis: Long, toMillis: Long, hiddenCalendarIds: Set<Long>, zone: ZoneId): List<ScheduledReminder> = emptyList()
        }
        val store = createStore(backgroundScope)
        val vm1 = CalendarViewModel(repo, store, FakeReminderScheduler(), clock, handle)
        val target = LocalDate.of(2027, 1, 15)
        vm1.selectDate(target)
        vm1.selectTab(HomeTab.MONTH)

        val vm2 = CalendarViewModel(repo, store, FakeReminderScheduler(), clock, handle)
        assertEquals(target, vm2.uiState.first().selectedDate)
        assertEquals(HomeTab.MONTH, vm2.uiState.first().activeTab)
    }

    @Test
    fun recreatedViewModelRestoresSearchQueryAndMatchingResults() = runTest(testDispatcher) {
        val match = EventInstance(
            eventId = 10L,
            calendarId = 1L,
            calendarColor = 0,
            calendarName = "Personal",
            title = "Team Standup",
            location = "Room 4B",
            description = "Morning sync",
            startMillis = 100L,
            endMillis = 200L,
            allDay = false,
            isRecurring = false,
            isWritable = true,
        )
        val hiddenMatch = match.copy(
            eventId = 11L,
            calendarId = 2L,
            calendarName = "Work",
            title = "Standup Planning",
        )
        val calendars = listOf(
            DeviceCalendar(1L, "Personal", "user@example.com", "personal", 0, isVisibleInProvider = true, isWritable = true),
            DeviceCalendar(2L, "Work", "user@example.com", "work", 0, isVisibleInProvider = true, isWritable = true),
        )
        val searchedQueries = mutableListOf<String>()
        val searchedHiddenIds = mutableListOf<Set<Long>>()
        val repo = object : CalendarRepository {
            override fun observeCalendars(): Flow<List<DeviceCalendar>> = flowOf(calendars)
            override fun observeInstances(startMillis: Long, endMillis: Long): Flow<List<EventInstance>> =
                flowOf(emptyList())
            override suspend fun getEventDetail(eventId: Long, instanceStartMillis: Long, instanceEndMillis: Long): EventDetail? = null
            override suspend fun searchInstances(query: String, startMillis: Long, endMillis: Long, hiddenCalendarIds: Set<Long>): List<EventInstance> {
                searchedQueries.add(query)
                searchedHiddenIds.add(hiddenCalendarIds)
                return listOf(match, hiddenMatch).filter {
                    query == "Standup" && it.calendarId !in hiddenCalendarIds
                }
            }
            override suspend fun createEvent(draft: EventDraft): Long = 1L
            override suspend fun updateEvent(eventId: Long, draft: EventDraft) = Unit
            override suspend fun deleteEvent(eventId: Long) = Unit
            override suspend fun getUpcomingReminders(fromMillis: Long, toMillis: Long, hiddenCalendarIds: Set<Long>, zone: ZoneId): List<ScheduledReminder> = emptyList()
        }
        val store = createStore(backgroundScope)
        store.setCalendarHidden(2L, true)
        val handle = SavedStateHandle()
        val original = CalendarViewModel(repo, store, FakeReminderScheduler(), clock, handle)
        original.updateSearchQuery("Standup")
        advanceUntilIdle()

        val recreated = CalendarViewModel(repo, store, FakeReminderScheduler(), clock, handle)
        advanceUntilIdle()

        assertEquals("Standup", recreated.searchQuery.value)
        assertEquals(listOf(10L), recreated.searchResults.value.map { it.eventId })
        assertEquals(listOf("Standup", "Standup"), searchedQueries)
        assertEquals(listOf(setOf(2L), setOf(2L)), searchedHiddenIds)
    }
}
