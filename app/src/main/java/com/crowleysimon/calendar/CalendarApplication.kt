package com.crowleysimon.calendar

import android.app.Application
import com.crowleysimon.calendar.reminders.ReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CalendarApplication : Application() {
    @Inject lateinit var reminderScheduler: ReminderScheduler

    override fun onCreate() {
        super.onCreate()
        // Provider and preference observation is independent of Activity/UI subscriptions.
        reminderScheduler.start()
    }
}
