package com.crowleysimon.calendar.testing.robots

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import com.crowleysimon.calendar.data.DayEventItem
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.ui.CalendarUiState
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.screens.home.HomeScreen
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertTrue

/** Owns composition and the home-specific tab, focus and month-grid controls. */
class HomeScreenControlsRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {

    fun render(
        state: CalendarUiState,
        canWrite: Boolean,
        controller: AppController,
        onSelectTab: (HomeTab) -> Unit = {},
        onStepMonth: (Long) -> Unit = {},
        onOpenDayFromMonth: (LocalDate) -> Unit = {},
        onNewEvent: () -> Unit = {},
    ) = render(
        state = { state },
        canWrite = canWrite,
        controller = controller,
        onSelectTab = onSelectTab,
        onStepMonth = onStepMonth,
        onOpenDayFromMonth = onOpenDayFromMonth,
        onNewEvent = onNewEvent,
    )

    fun render(
        state: () -> CalendarUiState,
        canWrite: Boolean,
        controller: AppController,
        onSelectTab: (HomeTab) -> Unit = {},
        onStepMonth: (Long) -> Unit = {},
        onOpenDayFromMonth: (LocalDate) -> Unit = {},
        onNewEvent: () -> Unit = {},
    ) {
        setContent {
            CalendarTheme {
                HomeScreenContent(
                    state = state,
                    canWrite = canWrite,
                    controller = controller,
                    onSelectTab = onSelectTab,
                    onStepMonth = onStepMonth,
                    onOpenDayFromMonth = onOpenDayFromMonth,
                    onNewEvent = onNewEvent,
                )
            }
        }
    }

    fun assertAgendaEventAndTodayHeading(eventTitle: String, heading: String) {
        assertTextDisplayed(eventTitle, substring = true)
        assertTextDisplayed(heading)
    }

    fun selectNextTabWithDpad() = pressKey(Key.DirectionRight)

    fun assertUpNavigationHintDisplayed() = assertTagDisplayed("hint-Up")

    fun assertUpNavigationHintAbsent() = assertTagAbsent("hint-Up")

    fun moveContentFocusToTabs() {
        pressKey(Key.DirectionUp)
        waitForIdle()
    }

    fun moveTabsFocusToContent() {
        pressKeyOnTag("home-tabs-focus", Key.DirectionDown)
        waitForIdle()
    }

    fun assertTabsFocused() = assertTagFocused("home-tabs-focus")

    fun openSelectedMonthDay() = pressKeyOnTag("month-grid", Key.DirectionCenter)

    fun focusMonthHeader() {
        clickTag("month-header")
        waitForIdle()
    }

    fun stepFocusedMonthRight() = pressKeyOnTag("month-header", Key.DirectionRight)

    fun assertMonthHeaderHints() {
        assertTagDisplayed("hint-←→")
        assertTagDisplayed("hint-Up")
    }

    fun assertReadOnlyAgendaEmpty() {
        assertTextDisplayed("No upcoming events")
        assertTextAbsent("Press Call", substring = true)
        assertTextDisplayed("Read-only")
    }

    fun assertReadOnlyDayEmpty() {
        assertTextDisplayed("No events")
        assertTextAbsent("Press Call", substring = true)
        assertTextDisplayed("Read-only")
    }

    fun assertHiddenCalendarAgenda() {
        assertTextDisplayed("No upcoming events")
        assertEventCreationHintsAbsent()
        assertTextAbsent("New")
    }

    fun assertHiddenCalendarDay() {
        assertTextDisplayed("No events")
        assertEventCreationHintsAbsent()
    }

    fun assertLoading(tab: HomeTab) {
        assertTextDisplayed("Loading…")
        assertTextAbsent(if (tab == HomeTab.AGENDA) "No upcoming events" else "No events")
        assertTagAbsent("hint-Call")
    }

    fun dispatchCall(controller: AppController) {
        runOnUiThread { controller.handleKey(HardwareKey.Call) }
        waitForIdle()
    }

    private fun assertEventCreationHintsAbsent() {
        assertTagAbsent("hint-Call")
        assertTextAbsent("Press Call", substring = true)
    }
}

/** Owns the native-graphics focus-border probe for empty Agenda and Day content. */
class EmptyHomeFocusRingRobot(mechanics: ScreenTestHarness) :
    CalendarScreenRobot<ScreenTestHarness>(mechanics) {

    fun assertPrimaryRingOnLeftEdge(state: CalendarUiState, controller: AppController, tag: String) {
        var primary = Color.Unspecified
        setContent {
            CalendarTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary
                HomeScreenContent(
                    state = { state },
                    canWrite = true,
                    controller = controller,
                )
            }
        }
        waitForIdle()

        assertTagFocused(tag)
        val bounds = tagBounds(tag)
        val pixels = captureRootPixels()
        val y = ((bounds.top + bounds.bottom) / 2f).toInt()
        val startX = bounds.left.toInt()
        val found = (startX..(startX + 12)).any { x ->
            val pixel = pixels[x, y]
            abs(pixel.red - primary.red) < 0.02f &&
                abs(pixel.green - primary.green) < 0.02f &&
                abs(pixel.blue - primary.blue) < 0.02f
        }
        assertTrue("Expected primary focus border along the left edge of $tag", found)
    }
}

@Composable
private fun HomeScreenContent(
    state: () -> CalendarUiState,
    canWrite: Boolean,
    controller: AppController,
    onSelectTab: (HomeTab) -> Unit = {},
    onStepMonth: (Long) -> Unit = {},
    onOpenDayFromMonth: (LocalDate) -> Unit = {},
    onNewEvent: () -> Unit = {},
) {
    HomeScreen(
        state = state(),
        canWrite = canWrite,
        controller = controller,
        onSelectTab = onSelectTab,
        onSelectDate = {},
        onStepDay = {},
        onStepMonth = onStepMonth,
        onJumpToday = {},
        onOpenDayFromMonth = onOpenDayFromMonth,
        onOpenEvent = { _: DayEventItem -> },
        onNewEvent = onNewEvent,
        onOpenActions = {},
    )
}
