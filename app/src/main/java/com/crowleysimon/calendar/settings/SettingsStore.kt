package com.crowleysimon.calendar.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.crowleysimon.calendar.data.DeviceCalendar
import com.crowleysimon.calendar.reminders.OccurrenceKey
import com.crowleysimon.calendar.reminders.ReminderFailureKind
import com.crowleysimon.calendar.reminders.ReminderOperationalState
import com.crowleysimon.calendar.reminders.ReminderOperationalStatus
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// (HomeTab, HintBarStyle and visibility conversions are intentionally small local models.)
enum class HomeTab { AGENDA, DAY, MONTH }
enum class HintBarStyle { DEFAULT, COMPACT, OFF }

fun HintBarStyle.toFamily(): FamilyHintBarStyle = when (this) {
    HintBarStyle.DEFAULT -> FamilyHintBarStyle.DEFAULT
    HintBarStyle.COMPACT -> FamilyHintBarStyle.COMPACT
    HintBarStyle.OFF -> FamilyHintBarStyle.OFF
}

fun effectiveHiddenCalendarIds(
    calendars: List<DeviceCalendar>,
    hiddenOverrides: Set<Long>,
    shownOverrides: Set<Long>,
): Set<Long> = buildSet {
    addAll(hiddenOverrides)
    for (cal in calendars) if (!cal.isVisibleInProvider && cal.id !in shownOverrides) add(cal.id)
}

data class ReminderRetry(val count: Int = 0, val nextAtMillis: Long = 0L, val failure: ReminderFailureKind? = null)

fun ReminderRetry.toOperationalState(): ReminderOperationalState = if (failure == null) {
    ReminderOperationalState()
} else {
    ReminderOperationalState(
        status = if (count > 0) ReminderOperationalStatus.RETRY_SCHEDULED else ReminderOperationalStatus.ACTION_REQUIRED,
        failure = failure,
        retryCount = count,
        nextRetryAtMillis = nextAtMillis.takeIf { it > 0L },
    )
}

