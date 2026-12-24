package com.crowleysimon.calendar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.reminders.OccurrenceKey
import com.crowleysimon.calendar.reminders.ReminderIntentExtras
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class NotificationDeepLinkRestorationTest {
    @get:Rule val hiltRule = HiltAndroidRule(this)
    @get:Rule val permissions = grantAllCalendarPermissionsRule()

    private fun intent(notification: Boolean = false) = Intent(
        ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java,
    ).apply {
        if (notification) {
            putExtra(ReminderIntentExtras.EXTRA_EVENT_ID, 42L)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, 123L)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, 456L)
            putExtra(ReminderIntentExtras.EXTRA_OCCURRENCE, OccurrenceKey(42L, 123L, 456L).encoded)
        }
    }

    @Test
    fun restoredHomeRoutesPendingNotificationAndRestoredDetailDoesNotDuplicate() {
        var controller = Robolectric.buildActivity(MainActivity::class.java, intent()).setup()
        val homeState = Bundle()
        controller.saveInstanceState(homeState).pause().stop().destroy()
        assertTrue(controller.get().navigator.current is Screen.Home)

        // Saved Home with a still-unhandled notification must route to the selected occurrence.
        controller = Robolectric.buildActivity(MainActivity::class.java, intent(notification = true)).setup(homeState)
        assertTrue("Pending link restored over Home", controller.get().navigator.current is Screen.Detail)

        val detailState = Bundle()
        controller.saveInstanceState(detailState).pause().stop().destroy()
        controller = Robolectric.buildActivity(MainActivity::class.java, intent(notification = true)).setup(detailState)
        assertTrue(controller.get().navigator.pop())
        assertTrue(controller.get().navigator.current is Screen.Home)
        assertFalse("Recreation must not add another Detail screen", controller.get().navigator.pop())
        controller.pause().stop().destroy()
    }
}
