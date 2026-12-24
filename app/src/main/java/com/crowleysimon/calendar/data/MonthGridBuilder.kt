package com.crowleysimon.calendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

data class MonthGridCell(
    val date: LocalDate,
    val inCurrentMonth: Boolean,
    val hasEvents: Boolean,
)

object MonthGridBuilder {
    /**
     * Builds a complete rectangular grid of 7-day rows covering [yearMonth],
     * starting on [firstDayOfWeek] (Monday or Sunday). Leading/trailing dates
     * from adjacent months fill the first/last row so D-pad navigation stays
     * uniform across all 7 columns.
     */
    fun build(
        yearMonth: YearMonth,
        firstDayOfWeek: DayOfWeek,
        eventDates: Set<LocalDate>,
    ): List<List<MonthGridCell>> {
        val firstOfMonth = yearMonth.atDay(1)
        val leadingOffset = (firstOfMonth.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
        val gridStart = firstOfMonth.minusDays(leadingOffset.toLong())

        val lastOfMonth = yearMonth.atEndOfMonth()
        val totalDaysInRange = leadingOffset + yearMonth.lengthOfMonth()
        val rowCount = (totalDaysInRange + 6) / 7

        val rows = ArrayList<List<MonthGridCell>>(rowCount)
        var cursor = gridStart
        repeat(rowCount) {
            val week = ArrayList<MonthGridCell>(7)
            repeat(7) {
                week.add(
                    MonthGridCell(
                        date = cursor,
                        inCurrentMonth = !cursor.isBefore(firstOfMonth) && !cursor.isAfter(lastOfMonth),
                        hasEvents = cursor in eventDates,
                    ),
                )
                cursor = cursor.plusDays(1)
            }
            rows.add(week)
        }
        return rows
    }

    fun dayOfWeekHeaders(firstDayOfWeek: DayOfWeek): List<DayOfWeek> =
        (0 until 7).map { offset -> firstDayOfWeek.plus(offset.toLong()) }
}
