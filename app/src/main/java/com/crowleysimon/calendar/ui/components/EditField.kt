package com.crowleysimon.calendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.input.isInitialPress

/**
 * T9-safe text field: wires both [KeyboardActions] and [onPreviewKeyEvent] for
 * OK/Enter, renders its placeholder inside [decorationBox] with a visible 2 dp
 * focus ring, and selects the whole value once on initial focus when prefilled.
 */
@Composable
fun CalendarTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    listSelected: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    singleLine: Boolean = true,
    onFocusedChange: (Boolean) -> Unit = {},
    onMoveDown: () -> Unit = {},
    onMoveUp: () -> Unit = {},
    onConfirm: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var hasFocused by remember { mutableStateOf(false) }
    val highlighted = focused || listSelected
    val shape = RoundedCornerShape(14.dp)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onConfirm() },
            onNext = { onMoveDown() },
            onSearch = { onConfirm() },
            onGo = { onConfirm() },
        ),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        if (highlighted) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape,
                    )
                    .border(
                        width = if (highlighted) 2.dp else 1.dp,
                        color = if (highlighted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = shape,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                innerTextField()
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                val wasFocused = focused
                focused = state.isFocused
                if (state.isFocused && !wasFocused) {
                    if (!hasFocused && value.text.isNotEmpty()) {
                        onValueChange(value.copy(selection = TextRange(0, value.text.length)))
                    }
                    hasFocused = true
                } else if (!state.isFocused && wasFocused && !value.selection.collapsed) {
                    onValueChange(value.copy(selection = TextRange(value.text.length)))
                }
                onFocusedChange(state.isFocused)
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> {
                        onMoveDown()
                        true
                    }

                    Key.DirectionUp -> {
                        onMoveUp()
                        true
                    }

                    Key.DirectionCenter, Key.Enter -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                            onConfirm()
                        }
                        true
                    }

                    else -> false
                }
            },
    )
}

fun seededTextFieldValue(text: String): TextFieldValue =
    TextFieldValue(text = text, selection = TextRange(text.length))

/** Deletes the selected range (if non-empty) or the character before the cursor. */
fun deleteLastOrSelection(value: TextFieldValue): TextFieldValue {
    val text = value.text
    if (text.isEmpty()) return value
    val sel = value.selection
    if (!sel.collapsed) {
        val start = sel.min.coerceIn(0, text.length)
        val end = sel.max.coerceIn(start, text.length)
        val updated = text.removeRange(start, end)
        return TextFieldValue(text = updated, selection = TextRange(start))
    }
    val cursor = sel.start.coerceIn(0, text.length)
    if (cursor == 0) {
        val updated = text.dropLast(1)
        return TextFieldValue(text = updated, selection = TextRange(updated.length))
    }
    val updated = text.removeRange(cursor - 1, cursor)
    return TextFieldValue(text = updated, selection = TextRange(cursor - 1))
}
