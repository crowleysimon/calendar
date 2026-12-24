package com.crowleysimon.calendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthGridBuilderTest {
    @Test
    fun buildsMondayStartGridForDecember2026() {
        // Dec 1, 2026 is a Tuesday.
        val ym = YearMonth.of(2026, 12)
        val eventDates = setOf(LocalDate.of(2026, 12, 12))
        val rows = MonthGridBuilder.build(ym, DayOfWeek.MONDAY, eventDates)

        assertEquals(5, rows.size)
        assertTrue(rows.all { it.size == 7 })
        assertEquals(LocalDate.of(2026, 11, 30), rows[0][0].date)
        assertFalse(rows[0][0].inCurrentMonth)
        assertEquals(LocalDate.of(2026, 12, 1), rows[0][1].date)
        assertTrue(rows[0][1].inCurrentMonth)

        val dec12 = rows.flatten().first { it.date == LocalDate.of(2026, 12, 12) }
        assertTrue(dec12.hasEvents)
        assertEquals(LocalDate.of(2027, 1, 3), rows.last().last().date)
    }

    @Test
    fun buildsSundayStartGridForDecember2026() {
        val ym = YearMonth.of(2026, 12)
        val rows = MonthGridBuilder.build(ym, DayOfWeek.SUNDAY, emptySet())
        assertEquals(LocalDate.of(2026, 11, 29), rows[0][0].date)
        assertEquals(DayOfWeek.SUNDAY, MonthGridBuilder.dayOfWeekHeaders(DayOfWeek.SUNDAY).first())
    }
}
