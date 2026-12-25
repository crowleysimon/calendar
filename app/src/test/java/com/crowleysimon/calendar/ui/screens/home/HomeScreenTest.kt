package com.crowleysimon.calendar.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.testing.robots.HomeScreenControlsRobot
import com.crowleysimon.calendar.testing.robots.ScreenTestHarness
import com.crowleysimon.calendar.ui.CalendarUiState
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeScreenTest {
    @get:Rule
    val rule = ScreenTestHarness()

    private val home = HomeScreenControlsRobot(rule)
    private val zone = ZoneId.of("Australia/Brisbane")
    private val today = LocalDate.of(2026, 12, 12)

    private fun sampleState(tab: HomeTab): CalendarUiState {
        val ev = EventInstance(
            eventId = 1L,
            calendarId = 1L,
            calendarColor = 0xFFC63434.toInt(),
            calendarName = "Personal",
            title = "Standup",
            location = "Room 1",
            description = "",
            startMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 0), zone),
            endMillis = CalendarTimeRules.timedMillis(today, LocalTime.of(9, 30), zone),
            allDay = false,
            isRecurring = false,
            isWritable = true,
        )
        return CalendarUiState(
            loading = false,
            today = today,
            selectedDate = today,
            activeTab = tab,
            weekStartDay = DayOfWeek.MONDAY,
            eventsByDay = CalendarTimeRules.expandInstancesByDay(listOf(ev), zone),
            zone = zone,
        )
    }

    @Test
    fun agendaShowsGroupedEventsAndRightSwitchesTab() {
        var switchedTab: HomeTab? = null
        val controller = AppController(Navigator())

        home.render(
            state = sampleState(HomeTab.AGENDA),
            canWrite = true,
            controller = controller,
            onSelectTab = { switchedTab = it },
        )

        home.assertAgendaEventAndTodayHeading("Standup", "TODAY · SAT 12 DEC")
        home.selectNextTabWithDpad()
        assertEquals(HomeTab.DAY, switchedTab)
    }

    @Test
    fun agendaUpMovesFocusToTabsFromListAndEmptyState() {
        var state by mutableStateOf(sampleState(HomeTab.AGENDA))
        val controller = AppController(Navigator())

        home.render(
            state = { state },
            canWrite = true,
            controller = controller,
        )

        home.assertUpNavigationHintDisplayed()
        home.moveContentFocusToTabs()
        home.assertTabsFocused()
        home.assertUpNavigationHintAbsent()

        home.moveTabsFocusToContent()
        home.runOnIdle { state = state.copy(eventsByDay = emptyMap()) }
        home.waitForIdle()

        home.assertUpNavigationHintDisplayed()
        home.moveContentFocusToTabs()
        home.assertTabsFocused()
    }

    @Test
    fun monthGridOkOpensSelectedDayAndHeaderStepsMonth() {
        var openedDay: LocalDate? = null
        var steppedMonth = 0L
        val controller = AppController(Navigator())

        home.render(
            state = sampleState(HomeTab.MONTH),
            canWrite = true,
            controller = controller,
            onStepMonth = { steppedMonth += it },
            onOpenDayFromMonth = { openedDay = it },
        )

        home.openSelectedMonthDay()
        assertEquals(today, openedDay)

        // Move focus to month-header and step whole month right.
        home.focusMonthHeader()
        home.stepFocusedMonthRight()
        assertEquals(1L, steppedMonth)
    }

    @Test
    fun monthHeaderAdvertisesUpToTabsAndMonthStep() {
        val controller = AppController(Navigator())

        home.render(
            state = sampleState(HomeTab.MONTH),
            canWrite = true,
            controller = controller,
        )

        home.focusMonthHeader()
        home.assertMonthHeaderHints()
    }

    @Test
    fun readOnlyEmptyStatesDoNotAdvertiseCallAction() {
        var tab by mutableStateOf(HomeTab.AGENDA)
        val controller = AppController(Navigator())

        home.render(
            state = {
                CalendarUiState(
                    loading = false,
                    today = today,
                    selectedDate = today,
                    activeTab = tab,
                    weekStartDay = DayOfWeek.MONDAY,
                    eventsByDay = emptyMap(),
                    zone = zone,
                )
            },
            canWrite = false,
            controller = controller,
        )

        home.assertReadOnlyAgendaEmpty()

        home.runOnIdle { tab = HomeTab.DAY }
        home.assertReadOnlyDayEmpty()
    }

    @Test
    fun hiddenOnlyWritableCalendarHidesCallHintAndEmptyStateCta() {
        val personal = DeviceCalendar(
            id = 1L,
            displayName = "Personal",
            accountName = "user@example.com",
            accountType = "com.google",
            color = 0xFFC63434.toInt(),
            isVisibleInProvider = true,
            isWritable = true,
            isPrimary = true,
        )
        var tab by mutableStateOf(HomeTab.AGENDA)
        var newEventInvoked = false
        val controller = AppController(Navigator())
        val hiddenOnlyState = CalendarUiState(
            loading = false,
            today = today,
            selectedDate = today,
            activeTab = HomeTab.AGENDA,
            weekStartDay = DayOfWeek.MONDAY,
            calendars = listOf(personal),
            hiddenCalendarIds = setOf(personal.id),
            eventsByDay = emptyMap(),
            zone = zone,
        )

        home.render(
            state = { hiddenOnlyState.copy(activeTab = tab) },
            canWrite = true,
            controller = controller,
            onNewEvent = { newEventInvoked = true },
        )

        home.assertHiddenCalendarAgenda()

        home.dispatchCall(controller)
        assertFalse(newEventInvoked)

        home.runOnIdle { tab = HomeTab.DAY }
        home.assertHiddenCalendarDay()
    }

    @Test
    fun agendaLoadingShowsLoadingHidesEmptyStateAndBlocksCall() {
        var newEventInvoked = false
        val controller = AppController(Navigator())
        val loadingState = CalendarUiState(
            loading = true,
            today = today,
            selectedDate = today,
            activeTab = HomeTab.AGENDA,
            weekStartDay = DayOfWeek.MONDAY,
            zone = zone,
        )

        home.render(
            state = loadingState,
            canWrite = true,
            controller = controller,
            onNewEvent = { newEventInvoked = true },
        )
        home.waitForIdle()

        home.assertLoading(HomeTab.AGENDA)
        home.dispatchCall(controller)
        assertFalse(newEventInvoked)
    }

    @Test
    fun dayLoadingShowsLoadingHidesEmptyStateAndBlocksCall() {
        var newEventInvoked = false
        val controller = AppController(Navigator())
        val loadingState = CalendarUiState(
            loading = true,
            today = today,
            selectedDate = today,
            activeTab = HomeTab.DAY,
            weekStartDay = DayOfWeek.MONDAY,
            zone = zone,
        )

        home.render(
            state = loadingState,
            canWrite = true,
            controller = controller,
            onNewEvent = { newEventInvoked = true },
        )
        home.waitForIdle()

        home.assertLoading(HomeTab.DAY)
        home.dispatchCall(controller)
        assertFalse(newEventInvoked)
    }
}
