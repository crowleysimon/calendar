package com.crowleysimon.calendar.ui.screens.home

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.ui.CalendarUiState
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.LocalCanWriteCalendar
import com.crowleysimon.calendar.ui.components.EventRow
import com.crowleysimon.calendar.ui.components.MonthFocusArea
import com.crowleysimon.calendar.ui.components.MonthGridView
import com.crowleysimon.calendar.ui.nav.ActionsContext
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.HomeTabs
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.SectionHeader
import com.crowleysimon.family.ui.input.shortcutNumberFor
import java.time.LocalDate

private sealed interface AgendaRow {
    val key: String

    data class Header(val date: LocalDate) : AgendaRow {
        override val key: String = "header:${date.toEpochDay()}"
    }

    data class Event(val item: DayEventItem, val shortcutPosition: Int) : AgendaRow {
        override val key: String =
            "event:${item.date.toEpochDay()}:${item.instance.eventId}:${item.instance.startMillis}"
    }
}

@Composable
fun HomeRoute(
    viewModel: CalendarViewModel,
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canWrite = LocalCanWriteCalendar.current ?: true
    val canCreateEvent = canWrite && state.writableCalendars.isNotEmpty()

    HomeScreen(
        state = state,
        canWrite = canWrite,
        controller = controller,
        onSelectTab = viewModel::selectTab,
        onSelectDate = viewModel::selectDate,
        onStepDay = viewModel::stepDay,
        onStepMonth = viewModel::stepMonth,
        onJumpToday = viewModel::jumpToToday,
        onOpenDayFromMonth = viewModel::openDayFromMonth,
        onOpenEvent = { item ->
            navigator.push(
                Screen.Detail(
                    eventId = item.instance.eventId,
                    instanceStartMillis = item.instance.startMillis,
                    instanceEndMillis = item.instance.endMillis,
                ),
            )
        },
        onNewEvent = {
            if (canCreateEvent) {
                val seedDate = if (state.activeTab == HomeTab.AGENDA) state.today else state.selectedDate
                navigator.push(
                    Screen.Edit(
                        eventId = null,
                        initialDateEpochDay = seedDate.toEpochDay(),
                    ),
                )
            }
        },
        onOpenActions = {
            navigator.push(Screen.Actions(context = ActionsContext.HOME))
        },
        modifier = modifier,
    )
}

