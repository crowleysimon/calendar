package com.crowleysimon.calendar.ui.nav

import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavigatorTest {
    @Test
    fun pushPopAndPopToRootNotifyOnPop() {
        val nav = Navigator()
        val popped = mutableListOf<Screen>()
        nav.onPop = { popped.add(it) }

        assertEquals(Screen.Home, nav.current)
        assertFalse(nav.canGoBack)
        assertFalse(nav.pop())

        val detail = Screen.Detail(eventId = 42L, instanceStartMillis = 1000L, instanceEndMillis = 2000L)
        val edit = Screen.Edit(eventId = 42L, initialDateEpochDay = 20000L)
        nav.push(detail)
        nav.push(edit)
        assertTrue(nav.canGoBack)
        assertEquals(edit, nav.current)

        assertTrue(nav.pop())
        assertEquals(detail, nav.current)
        assertEquals(listOf<Screen>(edit), popped)

        nav.push(Screen.Settings)
        nav.popToRoot()
        assertEquals(Screen.Home, nav.current)
        assertEquals(listOf<Screen>(edit, Screen.Settings, detail), popped)
    }

    @Test
    fun saveAndRestoreStatePreservesAllScreenVariants() {
        val original = Navigator()
        original.push(Screen.Detail(7L, 100L, 200L))
        original.push(Screen.Edit(null, 20100L))
        original.push(Screen.Search)
        original.push(Screen.Calendars)
        original.push(Screen.Settings)
        original.push(Screen.Actions(ActionsContext.DETAIL, eventId = 7L, instanceStartMillis = 100L, instanceEndMillis = 200L))
        original.push(Screen.Licences)

        val bundle = Bundle()
        original.saveState(bundle)

        val restored = Navigator()
        restored.restoreState(bundle)

        assertEquals(Screen.Licences, restored.current)
        assertTrue(restored.pop())
        assertEquals(
            Screen.Actions(ActionsContext.DETAIL, eventId = 7L, instanceStartMillis = 100L, instanceEndMillis = 200L),
            restored.current,
        )
        assertTrue(restored.pop())
        assertEquals(Screen.Settings, restored.current)
        assertTrue(restored.pop())
        assertEquals(Screen.Calendars, restored.current)
        assertTrue(restored.pop())
        assertEquals(Screen.Search, restored.current)
        assertTrue(restored.pop())
        assertEquals(Screen.Edit(null, 20100L), restored.current)
        assertTrue(restored.pop())
        assertEquals(Screen.Detail(7L, 100L, 200L), restored.current)
        assertTrue(restored.pop())
        assertEquals(Screen.Home, restored.current)
    }
}
