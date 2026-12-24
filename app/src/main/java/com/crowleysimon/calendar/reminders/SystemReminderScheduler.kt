package com.crowleysimon.calendar.reminders

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.di.ApplicationScope
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.settings.effectiveHiddenCalendarIds
import com.crowleysimon.calendar.settings.toOperationalState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.Clock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Single owner of Provider/DataStore -> claim -> notify -> replace-plan transactions. */
@Singleton
class SystemReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: CalendarRepository,
    private val settingsStore: SettingsStore,
    private val notifier: ReminderNotifier,
    private val clock: Clock,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ReminderScheduler {
    private val mutex = Mutex()
    private val requests = Channel<ScheduleReason>(Channel.CONFLATED)
    private val started = AtomicBoolean(false)
    private val _operationalState = MutableStateFlow(ReminderOperationalState())
    override val operationalState: StateFlow<ReminderOperationalState> = _operationalState

    override fun start() {
        if (!started.compareAndSet(false, true)) return
        applicationScope.launch {
            for (reason in requests) rescheduleAll(reason)
        }
        applicationScope.launch {
            rescheduleAll(ScheduleReason.STARTUP)
        }
        applicationScope.launch {
            merge(
                repository.observeCalendarChanges().map { ScheduleReason.PROVIDER },
                settingsStore.reminderVisibility.map { ScheduleReason.PREFERENCES }.drop(1),
            )
                .retry(2) { error ->
                    Log.w(TAG, "Restarting reminder observer after failure", error)
                    delay(1_000L)
                    true
                }
                .catch { error -> recordObserverFailure(error) }
                .collect { requests.send(it) }
        }
    }

    private enum class DeliveryPolicy { NONE, ALL_ELIGIBLE, PERSISTED_CLAIMS_ONLY }

    override suspend fun rescheduleAll(reason: ScheduleReason): ReminderReconciliation = mutex.withLock {
        val delivery = if (reason == ScheduleReason.STARTUP) {
            DeliveryPolicy.PERSISTED_CLAIMS_ONLY
        } else DeliveryPolicy.NONE
        reconcileLocked(delivery, reason)
    }

    override suspend fun restorePendingReminders(): ReminderReconciliation = mutex.withLock {
        reconcileLocked(DeliveryPolicy.PERSISTED_CLAIMS_ONLY, ScheduleReason.EXPLICIT)
    }

    override suspend fun onAlarm(action: String): ReminderReconciliation = mutex.withLock {
        require(action in setOf(
            ReminderIntentExtras.ACTION_FIRE_REMINDER,
            ReminderIntentExtras.ACTION_ROLLOVER_REMINDERS,
            ReminderIntentExtras.ACTION_RETRY_REMINDERS,
        )) { "Unsupported reminder alarm action" }
        val deliveryReason = when (action) {
            ReminderIntentExtras.ACTION_RETRY_REMINDERS -> ScheduleReason.RETRY
            ReminderIntentExtras.ACTION_FIRE_REMINDER -> ScheduleReason.ALARM
            else -> ScheduleReason.CLOCK_CHANGE
        }
        reconcileLocked(when (action) {
            ReminderIntentExtras.ACTION_FIRE_REMINDER -> DeliveryPolicy.ALL_ELIGIBLE
            ReminderIntentExtras.ACTION_RETRY_REMINDERS -> DeliveryPolicy.PERSISTED_CLAIMS_ONLY
            else -> DeliveryPolicy.NONE
        }, deliveryReason)
    }

    private suspend fun reconcileLocked(delivery: DeliveryPolicy, reason: ScheduleReason): ReminderReconciliation {
        val pendingRetry = try { settingsStore.retryState.firstValue() } catch (error: Throwable) {
            return fail(reason, error, ReminderFailureKind.PREFERENCES, null)
        }
        if (reason == ScheduleReason.RETRY && pendingRetry.nextAtMillis > clock.millis()) {
            return ReminderReconciliation(state = pendingRetry.toOperationalState().also { _operationalState.value = it })
        }
        val now = clock.millis()
        var delivered = 0
        var skipped = 0
        var notificationBlocked = false
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                return ReminderReconciliation(state = actionRequired(ReminderFailureKind.AUTHORIZATION))
            }
            val alarms = context.getSystemService(AlarmManager::class.java)
                ?: return ReminderReconciliation(state = actionRequired(ReminderFailureKind.SCHEDULER))
            val calendars = repository.observeCalendars().firstValue()
            val hidden = effectiveHiddenCalendarIds(
                calendars,
                settingsStore.hiddenCalendarIds.firstValue(),
                settingsStore.shownCalendarIds.firstValue(),
            )
            val legacyFloor = settingsStore.migrateLegacyWatermark(now)
            if (delivery != DeliveryPolicy.NONE) {
                // Ordinary provider/preference reconciliations never deliver. Alarm recovery admits
                // new bounded claims; restoration admits only persisted, still-eligible unposted claims.
                val due = repository.getUpcomingReminders(
                    fromMillis = now - OVERDUE_WINDOW_MS,
                    toMillis = now,
                    hiddenCalendarIds = hidden,
                    zone = clock.zone,
                ).filter { it.triggerAtMillis > legacyFloor }
                val candidates = if (delivery == DeliveryPolicy.PERSISTED_CLAIMS_ONLY) {
                    val claimed = settingsStore.pendingOccurrences(now)
                    due.filter { it.occurrenceKey() in claimed }
                } else due
                val eligible = candidates.sortedByDescending { it.triggerAtMillis }.take(MAX_OVERDUE_PER_PASS)
                skipped = (candidates.size - eligible.size).coerceAtLeast(0)
                val pending = if (delivery == DeliveryPolicy.ALL_ELIGIBLE) {
                    settingsStore.claimOccurrences(eligible.map { it.occurrenceKey() }, now)
                } else eligible.map { it.occurrenceKey() }
                val pendingIds = pending.toSet()
                for (reminder in eligible.sortedBy { it.triggerAtMillis }) {
                    if (reminder.occurrenceKey() !in pendingIds) continue
                    when (notifier.notifyReminder(
                        eventId = reminder.eventId,
                        instanceStartMillis = reminder.instanceStartMillis,
                        instanceEndMillis = reminder.instanceEndMillis,
                        title = reminder.title,
                        location = reminder.location,
                        allDay = reminder.allDay,
                        zone = clock.zone,
                        occurrence = reminder.occurrenceKey(),
                    )) {
                        NotificationPosting.POSTED -> {
                            settingsStore.markPosted(reminder.occurrenceKey(), now)
                            delivered++
                        }
                        NotificationPosting.PERMISSION_DENIED, NotificationPosting.UNAVAILABLE -> {
                            // Claim remains pending for explicit notification-authorization restoration.
                            notificationBlocked = true
                        }
                    }
                }
            }
            val next = repository.getUpcomingReminders(
                fromMillis = now,
                toMillis = now + WINDOW_MILLIS,
                hiddenCalendarIds = hidden,
                zone = clock.zone,
            ).firstOrNull()
            val trigger = next?.triggerAtMillis ?: now + WINDOW_MILLIS
            val intent = if (next == null) rolloverPendingIntent() else firePendingIntent()
            setAlarm(alarms, trigger, intent)
            if (notificationBlocked) {
                val state = actionRequired(ReminderFailureKind.NOTIFICATIONS)
                return ReminderReconciliation(trigger, delivered, skipped, state)
            }
            settingsStore.clearRetry()
            val state = ReminderOperationalState()
            _operationalState.value = state
            return ReminderReconciliation(trigger, delivered, skipped, state)
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return fail(reason, error, error.failureKind(), pendingRetry)
        }
    }

    private suspend fun fail(
        reason: ScheduleReason,
        error: Throwable,
        kind: ReminderFailureKind,
        previous: com.crowleysimon.calendar.settings.ReminderRetry?,
    ): ReminderReconciliation {
        Log.w(TAG, "Reminder reconciliation failed ($reason): $kind", error)
        if (kind in setOf(ReminderFailureKind.AUTHORIZATION, ReminderFailureKind.NOTIFICATIONS)) {
            return ReminderReconciliation(state = actionRequired(kind))
        }
        val count = if (previous?.failure == kind && reason !in setOf(ScheduleReason.EXPLICIT, ScheduleReason.PROVIDER)) {
            previous.count + 1
        } else 1
        val state = if (count > MAX_RETRY_COUNT) actionRequired(kind) else {
            val retryAt = clock.millis() + RETRY_DELAYS_MS[(count - 1).coerceIn(0, RETRY_DELAYS_MS.lastIndex)]
            _operationalState.value = ReminderOperationalState(
                ReminderOperationalStatus.RETRY_SCHEDULED, kind, count, retryAt,
            )
            try {
                settingsStore.scheduleRetry(count, retryAt, kind)
                val alarms = context.getSystemService(AlarmManager::class.java)
                    ?: throw IllegalStateException("AlarmManager unavailable")
                setInexactAlarm(alarms, retryAt, retryPendingIntent())
                _operationalState.value
            } catch (retryError: Throwable) {
                if (retryError is CancellationException) throw retryError
                error.addSuppressed(retryError)
                actionRequired(ReminderFailureKind.PREFERENCES)
            }
        }
        return ReminderReconciliation(state = state)
    }

    private suspend fun actionRequired(kind: ReminderFailureKind): ReminderOperationalState {
        val state = ReminderOperationalState(ReminderOperationalStatus.ACTION_REQUIRED, failure = kind)
        _operationalState.value = state
        return try {
            settingsStore.recordActionRequired(kind)
            state
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            Log.e(TAG, "Unable to persist reminder action-required state", error)
            state.copy(failure = ReminderFailureKind.PREFERENCES).also { _operationalState.value = it }
        }
    }

    private suspend fun recordObserverFailure(error: Throwable) {
        Log.e(TAG, "Reminder provider/settings observer stopped", error)
        actionRequired(error.failureKind())
    }

    private fun Throwable.failureKind(): ReminderFailureKind = when (this) {
        is SecurityException -> ReminderFailureKind.AUTHORIZATION
        is IOException -> ReminderFailureKind.PREFERENCES
        else -> ReminderFailureKind.PROVIDER
    }

    private fun setAlarm(manager: AlarmManager, trigger: Long, intent: android.app.PendingIntent) {
        val exact = try { manager.canScheduleExactAlarms() } catch (_: SecurityException) { false }
        if (exact) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, intent)
                return
            } catch (error: SecurityException) {
                Log.w(TAG, "Exact-alarm permission changed; using inexact fallback", error)
            }
        }
        setInexactAlarm(manager, trigger, intent)
    }

    private fun setInexactAlarm(manager: AlarmManager, trigger: Long, intent: android.app.PendingIntent) {
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, intent)
    }

    private fun firePendingIntent() = pendingIntent(ReminderIntentExtras.ACTION_FIRE_REMINDER)
    private fun rolloverPendingIntent() = pendingIntent(ReminderIntentExtras.ACTION_ROLLOVER_REMINDERS)
    private fun retryPendingIntent() = pendingIntent(ReminderIntentExtras.ACTION_RETRY_REMINDERS)

    private fun pendingIntent(action: String): android.app.PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply { this.action = action }
        return android.app.PendingIntent.getBroadcast(
            context, REQUEST_CODE_NEXT_REMINDER, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private suspend fun <T> kotlinx.coroutines.flow.Flow<T>.firstValue(): T =
        first()

    companion object {
        private const val TAG = "ReminderScheduler"
        const val REQUEST_CODE_NEXT_REMINDER = 4101
        const val WINDOW_MILLIS = 30L * 24L * 60L * 60L * 1000L
        const val OVERDUE_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L
        const val MAX_OVERDUE_PER_PASS = 32
        private val RETRY_DELAYS_MS = longArrayOf(60_000L, 5L * 60_000L, 15L * 60_000L)
        private const val MAX_RETRY_COUNT = 3
    }
}
