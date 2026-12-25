package com.crowleysimon.calendar.ui.screens

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.data.EventDraft
import com.crowleysimon.calendar.data.EventReminder
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.robots.CalendarPermissionScreenRobot
import com.crowleysimon.calendar.testing.robots.CalendarSettingsScreenRobot
import com.crowleysimon.calendar.testing.robots.CalendarVisibilityScreenRobot
import com.crowleysimon.calendar.testing.robots.EventActionsScreenRobot
import com.crowleysimon.calendar.testing.robots.EventDetailScreenRobot
import com.crowleysimon.calendar.testing.robots.EventEditorRouteRobot
import com.crowleysimon.calendar.testing.robots.EventEditorScreenRobot
import com.crowleysimon.calendar.testing.robots.EventSearchScreenRobot
import com.crowleysimon.calendar.testing.robots.ScreenTestHarness
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import java.io.File
import java.time.Clock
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

@RunWith(RobolectricTestRunner::class)
class ScreenTests {
    @get:Rule
    val rule = ScreenTestHarness()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val editor = EventEditorScreenRobot(rule)
    private val editorRoute = EventEditorRouteRobot(rule)
    private val actions = EventActionsScreenRobot(rule)
    private val search = EventSearchScreenRobot(rule)
    private val calendars = CalendarVisibilityScreenRobot(rule)
    private val settings = CalendarSettingsScreenRobot(rule)
    private val permission = CalendarPermissionScreenRobot(rule)
    private val detailScreen = EventDetailScreenRobot(rule)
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
        editor.render(
            eventId = 99L,
            existing = null,
            initialDate = today,
            writableCalendars = listOf(writableCal),
            preferredCalendarId = 1L,
            defaultReminderMinutes = 10,
            zone = zone,
            controller = AppController(Navigator()),
        )

        editor.assertMissingEvent()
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
        editor.render(
            eventId = 1L,
            existing = detail,
            initialDate = today,
            writableCalendars = listOf(writableCal),
            preferredCalendarId = 1L,
            defaultReminderMinutes = 10,
            zone = zone,
            controller = AppController(Navigator()),
        )

        editor.focusRemindersSummary()
        editor.assertMultipleRemindersPreserved()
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
        actions.renderDetailRoute(event, viewModel, navigator)
        actions.waitForIdle()

        actions.assertDetailIsLoading()

