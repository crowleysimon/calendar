package com.crowleysimon.calendar.testing.robots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import org.junit.Assert.assertEquals

/** Owns window-inset composition and pixel sampling for the shared hint bar. */
class HintBarInsetRobot(mechanics: ScreenTestHarness) : CalendarScreenRobot<ScreenTestHarness>(mechanics) {
    fun assertBottomNavigationInsetUsesBarColor(insets: WindowInsetsCompat) {
        var expectedBarColor = Color.Unspecified
        setContent {
            CalendarTheme(darkTheme = false) {
                expectedBarColor = MaterialTheme.colorScheme.surfaceContainerHigh
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.OverriddenWindowInsets(insets),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.weight(1f))
                        HintBar(listOf(Hint("Call", "New") {}))
                    }
                }
            }
        }

        val pixels = captureRootPixels()
        val bottomMid = pixels[pixels.width / 2, pixels.height - 4]
        assertEquals(expectedBarColor.red, bottomMid.red, 0.02f)
        assertEquals(expectedBarColor.green, bottomMid.green, 0.02f)
        assertEquals(expectedBarColor.blue, bottomMid.blue, 0.02f)
    }
}
