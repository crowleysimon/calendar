package com.crowleysimon.calendar.ui.screens.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.components.CalendarTextField
import com.crowleysimon.calendar.ui.components.EventRow
import com.crowleysimon.calendar.ui.components.deleteLastOrSelection
import com.crowleysimon.calendar.ui.components.seededTextFieldValue
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.input.shortcutNumberFor
import java.time.ZoneId

@Composable
fun SearchRoute(
    viewModel: CalendarViewModel,
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val loading by viewModel.searchLoading.collectAsStateWithLifecycle()

    SearchScreen(
        query = query,
        results = results,
        loading = loading,
        zone = state.zone,
        controller = controller,
        onQueryChange = viewModel::updateSearchQuery,
        onOpenEvent = { ev ->
            navigator.push(
                Screen.Detail(
                    eventId = ev.eventId,
                    instanceStartMillis = ev.startMillis,
                    instanceEndMillis = ev.endMillis,
                ),
            )
        },
        modifier = modifier,
    )
}

@Composable
fun SearchScreen(
    query: String,
    results: List<EventInstance>,
    loading: Boolean,
    zone: ZoneId,
    controller: AppController,
    onQueryChange: (String) -> Unit,
    onOpenEvent: (EventInstance) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldFocusRequester = remember { FocusRequester() }
    val listFocusRequester = remember { FocusRequester() }

    var fieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(seededTextFieldValue(query))
    }
    var fieldFocused by rememberSaveable { mutableStateOf(true) }
    var listFocused by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        fieldFocusRequester.requestFocus()
    }

    DisposableEffect(controller, fieldFocused) {
        controller.hardwareShortcutsEnabled = !fieldFocused
        onDispose { controller.hardwareShortcutsEnabled = true }
    }

    val owner = remember { Any() }
    DisposableEffect(controller) {
        controller.setKeyOverride(owner) { false }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val hintKeyDown = stringResource(R.string.hint_key_down)
    val hintKeyBack = stringResource(R.string.hint_key_back)
    val hintResults = stringResource(R.string.hint_results)
    val hintErase = stringResource(R.string.hint_erase)

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_search))

        CalendarTextField(
            value = fieldValue,
            onValueChange = { next ->
                val textChanged = next.text != fieldValue.text
                fieldValue = next
                if (textChanged) {
                    selected = 0
                    onQueryChange(next.text)
                }
            },
            placeholder = stringResource(R.string.search_placeholder),
            focusRequester = fieldFocusRequester,
            imeAction = ImeAction.Search,
            onFocusedChange = { fieldFocused = it },
            // Unconditionally move focus to the results container even when empty
            // so the keypad is never trapped inside the IME.
            onMoveDown = { listFocusRequester.requestFocus() },
            onConfirm = { listFocusRequester.requestFocus() },
        )

        val clamped = selected.coerceIn(0, maxOf(0, results.lastIndex))
        DpadList(
            items = results,
            keyOf = { "search:${it.eventId}:${it.startMillis}" },
            selectedIndex = clamped,
            onSelectedIndexChange = { selected = it },
            onConfirm = onOpenEvent,
            wrapUp = false,
            autoFocus = false,
            selectionVisible = !fieldFocused,
            numberedItems = results.size.coerceAtMost(9),
            focusRequester = listFocusRequester,
            onVerticalMove = { index, down ->
                if (!down && index == 0) {
                    fieldFocusRequester.requestFocus()
                    true
                } else {
                    false
                }
            },
            header = if (results.isEmpty()) {
                {
                    FocusableRow(
                        focused = listFocused,
                        modifier = Modifier.testTag("search-empty-state"),
                    ) {
                        EmptyState(
                            title = when {
                                loading -> stringResource(R.string.common_loading)
                                query.isBlank() -> stringResource(R.string.search_empty_prompt)
                                else -> stringResource(R.string.search_no_results)
                            },
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { listFocused = it.isFocused },
        ) { ev, focused ->
            val pos = results.indexOf(ev)
            val date = CalendarTimeRules.spannedLocalDates(ev, zone).first
            val item = DayEventItem(
                instance = ev,
                date = date,
                dayIndex = 1,
                totalDays = 1,
                startsOnThisDay = true,
                endsOnThisDay = true,
            )
            EventRow(
                item = item,
                zone = zone,
                focused = focused,
                shortcutNumber = shortcutNumberFor(pos),
                onClick = { onOpenEvent(ev) },
            )
        }

        if (fieldFocused) {
            SoftkeyBar(
                left = Softkey(hintKeyDown, hintResults) { listFocusRequester.requestFocus() },
                right = if (fieldValue.text.isNotEmpty()) {
                    Softkey(hintKeyBack, hintErase) {
                        val updated = deleteLastOrSelection(fieldValue)
                        fieldValue = updated
                        selected = 0
                        onQueryChange(updated.text)
                    }
                } else null,
            )
        } else {
            SoftkeyBar()
        }
    }
}
