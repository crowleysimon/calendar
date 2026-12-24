package com.crowleysimon.calendar.ui.screens.calendars

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.SectionHeader
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor

private sealed interface CalendarListRow {
    val key: String

    data class AccountHeader(val account: String) : CalendarListRow {
        override val key: String = "acct:$account"
    }

    data class CalendarEntry(val calendar: DeviceCalendar, val shortcutPos: Int) : CalendarListRow {
        override val key: String = "cal:${calendar.id}"
    }
}

@Composable
fun CalendarsRoute(
    viewModel: CalendarViewModel,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    CalendarsScreen(
        calendars = state.calendars,
        hiddenCalendarIds = state.hiddenCalendarIds,
        defaultCalendarId = state.preferredWritableCalendarId,
        controller = controller,
        onToggleVisibility = viewModel::toggleCalendarVisibility,
        onSetDefault = viewModel::setDefaultCalendar,
        modifier = modifier,
    )
}

@Composable
fun CalendarsScreen(
    calendars: List<DeviceCalendar>,
    hiddenCalendarIds: Set<Long>,
    defaultCalendarId: Long?,
    controller: AppController,
    onToggleVisibility: (Long) -> Unit,
    onSetDefault: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val localAccount = stringResource(R.string.calendars_local_account)
    val rows = remember(calendars, localAccount) {
        buildList {
            var pos = 0
            calendars.groupBy { it.accountName.ifBlank { localAccount } }
                .forEach { (account, group) ->
                    add(CalendarListRow.AccountHeader(account))
                    group.forEach { cal ->
                        add(CalendarListRow.CalendarEntry(cal, pos++))
                    }
                }
        }
    }

    var selected by rememberSaveable { mutableIntStateOf(0) }
    val clamped = selected.coerceIn(0, maxOf(0, rows.lastIndex))
    val focusedCalendar = (rows.getOrNull(clamped) as? CalendarListRow.CalendarEntry)?.calendar

    val owner = remember { Any() }
    DisposableEffect(controller, focusedCalendar) {
        controller.setKeyOverride(owner) { key ->
            when (key) {
                HardwareKey.Star -> {
                    if (focusedCalendar != null && focusedCalendar.isWritable) {
                        onSetDefault(focusedCalendar.id)
                        true
                    } else {
                        false
                    }
                }

                else -> false
            }
        }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val hintKeyLeftRight = stringResource(R.string.hint_key_left_right)
    val hintKeyStar = stringResource(R.string.hint_key_star)
    val hintChange = stringResource(R.string.hint_change)
    val hintSetDefault = stringResource(R.string.calendars_set_default)
    val dotCd = stringResource(R.string.cd_calendar_color)

    val hints = buildList {
        if (focusedCalendar != null) {
            add(Hint(hintKeyLeftRight, hintChange) { onToggleVisibility(focusedCalendar.id) })
            if (focusedCalendar.isWritable && focusedCalendar.id != defaultCalendarId) {
                add(Hint(hintKeyStar, hintSetDefault) { onSetDefault(focusedCalendar.id) })
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_calendars))

        if (rows.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.calendars_empty_title),
                subtitle = stringResource(R.string.calendars_empty_subtitle),
                modifier = Modifier.weight(1f),
            )
        } else {
            val totalCals = rows.count { it is CalendarListRow.CalendarEntry }
            DpadList(
                items = rows,
                keyOf = { it.key },
                selectedIndex = clamped,
                onSelectedIndexChange = { selected = it },
                onConfirm = { row ->
                    if (row is CalendarListRow.CalendarEntry) onToggleVisibility(row.calendar.id)
                },
                isSelectable = { it is CalendarListRow.CalendarEntry },
                numberedItems = totalCals.coerceAtMost(9),
                onHorizontal = { _ ->
                    val entry = rows.getOrNull(clamped) as? CalendarListRow.CalendarEntry
                    if (entry != null) {
                        onToggleVisibility(entry.calendar.id)
                        true
                    } else {
                        false
                    }
                },
                modifier = Modifier.weight(1f),
            ) { row, focused ->
                when (row) {
                    is CalendarListRow.AccountHeader -> SectionHeader(title = row.account)
                    is CalendarListRow.CalendarEntry -> {
                        val cal = row.calendar
                        val visible = cal.id !in hiddenCalendarIds
                        val isDefault = cal.id == defaultCalendarId
                        val statusParts = buildList {
                            add(stringResource(if (visible) R.string.common_visible else R.string.common_hidden))
                            if (isDefault) add(stringResource(R.string.common_default))
                            if (!cal.isWritable) add(stringResource(R.string.common_read_only))
                        }
                        val shortcut = shortcutNumberFor(row.shortcutPos)
                        FocusableRow(
                            focused = focused,
                            shortcutNumber = shortcut,
                            hideShortcutSemantics = shortcut != null,
                            onClick = { onToggleVisibility(cal.id) },
                            modifier = if (shortcut != null) {
                                Modifier.numberedSemantics(row.shortcutPos, cal.displayName)
                            } else {
                                Modifier
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cal.displayName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = statusParts.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(cal.color))
                                        .semantics { contentDescription = dotCd },
                                )
                            }
                        }
                    }
                }
            }
        }

        HintBar(hints)
    }
}
