package com.crowleysimon.calendar

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.crowleysimon.calendar.reminders.OccurrenceKey
import com.crowleysimon.calendar.reminders.ReminderIntentExtras
import com.crowleysimon.calendar.ui.CalendarRoot
import com.crowleysimon.calendar.ui.LocalAppController
import com.crowleysimon.calendar.ui.components.literalDigitChar
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.calendar.ui.nav.HardwareKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import com.crowleysimon.calendar.ui.theme.CalendarTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var navigator: Navigator
    private val controller: AppController by lazy { AppController(navigator) }
    private lateinit var handledDeepLinks: MutableSet<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        navigator.restoreState(savedInstanceState)
        handledDeepLinks = savedInstanceState?.getStringArrayList(KEY_HANDLED_DEEP_LINKS)?.toMutableSet()
            ?: mutableSetOf()
        // State restoration does not imply that this notification was routed. The stable
        // occurrence identity distinguishes a pending deep link from configuration recreation.
        handleReminderIntent(intent)
        enableEdgeToEdge()
        setContent {
            CalendarTheme {
                CompositionLocalProvider(LocalAppController provides controller) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        CalendarRoot(navigator = navigator, controller = controller)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        navigator.saveState(outState)
        outState.putStringArrayList(KEY_HANDLED_DEEP_LINKS, ArrayList(handledDeepLinks))
    }

    private fun handleReminderIntent(intent: Intent?) {
        val eventId = intent?.getLongExtra(ReminderIntentExtras.EXTRA_EVENT_ID, -1L) ?: -1L
        if (eventId <= 0L) return
        val start = intent?.getLongExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, 0L) ?: 0L
        val end = intent?.getLongExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, 0L) ?: 0L
        val identity = intent?.getStringExtra(ReminderIntentExtras.EXTRA_OCCURRENCE)
            ?: OccurrenceKey(eventId, start, 0L).encoded
        if (!handledDeepLinks.add(identity)) return
        navigator.popToRoot()
        navigator.push(Screen.Detail(eventId = eventId, instanceStartMillis = start, instanceEndMillis = end))
    }

    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val digit = event.literalDigitChar()
        if (digit != null && controller.hasDigitHandler()) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) controller.handleDigit(digit)
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
            KeyEvent.KEYCODE_CALL -> {
                if (event.repeatCount == 0 && controller.hardwareShortcutsEnabled) controller.handleKey(HardwareKey.Call)
                return true
            }
            KeyEvent.KEYCODE_STAR -> {
                if (controller.hardwareShortcutsEnabled) {
                    if (event.repeatCount == 0) controller.handleKey(HardwareKey.Star)
                    return true
                }
            }
            KeyEvent.KEYCODE_POUND -> {
                if (controller.hardwareShortcutsEnabled) {
                    if (event.repeatCount == 0) controller.handleKey(HardwareKey.Pound)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object { const val KEY_HANDLED_DEEP_LINKS = "calendar.handled_deep_links" }
}
