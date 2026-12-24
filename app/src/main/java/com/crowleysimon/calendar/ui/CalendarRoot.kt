package com.crowleysimon.calendar.ui

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.calendar.settings.toFamily
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.calendar.ui.nav.saveKey
import com.crowleysimon.calendar.ui.screens.actions.ActionsRoute
import com.crowleysimon.calendar.ui.screens.calendars.CalendarsRoute
import com.crowleysimon.calendar.ui.screens.detail.DetailRoute
import com.crowleysimon.calendar.ui.screens.edit.EditRoute
import com.crowleysimon.calendar.ui.screens.home.HomeRoute
import com.crowleysimon.calendar.ui.screens.licences.LicencesScreen
import com.crowleysimon.calendar.ui.screens.permission.PermissionScreen
import com.crowleysimon.calendar.ui.screens.search.SearchRoute
import com.crowleysimon.calendar.ui.screens.settings.SettingsRoute
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle

val LocalAppController = staticCompositionLocalOf<AppController> { error("No app controller") }

val LocalCanWriteCalendar = compositionLocalOf<Boolean?> { null }

@Composable
fun CalendarRoot(
    navigator: Navigator,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: CalendarViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(context.hasReadCalendar()) }
    var writable by remember { mutableStateOf(context.hasWriteCalendar()) }
    var notificationsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var asked by rememberSaveable { mutableStateOf(false) }

    fun updateNotificationPermission() {
        val now = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (now && !notificationsGranted) viewModel.restorePendingReminderNotifications()
        notificationsGranted = now
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        asked = true
        val now = context.hasReadCalendar()
        if (now && !granted) viewModel.refresh()
        granted = now
        writable = context.hasWriteCalendar()
        updateNotificationPermission()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context, viewModel) {
        val clockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action in setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
                    viewModel.onClockChanged()
                }
            }
        }
        var registered = false
        fun register() {
            if (registered) return
            ContextCompat.registerReceiver(
                context,
                clockReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            registered = true
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> register()
                Lifecycle.Event.ON_STOP -> if (registered) {
                    context.unregisterReceiver(clockReceiver)
                    registered = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    val now = context.hasReadCalendar()
                    if (now != granted) {
                        if (now) viewModel.refresh()
                        granted = now
                    }
                    writable = context.hasWriteCalendar()
                    updateNotificationPermission()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (registered) context.unregisterReceiver(clockReceiver)
        }
    }

    CompositionLocalProvider(
        LocalFamilyHintBarStyle provides state.hintBarStyle.toFamily(),
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                ),
        ) {
            if (!granted) {
                PermissionScreen(
                    denied = asked,
                    onRequest = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CALENDAR,
                                Manifest.permission.WRITE_CALENDAR,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ),
                        )
                    },
                    onOpenSettings = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    },
                    onExit = { (context as? Activity)?.finish() },
                    controller = controller,
                )
            } else {
                CompositionLocalProvider(LocalCanWriteCalendar provides writable) {
                    CalendarShell(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarShell(
    navigator: Navigator,
    controller: AppController,
    viewModel: CalendarViewModel,
) {
    BackHandler(enabled = navigator.canGoBack) { navigator.pop() }

    val stateHolder = rememberSaveableStateHolder()
    DisposableEffect(navigator, stateHolder, viewModel) {
        navigator.onPop = { popped ->
            stateHolder.removeState(popped.saveKey())
            if (popped == Screen.Search) viewModel.clearSearch()
        }
        onDispose { navigator.onPop = null }
    }

    when (val screen = navigator.current) {
        Screen.Home -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            HomeRoute(viewModel = viewModel, navigator = navigator, controller = controller)
        }

        is Screen.Detail -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            DetailRoute(
                eventId = screen.eventId,
                instanceStartMillis = screen.instanceStartMillis,
                instanceEndMillis = screen.instanceEndMillis,
                viewModel = viewModel,
                navigator = navigator,
                controller = controller,
            )
        }

        is Screen.Edit -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            EditRoute(
                eventId = screen.eventId,
                initialDateEpochDay = screen.initialDateEpochDay,
                viewModel = viewModel,
                navigator = navigator,
                controller = controller,
            )
        }

        Screen.Search -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            SearchRoute(viewModel = viewModel, navigator = navigator, controller = controller)
        }

        Screen.Calendars -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            CalendarsRoute(viewModel = viewModel, controller = controller)
        }

        Screen.Settings -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            SettingsRoute(viewModel = viewModel, navigator = navigator, controller = controller)
        }

        is Screen.Actions -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            ActionsRoute(
                context = screen.context,
                eventId = screen.eventId,
                instanceStartMillis = screen.instanceStartMillis,
                instanceEndMillis = screen.instanceEndMillis,
                viewModel = viewModel,
                navigator = navigator,
                controller = controller,
            )
        }

        Screen.Licences -> stateHolder.SaveableStateProvider(screen.saveKey()) {
            LicencesScreen(controller = controller)
        }
    }
}

private fun Context.hasReadCalendar(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

internal fun Context.hasWriteCalendar(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED
