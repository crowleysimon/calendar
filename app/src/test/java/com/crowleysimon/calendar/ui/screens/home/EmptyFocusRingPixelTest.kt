package com.crowleysimon.calendar.ui.screens.home

import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.testing.robots.EmptyHomeFocusRingRobot
import com.crowleysimon.calendar.testing.robots.ScreenTestHarness
import com.crowleysimon.calendar.ui.CalendarUiState
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class EmptyFocusRingPixelTest {
    @get:Rule
    val rule = ScreenTestHarness()

    private val focusRing = EmptyHomeFocusRingRobot(rule)
    private val zone = ZoneId.of("Australia/Brisbane")
    private val today = LocalDate.of(2026, 12, 12)

    private fun assertPrimaryRingOnLeftEdge(tag: String, tab: HomeTab) {
        focusRing.assertPrimaryRingOnLeftEdge(
            state = CalendarUiState(
                loading = false,
                today = today,
                selectedDate = today,
                activeTab = tab,
                weekStartDay = DayOfWeek.MONDAY,
                eventsByDay = emptyMap(),
                zone = zone,
            ),
            controller = AppController(Navigator()),
            tag = tag,
        )
    }

    @Test
    fun agendaEmptyStateDrawsFocusRing() {
        assertPrimaryRingOnLeftEdge("agenda-empty-focus", HomeTab.AGENDA)
    }

    @Test
    fun dayEmptyStateDrawsFocusRing() {
        assertPrimaryRingOnLeftEdge("day-empty-focus", HomeTab.DAY)
    }
}
