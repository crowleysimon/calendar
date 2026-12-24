package com.crowleysimon.calendar.ui

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.crowleysimon.calendar.settings.SettingsStore
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarClockInvalidationTest {
    @get:Rule val temporaryFolder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private class MutableClock(private var instant: Instant, private var zone: ZoneId) : Clock() {
        override fun instant(): Instant = instant
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
        fun moveTo(newZone: ZoneId) { zone = newZone }
    }

    @Test
    fun clockZoneChangeImmediatelyReevaluatesToday() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-12-12T11:30:00Z"), ZoneId.of("UTC"))
        val store = SettingsStore(PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(temporaryFolder.root, "${UUID.randomUUID()}.preferences_pb")
        })
        val vm = CalendarViewModel(FakeCalendarRepository().also { it.seed(emptyList()) }, store,
            FakeReminderScheduler(), clock, SavedStateHandle())
        assertEquals(LocalDate.of(2026, 12, 12), vm.uiState.first { !it.loading }.today)
        clock.moveTo(ZoneId.of("Pacific/Auckland"))
        vm.onClockChanged()
        assertEquals(LocalDate.of(2026, 12, 13), vm.uiState.first { it.today.dayOfMonth == 13 }.today)
    }
}