@Singleton
class SettingsStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    val defaultTab: Flow<HomeTab> = dataStore.data.mapEnum(KEY_DEFAULT_TAB, DEFAULT_TAB)
    val defaultReminderMinutes: Flow<Int> = dataStore.data.map { it[KEY_DEFAULT_REMINDER_MINUTES] ?: DEFAULT_REMINDER_MINUTES }
    val weekStartDay: Flow<DayOfWeek> = dataStore.data.mapEnum(KEY_WEEK_START_DAY, DEFAULT_WEEK_START)
    val hintBarStyle: Flow<HintBarStyle> = dataStore.data.mapEnum(KEY_HINT_BAR_STYLE, DEFAULT_HINT_BAR_STYLE)
    val hiddenCalendarIds: Flow<Set<Long>> = dataStore.data.map { it[KEY_HIDDEN_CALENDAR_IDS]?.toLongIds().orEmpty() }
    val shownCalendarIds: Flow<Set<Long>> = dataStore.data.map { it[KEY_SHOWN_CALENDAR_IDS]?.toLongIds().orEmpty() }
    val defaultCalendarId: Flow<Long?> = dataStore.data.map { it[KEY_DEFAULT_CALENDAR_ID] }
    val reminderVisibility: Flow<Pair<Set<Long>, Set<Long>>> = combine(hiddenCalendarIds, shownCalendarIds, ::Pair)

    /** Read for one-time migration only; never used as a delivery identity by the new coordinator. */
    val lastFiredReminderMillis: Flow<Long> = dataStore.data.map { it[KEY_LAST_FIRED_REMINDER_MILLIS] ?: 0L }
    val retryState: Flow<ReminderRetry> = dataStore.data.map { prefs ->
        ReminderRetry(
            count = (prefs[KEY_RETRY_COUNT] ?: 0).coerceIn(0, 3),
            nextAtMillis = prefs[KEY_RETRY_AT] ?: 0L,
            failure = prefs[KEY_FAILURE]?.let { runCatching { ReminderFailureKind.valueOf(it) }.getOrNull() },
        )
    }


    suspend fun setDefaultTab(tab: HomeTab) = dataStore.edit { it[KEY_DEFAULT_TAB] = tab.name }
    suspend fun setDefaultReminderMinutes(minutes: Int) = dataStore.edit { it[KEY_DEFAULT_REMINDER_MINUTES] = minutes }
    suspend fun setWeekStartDay(day: DayOfWeek) = dataStore.edit { it[KEY_WEEK_START_DAY] = day.name }
    suspend fun setHintBarStyle(style: HintBarStyle) = dataStore.edit { it[KEY_HINT_BAR_STYLE] = style.name }
    suspend fun setDefaultCalendarId(calendarId: Long?) = dataStore.edit {
        if (calendarId == null) it.remove(KEY_DEFAULT_CALENDAR_ID) else it[KEY_DEFAULT_CALENDAR_ID] = calendarId
    }

    suspend fun setCalendarHidden(calendarId: Long, hidden: Boolean) = dataStore.edit { prefs ->
        val id = calendarId.toString()
        val hiddenSet = prefs[KEY_HIDDEN_CALENDAR_IDS]?.toMutableSet() ?: mutableSetOf()
        val shownSet = prefs[KEY_SHOWN_CALENDAR_IDS]?.toMutableSet() ?: mutableSetOf()
        if (hidden) { hiddenSet.add(id); shownSet.remove(id) } else { hiddenSet.remove(id); shownSet.add(id) }
        prefs[KEY_HIDDEN_CALENDAR_IDS] = hiddenSet
        prefs[KEY_SHOWN_CALENDAR_IDS] = shownSet
    }

    suspend fun setLastFiredReminderMillis(millis: Long) = dataStore.edit { it[KEY_LAST_FIRED_REMINDER_MILLIS] = millis }

    suspend fun migrateLegacyWatermark(now: Long): Long = dataStore.edit { prefs ->
        if (prefs[KEY_LEDGER_MIGRATED] != true) {
            val previous = prefs[KEY_LAST_FIRED_REMINDER_MILLIS] ?: 0L
            // Preserve only recent legacy delivery history. Never import a future clock watermark.
            prefs[KEY_LEGACY_DELIVERY_FLOOR] =
                previous.coerceAtMost(now).coerceAtLeast(now - 24L * 60L * 60L * 1000L).takeIf { previous > 0L } ?: 0L
            prefs[KEY_LEDGER_MIGRATED] = true
        }
        prefs[KEY_LEGACY_DELIVERY_FLOOR] ?: 0L
    }.let { prefs -> prefs[KEY_LEGACY_DELIVERY_FLOOR] ?: 0L }

    /**
     * Atomically claims new IDs in this repository/process. Existing unposted claims are retried
     * after process death; posted IDs cannot be returned to another simultaneous callback.
     */
    suspend fun claimOccurrences(candidates: List<OccurrenceKey>, now: Long): List<OccurrenceKey> = dataStore.edit { prefs ->
        val cutoff = now - LEDGER_RETENTION_MS
        val posted = prefs[KEY_POSTED_OCCURRENCES].prune(cutoff)
        val claimed = prefs[KEY_CLAIMED_OCCURRENCES].prune(cutoff)
        candidates.forEach { if (it.encoded !in posted) claimed.add(it.encoded) }
        prefs[KEY_POSTED_OCCURRENCES] = posted
        prefs[KEY_CLAIMED_OCCURRENCES] = claimed
    }.let { prefs ->
        val posted = prefs[KEY_POSTED_OCCURRENCES].orEmpty()
        candidates.map(OccurrenceKey::encoded).distinct().filter { it !in posted }.map { decodeOccurrence(it) }
    }

    suspend fun pendingOccurrences(now: Long): Set<OccurrenceKey> = dataStore.data.first().let { prefs ->
        val cutoff = now - LEDGER_RETENTION_MS
        val posted = prefs[KEY_POSTED_OCCURRENCES].prune(cutoff)
        prefs[KEY_CLAIMED_OCCURRENCES].prune(cutoff)
            .filterNot { it in posted }
            .map(::decodeOccurrence)
            .toSet()
    }

    suspend fun markPosted(occurrence: OccurrenceKey, now: Long) = dataStore.edit { prefs ->
        val cutoff = now - LEDGER_RETENTION_MS
        val posted = prefs[KEY_POSTED_OCCURRENCES].prune(cutoff)
        posted.add(occurrence.encoded)
        prefs[KEY_POSTED_OCCURRENCES] = posted
        prefs[KEY_CLAIMED_OCCURRENCES] = prefs[KEY_CLAIMED_OCCURRENCES].prune(cutoff).apply { remove(occurrence.encoded) }
        prefs[KEY_LEGACY_DELIVERY_FLOOR] = 0L
    }

    suspend fun scheduleRetry(attempt: Int, at: Long, failure: ReminderFailureKind) = dataStore.edit {
        it[KEY_RETRY_COUNT] = attempt.coerceIn(1, 3)
        it[KEY_RETRY_AT] = at
        it[KEY_FAILURE] = failure.name
    }

    suspend fun recordActionRequired(failure: ReminderFailureKind) = dataStore.edit {
        it[KEY_RETRY_COUNT] = 0
        it[KEY_RETRY_AT] = 0L
        it[KEY_FAILURE] = failure.name
    }

    suspend fun clearRetry() = dataStore.edit {
        it.remove(KEY_RETRY_COUNT)
        it.remove(KEY_RETRY_AT)
        it.remove(KEY_FAILURE)
    }

    private fun Set<String>?.prune(cutoff: Long): MutableSet<String> = orEmpty()
        .filter { key -> runCatching { decodeOccurrence(key).triggerAtMillis >= cutoff }.getOrDefault(false) }
        .toMutableSet()

    companion object {
        private const val LEDGER_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L
        val DEFAULT_TAB = HomeTab.AGENDA
        const val DEFAULT_REMINDER_MINUTES = 10
        val DEFAULT_WEEK_START = DayOfWeek.MONDAY
        val DEFAULT_HINT_BAR_STYLE = HintBarStyle.DEFAULT
        const val REMINDER_NONE = -1
        private val KEY_DEFAULT_TAB = stringPreferencesKey("default_tab")
        private val KEY_DEFAULT_REMINDER_MINUTES = intPreferencesKey("default_reminder_minutes")
        private val KEY_WEEK_START_DAY = stringPreferencesKey("week_start_day")
        private val KEY_HINT_BAR_STYLE = stringPreferencesKey("hint_bar_style")
        private val KEY_HIDDEN_CALENDAR_IDS = stringSetPreferencesKey("hidden_calendar_ids")
        private val KEY_SHOWN_CALENDAR_IDS = stringSetPreferencesKey("shown_calendar_ids")
        private val KEY_DEFAULT_CALENDAR_ID = longPreferencesKey("default_calendar_id")
        private val KEY_LAST_FIRED_REMINDER_MILLIS = longPreferencesKey("last_fired_reminder_millis")
        private val KEY_CLAIMED_OCCURRENCES = stringSetPreferencesKey("claimed_occurrences")
        private val KEY_POSTED_OCCURRENCES = stringSetPreferencesKey("posted_occurrences")
        private val KEY_LEDGER_MIGRATED = booleanPreferencesKey("occurrence_ledger_migrated")
        private val KEY_LEGACY_DELIVERY_FLOOR = longPreferencesKey("legacy_delivery_floor")
        private val KEY_RETRY_COUNT = intPreferencesKey("reminder_retry_count")
        private val KEY_RETRY_AT = longPreferencesKey("reminder_retry_at")
        private val KEY_FAILURE = stringPreferencesKey("reminder_failure")

        private inline fun <reified T : Enum<T>> Flow<Preferences>.mapEnum(
            key: Preferences.Key<String>,
            default: T,
        ): Flow<T> = map { prefs -> prefs[key]?.let { raw -> enumValues<T>().firstOrNull { it.name == raw } } ?: default }
        private fun Set<String>.toLongIds(): Set<Long> = mapNotNull(String::toLongOrNull).toSet()
        private fun decodeOccurrence(value: String): OccurrenceKey {
            val parts = value.split(':')
            require(parts.size == 3) { "Invalid occurrence key" }
            return OccurrenceKey(parts[0].toLong(), parts[1].toLong(), parts[2].toLong())
        }
    }
}
