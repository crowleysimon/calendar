package com.crowleysimon.calendar.data

import org.junit.Assert.assertEquals
import org.junit.Test

class EventSearchTest {
    private val events = listOf(
        EventInstance(1L, 1L, 0, "Work", "Standup", "Room 4B", "Daily sync", 2000L, 3000L, false, true, true),
        EventInstance(2L, 1L, 0, "Home", "Dentist", "Queen St", "Bring X-ray", 1000L, 1500L, false, false, true),
        EventInstance(3L, 1L, 0, "Home", "Dinner", "Soho", "Catch up with Sam", 4000L, 5000L, false, false, true),
    )

    @Test
    fun matchesTitleLocationAndDescriptionCaseInsensitively() {
        assertEquals(listOf(1L), EventSearch.filter(events, "standup").map { it.eventId })
        assertEquals(listOf(2L), EventSearch.filter(events, "QUEEN ST").map { it.eventId })
        assertEquals(listOf(3L), EventSearch.filter(events, "sam").map { it.eventId })
    }

    @Test
    fun blankQueryReturnsEmptyAndResultsSortByStartTime() {
        assertEquals(emptyList<EventInstance>(), EventSearch.filter(events, "   "))
        assertEquals(listOf(2L, 1L), EventSearch.filter(events, "a").map { it.eventId }.take(2))
    }
}
