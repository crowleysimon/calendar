package com.crowleysimon.calendar.ui.nav

import android.os.Bundle
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import javax.inject.Inject
import javax.inject.Singleton

enum class ActionsContext {
    HOME,
    DETAIL,
}

sealed interface Screen {
    data object Home : Screen
    data class Detail(
        val eventId: Long,
        val instanceStartMillis: Long,
        val instanceEndMillis: Long,
    ) : Screen

    data class Edit(
        val eventId: Long?,
        val initialDateEpochDay: Long? = null,
    ) : Screen

    data object Search : Screen
    data object Calendars : Screen
    data object Settings : Screen
    data class Actions(
        val context: ActionsContext,
        val eventId: Long? = null,
        val instanceStartMillis: Long? = null,
        val instanceEndMillis: Long? = null,
    ) : Screen

    data object Licences : Screen
}

/** Stable key for per-entry saveable state (focus/selection memory). */
fun Screen.saveKey(): String = when (this) {
    Screen.Home -> "home"
    is Screen.Detail -> "detail:$eventId:$instanceStartMillis:$instanceEndMillis"
    is Screen.Edit -> "edit:${eventId ?: "new"}:${initialDateEpochDay ?: "none"}"
    Screen.Search -> "search"
    Screen.Calendars -> "calendars"
    Screen.Settings -> "settings"
    is Screen.Actions -> "actions:${context.name}:${eventId ?: "none"}"
    Screen.Licences -> "licences"
}

@Singleton
class Navigator @Inject constructor() {
    private val stack: SnapshotStateList<Screen> = mutableStateListOf(Screen.Home)

    /** Called for each screen removed by [pop] or [popToRoot]. */
    var onPop: ((Screen) -> Unit)? = null

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun replaceTop(screen: Screen) {
        if (stack.size <= 1) {
            stack.add(screen)
            return
        }
        val popped = stack.removeAt(stack.lastIndex)
        onPop?.invoke(popped)
        stack.add(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val popped = stack.removeAt(stack.lastIndex)
        onPop?.invoke(popped)
        return true
    }

    fun popToRoot() {
        while (stack.size > 1) {
            val popped = stack.removeAt(stack.lastIndex)
            onPop?.invoke(popped)
        }
    }

    fun saveState(outState: Bundle) {
        outState.putParcelableArrayList(
            KEY_ENTRIES,
            ArrayList(stack.map(::screenBundle)),
        )
    }

    fun restoreState(savedState: Bundle?) {
        if (savedState == null) return
        val entries = savedState.getParcelableArrayList(KEY_ENTRIES, Bundle::class.java)
            ?: return
        val screens = entries.mapNotNull { it.toScreen() }
        if (screens.size != entries.size || screens.firstOrNull() != Screen.Home) return
        stack.clear()
        stack.addAll(screens)
    }

    private fun screenBundle(screen: Screen): Bundle = Bundle().apply {
        when (screen) {
            Screen.Home -> putString(KEY_TYPE, TYPE_HOME)
            is Screen.Detail -> {
                putString(KEY_TYPE, TYPE_DETAIL)
                putLong(KEY_EVENT_ID, screen.eventId)
                putLong(KEY_START_MILLIS, screen.instanceStartMillis)
                putLong(KEY_END_MILLIS, screen.instanceEndMillis)
            }

            is Screen.Edit -> {
                putString(KEY_TYPE, TYPE_EDIT)
                if (screen.eventId != null) putLong(KEY_EVENT_ID, screen.eventId)
                if (screen.initialDateEpochDay != null) {
                    putLong(KEY_EPOCH_DAY, screen.initialDateEpochDay)
                }
            }

            Screen.Search -> putString(KEY_TYPE, TYPE_SEARCH)
            Screen.Calendars -> putString(KEY_TYPE, TYPE_CALENDARS)
            Screen.Settings -> putString(KEY_TYPE, TYPE_SETTINGS)
            is Screen.Actions -> {
                putString(KEY_TYPE, TYPE_ACTIONS)
                putString(KEY_ACTIONS_CONTEXT, screen.context.name)
                if (screen.eventId != null) putLong(KEY_EVENT_ID, screen.eventId)
                if (screen.instanceStartMillis != null) {
                    putLong(KEY_START_MILLIS, screen.instanceStartMillis)
                }
                if (screen.instanceEndMillis != null) {
                    putLong(KEY_END_MILLIS, screen.instanceEndMillis)
                }
            }

            Screen.Licences -> putString(KEY_TYPE, TYPE_LICENCES)
        }
    }

    private fun Bundle.toScreen(): Screen? = when (getString(KEY_TYPE)) {
        TYPE_HOME -> Screen.Home
        TYPE_DETAIL -> Screen.Detail(
            eventId = getLong(KEY_EVENT_ID),
            instanceStartMillis = getLong(KEY_START_MILLIS),
            instanceEndMillis = getLong(KEY_END_MILLIS),
        )

        TYPE_EDIT -> Screen.Edit(
            eventId = if (containsKey(KEY_EVENT_ID)) getLong(KEY_EVENT_ID) else null,
            initialDateEpochDay = if (containsKey(KEY_EPOCH_DAY)) getLong(KEY_EPOCH_DAY) else null,
        )

        TYPE_SEARCH -> Screen.Search
        TYPE_CALENDARS -> Screen.Calendars
        TYPE_SETTINGS -> Screen.Settings
        TYPE_ACTIONS -> {
            val ctxName = getString(KEY_ACTIONS_CONTEXT) ?: return null
            val ctx = runCatching { ActionsContext.valueOf(ctxName) }.getOrNull() ?: return null
            Screen.Actions(
                context = ctx,
                eventId = if (containsKey(KEY_EVENT_ID)) getLong(KEY_EVENT_ID) else null,
                instanceStartMillis = if (containsKey(KEY_START_MILLIS)) getLong(KEY_START_MILLIS) else null,
                instanceEndMillis = if (containsKey(KEY_END_MILLIS)) getLong(KEY_END_MILLIS) else null,
            )
        }

        TYPE_LICENCES -> Screen.Licences
        else -> null
    }

    private companion object {
        const val KEY_ENTRIES = "calendar.nav.entries"
        const val KEY_TYPE = "type"
        const val KEY_EVENT_ID = "eventId"
        const val KEY_START_MILLIS = "startMillis"
        const val KEY_END_MILLIS = "endMillis"
        const val KEY_EPOCH_DAY = "epochDay"
        const val KEY_ACTIONS_CONTEXT = "actionsContext"
        const val TYPE_HOME = "home"
        const val TYPE_DETAIL = "detail"
        const val TYPE_EDIT = "edit"
        const val TYPE_SEARCH = "search"
        const val TYPE_CALENDARS = "calendars"
        const val TYPE_SETTINGS = "settings"
        const val TYPE_ACTIONS = "actions"
        const val TYPE_LICENCES = "licences"
    }
}
