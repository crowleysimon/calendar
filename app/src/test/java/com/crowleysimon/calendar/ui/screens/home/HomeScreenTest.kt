package com.crowleysimon.calendar.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.data.EventInstance
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.ui.CalendarUiState
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.theme.CalendarTheme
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

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeScreenTest {
    @get:Rule
    val rule = createComposeRule()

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

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = sampleState(HomeTab.AGENDA),
                    canWrite = true,
                    controller = controller,
                    onSelectTab = { switchedTab = it },
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = {},
                    onOpenActions = {},
                )
            }
        }

        rule.onNodeWithText("Standup", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Today · Sat 12 Dec").assertIsDisplayed()
        rule.onNode(isFocused()).performKeyInput {
            pressKey(Key.DirectionRight)
        }
        assertEquals(HomeTab.DAY, switchedTab)
    }

    @Test
    fun agendaUpMovesFocusToTabsFromListAndEmptyState() {
        var state by mutableStateOf(sampleState(HomeTab.AGENDA))
        val controller = AppController(Navigator())

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = state,
                    canWrite = true,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = {},
                    onOpenActions = {},
                )
            }
        }

        rule.onNode(isFocused()).performKeyInput {
            pressKey(Key.DirectionUp)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("home-tabs-focus").assertIsFocused()

        rule.onNodeWithTag("home-tabs-focus").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        rule.waitForIdle()
        rule.runOnIdle { state = state.copy(eventsByDay = emptyMap()) }
        rule.waitForIdle()

        rule.onNode(isFocused()).performKeyInput {
            pressKey(Key.DirectionUp)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("home-tabs-focus").assertIsFocused()
    }

    @Test
    fun monthGridOkOpensSelectedDayAndHeaderStepsMonth() {
        var openedDay: LocalDate? = null
        var steppedMonth = 0L
        val controller = AppController(Navigator())

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = sampleState(HomeTab.MONTH),
                    canWrite = true,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = { steppedMonth += it },
                    onJumpToday = {},
                    onOpenDayFromMonth = { openedDay = it },
                    onOpenEvent = {},
                    onNewEvent = {},
                    onOpenActions = {},
                )
            }
        }

        rule.onNodeWithTag("month-grid").performKeyInput {
            pressKey(Key.DirectionCenter)
        }
        assertEquals(today, openedDay)

        // Move focus to month-header and step whole month right.
        rule.onNodeWithTag("month-header").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("month-header").performKeyInput {
            pressKey(Key.DirectionRight)
        }
        assertEquals(1L, steppedMonth)
    }

    @Test
    fun monthHeaderAdvertisesUpToTabsAndMonthStep() {
        val controller = AppController(Navigator())

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = sampleState(HomeTab.MONTH),
                    canWrite = true,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = {},
                    onOpenActions = {},
                )
            }
        }

        rule.onNodeWithTag("month-header").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("hint-Call").assertDoesNotExist()
        rule.onNodeWithTag("hint-*").assertIsDisplayed()
        rule.onNodeWithTag("hint-#").assertIsDisplayed()
        rule.onNodeWithTag("hint-←→").assertDoesNotExist()
        rule.onNodeWithTag("hint-Up").assertDoesNotExist()
    }

    @Test
    fun readOnlyEmptyStatesDoNotAdvertiseCallAction() {
        var tab by mutableStateOf(HomeTab.AGENDA)
        val controller = AppController(Navigator())

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = CalendarUiState(
                        loading = false,
                        today = today,
                        selectedDate = today,
                        activeTab = tab,
                        weekStartDay = DayOfWeek.MONDAY,
                        eventsByDay = emptyMap(),
                        zone = zone,
                    ),
                    canWrite = false,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = {},
                    onOpenActions = {},
                )
            }
        }

        rule.onNodeWithText("No upcoming events").assertIsDisplayed()
        rule.onNodeWithText("Press Call", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Read-only").assertIsDisplayed()

        rule.runOnIdle { tab = HomeTab.DAY }
        rule.onNodeWithText("No events").assertIsDisplayed()
        rule.onNodeWithText("Press Call", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Read-only").assertIsDisplayed()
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

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = hiddenOnlyState.copy(activeTab = tab),
                    canWrite = true,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = { newEventInvoked = true },
                    onOpenActions = {},
                )
            }
        }

        rule.onNodeWithText("No upcoming events").assertIsDisplayed()
        rule.onNodeWithTag("hint-Call").assertDoesNotExist()
        rule.onNodeWithText("New").assertDoesNotExist()
        rule.onNodeWithText("Press Call", substring = true).assertDoesNotExist()

        rule.runOnUiThread {
            controller.handleKey(HardwareKey.Call)
        }
        rule.waitForIdle()
        assertFalse(newEventInvoked)

        rule.runOnIdle { tab = HomeTab.DAY }
        rule.onNodeWithText("No events").assertIsDisplayed()
        rule.onNodeWithTag("hint-Call").assertDoesNotExist()
        rule.onNodeWithText("Press Call", substring = true).assertDoesNotExist()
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

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = loadingState,
                    canWrite = true,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = { newEventInvoked = true },
                    onOpenActions = {},
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithText("Loading…").assertIsDisplayed()
        rule.onNodeWithText("No upcoming events").assertDoesNotExist()
        rule.onNodeWithTag("hint-Call").assertDoesNotExist()

        rule.runOnUiThread {
            controller.handleKey(HardwareKey.Call)
        }
        rule.waitForIdle()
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

        rule.setContent {
            CalendarTheme {
                HomeScreen(
                    state = loadingState,
                    canWrite = true,
                    controller = controller,
                    onSelectTab = {},
                    onSelectDate = {},
                    onStepDay = {},
                    onStepMonth = {},
                    onJumpToday = {},
                    onOpenDayFromMonth = {},
                    onOpenEvent = {},
                    onNewEvent = { newEventInvoked = true },
                    onOpenActions = {},
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithText("Loading…").assertIsDisplayed()
        rule.onNodeWithText("No events").assertDoesNotExist()
        rule.onNodeWithTag("hint-Call").assertDoesNotExist()

        rule.runOnUiThread {
            controller.handleKey(HardwareKey.Call)
        }
        rule.waitForIdle()
        assertFalse(newEventInvoked)
    }
}
