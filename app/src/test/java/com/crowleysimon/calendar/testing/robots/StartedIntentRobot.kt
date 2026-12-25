package com.crowleysimon.calendar.testing.robots

import android.content.Intent
import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.robolectric.Shadows

/** Consumes started intents once, preserving Robolectric's launch ordering. */
class StartedIntentRobot(private val activity: CalendarAppRobot) {
    fun assertAppSettings(packageName: String) {
        val intent = activity.activity.let { Shadows.shadowOf(it).nextStartedActivity }
        assertNotNull("App-details settings intent must be started", intent)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent?.action)
        assertEquals("package", intent?.data?.scheme)
        assertEquals(packageName, intent?.data?.schemeSpecificPart)
    }

    fun nextIntent(): Intent? = Shadows.shadowOf(activity.activity).nextStartedActivity
    fun assertNothingLaunched() {
        org.junit.Assert.assertNull(nextIntent())
    }
}
