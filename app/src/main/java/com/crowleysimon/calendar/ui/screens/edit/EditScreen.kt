package com.crowleysimon.calendar.ui.screens.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.CalendarWriteException
import com.crowleysimon.calendar.data.CalendarWriteFailure
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.data.RecurrenceOption
import com.crowleysimon.calendar.data.RecurrenceRules
import com.crowleysimon.calendar.data.ReminderSelection
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.components.CalendarTextField
import com.crowleysimon.calendar.ui.components.DpadDatePickerCard
import com.crowleysimon.calendar.ui.components.DpadTimePickerCard
import com.crowleysimon.calendar.ui.components.deleteLastOrSelection
import com.crowleysimon.calendar.ui.components.seededTextFieldValue
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.calendar.ui.screens.detail.formatMinutesLabel
import com.crowleysimon.family.ui.components.ConfirmDialog
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

private enum class EditRowKind {
    TITLE,
    ALL_DAY,
    START_DATE,
    START_TIME,
    END_DATE,
    END_TIME,
    CALENDAR,
    REPEAT,
    REMINDER,
    LOCATION,
    DESCRIPTION,
    SAVE,
}

private enum class ActivePicker {
    NONE,
    START_DATE,
    START_TIME,
    END_DATE,
    END_TIME,
}

private enum class FocusedTextFieldKind {
    NONE,
    TITLE,
    LOCATION,
    DESCRIPTION,
}

private val TIMED_REMINDER_PRESETS = listOf(-1, 0, 10, 30, 60, 1440)
private val ALL_DAY_REMINDER_PRESETS = listOf(-1, 0, 1440, 2880)

@Composable
fun EditRoute(
    eventId: Long?,
    initialDateEpochDay: Long?,
    viewModel: CalendarViewModel,
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var loaded by remember(eventId) { mutableStateOf(eventId == null) }
    var existing by remember(eventId) { mutableStateOf<EventDetail?>(null) }
    var saveFailed by remember { mutableStateOf(false) }
    var saveFailure by remember { mutableStateOf<CalendarWriteFailure?>(null) }

    LaunchedEffect(eventId) {
        if (eventId != null) {
            existing = viewModel.loadEventDetail(eventId, 0L, 0L)
            loaded = true
        }
    }

    val initialDate = remember(initialDateEpochDay, state.selectedDate) {
        initialDateEpochDay?.let(LocalDate::ofEpochDay) ?: state.selectedDate
    }

    EditScreen(
        eventId = eventId,
        loaded = loaded,
        existing = existing,
        initialDate = initialDate,
        writableCalendars = state.writableCalendars,
        preferredCalendarId = state.preferredWritableCalendarId,
        defaultReminderMinutes = state.defaultReminderMinutes,
        zone = state.zone,
        clock = viewModel.clock,
        saveFailed = saveFailed,
        saveFailure = saveFailure,
        controller = controller,
        onSave = { draft ->
            scope.launch {
                val res = viewModel.saveEvent(eventId, draft)
                if (res.isSuccess) {
                    saveFailed = false
                    saveFailure = null
                    navigator.pop()
                } else {
                    saveFailed = true
                    saveFailure = (res.exceptionOrNull() as? CalendarWriteException)?.failure ?: CalendarWriteFailure.PROVIDER
                }
            }
        },
        onCancel = { navigator.pop() },
        onOpenCalendars = { navigator.replaceTop(Screen.Calendars) },
        modifier = modifier,
    )
}

