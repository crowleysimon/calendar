package com.crowleysimon.calendar.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Singleton

/**
 * Dynamic-zone system [Clock] whose [getZone] always delegates to
 * [ZoneId.systemDefault], so crossing time zones while the process is alive
 * never leaves scheduling or UI flows pinned to the boot-time zone.
 */
class DynamicSystemClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = system(zone)
    override fun instant(): Instant = Instant.now()
}

@Module
@InstallIn(SingletonComponent::class)
object ClockModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = DynamicSystemClock()
}