@Composable
fun HomeScreen(
    state: CalendarUiState,
    canWrite: Boolean,
    controller: AppController,
    onSelectTab: (HomeTab) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onStepDay: (Long) -> Unit,
    onStepMonth: (Long) -> Unit,
    onJumpToday: () -> Unit,
    onOpenDayFromMonth: (LocalDate) -> Unit,
    onOpenEvent: (DayEventItem) -> Unit,
    onNewEvent: () -> Unit,
    onOpenActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canCreateEvent = canWrite && state.writableCalendars.isNotEmpty()
    val tabs = remember { listOf(HomeTab.AGENDA, HomeTab.DAY, HomeTab.MONTH) }
    val tabLabels = listOf(
        stringResource(R.string.tab_agenda),
        stringResource(R.string.tab_day),
        stringResource(R.string.tab_month),
    )

    var agendaSelected by rememberSaveable { mutableIntStateOf(0) }
    var daySelected by rememberSaveable { mutableIntStateOf(0) }
    var tabsFocused by remember { mutableStateOf(false) }
    var agendaEmptyFocused by remember { mutableStateOf(false) }
    var dayEmptyFocused by remember { mutableStateOf(false) }
    var monthFocusArea by remember { mutableStateOf(MonthFocusArea.GRID) }

    val tabsFocusRequester = remember { FocusRequester() }
    val agendaFocusRequester = remember { FocusRequester() }
    val dayFocusRequester = remember { FocusRequester() }
    val agendaListState = rememberLazyListState()
    val dayListState = rememberLazyListState()

    val agendaRows = remember(state.agendaDays) {
        buildList {
            var eventPos = 0
            state.agendaDays.forEach { (date, items) ->
                add(AgendaRow.Header(date))
                items.forEach { item ->
                    add(AgendaRow.Event(item = item, shortcutPosition = eventPos++))
                }
            }
        }
    }

    fun stepTab(direction: Int) {
        val currentIdx = tabs.indexOf(state.activeTab).coerceAtLeast(0)
        val nextIdx = (currentIdx + direction + tabs.size) % tabs.size
        onSelectTab(tabs[nextIdx])
    }

    fun handleToday() {
        onJumpToday()
        val firstSelectable = agendaRows.indexOfFirst { it is AgendaRow.Event }
        if (firstSelectable >= 0) agendaSelected = firstSelectable
        daySelected = 0
    }

    val owner = remember { Any() }
    DisposableEffect(controller, canCreateEvent, state.loading, state.activeTab, state.selectedDate) {
        controller.setKeyOverride(owner) { key ->
            when (key) {
                HardwareKey.Call -> {
                    if (canCreateEvent && !state.loading) onNewEvent()
                    true
                }

                HardwareKey.Star -> {
                    onOpenActions()
                    true
                }

                HardwareKey.Pound -> {
                    handleToday()
                    true
                }
            }
        }
        onDispose { controller.clearKeyOverride(owner) }
    }

    // Request focus cleanly whenever tabsFocused, activeTab, loading, or empty/non-empty list state changes.
    LaunchedEffect(
        state.activeTab,
        state.loading,
        tabsFocused,
        agendaRows.isEmpty(),
        state.selectedDayEvents.isEmpty(),
    ) {
        if (tabsFocused) {
            monthFocusArea = MonthFocusArea.TABS
            tabsFocusRequester.requestFocus()
        } else {
            when (state.activeTab) {
                HomeTab.AGENDA -> agendaFocusRequester.requestFocus()
                HomeTab.DAY -> dayFocusRequester.requestFocus()
                HomeTab.MONTH -> {
                    if (monthFocusArea == MonthFocusArea.TABS) {
                        monthFocusArea = MonthFocusArea.GRID
                    }
                }
            }
        }
    }

    val headerSubtitle = when (state.activeTab) {
        HomeTab.MONTH -> CalendarTimeRules.formatMonthYear(state.selectedDate)
        HomeTab.DAY -> CalendarTimeRules.formatShortDate(state.selectedDate)
        HomeTab.AGENDA -> CalendarTimeRules.formatShortDate(state.today)
    }

    val hintKeyCall = stringResource(R.string.hint_key_call)
    val hintKeyStar = stringResource(R.string.hint_key_star)
    val hintKeyPound = stringResource(R.string.hint_key_pound)
    val hintKeyLeftRight = stringResource(R.string.hint_key_left_right)
    val hintKeyUp = stringResource(R.string.hint_key_up)
    val hintNew = stringResource(R.string.hint_new_event)
    val hintMore = stringResource(R.string.hint_actions)
    val hintToday = stringResource(R.string.hint_today)
    val hintDayStep = stringResource(R.string.hint_day_step)
    val hintMonthStep = stringResource(R.string.hint_month_step)
    val hintTabs = stringResource(R.string.hint_tabs)

    val hints = buildList {
        when (state.activeTab) {
            HomeTab.AGENDA -> {
                if (!tabsFocused) {
                    add(Hint(hintKeyUp, hintTabs) { tabsFocused = true })
                }
            }

            HomeTab.DAY -> {
                if (!tabsFocused) {
                    add(Hint(hintKeyLeftRight, hintDayStep) { onStepDay(1L) })
                    add(Hint(hintKeyUp, hintTabs) { tabsFocused = true })
                }
            }

            HomeTab.MONTH -> {
                if (monthFocusArea == MonthFocusArea.MONTH_HEADER) {
                    add(Hint(hintKeyLeftRight, hintMonthStep) { onStepMonth(1L) })
                    add(Hint(hintKeyUp, hintTabs) { tabsFocused = true })
                } else if (!tabsFocused) {
                    add(Hint(hintKeyUp, hintTabs) { tabsFocused = true })
                }
            }
        }
        if (canCreateEvent && !state.loading) add(Hint(hintKeyCall, hintNew, onNewEvent))
        add(Hint(hintKeyStar, hintMore, onOpenActions))
        add(Hint(hintKeyPound, hintToday, ::handleToday))
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.app_name),
            subtitle = headerSubtitle,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .padding(bottom = 4.dp)
                .testTag("home-tabs-focus")
                .focusRequester(tabsFocusRequester)
                .focusable()
                .border(
                    width = 2.dp,
                    color = if (tabsFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(22.dp),
                )
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || !tabsFocused) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            stepTab(-1)
                            true
                        }

                        Key.DirectionRight -> {
                            stepTab(1)
                            true
                        }

                        Key.DirectionDown, Key.DirectionCenter, Key.Enter -> {
                            tabsFocused = false
                            if (state.activeTab == HomeTab.MONTH) {
                                monthFocusArea = MonthFocusArea.MONTH_HEADER
                            }
                            true
                        }

                        else -> false
                    }
                },
        ) {
            HomeTabs(
                labels = tabLabels,
                selectedIndex = tabs.indexOf(state.activeTab).coerceAtLeast(0),
                onSelect = { idx ->
                    tabsFocused = false
                    onSelectTab(tabs[idx])
                },
            )
        }

        when (state.activeTab) {
            HomeTab.AGENDA -> {
                if (state.loading || agendaRows.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("agenda-empty-focus")
                            .focusRequester(agendaFocusRequester)
                            .onFocusChanged { agendaEmptyFocused = it.isFocused }
                            .focusable()
                            .border(
                                width = 2.dp,
                                color = if (agendaEmptyFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(22.dp),
                            )
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionLeft -> {
                                        stepTab(-1)
                                        true
                                    }

                                    Key.DirectionRight -> {
                                        stepTab(1)
                                        true
                                    }

                                    Key.DirectionUp -> {
                                        tabsFocused = true
                                        true
                                    }

                                    else -> false
                                }
                            },
                    ) {
                        if (state.loading) {
                            EmptyState(
                                title = stringResource(R.string.common_loading),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            EmptyState(
                                title = stringResource(R.string.agenda_empty_title),
                                subtitle = when {
                                    canCreateEvent -> stringResource(R.string.agenda_empty_subtitle)
                                    canWrite -> null
                                    else -> stringResource(R.string.common_read_only)
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                } else {
                    val clamped = agendaSelected.coerceIn(0, agendaRows.lastIndex)
                    val totalEvents = agendaRows.count { it is AgendaRow.Event }
                    val firstEventIndex = agendaRows.indexOfFirst { it is AgendaRow.Event }
                    DpadList(
                        items = agendaRows,
                        keyOf = { it.key },
                        selectedIndex = clamped,
                        onSelectedIndexChange = { agendaSelected = it },
                        onConfirm = { row ->
                            if (row is AgendaRow.Event) onOpenEvent(row.item)
                        },
                        isSelectable = { it is AgendaRow.Event },
                        numberedItems = totalEvents.coerceAtMost(9),
                        wrapUp = false,
                        focusRequester = agendaFocusRequester,
                        autoFocus = !tabsFocused,
                        selectionVisible = !tabsFocused,
                        listState = agendaListState,
                        onVerticalMove = { index, down ->
                            if (!down && index == firstEventIndex) {
                                tabsFocused = true
                                true
                            } else {
                                false
                            }
                        },
                        onHorizontal = { dir ->
                            stepTab(dir)
                            true
                        },
                        modifier = Modifier.weight(1f),
                    ) { row, focused ->
                        when (row) {
                            is AgendaRow.Header -> SectionHeader(
                                title = formatAgendaDayHeader(row.date, state.today),
                            )

                            is AgendaRow.Event -> EventRow(
                                item = row.item,
                                zone = state.zone,
                                focused = focused,
                                shortcutNumber = shortcutNumberFor(row.shortcutPosition),
                                onClick = { onOpenEvent(row.item) },
                            )
                        }
                    }
                }
            }

            HomeTab.DAY -> {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.day_header_format,
                                CalendarTimeRules.formatShortDate(state.selectedDate),
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val items = state.selectedDayEvents
                    if (state.loading || items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("day-empty-focus")
                                .focusRequester(dayFocusRequester)
                                .onFocusChanged { dayEmptyFocused = it.isFocused }
                                .focusable()
                                .border(
                                    width = 2.dp,
                                    color = if (dayEmptyFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(22.dp),
                                )
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (event.key) {
                                        Key.DirectionLeft -> {
                                            onStepDay(-1L)
                                            true
                                        }

                                        Key.DirectionRight -> {
                                            onStepDay(1L)
                                            true
                                        }

                                        Key.DirectionUp -> {
                                            tabsFocused = true
                                            true
                                        }

                                        else -> false
                                    }
                                },
                        ) {
                            if (state.loading) {
                                EmptyState(
                                    title = stringResource(R.string.common_loading),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                EmptyState(
                                    title = stringResource(R.string.day_empty_title),
                                    subtitle = when {
                                        canCreateEvent -> stringResource(R.string.day_empty_subtitle)
                                        canWrite -> null
                                        else -> stringResource(R.string.common_read_only)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    } else {
                        val clamped = daySelected.coerceIn(0, items.lastIndex)
                        DpadList(
                            items = items,
                            keyOf = { "day:${it.instance.eventId}:${it.instance.startMillis}" },
                            selectedIndex = clamped,
                            onSelectedIndexChange = { daySelected = it },
                            onConfirm = onOpenEvent,
                            numberedItems = items.size.coerceAtMost(9),
                            wrapUp = false,
                            focusRequester = dayFocusRequester,
                            autoFocus = !tabsFocused,
                            selectionVisible = !tabsFocused,
                            listState = dayListState,
                            onVerticalMove = { index, down ->
                                if (!down && index == 0) {
                                    tabsFocused = true
                                    true
                                } else {
                                    false
                                }
                            },
                            onHorizontal = { dir ->
                                onStepDay(dir.toLong())
                                daySelected = 0
                                true
                            },
                            modifier = Modifier.weight(1f),
                        ) { item, focused ->
                            val pos = items.indexOf(item)
                            EventRow(
                                item = item,
                                zone = state.zone,
                                focused = focused,
                                shortcutNumber = shortcutNumberFor(pos),
                                onClick = { onOpenEvent(item) },
                            )
                        }
                    }
                }
            }

            HomeTab.MONTH -> {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    MonthGridView(
                        selectedDate = state.selectedDate,
                        today = state.today,
                        weekStartDay = state.weekStartDay,
                        eventDates = state.eventDates,
                        selectedDayEvents = state.selectedDayEvents,
                        zone = state.zone,
                        focusArea = if (tabsFocused) MonthFocusArea.TABS else monthFocusArea,
                        onFocusAreaChange = { area ->
                            if (area == MonthFocusArea.TABS) {
                                tabsFocused = true
                            } else {
                                tabsFocused = false
                                monthFocusArea = area
                            }
                        },
                        onSelectDate = onSelectDate,
                        onStepMonth = onStepMonth,
                        onOpenDay = onOpenDayFromMonth,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        HintBar(hints)
    }
}

@Composable
private fun formatAgendaDayHeader(date: LocalDate, today: LocalDate): String {
    val short = CalendarTimeRules.formatShortDate(date)
    return when (date) {
        today -> "${stringResource(R.string.common_today)} · $short"
        today.plusDays(1) -> "${stringResource(R.string.common_tomorrow)} · $short"
        today.minusDays(1) -> "${stringResource(R.string.common_yesterday)} · $short"
        else -> short
    }
}
