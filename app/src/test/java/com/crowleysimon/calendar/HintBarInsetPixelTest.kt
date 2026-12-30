package com.crowleysimon.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class HintBarInsetPixelTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun hintBarBackgroundFillsBottomNavigationInset() {
        var expectedBarColor = Color.Unspecified
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .build()

        rule.setContent {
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

        val bitmap = rule.onRoot().captureToImage()
        val pixels = bitmap.toPixelMap()
        val bottomMid = pixels[pixels.width / 2, pixels.height - 4]
        assertEquals(expectedBarColor.red, bottomMid.red, 0.02f)
        assertEquals(expectedBarColor.green, bottomMid.green, 0.02f)
        assertEquals(expectedBarColor.blue, bottomMid.blue, 0.02f)
    }
}
