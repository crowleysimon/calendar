package com.crowleysimon.calendar.testing.robots

import com.crowleysimon.calendar.ui.nav.ActionsContext
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Navigation assertions remain explicit while avoiding repeated route plumbing. */
class CalendarNavigatorRobot(private val navigator: Navigator) {
    fun assertHome() = assertEquals(Screen.Home, navigator.current)
    fun assertDetail() = assertTrue("Expected Detail, was ${navigator.current}", navigator.current is Screen.Detail)
    fun assertEdit() = assertTrue("Expected Edit, was ${navigator.current}", navigator.current is Screen.Edit)
    fun assertSearch() = assertEquals(Screen.Search, navigator.current)
    fun assertCalendars() = assertEquals(Screen.Calendars, navigator.current)
    fun assertSettings() = assertEquals(Screen.Settings, navigator.current)
    fun assertLicences() = assertEquals(Screen.Licences, navigator.current)
    fun assertActions() = assertTrue("Expected Actions, was ${navigator.current}", navigator.current is Screen.Actions)
    fun assertActions(context: ActionsContext) = assertTrue(
        "Expected ${context.name} Actions, was ${navigator.current}",
        (navigator.current as? Screen.Actions)?.context == context,
    )
}
