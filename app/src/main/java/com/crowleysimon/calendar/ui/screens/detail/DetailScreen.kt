package com.crowleysimon.calendar.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.RecurrenceOption
import com.crowleysimon.calendar.data.RecurrenceRules
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.LocalCanWriteCalendar
import com.crowleysimon.calendar.ui.nav.ActionsContext
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import java.time.Instant
import java.time.ZoneId

private data class DetailRowModel(
    val key: String,
    val label: String,
    val value: String,
    val dotColor: Int? = null,
)

@Composable
fun DetailRoute(
    eventId: Long,
    instanceStartMillis: Long,
    instanceEndMillis: Long,
    viewModel: CalendarViewModel,
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canWrite = LocalCanWriteCalendar.current ?: true
    var loading by remember { mutableStateOf(true) }
    var detail by remember { mutableStateOf<EventDetail?>(null) }

    LaunchedEffect(eventId, instanceStartMillis, instanceEndMillis, state.eventsByDay) {
        detail = viewModel.loadEventDetail(eventId, instanceStartMillis, instanceEndMillis)
        loading = false
    }

    DetailScreen(
        detail = detail,
        loading = loading,
        zone = state.zone,
        canWrite = canWrite,
        controller = controller,
        onEdit = {
            if (canWrite && detail?.isWritable == true) {
                navigator.push(Screen.Edit(eventId = eventId))
            }
        },
        onOpenActions = {
            navigator.push(
                Screen.Actions(
                    context = ActionsContext.DETAIL,
                    eventId = eventId,
                    instanceStartMillis = instanceStartMillis,
                    instanceEndMillis = instanceEndMillis,
                ),
            )
        },
        modifier = modifier,
    )
}

@Composable
fun DetailScreen(
    detail: EventDetail?,
    loading: Boolean,
    zone: ZoneId,
    canWrite: Boolean,
    controller: AppController,
    onEdit: () -> Unit,
    onOpenActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editable = detail != null && detail.isWritable && canWrite
    val owner = remember { Any() }
    DisposableEffect(controller, editable, detail) {
        controller.setKeyOverride(owner) { key ->
            when (key) {
                HardwareKey.Call -> {
                    if (editable) onEdit()
                    true
                }

                HardwareKey.Star -> {
                    if (editable) onOpenActions()
                    true
                }

                HardwareKey.Pound -> false
            }
        }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val hintKeyCall = stringResource(R.string.hint_key_call)
    val hintKeyStar = stringResource(R.string.hint_key_star)
    val hintEdit = stringResource(R.string.hint_edit)
    val hintMore = stringResource(R.string.hint_actions)

    val hints = buildList {
        if (editable) add(Hint(hintKeyCall, hintEdit, onEdit))
        if (detail != null && editable) add(Hint(hintKeyStar, hintMore, onOpenActions))
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (loading) {
            ScreenHeader(title = stringResource(R.string.app_name))
            EmptyState(
                title = stringResource(R.string.common_loading),
                modifier = Modifier.weight(1f),
            )
            HintBar(emptyList())
            return
        }

        if (detail == null) {
            ScreenHeader(title = stringResource(R.string.title_detail_not_found))
            EmptyState(
                title = stringResource(R.string.title_detail_not_found),
                subtitle = stringResource(R.string.detail_not_found_body),
                modifier = Modifier.weight(1f),
            )
            HintBar(emptyList())
            return
        }

        val title = detail.title.ifBlank { stringResource(R.string.event_untitled) }
        ScreenHeader(
            title = title,
            subtitle = detail.calendarName.ifBlank { null },
        )

        val whenValue = formatDetailWhen(detail, zone)
        val repeatValue = formatRecurrenceLabel(detail.rrule)
        val remindersValue = formatRemindersLabel(detail)
        val calendarValue = if (detail.isWritable) {
            detail.calendarName
        } else {
            "${detail.calendarName} · ${stringResource(R.string.detail_read_only_note)}"
        }

        val labelWhen = stringResource(R.string.detail_label_when)
        val labelRepeat = stringResource(R.string.detail_label_repeat)
        val labelCalendar = stringResource(R.string.detail_label_calendar)
        val labelLocation = stringResource(R.string.detail_label_location)
        val labelReminders = stringResource(R.string.detail_label_reminders)
        val labelDescription = stringResource(R.string.detail_label_description)

        val rows = remember(detail, whenValue, repeatValue, remindersValue, calendarValue) {
            buildList {
                add(DetailRowModel("when", labelWhen, whenValue))
                if (detail.isRecurring) {
                    add(DetailRowModel("repeat", labelRepeat, repeatValue))
                }
                add(DetailRowModel("calendar", labelCalendar, calendarValue, dotColor = detail.calendarColor))
                if (detail.location.isNotBlank()) {
                    add(DetailRowModel("location", labelLocation, detail.location))
                }
                if (remindersValue != null) {
                    add(DetailRowModel("reminders", labelReminders, remindersValue))
                }
                if (detail.description.isNotBlank()) {
                    add(DetailRowModel("description", labelDescription, detail.description))
                }
            }
        }

        var selected by rememberSaveable { mutableIntStateOf(0) }
        val clamped = selected.coerceIn(0, maxOf(0, rows.lastIndex))
        val dotCd = stringResource(R.string.cd_calendar_color)

        DpadList(
            items = rows,
            keyOf = { it.key },
            selectedIndex = clamped,
            onSelectedIndexChange = { selected = it },
            onConfirm = { /* Read-only detail rows scroll on Up/Down; Call edits */ },
            modifier = Modifier.weight(1f),
        ) { row, focused ->
            FocusableRow(focused = focused) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = row.value,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (row.key == "description") 12 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (row.dotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(row.dotColor))
                                .semantics { contentDescription = dotCd },
                        )
                    }
                }
            }
        }

        if (rows.isEmpty()) {
            Spacer(modifier = Modifier.weight(1f))
        }
        HintBar(hints)
    }
}

