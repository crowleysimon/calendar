package com.crowleysimon.calendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.calendar.R
import com.crowleysimon.family.ui.input.isInitialPress
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

/**
 * Keypad-first date picker: Left/Right moves between Year, Month, Day;
 * Up/Down adjusts the focused unit; OK confirms.
 */
@Composable
fun DpadDatePickerCard(
    initialDate: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var date by remember(initialDate) { mutableStateOf(initialDate) }
    var unit by remember { mutableIntStateOf(2) } // 0 = Year, 1 = Month, 2 = Day
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun adjust(delta: Int) {
        date = when (unit) {
            0 -> {
                val targetYear = (date.year + delta).coerceIn(1970, 2100)
                val maxDay = YearMonth.of(targetYear, date.month).lengthOfMonth()
                LocalDate.of(targetYear, date.month, date.dayOfMonth.coerceAtMost(maxDay))
            }

            1 -> {
                val ym = YearMonth.from(date).plusMonths(delta.toLong())
                ym.atDay(date.dayOfMonth.coerceAtMost(ym.lengthOfMonth()))
            }

            else -> date.plusDays(delta.toLong())
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        unit = (unit + 2) % 3
                        true
                    }

                    Key.DirectionRight -> {
                        unit = (unit + 1) % 3
                        true
                    }

                    Key.DirectionUp -> {
                        adjust(1)
                        true
                    }

                    Key.DirectionDown -> {
                        adjust(-1)
                        true
                    }

                    Key.DirectionCenter, Key.Enter -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) onConfirm(date)
                        true
                    }

                    Key.Back, Key.Escape -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) onCancel()
                        true
                    }

                    else -> false
                }
            }
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .border(2.dp, MaterialTheme.colorScheme.primary, shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StepperCell(
                label = stringResource(R.string.picker_year),
                value = date.year.toString(),
                focused = unit == 0,
                onClick = { unit = 0; adjust(1) },
                modifier = Modifier.weight(1f),
            )
            StepperCell(
                label = stringResource(R.string.picker_month),
                value = String.format(Locale.US, "%02d", date.monthValue),
                focused = unit == 1,
                onClick = { unit = 1; adjust(1) },
                modifier = Modifier.weight(1f),
            )
            StepperCell(
                label = stringResource(R.string.picker_day),
                value = String.format(Locale.US, "%02d", date.dayOfMonth),
                focused = unit == 2,
                onClick = { unit = 2; adjust(1) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.common_cancel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onCancel),
            )
            Text(
                text = stringResource(R.string.picker_confirm),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onConfirm(date) },
            )
        }
    }
}

/**
 * Keypad-first time picker: Left selects Hour, Right selects Minute (1-min steps);
 * Up/Down adjusts; OK confirms.
 */
@Composable
fun DpadTimePickerCard(
    initialTime: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var time by remember(initialTime) { mutableStateOf(initialTime) }
    var unit by remember { mutableIntStateOf(0) } // 0 = Hour, 1 = Minute
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun adjust(delta: Int) {
        time = if (unit == 0) {
            time.plusHours(delta.toLong())
        } else {
            time.plusMinutes(delta.toLong())
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        unit = 0
                        true
                    }

                    Key.DirectionRight -> {
                        unit = 1
                        true
                    }

                    Key.DirectionUp -> {
                        adjust(1)
                        true
                    }

                    Key.DirectionDown -> {
                        adjust(-1)
                        true
                    }

                    Key.DirectionCenter, Key.Enter -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) onConfirm(time)
                        true
                    }

                    Key.Back, Key.Escape -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) onCancel()
                        true
                    }

                    else -> false
                }
            }
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .border(2.dp, MaterialTheme.colorScheme.primary, shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StepperCell(
                label = stringResource(R.string.picker_hour),
                value = String.format(Locale.US, "%02d", time.hour),
                focused = unit == 0,
                onClick = { unit = 0; adjust(1) },
                modifier = Modifier.weight(1f),
            )
            StepperCell(
                label = stringResource(R.string.picker_minute),
                value = String.format(Locale.US, "%02d", time.minute),
                focused = unit == 1,
                onClick = { unit = 1; adjust(1) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.common_cancel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onCancel),
            )
            Text(
                text = stringResource(R.string.picker_confirm),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onConfirm(time) },
            )
        }
    }
}

@Composable
private fun StepperCell(
    label: String,
    value: String,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (focused) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (focused) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
