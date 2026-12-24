package com.crowleysimon.calendar.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarTimeRulesTest {
    @Test
    fun allDayEventsDoNotShiftInNonUtcTimezones() {
        val date = LocalDate.of(2026, 12, 12)
        val startUtc = CalendarTimeRules.allDayStartMillis(date)
        val endUtc = CalendarTimeRules.allDayEndMillis(date)

        val event = sampleEvent(startMillis = startUtc, endMillis = endUtc, allDay = true)

        // UTC+10 (Brisbane) and UTC-5 (New York) must both land on Dec 12 only.
        assertEquals(
            date to date,
            CalendarTimeRules.spannedLocalDates(event, ZoneId.of("Australia/Brisbane")),
        )
        assertEquals(
            date to date,
            CalendarTimeRules.spannedLocalDates(event, ZoneId.of("America/New_York")),
        )
    }

    @Test
    fun multiDayAllDayEventExpandsAcrossAllSpannedDays() {
        val start = LocalDate.of(2026, 12, 12)
        val end = LocalDate.of(2026, 12, 14)
        val event = sampleEvent(
            title = "Conference",
            startMillis = CalendarTimeRules.allDayStartMillis(start),
            endMillis = CalendarTimeRules.allDayEndMillis(end),
            allDay = true,
        )

        val buckets = CalendarTimeRules.expandInstancesByDay(listOf(event), ZoneId.of("Australia/Brisbane"))
        assertEquals(setOf(start, start.plusDays(1), end), buckets.keys)

        val day1 = buckets.getValue(start).single()
        assertEquals(1, day1.dayIndex)
        assertEquals(3, day1.totalDays)
        assertTrue(day1.startsOnThisDay)
        assertFalse(day1.endsOnThisDay)

        val day2 = buckets.getValue(start.plusDays(1)).single()
        assertEquals(2, day2.dayIndex)
        assertEquals(3, day2.totalDays)
        assertFalse(day2.startsOnThisDay)
        assertFalse(day2.endsOnThisDay)

        val day3 = buckets.getValue(end).single()
        assertEquals(3, day3.dayIndex)
        assertEquals(3, day3.totalDays)
        assertFalse(day3.startsOnThisDay)
        assertTrue(day3.endsOnThisDay)
    }

    @Test
    fun overnightTimedEventSpansTwoDaysAndCleanMidnightEndDoesNotSpill() {
        val zone = ZoneId.of("Australia/Brisbane")
        val d1 = LocalDate.of(2026, 12, 12)
        val d2 = LocalDate.of(2026, 12, 13)

        val overnight = sampleEvent(
            eventId = 1L,
            title = "Night shift",
            startMillis = CalendarTimeRules.timedMillis(d1, LocalTime.of(22, 0), zone),
            endMillis = CalendarTimeRules.timedMillis(d2, LocalTime.of(2, 0), zone),
            allDay = false,
        )
        val endsAtMidnight = sampleEvent(
            eventId = 2L,
            title = "Late movie",
            startMillis = CalendarTimeRules.timedMillis(d1, LocalTime.of(21, 0), zone),
            endMillis = CalendarTimeRules.timedMillis(d2, LocalTime.of(0, 0), zone),
            allDay = false,
        )

        val d2Timed = sampleEvent(
            eventId = 3L,
            title = "Morning Standup",
            startMillis = CalendarTimeRules.timedMillis(d2, LocalTime.of(9, 0), zone),
            endMillis = CalendarTimeRules.timedMillis(d2, LocalTime.of(9, 30), zone),
            allDay = false,
        )

        val buckets = CalendarTimeRules.expandInstancesByDay(listOf(overnight, endsAtMidnight, d2Timed), zone)
        assertEquals(2, buckets.getValue(d1).size)
        assertEquals(2, buckets.getValue(d2).size)
        // Continuing overnight event sorts ahead of Day 2's 09:00 timed event.
        assertEquals("Night shift", buckets.getValue(d2)[0].instance.title)
        assertEquals("Morning Standup", buckets.getValue(d2)[1].instance.title)
        assertEquals(2, buckets.getValue(d2)[0].dayIndex)
        assertEquals(2, buckets.getValue(d2)[0].totalDays)
    }

    @Test
    fun allDayRemindersAnchorToNineAmLocalTime() {
        val zone = ZoneId.of("Australia/Brisbane") // UTC+10
        val date = LocalDate.of(2026, 12, 12)
        val startUtc = CalendarTimeRules.allDayStartMillis(date)

        val dayOf = CalendarTimeRules.allDayReminderTriggerMillis(startUtc, 0, zone)
        assertEquals(
            ZonedDateTime.of(date, LocalTime.of(9, 0), zone).toInstant().toEpochMilli(),
            dayOf,
        )

        val dayBefore = CalendarTimeRules.allDayReminderTriggerMillis(startUtc, 1440, zone)
        assertEquals(
            ZonedDateTime.of(date.minusDays(1), LocalTime.of(9, 0), zone).toInstant().toEpochMilli(),
            dayBefore,
        )
    }

    @Test
    fun dstSpringForwardTimedMillisResolvesCleanly() {
        val zone = ZoneId.of("America/New_York")
        val dstDay = LocalDate.of(2026, 3, 8)
        val start = CalendarTimeRules.timedMillis(dstDay, LocalTime.of(10, 0), zone)
        val end = CalendarTimeRules.timedMillis(dstDay, LocalTime.of(11, 30), zone)
        assertEquals("10:00–11:30", CalendarTimeRules.formatTimeRange(start, end, zone))
    }

    @Test
    fun parsesIsoDurationAndFormatsAllDayRruleDuration() {
        assertEquals(3_600_000L, CalendarTimeRules.parseIsoDurationMillis("PT3600S"))
        assertEquals(5_400_000L, CalendarTimeRules.parseIsoDurationMillis("PT1H30M"))
        assertEquals(3L * 86_400_000L, CalendarTimeRules.parseIsoDurationMillis("P3D"))
        assertEquals(7L * 86_400_000L, CalendarTimeRules.parseIsoDurationMillis("P1W"))
        assertEquals(
            "P3D",
            CalendarTimeRules.formatAllDayRruleDuration(
                LocalDate.of(2026, 12, 12),
                LocalDate.of(2026, 12, 14),
            ),
        )
    }

    @Test
    fun resolveZoneIdParsesValidAndFallsBackOnBlankOrInvalid() {
        val fallback = ZoneId.of("Australia/Brisbane")
        assertEquals(
            ZoneId.of("America/New_York"),
            CalendarTimeRules.resolveZoneId("America/New_York", fallback),
        )
        assertEquals(fallback, CalendarTimeRules.resolveZoneId("", fallback))
        assertEquals(fallback, CalendarTimeRules.resolveZoneId("   ", fallback))
        assertEquals(fallback, CalendarTimeRules.resolveZoneId(null, fallback))
        assertEquals(fallback, CalendarTimeRules.resolveZoneId("Not/A_Real_Zone", fallback))
    }

    private fun sampleEvent(
        eventId: Long = 1L,
        title: String = "Event",
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean,
    ) = EventInstance(
        eventId = eventId,
        calendarId = 1L,
        calendarColor = 0xFFC63434.toInt(),
        calendarName = "Personal",
        title = title,
        location = "",
        description = "",
        startMillis = startMillis,
        endMillis = endMillis,
        allDay = allDay,
        isRecurring = false,
        isWritable = true,
    )
}
