package com.crowleysimon.calendar.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.reminders.ReminderFailureKind
import com.crowleysimon.calendar.settings.HintBarStyle
import com.crowleysimon.calendar.settings.HomeTab
import com.crowleysimon.calendar.ui.CalendarViewModel
import com.crowleysimon.calendar.ui.hasWriteCalendar
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.calendar.ui.screens.detail.formatMinutesLabel
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import java.time.DayOfWeek

private enum class SettingRowKind {
    DEFAULT_TAB,
    DEFAULT_REMINDER,
    WEEK_START,
    HINT_BAR,
    NOTIFICATIONS,
    LICENCES,
    CALENDAR_ACCESS,
}

private val DEFAULT_REMINDER_OPTIONS = listOf(-1, 0, 10, 30, 60, 1440)

@Composable
fun SettingsRoute(
    viewModel: CalendarViewModel,
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reminderState by viewModel.reminderStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var calendarWritable by remember { mutableStateOf(context.hasWriteCalendar()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                calendarWritable = context.hasWriteCalendar()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SettingsScreen(
        defaultTab = state.defaultTab,
        defaultReminderMinutes = state.defaultReminderMinutes,
        weekStartDay = state.weekStartDay,
        hintBarStyle = state.hintBarStyle,
        notificationsGranted = notificationsGranted,
        calendarWritable = calendarWritable,
        reminderFailure = reminderState.failure,
        controller = controller,
        onDefaultTabChange = viewModel::setDefaultTab,
        onDefaultReminderChange = viewModel::setDefaultReminderMinutes,
        onWeekStartChange = viewModel::setWeekStartDay,
        onHintBarStyleChange = viewModel::setHintBarStyle,
        onOpenNotificationSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                },
            )
        },
        onOpenLicences = { navigator.push(Screen.Licences) },
        onOpenCalendarSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        },
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    defaultTab: HomeTab,
    defaultReminderMinutes: Int,
    weekStartDay: DayOfWeek,
    hintBarStyle: HintBarStyle,
    notificationsGranted: Boolean,
    calendarWritable: Boolean = false,
    reminderFailure: ReminderFailureKind? = null,
    controller: AppController,
    onDefaultTabChange: (HomeTab) -> Unit,
    onDefaultReminderChange: (Int) -> Unit,
    onWeekStartChange: (DayOfWeek) -> Unit,
    onHintBarStyleChange: (HintBarStyle) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenLicences: () -> Unit,
    onOpenCalendarSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val owner = remember { Any() }
    DisposableEffect(controller) {
        controller.setKeyOverride(owner) { false }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val rows = remember { SettingRowKind.entries }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val clamped = selected.coerceIn(0, rows.lastIndex)

    fun adjust(kind: SettingRowKind, dir: Int): Boolean = when (kind) {
        SettingRowKind.DEFAULT_TAB -> {
            val all = HomeTab.entries
            val next = all[(all.indexOf(defaultTab) + dir + all.size) % all.size]
            onDefaultTabChange(next)
            true
        }

        SettingRowKind.DEFAULT_REMINDER -> {
            val idx = DEFAULT_REMINDER_OPTIONS.indexOf(defaultReminderMinutes).takeIf { it >= 0 } ?: 2
            val next = DEFAULT_REMINDER_OPTIONS[(idx + dir + DEFAULT_REMINDER_OPTIONS.size) % DEFAULT_REMINDER_OPTIONS.size]
            onDefaultReminderChange(next)
            true
        }

        SettingRowKind.WEEK_START -> {
            val next = if (weekStartDay == DayOfWeek.MONDAY) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
            onWeekStartChange(next)
            true
        }

        SettingRowKind.HINT_BAR -> {
            val all = HintBarStyle.entries
            val next = all[(all.indexOf(hintBarStyle) + dir + all.size) % all.size]
            onHintBarStyleChange(next)
            true
        }

        SettingRowKind.NOTIFICATIONS, SettingRowKind.LICENCES, SettingRowKind.CALENDAR_ACCESS -> false
    }

    fun activate(kind: SettingRowKind) {
        when (kind) {
            SettingRowKind.NOTIFICATIONS -> onOpenNotificationSettings()
            SettingRowKind.LICENCES -> onOpenLicences()
            SettingRowKind.CALENDAR_ACCESS -> onOpenCalendarSettings()
            else -> adjust(kind, 1)
        }
    }

    val focusedKind = rows[clamped]
    val hintKeyLeftRight = stringResource(R.string.hint_key_left_right)
    val hintChange = stringResource(R.string.hint_change)
    val hints = if (
        focusedKind != SettingRowKind.NOTIFICATIONS &&
        focusedKind != SettingRowKind.LICENCES &&
        focusedKind != SettingRowKind.CALENDAR_ACCESS
    ) {
        listOf(Hint(hintKeyLeftRight, hintChange) { adjust(focusedKind, 1) })
    } else {
        emptyList()
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_settings))

        reminderFailure?.let { failure ->
            Text(
                text = when (failure) {
                    ReminderFailureKind.AUTHORIZATION -> stringResource(R.string.reminder_permission_failure)
                    ReminderFailureKind.NOTIFICATIONS -> stringResource(R.string.reminder_notification_failure)
                    ReminderFailureKind.PREFERENCES -> stringResource(R.string.reminder_preferences_failure)
                    ReminderFailureKind.PROVIDER -> stringResource(R.string.reminder_provider_failure)
                    ReminderFailureKind.SCHEDULER -> stringResource(R.string.reminder_scheduler_failure)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        DpadList(
            items = rows,
            keyOf = { it.name },
            selectedIndex = clamped,
            onSelectedIndexChange = { selected = it },
            onConfirm = ::activate,
            numberedItems = rows.size,
            onHorizontal = { dir -> adjust(rows[clamped], dir) },
            modifier = Modifier.weight(1f),
        ) { kind, focused ->
            val pos = rows.indexOf(kind)
            val label = when (kind) {
                SettingRowKind.DEFAULT_TAB -> stringResource(R.string.settings_default_tab)
                SettingRowKind.DEFAULT_REMINDER -> stringResource(R.string.settings_default_reminder)
                SettingRowKind.WEEK_START -> stringResource(R.string.settings_week_start)
                SettingRowKind.HINT_BAR -> stringResource(R.string.settings_hint_bar)
                SettingRowKind.NOTIFICATIONS -> stringResource(R.string.settings_notifications)
                SettingRowKind.LICENCES -> stringResource(R.string.settings_licences)
                SettingRowKind.CALENDAR_ACCESS -> stringResource(R.string.settings_calendar_access)
            }
            val value = when (kind) {
                SettingRowKind.DEFAULT_TAB -> when (defaultTab) {
                    HomeTab.AGENDA -> stringResource(R.string.tab_agenda)
                    HomeTab.DAY -> stringResource(R.string.tab_day)
                    HomeTab.MONTH -> stringResource(R.string.tab_month)
                }

                SettingRowKind.DEFAULT_REMINDER -> formatMinutesLabel(defaultReminderMinutes, allDay = false)
                SettingRowKind.WEEK_START -> stringResource(
                    if (weekStartDay == DayOfWeek.MONDAY) R.string.settings_week_monday else R.string.settings_week_sunday,
                )

                SettingRowKind.HINT_BAR -> when (hintBarStyle) {
                    HintBarStyle.DEFAULT -> stringResource(R.string.settings_hint_full)
                    HintBarStyle.COMPACT -> stringResource(R.string.settings_hint_compact)
                    HintBarStyle.OFF -> stringResource(R.string.settings_hint_off)
                }

                SettingRowKind.NOTIFICATIONS -> stringResource(
                    if (notificationsGranted) R.string.common_granted else R.string.common_denied,
                )

                SettingRowKind.LICENCES -> ""

                SettingRowKind.CALENDAR_ACCESS -> stringResource(
                    if (calendarWritable) R.string.common_granted else R.string.common_read_only,
                )
            }
            val shortcut = shortcutNumberFor(pos)
            FocusableRow(
                focused = focused,
                shortcutNumber = shortcut,
                hideShortcutSemantics = shortcut != null,
                onClick = { activate(kind) },
                modifier = Modifier.numberedSemantics(pos, label),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (value.isNotEmpty()) {
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        HintBar(hints)
    }
}
