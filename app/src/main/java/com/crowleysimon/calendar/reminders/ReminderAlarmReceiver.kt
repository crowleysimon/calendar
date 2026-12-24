package com.crowleysimon.calendar.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in setOf(
            ReminderIntentExtras.ACTION_FIRE_REMINDER,
            ReminderIntentExtras.ACTION_ROLLOVER_REMINDERS,
            ReminderIntentExtras.ACTION_RETRY_REMINDERS,
        )) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                scheduler.onAlarm(action)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                Log.e(TAG, "Unexpected reminder receiver failure", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object { const val TAG = "ReminderAlarm" }
}
