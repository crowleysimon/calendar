package com.crowleysimon.calendar.ui.screens.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.ui.CalendarUiState
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class EmptyFocusRingPixelTest {
    @get:Rule
    val rule = createComposeRule()

    private val zone = ZoneId.of("Australia/Brisbane")
    private val today = LocalDate.of(2026, 12, 12)

    private fun assertPrimaryRingOnLeftEdge(tag: String, tab: HomeTab) {
        var primary = Color.Unspecified
        val controller = AppController(Navigator())

        rule.setContent {
            CalendarTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary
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
        rule.waitForIdle()

        rule.onNodeWithTag(tag).assertIsFocused()
        val bounds = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val pixels = rule.onRoot().captureToImage().toPixelMap()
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

    @Test
    fun agendaEmptyStateDrawsFocusRing() {
        assertPrimaryRingOnLeftEdge("agenda-empty-focus", HomeTab.AGENDA)
    }

    @Test
    fun dayEmptyStateDrawsFocusRing() {
        assertPrimaryRingOnLeftEdge("day-empty-focus", HomeTab.DAY)
    }
}