@Composable
fun EditScreen(
    eventId: Long?,
    loaded: Boolean,
    existing: EventDetail?,
    initialDate: LocalDate,
    writableCalendars: List<DeviceCalendar>,
    preferredCalendarId: Long?,
    defaultReminderMinutes: Int,
    zone: ZoneId,
    clock: Clock = Clock.systemDefaultZone(),
    saveFailed: Boolean = false,
    saveFailure: CalendarWriteFailure? = null,
    controller: AppController,
    onSave: (EventDraft) -> Unit,
    onCancel: () -> Unit,
    onOpenCalendars: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!loaded) {
        Column(modifier = modifier.fillMaxSize()) {
            ScreenHeader(title = stringResource(R.string.title_edit_event))
            EmptyState(title = stringResource(R.string.common_loading), modifier = Modifier.weight(1f))
            HintBar(emptyList())
        }
        return
    }

    if (eventId != null && existing == null) {
        Column(modifier = modifier.fillMaxSize()) {
            ScreenHeader(title = stringResource(R.string.title_detail_not_found))
            EmptyState(
                title = stringResource(R.string.title_detail_not_found),
                subtitle = stringResource(R.string.detail_not_found_body),
                modifier = Modifier.weight(1f),
            )
            HintBar(emptyList())
        }
        return
    }

    val existingCalendarWritable = existing?.isWritable == true
    if (writableCalendars.isEmpty() && !existingCalendarWritable) {
        Column(modifier = modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(if (eventId == null) R.string.title_new_event else R.string.title_edit_event),
            )
            EmptyState(
                title = stringResource(R.string.edit_no_visible_writable_calendar),
            )
            DpadList(
                items = listOf(Unit),
                keyOf = { "open_calendars" },
                selectedIndex = 0,
                onSelectedIndexChange = {},
                onConfirm = { onOpenCalendars() },
                autoFocus = true,
                modifier = Modifier.weight(1f),
            ) { _, focused ->
                FocusableRow(
                    focused = focused,
                    onClick = onOpenCalendars,
                ) {
                    Text(
                        text = stringResource(R.string.edit_open_calendars),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HintBar(
                listOf(
                    Hint(
                        stringResource(R.string.hint_key_ok),
                        stringResource(R.string.hint_confirm),
                    ),
                ),
            )
        }
        return
    }

    val eventZone = remember(existing, zone) {
        if (existing != null && !existing.allDay) {
            CalendarTimeRules.resolveZoneId(existing.timeZoneId, zone)
        } else {
            zone
        }
    }
    val defaultNewRange = remember(existing, initialDate, clock) {
        if (existing == null && initialDate == LocalDate.now(clock)) {
            val nextHour = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS).plusHours(1)
            nextHour to nextHour.plusHours(1)
        } else {
            null
        }
    }
    val initialStartDate = remember(existing, initialDate, eventZone, defaultNewRange) {
        if (existing == null) {
            defaultNewRange?.first?.toLocalDate() ?: initialDate
        } else if (existing.allDay) {
            CalendarTimeRules.utcMillisToLocalDate(existing.masterStartMillis)
        } else {
            Instant.ofEpochMilli(existing.masterStartMillis).atZone(eventZone).toLocalDate()
        }
    }
    val initialEndDate = remember(existing, initialStartDate, eventZone, defaultNewRange) {
        if (existing == null) {
            defaultNewRange?.second?.toLocalDate() ?: initialStartDate
        } else if (existing.allDay) {
            CalendarTimeRules.allDayEndDateInclusive(existing.masterStartMillis, existing.masterEndMillis)
        } else {
            Instant.ofEpochMilli(existing.masterEndMillis).atZone(eventZone).toLocalDate()
        }
    }
    val initialStartTime = remember(existing, eventZone, defaultNewRange) {
        if (existing == null) {
            defaultNewRange?.first?.toLocalTime() ?: LocalTime.of(9, 0)
        } else if (existing.allDay) {
            LocalTime.of(9, 0)
        } else {
            Instant.ofEpochMilli(existing.masterStartMillis).atZone(eventZone).toLocalTime().withSecond(0).withNano(0)
        }
    }
    val initialEndTime = remember(existing, eventZone, defaultNewRange) {
        if (existing == null) {
            defaultNewRange?.second?.toLocalTime() ?: LocalTime.of(10, 0)
        } else if (existing.allDay) {
            LocalTime.of(10, 0)
        } else {
            Instant.ofEpochMilli(existing.masterEndMillis).atZone(eventZone).toLocalTime().withSecond(0).withNano(0)
        }
    }

    // Persist all draft fields via rememberSaveable so process death preserves unsaved edits.
    val seedKey = existing?.eventId ?: -1L
    var titleText by rememberSaveable(seedKey) { mutableStateOf(existing?.title.orEmpty()) }
    var locationText by rememberSaveable(seedKey) { mutableStateOf(existing?.location.orEmpty()) }
    var descriptionText by rememberSaveable(seedKey) { mutableStateOf(existing?.description.orEmpty()) }
    var titleValue by remember(seedKey) { mutableStateOf(seededTextFieldValue(titleText)) }
    var locationValue by remember(seedKey) { mutableStateOf(seededTextFieldValue(locationText)) }
    var descriptionValue by remember(seedKey) { mutableStateOf(seededTextFieldValue(descriptionText)) }

    var allDay by rememberSaveable(seedKey) { mutableStateOf(existing?.allDay ?: false) }
    var startDateEpoch by rememberSaveable(seedKey) { mutableLongStateOf(initialStartDate.toEpochDay()) }
    var endDateEpoch by rememberSaveable(seedKey) { mutableLongStateOf(initialEndDate.toEpochDay()) }
    var startTimeMin by rememberSaveable(seedKey) {
        mutableIntStateOf(initialStartTime.hour * 60 + initialStartTime.minute)
    }
    var endTimeMin by rememberSaveable(seedKey) {
        mutableIntStateOf(initialEndTime.hour * 60 + initialEndTime.minute)
    }
    val startDate = LocalDate.ofEpochDay(startDateEpoch)
    val endDate = LocalDate.ofEpochDay(endDateEpoch)
    val startTime = LocalTime.of((startTimeMin / 60).coerceIn(0, 23), (startTimeMin % 60).coerceIn(0, 59))
    val endTime = LocalTime.of((endTimeMin / 60).coerceIn(0, 23), (endTimeMin % 60).coerceIn(0, 59))

    var calendarId by rememberSaveable(seedKey, preferredCalendarId) {
        mutableLongStateOf(
            existing?.takeIf { detail ->
                detail.isWritable || writableCalendars.any { it.id == detail.calendarId }
            }?.calendarId
                ?: preferredCalendarId
                ?: writableCalendars.first().id,
        )
    }
    var recurrenceName by rememberSaveable(seedKey) {
        mutableStateOf(RecurrenceRules.fromRrule(existing?.rrule).name)
    }
    val recurrence = runCatching { RecurrenceOption.valueOf(recurrenceName) }
        .getOrDefault(RecurrenceOption.NONE)

    // -2 = Unchanged, -1 = None, >= 0 = Minutes
    val existingReminders: List<EventReminder> = existing?.reminders.orEmpty()
    var reminderCode by rememberSaveable(seedKey, defaultReminderMinutes) {
        mutableIntStateOf(
            if (existing != null) {
                REMINDER_UNCHANGED_CODE
            } else if (defaultReminderMinutes == SettingsStore.REMINDER_NONE) {
                -1
            } else {
                defaultReminderMinutes
            },
        )
    }
    val reminderSelection: ReminderSelection = when {
        reminderCode == REMINDER_UNCHANGED_CODE -> ReminderSelection.Unchanged
        reminderCode < 0 -> ReminderSelection.None
        else -> ReminderSelection.Minutes(reminderCode)
    }

    var dirty by rememberSaveable(seedKey) { mutableStateOf(false) }
    var showTitleError by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var activePicker by remember { mutableStateOf(ActivePicker.NONE) }
    var focusedField by remember { mutableStateOf(FocusedTextFieldKind.NONE) }
    val imeFocused = focusedField != FocusedTextFieldKind.NONE
    var pendingFocusTitle by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val listFocusRequester = remember { FocusRequester() }
    val titleFocusRequester = remember { FocusRequester() }
    val locationFocusRequester = remember { FocusRequester() }
    val descriptionFocusRequester = remember { FocusRequester() }

    val rows = remember(allDay) {
        buildList {
            add(EditRowKind.TITLE)
            add(EditRowKind.ALL_DAY)
            add(EditRowKind.START_DATE)
            if (!allDay) add(EditRowKind.START_TIME)
            add(EditRowKind.END_DATE)
            if (!allDay) add(EditRowKind.END_TIME)
            add(EditRowKind.CALENDAR)
            add(EditRowKind.REPEAT)
            add(EditRowKind.REMINDER)
            add(EditRowKind.LOCATION)
            add(EditRowKind.DESCRIPTION)
            add(EditRowKind.SAVE)
        }
    }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val clamped = selected.coerceIn(0, rows.lastIndex)

    // Focus Title on create once mounted.
    LaunchedEffect(eventId) {
        if (eventId == null && activePicker == ActivePicker.NONE) {
            listState.scrollToItem(0)
            titleFocusRequester.requestFocus()
        }
    }

    // Restore DpadList focus after closing a date/time picker on a new event.
    var previousPicker by remember { mutableStateOf(activePicker) }
    LaunchedEffect(activePicker) {
        if (previousPicker != ActivePicker.NONE && activePicker == ActivePicker.NONE) {
            listFocusRequester.requestFocus()
        }
        previousPicker = activePicker
    }

    // Safely scroll Title back into view before focusing it when validation fails.
    LaunchedEffect(pendingFocusTitle) {
        if (pendingFocusTitle) {
            selected = 0
            listState.scrollToItem(0)
            titleFocusRequester.requestFocus()
            pendingFocusTitle = false
        }
    }

    fun attemptSave() {
        if (titleValue.text.isBlank()) {
            showTitleError = true
            pendingFocusTitle = true
            return
        }
        onSave(
            EventDraft(
                calendarId = calendarId,
                title = titleValue.text.trim(),
                location = locationValue.text.trim(),
                description = descriptionValue.text.trim(),
                allDay = allDay,
                startDate = startDate,
                startTime = startTime,
                endDate = if (endDate.isBefore(startDate)) startDate else endDate,
                endTime = endTime,
                timeZone = eventZone,
                recurrence = recurrence,
                existingRawRrule = existing?.rrule,
                reminder = reminderSelection,
            ),
        )
    }

    fun clampEndAfterStart() {
        if (endDateEpoch < startDateEpoch) {
            endDateEpoch = startDateEpoch
        }
        if (!allDay && endDateEpoch == startDateEpoch && endTimeMin <= startTimeMin) {
            val start = LocalTime.of((startTimeMin / 60).coerceIn(0, 23), (startTimeMin % 60).coerceIn(0, 59))
            val nextEnd = start.plusHours(1)
            endTimeMin = nextEnd.hour * 60 + nextEnd.minute
            if (nextEnd.isBefore(start)) {
                endDateEpoch = startDateEpoch + 1
            }
        }
    }

    fun requestBack() {
        if (activePicker != ActivePicker.NONE) {
            activePicker = ActivePicker.NONE
        } else if (dirty) {
            showDiscardConfirm = true
        } else {
            onCancel()
        }
    }

    BackHandler(enabled = activePicker != ActivePicker.NONE || dirty) {
        requestBack()
    }

    DisposableEffect(controller, imeFocused, activePicker, showDiscardConfirm) {
        controller.hardwareShortcutsEnabled =
            !imeFocused && activePicker == ActivePicker.NONE && !showDiscardConfirm
        onDispose { controller.hardwareShortcutsEnabled = true }
    }

    val owner = remember { Any() }
    DisposableEffect(
        controller,
        titleValue,
        locationValue,
        descriptionValue,
        allDay,
        startDateEpoch,
        endDateEpoch,
        startTimeMin,
        endTimeMin,
        calendarId,
        recurrenceName,
        reminderCode,
        eventZone,
        showDiscardConfirm,
    ) {
        controller.setKeyOverride(owner) { key ->
            when (key) {
                HardwareKey.Call -> {
                    if (showDiscardConfirm) {
                        false
                    } else {
                        attemptSave()
                        true
                    }
                }

                else -> false
            }
        }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val canChangeCalendar = writableCalendars.size > 1 ||
        (writableCalendars.isNotEmpty() && writableCalendars.none { it.id == calendarId })

    fun cycleCalendar(dir: Int) {
        if (writableCalendars.isEmpty()) return
        val idx = writableCalendars.indexOfFirst { it.id == calendarId }
        if (idx < 0) {
            calendarId = writableCalendars[if (dir >= 0) 0 else writableCalendars.lastIndex].id
            dirty = true
            return
        }
        if (writableCalendars.size <= 1) return
        calendarId = writableCalendars[(idx + dir + writableCalendars.size) % writableCalendars.size].id
        dirty = true
    }

    fun cycleRecurrence(dir: Int) {
        val options = buildList {
            add(RecurrenceOption.NONE)
            add(RecurrenceOption.DAILY)
            add(RecurrenceOption.WEEKLY)
            add(RecurrenceOption.MONTHLY)
            add(RecurrenceOption.YEARLY)
            if (existing?.rrule != null && RecurrenceRules.fromRrule(existing.rrule) == RecurrenceOption.CUSTOM) {
                add(RecurrenceOption.CUSTOM)
            }
        }
        val idx = options.indexOf(recurrence).coerceAtLeast(0)
        recurrenceName = options[(idx + dir + options.size) % options.size].name
        dirty = true
    }

    fun cycleReminder(dir: Int) {
        val presets = if (allDay) ALL_DAY_REMINDER_PRESETS else TIMED_REMINDER_PRESETS
        val currentMinutes = when (val sel = reminderSelection) {
            ReminderSelection.Unchanged -> existingReminders.singleOrNull()?.minutesBefore
            ReminderSelection.None -> -1
            is ReminderSelection.Minutes -> sel.minutesBefore
        }
        val idx = currentMinutes?.let { presets.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        reminderCode = presets[(idx + dir + presets.size) % presets.size]
        dirty = true
    }

    fun adjustRow(kind: EditRowKind, dir: Int): Boolean = when (kind) {
        EditRowKind.ALL_DAY -> {
            allDay = !allDay
            dirty = true
            true
        }

        EditRowKind.CALENDAR -> if (canChangeCalendar) {
            cycleCalendar(dir)
            true
        } else {
            false
        }

        EditRowKind.REPEAT -> {
            cycleRecurrence(dir)
            true
        }

        EditRowKind.REMINDER -> {
            cycleReminder(dir)
            true
        }

        else -> false
    }

    fun activateRow(kind: EditRowKind) {
        when (kind) {
            EditRowKind.TITLE -> titleFocusRequester.requestFocus()
            EditRowKind.ALL_DAY -> {
                allDay = !allDay
                dirty = true
            }

            EditRowKind.START_DATE -> activePicker = ActivePicker.START_DATE
            EditRowKind.START_TIME -> activePicker = ActivePicker.START_TIME
            EditRowKind.END_DATE -> activePicker = ActivePicker.END_DATE
            EditRowKind.END_TIME -> activePicker = ActivePicker.END_TIME
            EditRowKind.CALENDAR -> cycleCalendar(1)
            EditRowKind.REPEAT -> cycleRecurrence(1)
            EditRowKind.REMINDER -> cycleReminder(1)
            EditRowKind.LOCATION -> locationFocusRequester.requestFocus()
            EditRowKind.DESCRIPTION -> descriptionFocusRequester.requestFocus()
            EditRowKind.SAVE -> attemptSave()
        }
    }

    fun eraseFocusedField() {
        when (focusedField) {
            FocusedTextFieldKind.TITLE -> {
                val updated = deleteLastOrSelection(titleValue)
                titleValue = updated
                titleText = updated.text
                dirty = true
            }

            FocusedTextFieldKind.LOCATION -> {
                val updated = deleteLastOrSelection(locationValue)
                locationValue = updated
                locationText = updated.text
                dirty = true
            }

            FocusedTextFieldKind.DESCRIPTION -> {
                val updated = deleteLastOrSelection(descriptionValue)
                descriptionValue = updated
                descriptionText = updated.text
                dirty = true
            }

            FocusedTextFieldKind.NONE -> Unit
        }
    }

    val activeFieldNonEmpty = when (focusedField) {
        FocusedTextFieldKind.TITLE -> titleValue.text.isNotEmpty()
        FocusedTextFieldKind.LOCATION -> locationValue.text.isNotEmpty()
        FocusedTextFieldKind.DESCRIPTION -> descriptionValue.text.isNotEmpty()
        FocusedTextFieldKind.NONE -> false
    }

    if (showDiscardConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.edit_discard_title),
            message = stringResource(R.string.edit_discard_body),
            confirmLabel = stringResource(R.string.common_discard),
            cancelLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                showDiscardConfirm = false
                onCancel()
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }

    val hintKeyCall = stringResource(R.string.hint_key_call)
    val hintKeyDown = stringResource(R.string.hint_key_down)
    val hintKeyBack = stringResource(R.string.hint_key_back)
    val hintKeyLeftRight = stringResource(R.string.hint_key_left_right)
    val hintKeyUpDown = stringResource(R.string.hint_key_up_down)
    val hintKeyOk = stringResource(R.string.hint_key_ok)
    val hintSave = stringResource(R.string.hint_save)
    val hintNext = stringResource(R.string.hint_next)
    val hintErase = stringResource(R.string.hint_erase)
    val hintUnit = stringResource(R.string.hint_unit)
    val hintAdjust = stringResource(R.string.hint_adjust)
    val hintConfirm = stringResource(R.string.hint_confirm)
    val hintChange = stringResource(R.string.hint_change)

    val focusedRow = rows[clamped]
    val canAdjustHorizontally = when (focusedRow) {
        EditRowKind.ALL_DAY, EditRowKind.REPEAT, EditRowKind.REMINDER -> true
        EditRowKind.CALENDAR -> canChangeCalendar
        else -> false
    }

    val hints = buildList {
        when {
            activePicker != ActivePicker.NONE -> {
                add(Hint(hintKeyLeftRight, hintUnit))
                add(Hint(hintKeyUpDown, hintAdjust))
                add(Hint(hintKeyOk, hintConfirm))
            }

            imeFocused -> {
                add(
                    Hint(hintKeyDown, hintNext) {
                        selected = (selected + 1).coerceAtMost(rows.lastIndex)
                        listFocusRequester.requestFocus()
                    },
                )
                if (activeFieldNonEmpty) {
                    add(Hint(hintKeyBack, hintErase, ::eraseFocusedField))
                }
            }

            else -> {
                if (canAdjustHorizontally) {
                    add(Hint(hintKeyLeftRight, hintChange) { adjustRow(focusedRow, 1) })
                }
                if (!showDiscardConfirm) {
                    add(Hint(hintKeyCall, hintSave, ::attemptSave))
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(if (eventId == null) R.string.title_new_event else R.string.title_edit_event),
            subtitle = if (existing?.isRecurring == true) {
                stringResource(R.string.edit_series_subtitle)
            } else {
                null
            },
        )

        if (showTitleError) {
            Text(
                text = stringResource(R.string.edit_title_required),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        } else if (saveFailed) {
            Text(
                text = stringResource(when (saveFailure) {
                    CalendarWriteFailure.NOT_FOUND -> R.string.error_save_not_found
                    CalendarWriteFailure.DENIED -> R.string.error_save_denied
                    CalendarWriteFailure.PARTIAL_RECOVERED -> R.string.error_save_recovered
                    CalendarWriteFailure.PARTIAL_UNRECOVERED -> R.string.error_save_unrecovered
                    CalendarWriteFailure.PROVIDER, null -> R.string.edit_save_failed
                }),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }

        when (activePicker) {
            ActivePicker.START_DATE -> {
                Column(modifier = Modifier.weight(1f)) {
                    DpadDatePickerCard(
                        initialDate = startDate,
                        onConfirm = { picked ->
                            startDateEpoch = picked.toEpochDay()
                            clampEndAfterStart()
                            dirty = true
                            activePicker = ActivePicker.NONE
                        },
                        onCancel = { activePicker = ActivePicker.NONE },
                    )
                }
            }

            ActivePicker.END_DATE -> {
                Column(modifier = Modifier.weight(1f)) {
                    DpadDatePickerCard(
                        initialDate = endDate,
                        onConfirm = { picked ->
                            endDateEpoch = picked.toEpochDay()
                            clampEndAfterStart()
                            dirty = true
                            activePicker = ActivePicker.NONE
                        },
                        onCancel = { activePicker = ActivePicker.NONE },
                    )
                }
            }

            ActivePicker.START_TIME -> {
                Column(modifier = Modifier.weight(1f)) {
                    DpadTimePickerCard(
                        initialTime = startTime,
                        onConfirm = { picked ->
                            startTimeMin = picked.hour * 60 + picked.minute
                            clampEndAfterStart()
                            dirty = true
                            activePicker = ActivePicker.NONE
                        },
                        onCancel = { activePicker = ActivePicker.NONE },
                    )
                }
            }

            ActivePicker.END_TIME -> {
                Column(modifier = Modifier.weight(1f)) {
                    DpadTimePickerCard(
                        initialTime = endTime,
                        onConfirm = { picked ->
                            endTimeMin = picked.hour * 60 + picked.minute
                            clampEndAfterStart()
                            dirty = true
                            activePicker = ActivePicker.NONE
                        },
                        onCancel = { activePicker = ActivePicker.NONE },
                    )
                }
            }

            ActivePicker.NONE -> {
                DpadList(
                    items = rows,
                    keyOf = { it.name },
                    selectedIndex = clamped,
                    onSelectedIndexChange = { selected = it },
                    onConfirm = ::activateRow,
                    focusRequester = listFocusRequester,
                    autoFocus = eventId != null,
                    listState = listState,
                    selectionVisible = !imeFocused,
                    onHorizontal = { dir -> adjustRow(rows[clamped], dir) },
                    modifier = Modifier.weight(1f),
                ) { kind, focused ->
                    when (kind) {
                        EditRowKind.TITLE -> CalendarTextField(
                            value = titleValue,
                            onValueChange = {
                                val textChanged = it.text != titleValue.text
                                titleValue = it
                                titleText = it.text
                                showTitleError = false
                                if (textChanged) dirty = true
                            },
                            placeholder = stringResource(R.string.edit_title_placeholder),
                            focusRequester = titleFocusRequester,
                            listSelected = focused,
                            imeAction = ImeAction.Next,
                            onFocusedChange = { isFocused ->
                                if (isFocused) {
                                    focusedField = FocusedTextFieldKind.TITLE
                                    selected = rows.indexOf(EditRowKind.TITLE)
                                } else if (focusedField == FocusedTextFieldKind.TITLE) {
                                    focusedField = FocusedTextFieldKind.NONE
                                }
                            },
                            onMoveDown = {
                                selected = (rows.indexOf(EditRowKind.TITLE) + 1).coerceAtMost(rows.lastIndex)
                                listFocusRequester.requestFocus()
                            },
                            onMoveUp = { listFocusRequester.requestFocus() },
                            onConfirm = {
                                selected = (rows.indexOf(EditRowKind.TITLE) + 1).coerceAtMost(rows.lastIndex)
                                listFocusRequester.requestFocus()
                            },
                        )

                        EditRowKind.LOCATION -> CalendarTextField(
                            value = locationValue,
                            onValueChange = {
                                val textChanged = it.text != locationValue.text
                                locationValue = it
                                locationText = it.text
                                if (textChanged) dirty = true
                            },
                            placeholder = stringResource(R.string.edit_location_placeholder),
                            focusRequester = locationFocusRequester,
                            listSelected = focused,
                            imeAction = ImeAction.Next,
                            onFocusedChange = { isFocused ->
                                if (isFocused) {
                                    focusedField = FocusedTextFieldKind.LOCATION
                                    selected = rows.indexOf(EditRowKind.LOCATION)
                                } else if (focusedField == FocusedTextFieldKind.LOCATION) {
                                    focusedField = FocusedTextFieldKind.NONE
                                }
                            },
                            onMoveDown = {
                                selected = (rows.indexOf(EditRowKind.LOCATION) + 1).coerceAtMost(rows.lastIndex)
                                listFocusRequester.requestFocus()
                            },
                            onMoveUp = {
                                selected = (rows.indexOf(EditRowKind.LOCATION) - 1).coerceAtLeast(0)
                                listFocusRequester.requestFocus()
                            },
                            onConfirm = {
                                selected = (rows.indexOf(EditRowKind.LOCATION) + 1).coerceAtMost(rows.lastIndex)
                                listFocusRequester.requestFocus()
                            },
                        )

                        EditRowKind.DESCRIPTION -> CalendarTextField(
                            value = descriptionValue,
                            onValueChange = {
                                val textChanged = it.text != descriptionValue.text
                                descriptionValue = it
                                descriptionText = it.text
                                if (textChanged) dirty = true
                            },
                            placeholder = stringResource(R.string.edit_description_placeholder),
                            focusRequester = descriptionFocusRequester,
                            listSelected = focused,
                            imeAction = ImeAction.Done,
                            singleLine = false,
                            onFocusedChange = { isFocused ->
                                if (isFocused) {
                                    focusedField = FocusedTextFieldKind.DESCRIPTION
                                    selected = rows.indexOf(EditRowKind.DESCRIPTION)
                                } else if (focusedField == FocusedTextFieldKind.DESCRIPTION) {
                                    focusedField = FocusedTextFieldKind.NONE
                                }
                            },
                            onMoveDown = {
                                selected = rows.lastIndex
                                listFocusRequester.requestFocus()
                            },
                            onMoveUp = {
                                selected = (rows.indexOf(EditRowKind.DESCRIPTION) - 1).coerceAtLeast(0)
                                listFocusRequester.requestFocus()
                            },
                            onConfirm = { listFocusRequester.requestFocus() },
                        )

                        EditRowKind.SAVE -> FocusableRow(
                            focused = focused,
                            onClick = ::attemptSave,
                        ) {
                            Text(
                                text = stringResource(R.string.common_save),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        else -> {
                            val label = when (kind) {
                                EditRowKind.ALL_DAY -> stringResource(R.string.edit_field_all_day)
                                EditRowKind.START_DATE -> stringResource(R.string.edit_field_start_date)
                                EditRowKind.START_TIME -> stringResource(R.string.edit_field_start_time)
                                EditRowKind.END_DATE -> stringResource(R.string.edit_field_end_date)
                                EditRowKind.END_TIME -> stringResource(R.string.edit_field_end_time)
                                EditRowKind.CALENDAR -> stringResource(R.string.edit_field_calendar)
                                EditRowKind.REPEAT -> stringResource(R.string.edit_field_repeat)
                                EditRowKind.REMINDER -> stringResource(R.string.edit_field_reminder)
                                EditRowKind.TITLE, EditRowKind.LOCATION, EditRowKind.DESCRIPTION, EditRowKind.SAVE -> ""
                            }
                            val value = when (kind) {
                                EditRowKind.ALL_DAY -> stringResource(if (allDay) R.string.common_on else R.string.common_off)
                                EditRowKind.START_DATE -> CalendarTimeRules.formatShortDate(startDate)
                                EditRowKind.START_TIME -> String.format(Locale.US, "%02d:%02d", startTime.hour, startTime.minute)
                                EditRowKind.END_DATE -> CalendarTimeRules.formatShortDate(endDate)
                                EditRowKind.END_TIME -> String.format(Locale.US, "%02d:%02d", endTime.hour, endTime.minute)
                                EditRowKind.CALENDAR -> writableCalendars.firstOrNull { it.id == calendarId }?.displayName
                                    ?: existing?.takeIf { it.calendarId == calendarId }?.calendarName.orEmpty()
                                EditRowKind.REPEAT -> when (recurrence) {
                                    RecurrenceOption.NONE -> stringResource(R.string.recurrence_none)
                                    RecurrenceOption.DAILY -> stringResource(R.string.recurrence_daily)
                                    RecurrenceOption.WEEKLY -> stringResource(R.string.recurrence_weekly)
                                    RecurrenceOption.MONTHLY -> stringResource(R.string.recurrence_monthly)
                                    RecurrenceOption.YEARLY -> stringResource(R.string.recurrence_yearly)
                                    RecurrenceOption.CUSTOM -> stringResource(R.string.recurrence_custom)
                                }

                                EditRowKind.REMINDER -> formatEditReminderValue(
                                    selection = reminderSelection,
                                    existingReminders = existingReminders,
                                    allDay = allDay,
                                )

                                EditRowKind.TITLE, EditRowKind.LOCATION, EditRowKind.DESCRIPTION, EditRowKind.SAVE -> ""
                            }
                            FocusableRow(
                                focused = focused,
                                onClick = { activateRow(kind) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HintBar(hints)
    }
}

private const val REMINDER_UNCHANGED_CODE = -2

@Composable
private fun formatEditReminderValue(
    selection: ReminderSelection,
    existingReminders: List<EventReminder>,
    allDay: Boolean,
): String = when (selection) {
    ReminderSelection.None -> stringResource(R.string.reminder_none)
    is ReminderSelection.Minutes -> formatMinutesLabel(selection.minutesBefore, allDay)
    ReminderSelection.Unchanged -> when (existingReminders.size) {
        0 -> stringResource(R.string.reminder_none)
        1 -> {
            val mins = existingReminders.single().minutesBefore
            val presets = if (allDay) ALL_DAY_REMINDER_PRESETS else TIMED_REMINDER_PRESETS
            val formatted = formatMinutesLabel(mins, allDay)
            if (mins in presets) formatted else stringResource(R.string.reminder_custom_keep, formatted)
        }

        else -> pluralStringResource(R.plurals.reminder_multiple, existingReminders.size, existingReminders.size)
    }
}
