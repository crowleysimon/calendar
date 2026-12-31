package com.crowleysimon.calendar.ui.screens.actions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.LocalCanWriteCalendar
import com.crowleysimon.calendar.ui.components.DpadDatePickerCard
import com.crowleysimon.calendar.ui.nav.ActionsContext
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.family.ui.components.ConfirmDialog
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import java.time.LocalDate
import kotlinx.coroutines.launch

enum class ActionEntry {
    SEARCH,
    CALENDARS,
    JUMP_DATE,
    SETTINGS,
    TODAY,
    EDIT_EVENT,
    DELETE_EVENT,
}

@Composable
fun ActionsRoute(
    context: ActionsContext,
    eventId: Long?,
    instanceStartMillis: Long?,
    instanceEndMillis: Long?,
    viewModel: CalendarViewModel,
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canWrite = LocalCanWriteCalendar.current ?: true
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(context == ActionsContext.DETAIL) }
    var detail by remember { mutableStateOf<EventDetail?>(null) }
    var deleteError by remember { mutableStateOf(false) }

    LaunchedEffect(context, eventId) {
        if (context == ActionsContext.DETAIL) {
            if (eventId != null) {
                detail = viewModel.loadEventDetail(
                    eventId,
                    instanceStartMillis ?: 0L,
                    instanceEndMillis ?: 0L,
                )
            }
            loading = false
        }
    }

    ActionsScreen(
        context = context,
        selectedDate = state.selectedDate,
        today = state.today,
        loading = loading,
        isRecurring = detail?.isRecurring == true,
        canModifyEvent = canWrite && detail?.isWritable == true,
        deleteError = deleteError,
        controller = controller,
        onSearch = { navigator.replaceTop(Screen.Search) },
        onCalendars = { navigator.replaceTop(Screen.Calendars) },
        onSettings = { navigator.replaceTop(Screen.Settings) },
        onJumpToday = {
            viewModel.jumpToToday()
            navigator.pop()
        },
        onJumpToDate = { date ->
            viewModel.jumpToDate(date)
            navigator.pop()
        },
        onEditEvent = {
            if (eventId != null) {
                navigator.replaceTop(Screen.Edit(eventId = eventId))
            }
        },
        onDeleteEvent = {
            if (eventId != null) {
                scope.launch {
                    val result = viewModel.deleteEvent(eventId)
                    if (result.isSuccess) {
                        deleteError = false
                        navigator.popToRoot()
                    } else {
                        deleteError = true
                    }
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
fun ActionsScreen(
    context: ActionsContext,
    selectedDate: LocalDate,
    today: LocalDate,
    isRecurring: Boolean,
    canModifyEvent: Boolean,
    deleteError: Boolean = false,
    loading: Boolean = false,
    controller: AppController,
    onSearch: () -> Unit,
    onCalendars: () -> Unit,
    onSettings: () -> Unit,
    onJumpToday: () -> Unit,
    onJumpToDate: (LocalDate) -> Unit,
    onEditEvent: () -> Unit,
    onDeleteEvent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owner = remember { Any() }
    DisposableEffect(controller) {
        controller.setKeyOverride(owner) { false }
        onDispose { controller.clearKeyOverride(owner) }
    }

    var showJumpPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = showJumpPicker) {
        showJumpPicker = false
    }

    val entries = remember(context, selectedDate, today, canModifyEvent) {
        when (context) {
            ActionsContext.HOME -> buildList {
                add(ActionEntry.SEARCH)
                add(ActionEntry.CALENDARS)
                add(ActionEntry.JUMP_DATE)
                add(ActionEntry.SETTINGS)
                if (selectedDate != today) add(ActionEntry.TODAY)
            }

            ActionsContext.DETAIL -> buildList {
                if (canModifyEvent) {
                    add(ActionEntry.EDIT_EVENT)
                    add(ActionEntry.DELETE_EVENT)
                }
            }
        }
    }

    var selected by rememberSaveable { mutableIntStateOf(0) }
    val clamped = selected.coerceIn(0, maxOf(0, entries.lastIndex))

    fun activate(entry: ActionEntry) {
        when (entry) {
            ActionEntry.SEARCH -> onSearch()
            ActionEntry.CALENDARS -> onCalendars()
            ActionEntry.JUMP_DATE -> showJumpPicker = true
            ActionEntry.SETTINGS -> onSettings()
            ActionEntry.TODAY -> onJumpToday()
            ActionEntry.EDIT_EVENT -> onEditEvent()
            ActionEntry.DELETE_EVENT -> showDeleteConfirm = true
        }
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(
                if (isRecurring) R.string.delete_series_confirm_title else R.string.delete_confirm_title,
            ),
            message = stringResource(
                if (isRecurring) R.string.delete_series_confirm_body else R.string.delete_confirm_body,
            ),
            confirmLabel = stringResource(R.string.common_delete),
            cancelLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                showDeleteConfirm = false
                onDeleteEvent()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    val hintKeyLeftRight = stringResource(R.string.hint_key_left_right)
    val hintKeyUpDown = stringResource(R.string.hint_key_up_down)
    val hintKeyOk = stringResource(R.string.hint_key_ok)
    val hintUnit = stringResource(R.string.hint_unit)
    val hintAdjust = stringResource(R.string.hint_adjust)
    val hintConfirm = stringResource(R.string.hint_confirm)

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = if (showJumpPicker) {
                stringResource(R.string.picker_jump_title)
            } else {
                stringResource(R.string.title_actions)
            },
            subtitle = stringResource(R.string.app_name),
        )

        if (deleteError) {
            Text(
                text = stringResource(R.string.action_delete_failed),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }

        if (loading) {
            EmptyState(
                title = stringResource(R.string.common_loading),
                modifier = Modifier.weight(1f),
            )
        } else if (showJumpPicker) {
            Column(modifier = Modifier.weight(1f)) {
                DpadDatePickerCard(
                    initialDate = selectedDate,
                    onConfirm = { date ->
                        showJumpPicker = false
                        onJumpToDate(date)
                    },
                    onCancel = { showJumpPicker = false },
                )
            }
        } else if (entries.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.actions_empty),
                modifier = Modifier.weight(1f),
            )
        } else {
            DpadList(
                items = entries,
                keyOf = { it.name },
                selectedIndex = clamped,
                onSelectedIndexChange = { selected = it },
                onConfirm = ::activate,
                numberedItems = entries.size.coerceAtMost(9),
                modifier = Modifier.weight(1f),
            ) { entry, focused ->
                val pos = entries.indexOf(entry)
                val label = when (entry) {
                    ActionEntry.SEARCH -> stringResource(R.string.action_search)
                    ActionEntry.CALENDARS -> stringResource(R.string.action_calendars)
                    ActionEntry.JUMP_DATE -> stringResource(R.string.action_jump_date)
                    ActionEntry.SETTINGS -> stringResource(R.string.action_settings)
                    ActionEntry.TODAY -> stringResource(R.string.action_today)
                    ActionEntry.EDIT_EVENT -> stringResource(R.string.action_edit_event)
                    ActionEntry.DELETE_EVENT -> stringResource(R.string.action_delete_event)
                }
                val shortcut = shortcutNumberFor(pos)
                FocusableRow(
                    focused = focused,
                    shortcutNumber = shortcut,
                    hideShortcutSemantics = shortcut != null,
                    onClick = { activate(entry) },
                    modifier = Modifier.numberedSemantics(pos, label),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (entry == ActionEntry.DELETE_EVENT) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (showJumpPicker) {
            SoftkeyBar(
                left = Softkey(hintKeyLeftRight, hintUnit),
                center = Softkey(hintKeyUpDown, hintAdjust),
                right = Softkey(hintKeyOk, hintConfirm),
            )
        } else {
            SoftkeyBar()
        }
    }
}