@Composable
internal fun formatDetailWhen(detail: EventDetail, zone: ZoneId): String {
    if (detail.allDay) {
        val start = CalendarTimeRules.utcMillisToLocalDate(detail.instanceStartMillis)
        val end = CalendarTimeRules.allDayEndDateInclusive(detail.instanceStartMillis, detail.instanceEndMillis)
        val allDayLabel = stringResource(R.string.event_all_day)
        return if (start == end) {
            "${CalendarTimeRules.formatShortDate(start)} · $allDayLabel"
        } else {
            "${CalendarTimeRules.formatShortDate(start)} – ${CalendarTimeRules.formatShortDate(end)} · $allDayLabel"
        }
    }
    val eventZone = CalendarTimeRules.resolveZoneId(detail.timeZoneId, zone)
    val startZdt = Instant.ofEpochMilli(detail.instanceStartMillis).atZone(eventZone)
    val endZdt = Instant.ofEpochMilli(detail.instanceEndMillis).atZone(eventZone)
    val range = CalendarTimeRules.formatTimeRange(detail.instanceStartMillis, detail.instanceEndMillis, eventZone)
    val base = if (startZdt.toLocalDate() == endZdt.toLocalDate()) {
        "${CalendarTimeRules.formatShortDate(startZdt.toLocalDate())} · $range"
    } else {
        "${CalendarTimeRules.formatShortDate(startZdt.toLocalDate())} ${CalendarTimeRules.formatTime(detail.instanceStartMillis, eventZone)} – " +
            "${CalendarTimeRules.formatShortDate(endZdt.toLocalDate())} ${CalendarTimeRules.formatTime(detail.instanceEndMillis, eventZone)}"
    }
    return if (eventZone != zone) {
        "$base · ${eventZone.id}"
    } else {
        base
    }
}

@Composable
fun formatRecurrenceLabel(rrule: String?): String = when (RecurrenceRules.fromRrule(rrule)) {
    RecurrenceOption.NONE -> stringResource(R.string.recurrence_none)
    RecurrenceOption.DAILY -> stringResource(R.string.recurrence_daily)
    RecurrenceOption.WEEKLY -> stringResource(R.string.recurrence_weekly)
    RecurrenceOption.MONTHLY -> stringResource(R.string.recurrence_monthly)
    RecurrenceOption.YEARLY -> stringResource(R.string.recurrence_yearly)
    RecurrenceOption.CUSTOM -> stringResource(R.string.recurrence_custom)
}

@Composable
fun formatMinutesLabel(minutes: Int, allDay: Boolean): String {
    if (minutes < 0) return stringResource(R.string.reminder_none)
    if (allDay) {
        return when {
            minutes == 0 -> stringResource(R.string.reminder_day_of_all_day)
            minutes % 1440 == 0 -> {
                val days = minutes / 1440
                pluralStringResource(R.plurals.reminder_days_before_all_day, days, days)
            }

            else -> stringResource(R.string.reminder_minutes_before, minutes)
        }
    }
    return when {
        minutes == 0 -> stringResource(R.string.reminder_at_time)
        minutes % 1440 == 0 -> {
            val days = minutes / 1440
            pluralStringResource(R.plurals.reminder_days_before, days, days)
        }

        minutes % 60 == 0 -> stringResource(R.string.reminder_hours_before, minutes / 60)
        else -> stringResource(R.string.reminder_minutes_before, minutes)
    }
}

@Composable
private fun formatRemindersLabel(detail: EventDetail): String? {
    if (detail.reminders.isEmpty()) return null
    return detail.reminders.map { formatMinutesLabel(it.minutesBefore, detail.allDay) }.joinToString(", ")
}
