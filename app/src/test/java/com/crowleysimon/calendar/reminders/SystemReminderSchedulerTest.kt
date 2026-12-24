package com.crowleysimon.calendar.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.calendar.data.CalendarTimeRules
import com.crowleysimon.calendar.data.ScheduledReminder
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SystemReminderSchedulerTest {
    @get:Rule val tempFolder = TemporaryFolder()
    @get:Rule val permissions = com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule()

    private fun reminder(now: Long, id: Long = 1L, trigger: Long = now + 300_000L) = ScheduledReminder(
        eventId = id, instanceStartMillis = trigger + 600_000L,
        instanceEndMillis = trigger + 3_600_000L, triggerAtMillis = trigger,
        title = "Event $id", location = "", allDay = false, calendarColor = 0,
    )

    private fun defaultRepository(reminders: MutableList<ScheduledReminder> = CopyOnWriteArrayList()) = object : FakeCalendarRepository() {
        @Volatile var error: Throwable? = null
        val providerQueries = AtomicInteger(0)
        override suspend fun getUpcomingReminders(
            fromMillis: Long, toMillis: Long, hiddenCalendarIds: Set<Long>, zone: ZoneId,
        ): List<ScheduledReminder> {
            error?.let { throw it }
            providerQueries.incrementAndGet()
            return reminders.filter { it.triggerAtMillis in fromMillis..toMillis }
        }
    }

    private fun store(scope: kotlinx.coroutines.CoroutineScope) = SettingsStore(PreferenceDataStoreFactory.create(
        scope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + scope.coroutineContext,
        ),
    ) {
        File(tempFolder.root, "${UUID.randomUUID()}.preferences_pb")
    })

    private fun context(): android.app.Application = ApplicationProvider.getApplicationContext()
    @Test
    fun firstProviderTickReconfiguresAlarmWithoutSyntheticInitialEmission() = runTest {
        val context = context()
        val now = 1_700_000_000_000L
        val reminders = CopyOnWriteArrayList(listOf(reminder(now)))
        val repo = defaultRepository(reminders)
        val providerTicks = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        repo.observeCalendarChangesOverride = { providerTicks }
        val scheduler = SystemReminderScheduler(
            context, repo, store(backgroundScope), ReminderNotifier(context),
            Clock.fixed(Instant.ofEpochMilli(now), ZoneId.of("UTC")), backgroundScope,
        )
        scheduler.start()
        // Wait for startup and its independent preference reconciliation plus initial alarm scheduling.
        awaitAlarm(context, now + 300_000L)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(5_000L) {
                while (repo.providerQueries.get() < 2 || providerTicks.subscriptionCount.value == 0) {
                    kotlinx.coroutines.delay(10L)
                }
            }
        }
        assertTrue(providerTicks.subscriptionCount.value > 0)

        reminders[0] = reminder(now, trigger = now + 60_000L)
        providerTicks.tryEmit(Unit)

        awaitAlarm(context, now + 60_000L)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(5_000L) {
                while (repo.providerQueries.get() < 3) kotlinx.coroutines.delay(10L)
            }
        }
        assertEquals(3, repo.providerQueries.get())
    }

    private suspend fun awaitAlarm(context: Context, trigger: Long) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(5_000L) {
                val manager = Shadows.shadowOf(context.getSystemService(AlarmManager::class.java))
                while (manager.scheduledAlarms.none { it.triggerAtTime == trigger }) {
                    kotlinx.coroutines.delay(10L)
                }
            }
        }

    @Test
    fun simultaneousAndStaleCallbacksCannotDuplicateTheSameOccurrence() = runTest {
        val context = context()
        val now = 1_700_000_000_000L
        val one = reminder(now, id = 1L, trigger = now - 1_000L)
        val two = reminder(now, id = 2L, trigger = now + 500_000L)
        val repo = defaultRepository(mutableListOf(one, two))
        val scheduler = SystemReminderScheduler(context, repo, store(backgroundScope), ReminderNotifier(context),
            Clock.fixed(Instant.ofEpochMilli(now), ZoneId.of("UTC")), backgroundScope)
        val first = async { scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER) }
        val second = async { scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER) }
        val stale = async { scheduler.rescheduleAll(ScheduleReason.PROVIDER) }
        assertEquals(1, first.await().deliveredCount + second.await().deliveredCount)
        stale.await()
        assertEquals(now + 500_000L,
            Shadows.shadowOf(context.getSystemService(AlarmManager::class.java)).nextScheduledAlarm!!.triggerAtTime)
    }

    @Test
    fun occurrenceLedgerAllowsRemainingRemindersAfterClockCorrection() = runTest {
        val context = context()
        val now = 1_700_000_000_000L
        var current = Clock.fixed(Instant.ofEpochMilli(now), ZoneId.of("UTC"))
        val reminders = mutableListOf(reminder(now, 1, now))
        val repo = defaultRepository(reminders)
        val settings = store(backgroundScope)
        var scheduler = SystemReminderScheduler(context, repo, settings, ReminderNotifier(context), current, backgroundScope)
        assertEquals(1, scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER).deliveredCount)
        current = Clock.offset(current, Duration.ofHours(1))
        scheduler = SystemReminderScheduler(context, repo, settings, ReminderNotifier(context), current, backgroundScope)
        reminders += reminder(now, 2, now + 1_800_000L)
        assertEquals(1, scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER).deliveredCount)
        current = Clock.offset(current, Duration.ofMinutes(-59))
        scheduler = SystemReminderScheduler(context, repo, settings, ReminderNotifier(context), current, backgroundScope)
        reminders += reminder(now, 3, now + 30_000L)
        val corrected = scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER)
        assertEquals(1, corrected.deliveredCount)
        assertEquals(0, scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER).deliveredCount)
    }

    @Test
    fun overdueRecoveryIsBoundedAndProviderFailureSchedulesFiniteRetry() = runTest {
        val context = context()
        val now = 1_700_000_000_000L
        val many = (1L..40L).map { id -> reminder(now, id, now - id * 1_000L) }.toMutableList()
        many += reminder(now, 99L, now - SystemReminderScheduler.OVERDUE_WINDOW_MS - 1L)
        val repo = defaultRepository(many)
        val settings = store(backgroundScope)
        val scheduler = SystemReminderScheduler(context, repo, settings, ReminderNotifier(context),
            Clock.fixed(Instant.ofEpochMilli(now), ZoneId.of("UTC")), backgroundScope)
        val result = scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER)
        assertEquals(SystemReminderScheduler.MAX_OVERDUE_PER_PASS, result.deliveredCount)
        assertEquals(8, result.skippedOverdueCount) // Older than seven days is not considered at all.
        repo.error = IllegalStateException("injected provider failure")
        val failed = scheduler.rescheduleAll()
        assertEquals(ReminderOperationalStatus.RETRY_SCHEDULED, failed.state.status)
        assertEquals(ReminderFailureKind.PROVIDER, failed.state.failure)
        assertEquals(1, failed.state.retryCount)
        assertEquals(now + 60_000L, failed.state.nextRetryAtMillis)
    }

    @Test
    fun notificationAuthorizationRestorationDeliversOnlyPersistedClaims() = runTest {
        val context = context()
        val now = 1_700_000_000_000L
        val reminders = mutableListOf(reminder(now, id = 1L, trigger = now - 1_000L))
        val repo = defaultRepository(reminders)
        val settings = store(backgroundScope)
        val scheduler = SystemReminderScheduler(
            context, repo, settings, ReminderNotifier(context),
            Clock.fixed(Instant.ofEpochMilli(now), ZoneId.of("UTC")), backgroundScope,
        )
        Shadows.shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        try {
            val blocked = scheduler.onAlarm(ReminderIntentExtras.ACTION_FIRE_REMINDER)
            assertEquals(ReminderOperationalStatus.ACTION_REQUIRED, blocked.state.status)
            assertEquals(ReminderFailureKind.NOTIFICATIONS, blocked.state.failure)
            assertEquals(setOf(reminders[0].occurrenceKey()), settings.pendingOccurrences(now))
            assertTrue(postedNotificationTitles(context).isEmpty())

            // New overdue history is not admitted just because notification access returned.
            reminders += reminder(now, id = 2L, trigger = now - 2_000L)
            Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            val restored = scheduler.restorePendingReminders()

            assertEquals(1, restored.deliveredCount)
            assertEquals(ReminderOperationalStatus.HEALTHY, restored.state.status)
            assertEquals(listOf("Event 1"), postedNotificationTitles(context))
            assertTrue(settings.pendingOccurrences(now).isEmpty())
            assertEquals(0, scheduler.restorePendingReminders().deliveredCount)
            assertEquals(0, scheduler.rescheduleAll(ScheduleReason.PROVIDER).deliveredCount)
        } finally {
            Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun postedNotificationTitles(context: Context): List<String> =
        Shadows.shadowOf(context.getSystemService(NotificationManager::class.java))
            .allNotifications.map { it.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString() }
}
