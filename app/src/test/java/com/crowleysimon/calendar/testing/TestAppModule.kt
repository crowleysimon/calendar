package com.crowleysimon.calendar.testing

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.di.ClockModule
import com.crowleysimon.calendar.di.DataModule
import com.crowleysimon.calendar.di.ReminderModule
import com.crowleysimon.calendar.di.SettingsModule
import com.crowleysimon.calendar.reminders.ReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [DataModule::class, ReminderModule::class, ClockModule::class, SettingsModule::class],
)
abstract class TestAppModule {
    @Binds
    @Singleton
    abstract fun bindCalendarRepository(impl: FakeCalendarRepository): CalendarRepository

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(impl: FakeReminderScheduler): ReminderScheduler

    companion object {
        val FIXED_ZONE: ZoneId = ZoneId.of("Australia/Brisbane")
        val FIXED_INSTANT: Instant = Instant.parse("2026-12-11T23:00:00Z") // 2026-12-12 09:00 UTC+10

        @Provides
        @Singleton
        fun provideClock(): Clock = Clock.fixed(FIXED_INSTANT, FIXED_ZONE)

        @Provides
        @Singleton
        fun providePreferencesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = {
                File(context.cacheDir, "calendar-test-${UUID.randomUUID()}.preferences_pb")
            },
        )
    }
}
