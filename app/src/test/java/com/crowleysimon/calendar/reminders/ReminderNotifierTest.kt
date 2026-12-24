package com.crowleysimon.calendar.reminders

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.R
import java.time.ZoneId
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class ReminderNotifierTest {

    @Test
    fun notifyReminderUsesProperlySizedStatusBarIcon() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val context: Context = app
        val notifier = ReminderNotifier(context)

        notifier.notifyReminder(
            eventId = 42L,
            instanceStartMillis = 1_700_000_000_000L,
            instanceEndMillis = 1_700_003_600_000L,
            title = "Dentist",
            location = "Clinic",
            allDay = false,
            zone = ZoneId.of("UTC"),
        )

        val manager = context.getSystemService(NotificationManager::class.java)!!
        val posted = Shadows.shadowOf(manager).allNotifications.singleOrNull()
        assertNotNull("Expected a reminder notification to be posted", posted)

        val iconResId = posted!!.smallIcon.resId
        assertEquals(
            "Status bar icon should use the dedicated 24dp calendar status bar drawable",
            R.drawable.ic_stat_calendar,
            iconResId,
        )

        val drawable = ContextCompat.getDrawable(context, iconResId)
        assertNotNull("Expected notification small icon drawable to load", drawable)
        val expectedPx = (24f * context.resources.displayMetrics.density).roundToInt()
        assertEquals("Status bar icon width should be 24dp", expectedPx, drawable!!.intrinsicWidth)
        assertEquals("Status bar icon height should be 24dp", expectedPx, drawable.intrinsicHeight)
    }
}
