package com.crowleysimon.calendar.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object CalendarTimeRules {
    val ALL_DAY_REMINDER_ANCHOR_TIME: LocalTime = LocalTime.of(9, 0)

    /**
     * Android's CalendarContract stores all-day events at UTC midnight
     * (inclusive start, exclusive end). Convert using UTC so non-UTC zones
     * never shift dates by a day.
     */
    fun allDayStartMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Exclusive UTC midnight of the day after [endDateInclusive]. */
    fun allDayEndMillis(endDateInclusive: LocalDate): Long =
        endDateInclusive.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun utcMillisToLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

    /**
     * Inclusive end [LocalDate] for an all-day event whose [endMillis] is
     * exclusive UTC midnight (or equal to [startMillis] on quirky providers).
     */
    fun allDayEndDateInclusive(startMillis: Long, endMillis: Long): LocalDate {
        val startDate = utcMillisToLocalDate(startMillis)
        if (endMillis <= startMillis) return startDate
        val exclusiveEnd = utcMillisToLocalDate(endMillis)
        val candidate = exclusiveEnd.minusDays(1)
        return if (candidate.isBefore(startDate)) startDate else candidate
    }

    fun timedMillis(date: LocalDate, time: LocalTime, zone: ZoneId): Long =
        ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()

    /**
     * Resolves an event's stored IANA timezone ID, falling back to [fallback]
     * when the ID is null, blank, or unrecognized.
     */
    fun resolveZoneId(timeZoneId: String?, fallback: ZoneId = ZoneId.systemDefault()): ZoneId {
        val trimmed = timeZoneId?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallback
        return runCatching { ZoneId.of(trimmed) }.getOrDefault(fallback)
    }

    /**
     * Expands each [EventInstance] across every local date it spans so Agenda,
     * Day, and Month views represent multi-day all-day and overnight timed
     * events accurately.
     */
    fun expandInstancesByDay(
        instances: List<EventInstance>,
        zone: ZoneId,
    ): Map<LocalDate, List<DayEventItem>> {
        val buckets = linkedMapOf<LocalDate, MutableList<DayEventItem>>()
        for (instance in instances) {
            val (startDate, endDate) = spannedLocalDates(instance, zone)
            val totalDays = (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceAtLeast(1)
            var current = startDate
            var index = 1
            while (!current.isAfter(endDate)) {
                buckets.getOrPut(current) { mutableListOf() }.add(
                    DayEventItem(
                        instance = instance,
                        date = current,
                        dayIndex = index,
                        totalDays = totalDays,
                        startsOnThisDay = index == 1,
                        endsOnThisDay = index == totalDays,
                    ),
                )
                current = current.plusDays(1)
                index += 1
            }
        }
        return buckets.mapValues { (_, items) ->
            items.sortedWith(
                compareBy<DayEventItem>(
                    { !it.instance.allDay },
                    { it.startsOnThisDay },
                    { it.instance.startMillis },
                    { it.instance.title.lowercase(Locale.ROOT) },
                    { it.instance.eventId },
                ),
            )
        }
    }

    fun spannedLocalDates(instance: EventInstance, zone: ZoneId): Pair<LocalDate, LocalDate> {
        if (instance.allDay) {
            val start = utcMillisToLocalDate(instance.startMillis)
            val end = allDayEndDateInclusive(instance.startMillis, instance.endMillis)
            return start to end
        }
        val startZdt = Instant.ofEpochMilli(instance.startMillis).atZone(zone)
        val startDate = startZdt.toLocalDate()
        if (instance.endMillis <= instance.startMillis) {
            return startDate to startDate
        }
        // Subtract 1 ms so an event ending cleanly at 00:00 does not spill into the next day.
        val endZdt = Instant.ofEpochMilli(instance.endMillis - 1L).atZone(zone)
        val endDate = endZdt.toLocalDate()
        return startDate to if (endDate.isBefore(startDate)) startDate else endDate
    }

    /**
     * All-day reminders anchor to 09:00 local time on the event's local start
     * date minus [minutesBefore] (e.g. 0 -> 09:00 day of; 1440 -> 09:00 day before).
     */
    fun allDayReminderTriggerMillis(
        startMillisUtc: Long,
        minutesBefore: Int,
        zone: ZoneId,
    ): Long {
        val localDate = utcMillisToLocalDate(startMillisUtc)
        val anchor = ZonedDateTime.of(localDate, ALL_DAY_REMINDER_ANCHOR_TIME, zone)
        return anchor.minusMinutes(minutesBefore.toLong()).toInstant().toEpochMilli()
    }

    fun timedReminderTriggerMillis(startMillis: Long, minutesBefore: Int): Long =
        startMillis - minutesBefore.toLong() * 60_000L

    fun formatTime(millis: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(TIME_FORMATTER)

    fun formatTimeRange(startMillis: Long, endMillis: Long, zone: ZoneId): String {
        val start = formatTime(startMillis, zone)
        if (endMillis <= startMillis) return start
        val end = formatTime(endMillis, zone)
        return "$start–$end"
    }

    fun formatShortDate(date: LocalDate): String = date.format(SHORT_DATE_FORMATTER)

    fun formatMonthYear(date: LocalDate): String = date.format(MONTH_YEAR_FORMATTER)

    /**
     * Parses RFC 5545 DURATION strings written by Android's CalendarContract
     * (e.g. "P3D", "P1W", "PT3600S", "PT1H30M", "P1DT2H") into milliseconds.
     */
    fun parseIsoDurationMillis(duration: String?): Long? {
        val raw = duration?.trim()?.uppercase(Locale.ROOT).orEmpty()
        if (!raw.startsWith("P")) return null
        val match = ISO_DURATION_REGEX.matchEntire(raw) ?: return null
        val weeks = match.groupValues[1].toLongOrNull() ?: 0L
        val days = match.groupValues[2].toLongOrNull() ?: 0L
        val hours = match.groupValues[3].toLongOrNull() ?: 0L
        val minutes = match.groupValues[4].toLongOrNull() ?: 0L
        val seconds = match.groupValues[5].toLongOrNull() ?: 0L
        val totalSeconds = (weeks * 7L + days) * 86_400L + hours * 3_600L + minutes * 60L + seconds
        return if (totalSeconds > 0L) totalSeconds * 1_000L else null
    }

    /** Formats an RFC 5545 all-day duration ("P1D", "P3D", …) for recurring all-day events. */
    fun formatAllDayRruleDuration(startDate: LocalDate, endDateInclusive: LocalDate): String {
        val days = (ChronoUnit.DAYS.between(startDate, endDateInclusive) + 1L).coerceAtLeast(1L)
        return "P${days}D"
    }

    private val ISO_DURATION_REGEX =
        Regex("""^P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""")
    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val SHORT_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)
    private val MONTH_YEAR_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
}
