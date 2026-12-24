package com.crowleysimon.calendar

import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThemeNightTest {
    @Test
    fun dayAndNightThemesHaveNoActionBar() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES).forEach { mode ->
            val config = Configuration(base.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
            }
            val themed = base.createConfigurationContext(config).apply {
                setTheme(R.style.Theme_Calendar)
            }
            val noTitle = TypedValue()
            assertTrue(themed.theme.resolveAttribute(android.R.attr.windowNoTitle, noTitle, true))
            assertTrue("Expected windowNoTitle=true for uiMode=$mode", noTitle.data != 0)

            val actionBar = TypedValue()
            if (themed.theme.resolveAttribute(android.R.attr.windowActionBar, actionBar, true)) {
                assertFalse("Expected windowActionBar=false for uiMode=$mode", actionBar.data != 0)
            }
        }
    }
}
