package com.crowleysimon.calendar.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.DayOfWeek
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createStore(): SettingsStore {
        val file = File(tempFolder.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val ds = PreferenceDataStoreFactory.create { file }
        return SettingsStore(ds)
    }

    @Test
    fun defaultsAreExpected() = runTest {
        val store = createStore()
        assertEquals(HomeTab.AGENDA, store.defaultTab.first())
        assertEquals(10, store.defaultReminderMinutes.first())
        assertEquals(DayOfWeek.MONDAY, store.weekStartDay.first())
        assertEquals(HintBarStyle.DEFAULT, store.hintBarStyle.first())
        assertEquals(emptySet<Long>(), store.hiddenCalendarIds.first())
        assertNull(store.defaultCalendarId.first())
    }

    @Test
    fun updatesPersistAcrossReads() = runTest {
        val store = createStore()
        store.setDefaultTab(HomeTab.MONTH)
        store.setDefaultReminderMinutes(30)
        store.setWeekStartDay(DayOfWeek.SUNDAY)
        store.setHintBarStyle(HintBarStyle.COMPACT)
        store.setCalendarHidden(5L, true)
        store.setCalendarHidden(9L, true)
        store.setCalendarHidden(5L, false)
        store.setDefaultCalendarId(9L)

        assertEquals(HomeTab.MONTH, store.defaultTab.first())
        assertEquals(30, store.defaultReminderMinutes.first())
        assertEquals(DayOfWeek.SUNDAY, store.weekStartDay.first())
        assertEquals(HintBarStyle.COMPACT, store.hintBarStyle.first())
        assertEquals(setOf(9L), store.hiddenCalendarIds.first())
        assertEquals(9L, store.defaultCalendarId.first())
    }
}
