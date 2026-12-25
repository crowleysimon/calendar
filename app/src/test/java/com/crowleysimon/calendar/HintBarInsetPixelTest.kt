package com.crowleysimon.calendar

import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.calendar.testing.robots.HintBarInsetRobot
import com.crowleysimon.calendar.testing.robots.ScreenTestHarness
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class HintBarInsetPixelTest {
    @get:Rule
    val rule = ScreenTestHarness()

    private val hintBar = HintBarInsetRobot(rule)

    @Test
    fun hintBarBackgroundFillsBottomNavigationInset() {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .build()

        hintBar.assertBottomNavigationInsetUsesBarColor(insets)
    }
}
