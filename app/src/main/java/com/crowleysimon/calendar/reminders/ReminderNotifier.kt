package com.crowleysimon.calendar.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.crowleysimon.calendar.MainActivity
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.CalendarTimeRules
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

enum class NotificationPosting { POSTED, PERMISSION_DENIED, UNAVAILABLE }

@Singleton
class ReminderNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager: NotificationManager? get() = context.getSystemService(NotificationManager::class.java)

    fun ensureChannel() {
        val mgr = manager ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        mgr.createNotificationChannel(NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.notification_channel_reminders_desc) })
    }

    fun notifyReminder(
        eventId: Long,
        instanceStartMillis: Long,
        instanceEndMillis: Long,
        title: String,
        location: String,
        allDay: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
        occurrence: OccurrenceKey = OccurrenceKey(eventId, instanceStartMillis, instanceStartMillis),
    ): NotificationPosting {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return NotificationPosting.PERMISSION_DENIED
        }
        ensureChannel()
        val mgr = manager ?: return NotificationPosting.UNAVAILABLE
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReminderIntentExtras.EXTRA_EVENT_ID, eventId)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, instanceStartMillis)
            putExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, instanceEndMillis)
            putExtra(ReminderIntentExtras.EXTRA_OCCURRENCE, occurrence.encoded)
        }
        val requestCode = occurrence.notificationRequestCode
        val contentPendingIntent = android.app.PendingIntent.getActivity(
            context, requestCode, openIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val timeText = if (allDay) context.getString(R.string.event_all_day) else {
            CalendarTimeRules.formatTimeRange(instanceStartMillis, instanceEndMillis, zone)
        }
        val contentText = if (location.isNotBlank()) "$timeText · $location" else timeText
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_calendar)
            .setContentTitle(title.ifBlank { context.getString(R.string.event_untitled) })
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()
        return try {
            // Tag is the full occurrence ID, preventing different occurrences replacing each other.
            mgr.notify(occurrence.encoded, requestCode, notification)
            NotificationPosting.POSTED
        } catch (_: SecurityException) {
            NotificationPosting.PERMISSION_DENIED
        }
    }

    companion object { const val CHANNEL_ID = "calendar_reminders" }
}
