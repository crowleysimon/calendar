package com.crowleysimon.calendar.testing

import com.crowleysimon.calendar.reminders.ReminderOperationalState
import com.crowleysimon.calendar.reminders.ReminderReconciliation
import com.crowleysimon.calendar.reminders.ReminderScheduler
import com.crowleysimon.calendar.reminders.ScheduleReason
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Singleton
class FakeReminderScheduler @Inject constructor() : ReminderScheduler {
    private val _rescheduleCount = AtomicInteger(0)
    private val _restorationCount = AtomicInteger(0)

    val rescheduleCount: Int
        get() = _rescheduleCount.get()
    val restorationCount: Int
        get() = _restorationCount.get()

    private val _operationalState = MutableStateFlow(ReminderOperationalState())
    override val operationalState: StateFlow<ReminderOperationalState> = _operationalState
    override fun start() = Unit
    override suspend fun rescheduleAll(reason: ScheduleReason): ReminderReconciliation {
        _rescheduleCount.incrementAndGet()
        return ReminderReconciliation(state = _operationalState.value)
    }
    override suspend fun restorePendingReminders(): ReminderReconciliation {
        _restorationCount.incrementAndGet()
        return ReminderReconciliation(state = _operationalState.value)
    }
    override suspend fun onAlarm(action: String) = ReminderReconciliation(state = _operationalState.value)
    fun reset() {
        _rescheduleCount.set(0)
        _restorationCount.set(0)
    }
}
