package com.crowleysimon.calendar.testing.robots

import androidx.compose.ui.input.key.Key
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.nav.ActionsContext
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.screens.actions.ActionsRoute
import com.crowleysimon.calendar.ui.screens.actions.ActionsScreen
import com.crowleysimon.calendar.ui.screens.calendars.CalendarsScreen
import com.crowleysimon.calendar.ui.screens.detail.DetailScreen
import com.crowleysimon.calendar.ui.screens.permission.PermissionScreen
import com.crowleysimon.calendar.ui.screens.search.SearchScreen
import com.crowleysimon.calendar.ui.screens.settings.SettingsScreen
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** Owns detail rendering and event time-zone presentation assertions. */
class EventDetailScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun render(detail: EventDetail?, zone: ZoneId) {
        setContent {
            CalendarTheme {
                DetailScreen(
                    detail = detail,
                    loading = false,
                    zone = zone,
                    canWrite = true,
                    controller = AppController(Navigator()),
                    onEdit = {},
                    onOpenActions = {},
                )
            }
        }
    }

    fun assertMissingEvent() = assertTextDisplayed("This event may have been deleted.")

    fun assertTimeZoneLabelDisplayed(label: String) = assertTextDisplayed(label)

    fun assertTimeZoneNotDisplayed(zone: ZoneId) = assertTextAbsent(zone.id, substring = true)
}

/** Owns isolated Actions routes and the recurring-delete confirmation dialog. */
class EventActionsScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun renderDetailRoute(event: EventDetail, viewModel: CalendarViewModel, navigator: Navigator) {
        setContent {
            CalendarTheme {
                ActionsRoute(
                    context = ActionsContext.DETAIL,
                    eventId = event.eventId,
                    instanceStartMillis = event.instanceStartMillis,
                    instanceEndMillis = event.instanceEndMillis,
                    viewModel = viewModel,
                    navigator = navigator,
                    controller = AppController(navigator),
                )
            }
        }
    }

    fun assertDetailIsLoading() {
        assertTextAbsent("No actions available")
        assertTextDisplayed("Loading…")
    }

    fun awaitEditAction() {
        awaitText("Edit event", substring = false, timeoutMillis = 5_000L)
        assertTextAbsent("Loading…")
    }

    fun renderRecurringDeleteAction(today: LocalDate, onDelete: () -> Unit) {
        setContent {
            CalendarTheme {
                ActionsScreen(
                    context = ActionsContext.DETAIL,
                    selectedDate = today,
                    today = today,
                    isRecurring = true,
                    canModifyEvent = true,
                    controller = AppController(Navigator()),
                    onSearch = {},
                    onCalendars = {},
                    onSettings = {},
                    onJumpToday = {},
                    onJumpToDate = {},
                    onEditEvent = {},
                    onDeleteEvent = onDelete,
                )
            }
        }
    }

    fun openDeleteConfirmation() {
        clickText("Delete event", substring = true)
        waitForIdle()
    }

    fun assertRecurringDeleteConfirmation() =
        assertTextDisplayed("Delete entire recurring series?")

    fun pressCallOnCancel() {
        pressKeyOnText("Cancel", Key.Call)
        waitForIdle()
    }
}

/** Owns search empty-state rendering, erasing and query/empty-state focus. */
class EventSearchScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun renderEmpty(query: String, zone: ZoneId, onQueryChange: (String) -> Unit = {}) {
        setContent {
            CalendarTheme {
                SearchScreen(
                    query = query,
                    results = emptyList<EventInstance>(),
                    loading = false,
                    zone = zone,
                    controller = AppController(Navigator()),
                    onQueryChange = onQueryChange,
                    onOpenEvent = {},
                )
            }
        }
    }

    fun assertNoResults() = assertTextDisplayed("No matching events")

    fun eraseQuery() {
        clickText("Erase")
        waitForIdle()
    }

    fun assertQueryFocused() = assertFieldFocused()

    fun assertEmptyStateNotSelected() = assertTagNotSelected("search-empty-state")

    fun focusEmptyState() {
        pressKey(Key.DirectionDown)
        waitForIdle()
    }

    fun assertEmptyStateFocusedAndSelected() {
        assertTagDisplayed("search-empty-state")
        assertTagSelected("search-empty-state")
    }

    fun returnFocusToQuery() {
        pressKey(Key.DirectionUp)
        waitForIdle()
    }
}

/** Owns the visible-calendar list and its focused-row visibility control. */
class CalendarVisibilityScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun render(calendar: DeviceCalendar, onToggleVisibility: (Long) -> Unit) {
        setContent {
            CalendarTheme {
                CalendarsScreen(
                    calendars = listOf(calendar),
                    hiddenCalendarIds = emptySet(),
                    defaultCalendarId = 1L,
                    controller = AppController(Navigator()),
                    onToggleVisibility = onToggleVisibility,
                    onSetDefault = {},
                )
            }
        }
    }

    fun assertCalendarDisplayed(name: String) = assertTextDisplayed(name, substring = true)

    fun toggleFocusedCalendar() = pressKey(Key.DirectionRight)
}

/** Owns settings rows while retaining their original per-key idle boundaries. */
class CalendarSettingsScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun render(
        onDefaultTabChange: (HomeTab) -> Unit = {},
        onOpenNotificationSettings: () -> Unit = {},
    ) {
        setContent {
            CalendarTheme {
                SettingsScreen(
                    defaultTab = HomeTab.AGENDA,
                    defaultReminderMinutes = 10,
                    weekStartDay = DayOfWeek.MONDAY,
                    hintBarStyle = HintBarStyle.DEFAULT,
                    notificationsGranted = true,
                    controller = AppController(Navigator()),
                    onDefaultTabChange = onDefaultTabChange,
                    onDefaultReminderChange = {},
                    onWeekStartChange = {},
                    onHintBarStyleChange = {},
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenLicences = {},
                )
            }
        }
    }

    fun assertDefaultViewSettingDisplayed() = assertTextDisplayed("Default view", substring = true)

    fun cycleFocusedDefaultView() = pressKey(Key.DirectionRight)

    fun assertNotificationsGranted() = assertTextDisplayed("Granted", substring = true)

    fun openNotificationSettingsFromFirstRow() {
        repeat(4) {
            pressKey(Key.DirectionDown)
            waitForIdle()
        }
        pressKey(Key.DirectionCenter)
    }
}

/** Owns isolated permission actions and their focused-row confirmation. */
class CalendarPermissionScreenRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun render(onRequest: () -> Unit) {
        setContent {
            CalendarTheme {
                PermissionScreen(
                    denied = false,
                    onRequest = onRequest,
                    onOpenSettings = {},
                    onExit = {},
                    controller = AppController(Navigator()),
                )
            }
        }
    }

    fun assertGrantPermissionDisplayed() = assertTextDisplayed("Grant permission", substring = true)

    fun requestPermissionFromFocusedRow() = pressKey(Key.DirectionCenter)
}
