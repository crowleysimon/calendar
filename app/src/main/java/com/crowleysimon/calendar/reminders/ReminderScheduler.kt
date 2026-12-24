package com.crowleysimon.calendar.reminders

import com.crowleysimon.calendar.data.ScheduledReminder
import kotlinx.coroutines.flow.StateFlow

/** All callers share this serialized, application-scope coordinator. */
interface ReminderScheduler {
    val operationalState: StateFlow<ReminderOperationalState>
    fun start()
    suspend fun rescheduleAll(reason: ScheduleReason = ScheduleReason.EXPLICIT): ReminderReconciliation
    /** Delivers only persisted, still-eligible claims, never a new broad overdue batch. */
    suspend fun restorePendingReminders(): ReminderReconciliation
    suspend fun onAlarm(action: String): ReminderReconciliation
}

enum class ScheduleReason { STARTUP, PROVIDER, PREFERENCES, EXPLICIT, CLOCK_CHANGE, ALARM, RETRY }
enum class ReminderFailureKind { AUTHORIZATION, PROVIDER, PREFERENCES, NOTIFICATIONS, SCHEDULER }
enum class ReminderOperationalStatus { HEALTHY, RETRY_SCHEDULED, ACTION_REQUIRED }

data class ReminderOperationalState(
    val status: ReminderOperationalStatus = ReminderOperationalStatus.HEALTHY,
    val failure: ReminderFailureKind? = null,
    val retryCount: Int = 0,
    val nextRetryAtMillis: Long? = null,
)

data class ReminderReconciliation(
    val nextTriggerAtMillis: Long? = null,
    val deliveredCount: Int = 0,
    val skippedOverdueCount: Int = 0,
    val state: ReminderOperationalState = ReminderOperationalState(),
)

data class OccurrenceKey(val eventId: Long, val instanceStartMillis: Long, val triggerAtMillis: Long) {
    val encoded get() = "$eventId:$instanceStartMillis:$triggerAtMillis"
    val notificationRequestCode get() = encoded.hashCode()
}

fun ScheduledReminder.occurrenceKey() = OccurrenceKey(eventId, instanceStartMillis, triggerAtMillis)

object ReminderIntentExtras {
    const val EXTRA_EVENT_ID = "com.crowleysimon.calendar.extra.EVENT_ID"
    const val EXTRA_INSTANCE_START = "com.crowleysimon.calendar.extra.INSTANCE_START"
    const val EXTRA_INSTANCE_END = "com.crowleysimon.calendar.extra.INSTANCE_END"
    const val EXTRA_OCCURRENCE = "com.crowleysimon.calendar.extra.OCCURRENCE"
    const val EXTRA_TRIGGER_AT = "com.crowleysimon.calendar.extra.TRIGGER_AT"
    const val ACTION_FIRE_REMINDER = "com.crowleysimon.calendar.action.FIRE_REMINDER"
    const val ACTION_ROLLOVER_REMINDERS = "com.crowleysimon.calendar.action.ROLLOVER_REMINDERS"
    const val ACTION_RETRY_REMINDERS = "com.crowleysimon.calendar.action.RETRY_REMINDERS"
}