        gate.complete(Unit)
        actions.awaitEditAction()
    }

    @Test
    fun actionsScreenDeleteConfirmSwallowsCallKey() {
        var deleted = false
        actions.renderRecurringDeleteAction(today = today, onDelete = { deleted = true })

        actions.openDeleteConfirmation()
        actions.assertRecurringDeleteConfirmation()

        // Pressing Call inside ConfirmDialog must not confirm deletion.
        actions.pressCallOnCancel()
        assertFalse(deleted)
    }

    @Test
    fun searchScreenRendersEmptyAndEraseHintIsInteractive() {
        var latestQuery = "abc"
        search.renderEmpty(
            query = latestQuery,
            zone = zone,
            onQueryChange = { latestQuery = it },
        )

        search.assertNoResults()
        // Field auto-selects prefilled query on focus gain, so Erase clears the selection.
        search.eraseQuery()
        assertEquals("", latestQuery)
    }

    @Test
    fun searchEmptyStateShowsFocusRingOnDownAndUpReturnsFocusToField() {
        search.renderEmpty(query = "UnmatchedQuery", zone = zone)
        search.waitForIdle()

        search.assertQueryFocused()
        search.assertEmptyStateNotSelected()

        search.focusEmptyState()
        search.assertEmptyStateFocusedAndSelected()

        search.returnFocusToQuery()
        search.assertQueryFocused()
        search.assertEmptyStateNotSelected()
    }

    @Test
    fun calendarsSettingsDetailAndPermissionScreensRenderAndRespondToKeys() {
        var toggledCal: Long? = null
        calendars.render(calendar = writableCal, onToggleVisibility = { toggledCal = it })

        calendars.assertCalendarDisplayed("Personal")
        calendars.toggleFocusedCalendar()
        assertEquals(1L, toggledCal)
    }

    @Test
    fun settingsScreenCyclesDefaultViewOnRight() {
        var chosenTab: HomeTab? = null
        settings.render(onDefaultTabChange = { chosenTab = it })

        settings.assertDefaultViewSettingDisplayed()
        settings.cycleFocusedDefaultView()
        assertEquals(HomeTab.DAY, chosenTab)
    }

    @Test
    fun settingsScreenOpensNotificationSettingsWhenAlreadyGranted() {
        var opened = false
        settings.render(onOpenNotificationSettings = { opened = true })

        settings.assertNotificationsGranted()
        // Move to the Notifications row (row 5) and confirm it.
        settings.openNotificationSettingsFromFirstRow()
        assertTrue(opened)
    }

    @Test
    fun permissionAndDetailScreensRenderCleanly() {
        var requested = false
        permission.render(onRequest = { requested = true })

        permission.assertGrantPermissionDisplayed()
        permission.requestPermissionFromFocusedRow()
        assertTrue(requested)
    }

    @Test
    fun detailScreenNotFoundRendersEmptyState() {
        detailScreen.render(detail = null, zone = zone)

        detailScreen.assertMissingEvent()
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
        detailScreen.render(detail = nyDetail, zone = zone)

        detailScreen.assertTimeZoneLabelDisplayed("Sun 13 Dec · 09:00–10:00 · America/New_York")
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
        detailScreen.render(detail = localDetail, zone = zone)

        detailScreen.assertTimeZoneLabelDisplayed("Sun 13 Dec · 09:00–10:00")
        detailScreen.assertTimeZoneNotDisplayed(zone)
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
        editor.render(
            eventId = 12L,
            existing = nyDetail,
            initialDate = today,
            writableCalendars = listOf(writableCal),
            preferredCalendarId = 1L,
            defaultReminderMinutes = 10,
            zone = zone,
            controller = controller,
            onSave = { savedDraft = it },
        )
        editor.waitForIdle()

        // In Brisbane, 13 Dec 09:00 NY would be 14 Dec 00:00; EditScreen must show NY date/time.
        editor.assertTimeRangeDisplayed(LocalTime.of(9, 0), LocalTime.of(10, 0))
        editor.assertDateAbsent("Mon 14 Dec")

        // Trigger Save via Call key override on AppController.
        editor.saveWithCall(controller)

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
        editor.render(
            eventId = 13L,
            existing = badTzDetail,
            initialDate = today,
            writableCalendars = listOf(writableCal),
            preferredCalendarId = 1L,
            defaultReminderMinutes = 10,
            zone = zone,
            controller = controller,
            onSave = { savedDraft = it },
        )
        editor.waitForIdle()

        editor.assertTimeDisplayed(LocalTime.of(14, 30))
        editor.saveWithCall(controller)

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
        editor.render(
            eventId = 14L,
            existing = detail,
            initialDate = today,
            writableCalendars = listOf(writableCal),
            preferredCalendarId = 1L,
            defaultReminderMinutes = 10,
            zone = zone,
            controller = controller,
            onSave = { savedDraft = it },
        )
        editor.waitForIdle()

        editor.assertTimeRangeDisplayed(LocalTime.of(13, 12), LocalTime.of(14, 12))
        editor.openEndTimePicker()
        editor.chooseEarlierTimeWithDpad()
        editor.assertClampedEndTime(LocalTime.of(14, 12), rejectedTime = LocalTime.of(12, 12))

        editor.saveWithCall(controller)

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
        editor.render(
            eventId = 15L,
            existing = detail,
            initialDate = today,
            writableCalendars = listOf(writableCal),
            preferredCalendarId = 1L,
            defaultReminderMinutes = 10,
            zone = zone,
            controller = AppController(Navigator()),
        )
        editor.waitForIdle()

        // Title (non-adjustable): Change hint is absent.
        editor.assertTitleHasNoChangeHint()

        // Move to All-day: Change hint appears and clicking it toggles Off -> On.
        editor.moveFocusDownAndSettle()
        editor.assertAllDayOffWithChangeHint()
        editor.changeFocusedValueWithHorizontalHint()
        editor.assertAllDayOn()

        // Move to Start date (non-adjustable): Change hint is absent.
        editor.moveFocusDownAndSettle()
        editor.assertHorizontalChangeHintAbsent()

        // Move past End date to Calendar (only 1 writable calendar): Change hint stays absent.
        editor.moveFocusDown(rows = 2)
        editor.assertHorizontalChangeHintAbsent()

        // Move to Repeat: Change hint appears and clicking it advances Does not repeat -> Daily.
        editor.moveFocusDownAndSettle()
        editor.assertDoesNotRepeatWithChangeHint()
        editor.changeFocusedValueWithHorizontalHint()
        editor.assertDailyRepeat()
    }

    @Test
    fun editRouteDefaultsNewEventForTodayToNextWholeHour() {
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(12, 25)))
        val navigator = Navigator()
        editorRoute.renderNewEvent(initialDate = today, viewModel = vm, navigator = navigator)
        editorRoute.awaitEditorDefaults()

        editorRoute.assertTimeRangeDisplayed(LocalTime.of(13, 0), LocalTime.of(14, 0))
        editorRoute.assertTimeAbsent(LocalTime.of(9, 0))
        editorRoute.assertDateShownExactlyOncePerDateRow(today)
    }

    @Test
    fun editRouteRollsEndDateToTomorrowWhenNextHourIs2300() {
        val tomorrow = today.plusDays(1)
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(22, 25)))
        val navigator = Navigator()
        editorRoute.renderNewEvent(initialDate = today, viewModel = vm, navigator = navigator)
        editorRoute.awaitEditorDefaults()

        editorRoute.assertTimeRangeDisplayed(LocalTime.of(23, 0), LocalTime.of(0, 0))
        editorRoute.assertDateDisplayed(today)
        editorRoute.assertDateDisplayed(tomorrow)
    }

    @Test
    fun editRouteRollsStartAndEndDateToTomorrowAfter2300() {
        val tomorrow = today.plusDays(1)
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(23, 25)))
        val navigator = Navigator()
        editorRoute.renderNewEvent(initialDate = today, viewModel = vm, navigator = navigator)
        editorRoute.awaitEditorDefaults()

        editorRoute.assertTimeRangeDisplayed(LocalTime.of(0, 0), LocalTime.of(1, 0))
        editorRoute.assertDateShownExactlyOncePerDateRow(tomorrow)
        editorRoute.assertDateAbsent(today)
    }

    @Test
    fun editRouteKeepsNineToTenForNonTodayInitialDate() {
        val tomorrow = today.plusDays(1)
        val vm = createViewModel(fixedClockAt(today, LocalTime.of(12, 25)))
        val navigator = Navigator()
        editorRoute.renderNewEvent(initialDate = tomorrow, viewModel = vm, navigator = navigator)
        editorRoute.awaitEditorDefaults()

        editorRoute.assertTimeRangeDisplayed(LocalTime.of(9, 0), LocalTime.of(10, 0))
        editorRoute.assertDateShownExactlyOncePerDateRow(tomorrow)
    }
}
