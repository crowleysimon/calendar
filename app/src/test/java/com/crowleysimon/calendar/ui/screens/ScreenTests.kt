package com.crowleysimon.calendar.ui.screens

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.nav.ActionsContext
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.screens.actions.ActionsRoute
import com.crowleysimon.calendar.ui.screens.actions.ActionsScreen
import com.crowleysimon.calendar.ui.screens.calendars.CalendarsScreen
import com.crowleysimon.calendar.ui.screens.detail.DetailScreen
import com.crowleysimon.calendar.ui.screens.edit.EditRoute
import com.crowleysimon.calendar.ui.screens.edit.EditScreen
import com.crowleysimon.calendar.ui.screens.permission.PermissionScreen
import com.crowleysimon.calendar.ui.screens.search.SearchScreen
import com.crowleysimon.calendar.ui.screens.settings.SettingsScreen
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.io.File
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ScreenTests {
    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val zone = ZoneId.of("Australia/Brisbane")
    private val today = LocalDate.of(2026, 12, 12)
    private val writableCal = DeviceCalendar(1L, "Personal", "user@example.com", "com.google", 0xFFC63434.toInt(), true, true, true)

    private fun fixedClockAt(date: LocalDate, time: LocalTime): Clock =
        Clock.fixed(LocalDateTime.of(date, time).atZone(zone).toInstant(), zone)

    private fun createViewModel(clock: Clock): CalendarViewModel {
        val repo = FakeCalendarRepository().apply {
            seed(calendars = listOf(writableCal))
        }
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.root, "screen-${UUID.randomUUID()}.preferences_pb") },
        )
        return CalendarViewModel(
            repository = repo,
            settingsStore = SettingsStore(dataStore),
            reminderScheduler = FakeReminderScheduler(),
            clock = clock,
            savedStateHandle = SavedStateHandle(),
        )
    }

    @Test
    fun editScreenShowsNotFoundWhenExistingEventMissing() {
        rule.setContent {
            CalendarTheme {
                EditScreen(
                    eventId = 99L,
                    loaded = true,
                    existing = null,
                    initialDate = today,
                    writableCalendars = listOf(writableCal),
                    preferredCalendarId = 1L,
                    defaultReminderMinutes = 10,
                    zone = zone,
                    controller = AppController(Navigator()),
                    onSave = {},
                    onCancel = {},
                )
            }
        }
        rule.onNodeWithText("This event may have been deleted.").assertIsDisplayed()
    }

    @Test
    fun editScreenPreservesMultipleRemindersDisplayAndFocusesTitleOnCreate() {
        val detail = EventDetail(
            eventId = 1L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "Board Meeting",
            location = "",
            description = "",
            masterStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
            masterEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(11, 0), zone),
            instanceStartMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(10, 0), zone),
            instanceEndMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(11, 0), zone),
            allDay = false,
            timeZoneId = zone.id,
            rrule = null,
            reminders = listOf(EventReminder(10), EventReminder(60)),
        )
        rule.setContent {
            CalendarTheme {
                EditScreen(
                    eventId = 1L,
                    loaded = true,
                    existing = detail,
                    initialDate = today,
                    writableCalendars = listOf(writableCal),
                    preferredCalendarId = 1L,
                    defaultReminderMinutes = 10,
                    zone = zone,
                    controller = AppController(Navigator()),
                    onSave = {},
                    onCancel = {},
                )
            }
        }
        repeat(8) {
            rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        }
        rule.waitForIdle()
        rule.onNodeWithText("2 reminders (keep)").assertIsDisplayed()
    }

    @Test
    fun detailActionsShowsLoadingInsteadOfEmptyStateUntilDetailResolves() {
        val calendar = CalendarTestFixtures.personalCalendar()
        val event = CalendarTestFixtures.timedEvent(1L, calendar, "Meeting")
        val gate = CompletableDeferred<Unit>()
        val fake = FakeCalendarRepository().apply {
            seed(calendars = listOf(calendar), events = listOf(event))
        }
        val repository = object : CalendarRepository by fake {
            override suspend fun getEventDetail(
                eventId: Long,
                instanceStartMillis: Long,
                instanceEndMillis: Long,
            ): EventDetail? {
                gate.await()
                return fake.getEventDetail(eventId, instanceStartMillis, instanceEndMillis)
            }
        }
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.root, "actions-${UUID.randomUUID()}.preferences_pb") },
        )
        val viewModel = CalendarViewModel(
            repository = repository,
            settingsStore = SettingsStore(dataStore),
            reminderScheduler = FakeReminderScheduler(),
            clock = fixedClockAt(today, LocalTime.of(9, 0)),
            savedStateHandle = SavedStateHandle(),
        )
        val navigator = Navigator()
        rule.setContent {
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
        rule.waitForIdle()

        rule.onNodeWithText("No actions available").assertDoesNotExist()
        rule.onNodeWithText("Loading…").assertIsDisplayed()

        gate.complete(Unit)
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithText("Edit event").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Loading…").assertDoesNotExist()
    }

    @Test
    fun actionsScreenDeleteConfirmSwallowsCallKey() {
        var deleted = false
        rule.setContent {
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
                    onDeleteEvent = { deleted = true },
                )
            }
        }

        rule.onNodeWithText("Delete event", substring = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Delete entire recurring series?").assertIsDisplayed()

        // Pressing Call inside ConfirmDialog must not confirm deletion.
        rule.onNodeWithText("Cancel").performKeyInput { pressKey(Key.Call) }
        rule.waitForIdle()
        assertFalse(deleted)
    }

    @Test
    fun searchScreenRendersEmptyAndEraseHintIsInteractive() {
        var latestQuery = "abc"
        rule.setContent {
            CalendarTheme {
                SearchScreen(
                    query = latestQuery,
                    results = emptyList(),
                    loading = false,
                    zone = zone,
                    controller = AppController(Navigator()),
                    onQueryChange = { latestQuery = it },
                    onOpenEvent = {},
                )
            }
        }
        rule.onNodeWithText("No matching events").assertIsDisplayed()
        // Field auto-selects prefilled query on focus gain, so Erase clears the selection.
        rule.onNodeWithText("Erase").performClick()
        rule.waitForIdle()
        assertEquals("", latestQuery)
    }

    @Test
    fun searchEmptyStateShowsFocusRingOnDownAndUpReturnsFocusToField() {
        rule.setContent {
            CalendarTheme {
                SearchScreen(
                    query = "UnmatchedQuery",
                    results = emptyList(),
                    loading = false,
                    zone = zone,
                    controller = AppController(Navigator()),
                    onQueryChange = {},
                    onOpenEvent = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNode(hasSetTextAction()).assertIsFocused()
        rule.onNodeWithTag("search-empty-state").assertIsNotSelected()

        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNodeWithTag("search-empty-state").assertIsDisplayed().assertIsSelected()

        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }
        rule.waitForIdle()
        rule.onNode(hasSetTextAction()).assertIsFocused()
        rule.onNodeWithTag("search-empty-state").assertIsNotSelected()
    }

    @Test
    fun calendarsSettingsDetailAndPermissionScreensRenderAndRespondToKeys() {
        var toggledCal: Long? = null
        rule.setContent {
            CalendarTheme {
                CalendarsScreen(
                    calendars = listOf(writableCal),
                    hiddenCalendarIds = emptySet(),
                    defaultCalendarId = 1L,
                    controller = AppController(Navigator()),
                    onToggleVisibility = { toggledCal = it },
                    onSetDefault = {},
                )
            }
        }
        rule.onNodeWithText("Personal", substring = true).assertIsDisplayed()
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(1L, toggledCal)
    }

    @Test
    fun settingsScreenCyclesDefaultViewOnRight() {
        var chosenTab: HomeTab? = null
        rule.setContent {
            CalendarTheme {
                SettingsScreen(
                    defaultTab = HomeTab.AGENDA,
                    defaultReminderMinutes = 10,
                    weekStartDay = DayOfWeek.MONDAY,
                    hintBarStyle = HintBarStyle.DEFAULT,
                    notificationsGranted = true,
                    controller = AppController(Navigator()),
                    onDefaultTabChange = { chosenTab = it },
                    onDefaultReminderChange = {},
                    onWeekStartChange = {},
                    onHintBarStyleChange = {},
                    onOpenNotificationSettings = {},
                    onOpenLicences = {},
                )
            }
        }
        rule.onNodeWithText("Default view", substring = true).assertIsDisplayed()
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(HomeTab.DAY, chosenTab)
    }

    @Test
    fun settingsScreenOpensNotificationSettingsWhenAlreadyGranted() {
        var opened = false
        rule.setContent {
            CalendarTheme {
                SettingsScreen(
                    defaultTab = HomeTab.AGENDA,
                    defaultReminderMinutes = 10,
                    weekStartDay = DayOfWeek.MONDAY,
                    hintBarStyle = HintBarStyle.DEFAULT,
                    notificationsGranted = true,
                    controller = AppController(Navigator()),
                    onDefaultTabChange = {},
                    onDefaultReminderChange = {},
                    onWeekStartChange = {},
                    onHintBarStyleChange = {},
                    onOpenNotificationSettings = { opened = true },
                    onOpenLicences = {},
                )
            }
        }
        rule.onNodeWithText("Granted", substring = true).assertIsDisplayed()
        // Move to the Notifications row (row 5) and confirm it.
        repeat(4) {
            rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
            rule.waitForIdle()
        }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        assertTrue(opened)
    }

    @Test
    fun permissionAndDetailScreensRenderCleanly() {
        var requested = false
        rule.setContent {
            CalendarTheme {
                PermissionScreen(
                    denied = false,
                    onRequest = { requested = true },
                    onOpenSettings = {},
                    onExit = {},
                    controller = AppController(Navigator()),
                )
            }
        }
        rule.onNodeWithText("Grant permission", substring = true).assertIsDisplayed()
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        assertTrue(requested)
    }

    @Test
    fun detailScreenNotFoundRendersEmptyState() {
        rule.setContent {
            CalendarTheme {
                DetailScreen(
                    detail = null,
                    loading = false,
                    zone = zone,
                    canWrite = true,
                    controller = AppController(Navigator()),
                    onEdit = {},
                    onOpenActions = {},
                )
            }
        }
        rule.onNodeWithText("This event may have been deleted.").assertIsDisplayed()
    }

    @Test
    fun detailScreenFormatsNonLocalTimeZoneWithLabelAndLocalWithout() {
        val nyZone = ZoneId.of("America/New_York")
        val dec13 = LocalDate.of(2026, 12, 13)
        val nyStart = CalendarTimeRules.timedMillis(dec13, LocalTime.of(9, 0), nyZone)
        val nyEnd = CalendarTimeRules.timedMillis(dec13, LocalTime.of(10, 0), nyZone)
        val nyDetail = EventDetail(
            eventId = 10L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "NYC Standup",
            location = "",
            description = "",
            masterStartMillis = nyStart,
            masterEndMillis = nyEnd,
            instanceStartMillis = nyStart,
            instanceEndMillis = nyEnd,
            allDay = false,
            timeZoneId = nyZone.id,
            rrule = null,
            reminders = emptyList(),
        )
        rule.setContent {
            CalendarTheme {
                DetailScreen(
                    detail = nyDetail,
                    loading = false,
                    zone = zone, // Australia/Brisbane (where 09:00 NY is 00:00 Dec 14)
                    canWrite = true,
                    controller = AppController(Navigator()),
                    onEdit = {},
                    onOpenActions = {},
                )
            }
        }
        rule.onNodeWithText("Sun 13 Dec · 09:00–10:00 · America/New_York").assertIsDisplayed()
    }

    @Test
    fun detailScreenOmitsTimeZoneLabelWhenEventMatchesDeviceZone() {
        val dec13 = LocalDate.of(2026, 12, 13)
        val start = CalendarTimeRules.timedMillis(dec13, LocalTime.of(9, 0), zone)
        val end = CalendarTimeRules.timedMillis(dec13, LocalTime.of(10, 0), zone)
        val localDetail = EventDetail(
            eventId = 11L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "Brisbane Coffee",
            location = "",
            description = "",
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = false,
            timeZoneId = zone.id,
            rrule = null,
            reminders = emptyList(),
        )
        rule.setContent {
            CalendarTheme {
                DetailScreen(
                    detail = localDetail,
                    loading = false,
                    zone = zone,
                    canWrite = true,
                    controller = AppController(Navigator()),
                    onEdit = {},
                    onOpenActions = {},
                )
            }
        }
        rule.onNodeWithText("Sun 13 Dec · 09:00–10:00").assertIsDisplayed()
        rule.onNodeWithText("Australia/Brisbane", substring = true).assertDoesNotExist()
    }

    @Test
    fun editScreenPreservesNonLocalEventDateTimeAndZoneOnLoadAndSave() {
        val nyZone = ZoneId.of("America/New_York")
        val dec13 = LocalDate.of(2026, 12, 13)
        val nyStart = CalendarTimeRules.timedMillis(dec13, LocalTime.of(9, 0), nyZone)
        val nyEnd = CalendarTimeRules.timedMillis(dec13, LocalTime.of(10, 0), nyZone)
        val nyDetail = EventDetail(
            eventId = 12L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "NYC Sync",
            location = "",
            description = "",
            masterStartMillis = nyStart,
            masterEndMillis = nyEnd,
            instanceStartMillis = nyStart,
            instanceEndMillis = nyEnd,
            allDay = false,
            timeZoneId = nyZone.id,
            rrule = null,
            reminders = emptyList(),
        )
        var savedDraft: EventDraft? = null
        val controller = AppController(Navigator())
        rule.setContent {
            CalendarTheme {
                EditScreen(
                    eventId = 12L,
                    loaded = true,
                    existing = nyDetail,
                    initialDate = today,
                    writableCalendars = listOf(writableCal),
                    preferredCalendarId = 1L,
                    defaultReminderMinutes = 10,
                    zone = zone, // Australia/Brisbane
                    controller = controller,
                    onSave = { savedDraft = it },
                    onCancel = {},
                )
            }
        }
        rule.waitForIdle()
        // In Brisbane, 13 Dec 09:00 NY would be 14 Dec 00:00; EditScreen must show NY date/time.
        rule.onNodeWithText("09:00").assertIsDisplayed()
        rule.onNodeWithText("10:00").assertIsDisplayed()
        rule.onNodeWithText("Mon 14 Dec").assertDoesNotExist()

        // Trigger Save via Call key override on AppController.
        rule.runOnUiThread {
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        rule.waitForIdle()

        val draft = requireNotNull(savedDraft)
        assertEquals(dec13, draft.startDate)
        assertEquals(LocalTime.of(9, 0), draft.startTime)
        assertEquals(dec13, draft.endDate)
        assertEquals(LocalTime.of(10, 0), draft.endTime)
        assertEquals(nyZone, draft.timeZone)
    }

    @Test
    fun editScreenFallsBackToDeviceZoneWhenExistingTimeZoneIdIsInvalid() {
        val dec13 = LocalDate.of(2026, 12, 13)
        val start = CalendarTimeRules.timedMillis(dec13, LocalTime.of(14, 30), zone)
        val end = CalendarTimeRules.timedMillis(dec13, LocalTime.of(15, 30), zone)
        val badTzDetail = EventDetail(
            eventId = 13L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "Bad TZ Event",
            location = "",
            description = "",
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = false,
            timeZoneId = "Invalid/Timezone",
            rrule = null,
            reminders = emptyList(),
        )
        var savedDraft: EventDraft? = null
        val controller = AppController(Navigator())
        rule.setContent {
            CalendarTheme {
                EditScreen(
                    eventId = 13L,
                    loaded = true,
                    existing = badTzDetail,
                    initialDate = today,
                    writableCalendars = listOf(writableCal),
                    preferredCalendarId = 1L,
                    defaultReminderMinutes = 10,
                    zone = zone,
                    controller = controller,
                    onSave = { savedDraft = it },
                    onCancel = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("14:30").assertIsDisplayed()

        rule.runOnUiThread {
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        rule.waitForIdle()

        val draft = requireNotNull(savedDraft)
        assertEquals(zone, draft.timeZone)
        assertEquals(dec13, draft.startDate)
        assertEquals(LocalTime.of(14, 30), draft.startTime)
    }

    @Test
    fun editScreenClampsEndTimeAfterStartTimeWhenPickedEarlier() {
        val start = CalendarTimeRules.timedMillis(today, LocalTime.of(13, 12), zone)
        val end = CalendarTimeRules.timedMillis(today, LocalTime.of(14, 12), zone)
        val detail = EventDetail(
            eventId = 14L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "Afternoon Sync",
            location = "",
            description = "",
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = false,
            timeZoneId = zone.id,
            rrule = null,
            reminders = emptyList(),
        )
        var savedDraft: EventDraft? = null
        val controller = AppController(Navigator())
        rule.setContent {
            CalendarTheme {
                EditScreen(
                    eventId = 14L,
                    loaded = true,
                    existing = detail,
                    initialDate = today,
                    writableCalendars = listOf(writableCal),
                    preferredCalendarId = 1L,
                    defaultReminderMinutes = 10,
                    zone = zone,
                    controller = controller,
                    onSave = { savedDraft = it },
                    onCancel = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("13:12").assertIsDisplayed()
        rule.onNodeWithText("14:12").assertIsDisplayed()

        rule.onNodeWithText("End time").performClick()
        rule.waitForIdle()
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()

        rule.onNodeWithText("14:12").assertIsDisplayed()
        rule.onNodeWithText("12:12").assertDoesNotExist()

        rule.runOnUiThread {
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        rule.waitForIdle()

        val draft = requireNotNull(savedDraft)
        assertEquals(today, draft.startDate)
        assertEquals(LocalTime.of(13, 12), draft.startTime)
        assertEquals(today, draft.endDate)
        assertEquals(LocalTime.of(14, 12), draft.endTime)
    }

    @Test
    fun editScreenShowsChangeHintOnlyOnHorizontallyAdjustableRowsAndClickingAdvancesValue() {
        val start = CalendarTimeRules.timedMillis(today, LocalTime.of(12, 0), zone)
        val end = CalendarTimeRules.timedMillis(today, LocalTime.of(13, 0), zone)
        val detail = EventDetail(
            eventId = 15L,
            calendarId = 1L,
            calendarName = "Personal",
            calendarColor = 0xFFC63434.toInt(),
            isWritable = true,
            title = "Team Lunch",
            location = "",
            description = "",
            masterStartMillis = start,
            masterEndMillis = end,
            instanceStartMillis = start,
            instanceEndMillis = end,
            allDay = false,
            timeZoneId = zone.id,
            rrule = null,
            reminders = emptyList(),
        )
        rule.setContent {
            CalendarTheme {
                EditScreen(
                    eventId = 15L,
                    loaded = true,
                    existing = detail,
                    initialDate = today,
                    writableCalendars = listOf(writableCal),
                    preferredCalendarId = 1L,
                    defaultReminderMinutes = 10,
                    zone = zone,
                    controller = AppController(Navigator()),
                    onSave = {},
                    onCancel = {},
                )
            }
        }
        rule.waitForIdle()

        // Title (non-adjustable): Change hint is absent.
        rule.onNodeWithTag("hint-←→").assertDoesNotExist()
        rule.onNodeWithText("Change").assertDoesNotExist()

        // Move to All-day: Change hint appears and clicking it toggles Off -> On.
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNodeWithText("Off").assertIsDisplayed()
        rule.onNodeWithTag("hint-←→").assertIsDisplayed()
        rule.onNodeWithText("Change").assertIsDisplayed()
        rule.onNodeWithTag("hint-←→").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("On").assertIsDisplayed()

        // Move to Start date (non-adjustable): Change hint is absent.
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNodeWithTag("hint-←→").assertDoesNotExist()

        // Move past End date to Calendar (only 1 writable calendar): Change hint stays absent.
        repeat(2) {
            rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("hint-←→").assertDoesNotExist()

        // Move to Repeat: Change hint appears and clicking it advances Does not repeat -> Daily.
        rule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNodeWithText("Does not repeat").assertIsDisplayed()
        rule.onNodeWithTag("hint-←→").assertIsDisplayed()
        rule.onNodeWithTag("hint-←→").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Daily").assertIsDisplayed()
    }

    @Test
    fun editRouteDefaultsNewEventForTodayToNextWholeHour() {
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(12, 25)))
        val navigator = Navigator()
        rule.setContent {
            CalendarTheme {
                EditRoute(
                    eventId = null,
                    initialDateEpochDay = today.toEpochDay(),
                    viewModel = vm,
                    navigator = navigator,
                    controller = AppController(navigator),
                )
            }
        }
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithText("Start time").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()

        rule.onNodeWithText("13:00").assertIsDisplayed()
        rule.onNodeWithText("14:00").assertIsDisplayed()
        rule.onNodeWithText("09:00").assertDoesNotExist()
        assertEquals(2, rule.onAllNodesWithText(CalendarTimeRules.formatShortDate(today)).fetchSemanticsNodes().size)
    }

    @Test
    fun editRouteRollsEndDateToTomorrowWhenNextHourIs2300() {
        val tomorrow = today.plusDays(1)
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(22, 25)))
        val navigator = Navigator()
        rule.setContent {
            CalendarTheme {
                EditRoute(
                    eventId = null,
                    initialDateEpochDay = today.toEpochDay(),
                    viewModel = vm,
                    navigator = navigator,
                    controller = AppController(navigator),
                )
            }
        }
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithText("Start time").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()

        rule.onNodeWithText("23:00").assertIsDisplayed()
        rule.onNodeWithText("00:00").assertIsDisplayed()
        rule.onNodeWithText(CalendarTimeRules.formatShortDate(today)).assertIsDisplayed()
        rule.onNodeWithText(CalendarTimeRules.formatShortDate(tomorrow)).assertIsDisplayed()
    }

    @Test
    fun editRouteRollsStartAndEndDateToTomorrowAfter2300() {
        val tomorrow = today.plusDays(1)
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(23, 25)))
        val navigator = Navigator()
        rule.setContent {
            CalendarTheme {
                EditRoute(
                    eventId = null,
                    initialDateEpochDay = today.toEpochDay(),
                    viewModel = vm,
                    navigator = navigator,
                    controller = AppController(navigator),
                )
            }
        }
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithText("Start time").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()

        rule.onNodeWithText("00:00").assertIsDisplayed()
        rule.onNodeWithText("01:00").assertIsDisplayed()
        assertEquals(2, rule.onAllNodesWithText(CalendarTimeRules.formatShortDate(tomorrow)).fetchSemanticsNodes().size)
        rule.onNodeWithText(CalendarTimeRules.formatShortDate(today)).assertDoesNotExist()
    }

    @Test
    fun editRouteKeepsNineToTenForNonTodayInitialDate() {
        val tomorrow = today.plusDays(1)
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(12, 25)))
        val navigator = Navigator()
        rule.setContent {
            CalendarTheme {
                EditRoute(
                    eventId = null,
                    initialDateEpochDay = tomorrow.toEpochDay(),
                    viewModel = vm,
                    navigator = navigator,
                    controller = AppController(navigator),
                )
            }
        }
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithText("Start time").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()

        rule.onNodeWithText("09:00").assertIsDisplayed()
        rule.onNodeWithText("10:00").assertIsDisplayed()
        assertEquals(2, rule.onAllNodesWithText(CalendarTimeRules.formatShortDate(tomorrow)).fetchSemanticsNodes().size)
    }
}
