package com.crowleysimon.calendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.calendar.data.MonthGridBuilder
import com.crowleysimon.family.ui.input.isInitialPress
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class MonthFocusArea {
    TABS,
    MONTH_HEADER,
    GRID,
}

@Composable
fun MonthGridView(
    selectedDate: LocalDate,
    today: LocalDate,
    weekStartDay: DayOfWeek,
    eventDates: Set<LocalDate>,
    selectedDayEvents: List<DayEventItem>,
    zone: ZoneId,
    focusArea: MonthFocusArea,
    onFocusAreaChange: (MonthFocusArea) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onStepMonth: (Long) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val yearMonth = YearMonth.from(selectedDate)
    val rows = remember(yearMonth, weekStartDay, eventDates) {
        MonthGridBuilder.build(yearMonth, weekStartDay, eventDates)
    }
    val headers = remember(weekStartDay) { MonthGridBuilder.dayOfWeekHeaders(weekStartDay) }

    val headerFocusRequester = remember { FocusRequester() }
    val gridFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusArea) {
        when (focusArea) {
            MonthFocusArea.MONTH_HEADER -> headerFocusRequester.requestFocus()
            MonthFocusArea.GRID -> gridFocusRequester.requestFocus()
            MonthFocusArea.TABS -> Unit
        }
    }

    val headerFocused = focusArea == MonthFocusArea.MONTH_HEADER
    val gridFocused = focusArea == MonthFocusArea.GRID

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        // Focusable < Month Year > header row: Left/Right steps whole months; Up -> Tabs; Down -> Grid.
        val headerShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("month-header")
                .focusRequester(headerFocusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onStepMonth(-1L)
                            true
                        }

                        Key.DirectionRight -> {
                            onStepMonth(1L)
                            true
                        }

                        Key.DirectionUp -> {
                            onFocusAreaChange(MonthFocusArea.TABS)
                            true
                        }

                        Key.DirectionDown -> {
                            onFocusAreaChange(MonthFocusArea.GRID)
                            true
                        }

                        else -> false
                    }
                }
                .clip(headerShape)
                .background(
                    if (headerFocused) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    headerShape,
                )
                .border(
                    width = 2.dp,
                    color = if (headerFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = headerShape,
                )
                .clickable { onFocusAreaChange(MonthFocusArea.MONTH_HEADER) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.month_header_format, CalendarTimeRules.formatMonthYear(selectedDate)),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Day-of-week column headers.
        Row(modifier = Modifier.fillMaxWidth()) {
            headers.forEach { dow ->
                Text(
                    text = dow.getDisplayName(TextStyle.NARROW, Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // 7-column D-pad grid.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("month-grid")
                .focusRequester(gridFocusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onSelectDate(selectedDate.minusDays(1))
                            true
                        }

                        Key.DirectionRight -> {
                            onSelectDate(selectedDate.plusDays(1))
                            true
                        }

                        Key.DirectionDown -> {
                            onSelectDate(selectedDate.plusDays(7))
                            true
                        }

                        Key.DirectionUp -> {
                            val inTopRow = rows.firstOrNull()?.any { it.date == selectedDate } == true
                            if (inTopRow) {
                                onFocusAreaChange(MonthFocusArea.MONTH_HEADER)
                            } else {
                                onSelectDate(selectedDate.minusDays(7))
                            }
                            true
                        }

                        Key.DirectionCenter, Key.Enter -> {
                            if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                onOpenDay(selectedDate)
                            }
                            true
                        }

                        else -> false
                    }
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            rows.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    week.forEach { cell ->
                        val isSelected = cell.date == selectedDate
                        val isToday = cell.date == today
                        val cellFocused = isSelected && gridFocused
                        val shape = RoundedCornerShape(8.dp)
                        val bg = when {
                            cellFocused -> MaterialTheme.colorScheme.primaryContainer
                            isToday -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> Color.Transparent
                        }
                        val borderColor = when {
                            cellFocused -> MaterialTheme.colorScheme.primary
                            isSelected -> MaterialTheme.colorScheme.outlineVariant
                            else -> Color.Transparent
                        }
                        val textColor = when {
                            cellFocused -> MaterialTheme.colorScheme.onPrimaryContainer
                            isToday -> MaterialTheme.colorScheme.primary
                            cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(bg, shape)
                                .border(if (cellFocused) 2.dp else 1.dp, borderColor, shape)
                                .clickable {
                                    if (isSelected) {
                                        onOpenDay(cell.date)
                                    } else {
                                        onSelectDate(cell.date)
                                        onFocusAreaChange(MonthFocusArea.GRID)
                                    }
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = cell.date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                ),
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (cell.hasEvents) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact 2-line preview of the focused date.
        val countLabel = if (selectedDayEvents.isEmpty()) {
            stringResource(R.string.month_no_events)
        } else {
            pluralStringResource(R.plurals.month_event_count, selectedDayEvents.size, selectedDayEvents.size)
        }
        val firstSummary = selectedDayEvents.firstOrNull()?.let { item ->
            val time = formatEventTimeSubtitle(item, zone)
            val title = item.instance.title.ifBlank { stringResource(R.string.event_untitled) }
            "$time · $title"
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable { onOpenDay(selectedDate) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = "${CalendarTimeRules.formatShortDate(selectedDate)} · $countLabel",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (firstSummary != null) {
                Text(
                    text = firstSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
