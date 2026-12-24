package com.crowleysimon.calendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.input.numberedSemantics
import java.time.ZoneId

@Composable
fun EventRow(
    item: DayEventItem,
    zone: ZoneId,
    focused: Boolean,
    shortcutNumber: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val instance = item.instance
    val title = instance.title.ifBlank { stringResource(R.string.event_untitled) }
    val timeLabel = formatEventTimeSubtitle(item, zone)
    val subtitle = if (instance.location.isNotBlank()) {
        "$timeLabel · ${instance.location}"
    } else {
        timeLabel
    }
    val dotDescription = stringResource(R.string.cd_calendar_color)

    val rowModifier = if (shortcutNumber != null) {
        modifier.numberedSemantics(shortcutNumber - 1, title)
    } else {
        modifier
    }

    FocusableRow(
        focused = focused,
        shortcutNumber = shortcutNumber,
        hideShortcutSemantics = shortcutNumber != null,
        onClick = onClick,
        modifier = rowModifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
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
                    .background(Color(instance.calendarColor))
                    .semantics { contentDescription = dotDescription },
            )
        }
    }
}

@Composable
fun formatEventTimeSubtitle(item: DayEventItem, zone: ZoneId): String {
    val instance = item.instance
    if (instance.allDay) {
        return if (item.isMultiDay) {
            stringResource(R.string.event_day_of, item.dayIndex, item.totalDays)
        } else {
            stringResource(R.string.event_all_day)
        }
    }
    if (!item.isMultiDay) {
        return CalendarTimeRules.formatTimeRange(instance.startMillis, instance.endMillis, zone)
    }
    return when {
        item.startsOnThisDay -> stringResource(
            R.string.event_starts_at,
            CalendarTimeRules.formatTime(instance.startMillis, zone),
        )

        item.endsOnThisDay -> stringResource(
            R.string.event_continues_until,
            CalendarTimeRules.formatTime(instance.endMillis, zone),
        )

        else -> stringResource(R.string.event_day_of, item.dayIndex, item.totalDays)
    }
}
