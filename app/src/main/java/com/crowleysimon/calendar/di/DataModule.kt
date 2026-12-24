package com.crowleysimon.calendar.di

import com.crowleysimon.calendar.data.CalendarRepository
import com.crowleysimon.calendar.data.SystemCalendarRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindCalendarRepository(impl: SystemCalendarRepository): CalendarRepository
}
