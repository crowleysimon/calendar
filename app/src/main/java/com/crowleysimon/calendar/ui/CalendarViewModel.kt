package com.crowleysimon.calendar.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.CalendarWriteException
import com.crowleysimon.calendar.data.CalendarWriteFailure
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.reminders.ReminderScheduler
import com.crowleysimon.calendar.reminders.ScheduleReason
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.settings.effectiveHiddenCalendarIds
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CalendarUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val activeTab: HomeTab = HomeTab.AGENDA,
    val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val hintBarStyle: HintBarStyle = HintBarStyle.DEFAULT,
    val defaultTab: HomeTab = HomeTab.AGENDA,
    val defaultReminderMinutes: Int = SettingsStore.DEFAULT_REMINDER_MINUTES,
    val defaultCalendarId: Long? = null,
    val calendars: List<DeviceCalendar> = emptyList(),
    val hiddenCalendarIds: Set<Long> = emptySet(),
    val eventsByDay: Map<LocalDate, List<DayEventItem>> = emptyMap(),
    val zone: ZoneId = ZoneId.systemDefault(),
) {
    val writableCalendars: List<DeviceCalendar>
        get() = calendars.filter { it.isWritable && it.id !in hiddenCalendarIds }

    val preferredWritableCalendarId: Long?
        get() = defaultCalendarId?.takeIf { id -> writableCalendars.any { it.id == id } }
            ?: writableCalendars.firstOrNull { it.isPrimary }?.id
            ?: writableCalendars.firstOrNull()?.id

    val agendaDays: List<Pair<LocalDate, List<DayEventItem>>>
        get() = eventsByDay.entries
            .filter { (date, items) -> !date.isBefore(today) && items.isNotEmpty() }
            .sortedBy { it.key }
            .map { it.key to it.value }

    val selectedDayEvents: List<DayEventItem>
        get() = eventsByDay[selectedDate].orEmpty()

    val eventDates: Set<LocalDate>
        get() = eventsByDay.entries.filter { it.value.isNotEmpty() }.map { it.key }.toSet()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repository: CalendarRepository,
    private val settingsStore: SettingsStore,
    private val reminderScheduler: ReminderScheduler,
    internal val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val refreshNonce = MutableStateFlow(0)
    private val _selectedDate = MutableStateFlow(
        savedStateHandle.get<Long>(KEY_SELECTED_DATE_EPOCH)?.let(LocalDate::ofEpochDay)
            ?: LocalDate.now(clock),
    )
    private val _activeTab = MutableStateFlow<HomeTab?>(
        savedStateHandle.get<String>(KEY_ACTIVE_TAB)?.let { raw ->
            runCatching { HomeTab.valueOf(raw) }.getOrNull()
        },
    )

    private var searchJob: Job? = null
    private val _searchQuery = MutableStateFlow(
        savedStateHandle.get<String>(KEY_SEARCH_QUERY).orEmpty(),
    )
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<EventInstance>>(emptyList())
    val searchResults: StateFlow<List<EventInstance>> = _searchResults.asStateFlow()

    private val _searchLoading = MutableStateFlow(false)
    val searchLoading: StateFlow<Boolean> = _searchLoading.asStateFlow()

    private val clockInvalidation = MutableStateFlow(0)
    private val clockTicks = flow {
        while (true) {
            emit(Unit)
            val nextMidnight = LocalDate.now(clock).plusDays(1).atStartOfDay(clock.zone).toInstant().toEpochMilli()
            val waitMs = (nextMidnight - clock.millis() + 1_000L).coerceIn(5_000L, 6L * 60L * 60L * 1000L)
            delay(waitMs)
        }
    }
    private val todayFlow: Flow<LocalDate> = combine(clockTicks, clockInvalidation) { _, _ -> LocalDate.now(clock) }

    private val calendarsFlow: Flow<List<DeviceCalendar>> = refreshNonce
        .flatMapLatest { repository.observeCalendars() }

    private val instancesFlow: Flow<List<EventInstance>> = combine(
        refreshNonce,
        todayFlow,
        _selectedDate,
    ) { _, today, selected ->
        val anchorStart = minOf(today, selected.withDayOfMonth(1)).minusDays(14)
        val anchorEnd = maxOf(today.plusDays(AGENDA_LOOKAHEAD_DAYS), selected.withDayOfMonth(1).plusMonths(2))
        val startMillis = anchorStart.atStartOfDay(clock.zone).toInstant().toEpochMilli()
        val endMillis = anchorEnd.atStartOfDay(clock.zone).toInstant().toEpochMilli()
        startMillis to endMillis
    }.flatMapLatest { (startMillis, endMillis) ->
        repository.observeInstances(startMillis, endMillis)
    }

    private data class SettingsSnapshot(
        val defaultTab: HomeTab,
        val defaultReminderMinutes: Int,
        val weekStartDay: DayOfWeek,
        val hintBarStyle: HintBarStyle,
        val hiddenCalendarIds: Set<Long>,
        val shownCalendarIds: Set<Long>,
        val defaultCalendarId: Long?,
    )

    private val settingsFlow: Flow<SettingsSnapshot> = combine(
        settingsStore.defaultTab,
        settingsStore.defaultReminderMinutes,
        settingsStore.weekStartDay,
        settingsStore.hintBarStyle,
        combine(
            settingsStore.hiddenCalendarIds,
            settingsStore.shownCalendarIds,
            settingsStore.defaultCalendarId,
        ) { h, s, d -> Triple(h, s, d) },
    ) { tab, reminder, weekStart, hintStyle, (hidden, shown, defaultCal) ->
        SettingsSnapshot(
            defaultTab = tab,
            defaultReminderMinutes = reminder,
            weekStartDay = weekStart,
            hintBarStyle = hintStyle,
            hiddenCalendarIds = hidden,
            shownCalendarIds = shown,
            defaultCalendarId = defaultCal,
        )
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        todayFlow,
        _selectedDate,
        _activeTab,
        combine(calendarsFlow, instancesFlow) { c, i -> c to i },
        settingsFlow,
    ) { today, selectedDate, chosenTab, (calendars, instances), settings ->
        val effectiveHidden = effectiveHiddenCalendarIds(
            calendars = calendars,
            hiddenOverrides = settings.hiddenCalendarIds,
            shownOverrides = settings.shownCalendarIds,
        )
        val visibleInstances = instances.filterNot { it.calendarId in effectiveHidden }
        CalendarUiState(
            loading = false,
            today = today,
            selectedDate = selectedDate,
            activeTab = chosenTab ?: settings.defaultTab,
            weekStartDay = settings.weekStartDay,
            hintBarStyle = settings.hintBarStyle,
            defaultTab = settings.defaultTab,
            defaultReminderMinutes = settings.defaultReminderMinutes,
            defaultCalendarId = settings.defaultCalendarId,
            calendars = calendars,
            hiddenCalendarIds = effectiveHidden,
            eventsByDay = CalendarTimeRules.expandInstancesByDay(visibleInstances, clock.zone),
            zone = clock.zone,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000L),
        CalendarUiState(
            loading = true,
            today = LocalDate.now(clock),
            selectedDate = _selectedDate.value,
            activeTab = _activeTab.value ?: HomeTab.AGENDA,
            zone = clock.zone,
        ),
    )

    init {
        viewModelScope.launch {
            reminderScheduler.rescheduleAll()
        }
        if (_searchQuery.value.isNotBlank()) {
            launchSearch(_searchQuery.value)
        }
    }

    val reminderStatus = reminderScheduler.operationalState

    fun onClockChanged() {
        clockInvalidation.update { it + 1 }
        refresh(false)
    }

    fun restorePendingReminderNotifications() {
        viewModelScope.launch { reminderScheduler.restorePendingReminders() }
    }

    fun refresh(schedule: Boolean = true) {
        refreshNonce.value += 1
        if (schedule) {
            viewModelScope.launch { reminderScheduler.rescheduleAll(ScheduleReason.CLOCK_CHANGE) }
        }
    }

    fun selectTab(tab: HomeTab) {
        _activeTab.value = tab
        savedStateHandle[KEY_ACTIVE_TAB] = tab.name
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        savedStateHandle[KEY_SELECTED_DATE_EPOCH] = date.toEpochDay()
    }

    fun stepDay(deltaDays: Long) {
        selectDate(_selectedDate.value.plusDays(deltaDays))
    }

    fun stepMonth(deltaMonths: Long) {
        val current = _selectedDate.value
        val targetYm = YearMonth.from(current).plusMonths(deltaMonths)
        val clampedDay = current.dayOfMonth.coerceAtMost(targetYm.lengthOfMonth())
        selectDate(targetYm.atDay(clampedDay))
    }

    fun jumpToToday() {
        selectDate(LocalDate.now(clock))
    }

    fun jumpToDate(date: LocalDate) {
        selectDate(date)
        if (uiState.value.activeTab != HomeTab.MONTH) {
            selectTab(HomeTab.DAY)
        }
    }

    fun openDayFromMonth(date: LocalDate) {
        selectDate(date)
        selectTab(HomeTab.DAY)
    }

    suspend fun loadEventDetail(
        eventId: Long,
        instanceStartMillis: Long,
        instanceEndMillis: Long,
    ): EventDetail? = repository.getEventDetail(eventId, instanceStartMillis, instanceEndMillis)

    suspend fun saveEvent(eventId: Long?, draft: EventDraft): Result<Long> = runCatching {
        val id = if (eventId == null) {
            repository.createEvent(draft)
        } else {
            repository.updateEvent(eventId, draft)
            eventId
        }
        refresh()
        id
    }.onFailure { error ->
        if (error is CalendarWriteException && error.failure in (
            setOf(CalendarWriteFailure.PARTIAL_RECOVERED, CalendarWriteFailure.PARTIAL_UNRECOVERED)
        )) refresh()
    }

    suspend fun deleteEvent(eventId: Long): Result<Unit> = runCatching {
        repository.deleteEvent(eventId)
        refresh()
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchJob = null
        _searchQuery.value = ""
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        _searchResults.value = emptyList()
        _searchLoading.value = false
    }

    fun updateSearchQuery(query: String) {
        searchJob?.cancel()
        _searchQuery.value = query
        savedStateHandle[KEY_SEARCH_QUERY] = query
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _searchLoading.value = false
            return
        }
        launchSearch(query)
    }

    private fun launchSearch(query: String) {
        searchJob = viewModelScope.launch {
            _searchLoading.value = true
            val today = LocalDate.now(clock)
            val startMillis = today.minusYears(1).atStartOfDay(clock.zone).toInstant().toEpochMilli()
            val endMillis = today.plusYears(2).atStartOfDay(clock.zone).toInstant().toEpochMilli()
            val hidden = uiState.first { !it.loading }.hiddenCalendarIds
            val found = repository.searchInstances(query, startMillis, endMillis, hidden)
            if (_searchQuery.value == query) {
                _searchResults.value = found
                _searchLoading.value = false
            }
        }
    }

    fun toggleCalendarVisibility(calendarId: Long) {
        val currentlyHidden = calendarId in uiState.value.hiddenCalendarIds
        viewModelScope.launch {
            settingsStore.setCalendarHidden(calendarId, !currentlyHidden)
            reminderScheduler.rescheduleAll()
        }
    }

    fun setDefaultCalendar(calendarId: Long) {
        viewModelScope.launch {
            settingsStore.setDefaultCalendarId(calendarId)
        }
    }

    fun setDefaultTab(tab: HomeTab) {
        viewModelScope.launch { settingsStore.setDefaultTab(tab) }
    }

    fun setDefaultReminderMinutes(minutes: Int) {
        viewModelScope.launch { settingsStore.setDefaultReminderMinutes(minutes) }
    }

    fun setWeekStartDay(day: DayOfWeek) {
        viewModelScope.launch { settingsStore.setWeekStartDay(day) }
    }

    fun setHintBarStyle(style: HintBarStyle) {
        viewModelScope.launch { settingsStore.setHintBarStyle(style) }
    }

    private companion object {
        const val AGENDA_LOOKAHEAD_DAYS = 60L
        const val KEY_SELECTED_DATE_EPOCH = "calendar.selected_date_epoch"
        const val KEY_ACTIVE_TAB = "calendar.active_tab"
        const val KEY_SEARCH_QUERY = "calendar.search_query"
    }
}
