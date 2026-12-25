package com.crowleysimon.calendar.testing.robots

import android.Manifest
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.calendar.MainActivity
import com.crowleysimon.calendar.data.EventDetail
import com.crowleysimon.calendar.reminders.ReminderIntentExtras
import dagger.hilt.android.testing.HiltAndroidRule
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows

typealias CalendarActivityRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

interface CalendarKeyInput : ScreenInteractions {
    fun pressKey(keyCode: Int)
    fun pressKeyPair(keyCode: Int)
    fun holdKey(keyCode: Int, repeats: Int)
    fun dispatchKeyStream(events: List<KeyEvent>)
    fun pressBack()
}

/** Owns the real activity, lifecycle, hardware shortcuts and hardware intents. */
class CalendarAppRobot : ComposeRobot<CalendarActivityRule>(createAndroidComposeRule<MainActivity>()),
    CalendarKeyInput {
    val home = AgendaRobot(this)
    val detail = EventDetailRobot(this)
    val actions = ActionsRobot(this)
    val editor = EventEditorRobot(this)
    val search = SearchRobot(this)
    val calendars = CalendarsRobot(this)
    val settings = SettingsRobot(this)
    val licences = LicencesRobot(this)
    val permission = PermissionRobot(this)

    val activity: MainActivity get() = composeRule.activity

    fun onActivity(action: (MainActivity) -> Unit) = composeRule.activityRule.scenario.onActivity(action)
    fun recreateActivity() = composeRule.activityRule.scenario.recreate()
    fun backOnUiThread() {
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    val input = StartedIntentRobot(this)

    /** Calendar's shared helper: scenario dispatch and an idle boundary per event. */
    override fun dispatchKeyStream(events: List<KeyEvent>) = events.forEach { event ->
        onActivity { it.dispatchKeyEvent(event) }
        waitForIdle()
    }
    override fun pressKey(keyCode: Int) = dispatchKeyStream(keyEvents(keyCode, repeats = 0))
    /** Legacy per-calendar-flow dispatch: each event is sent on the Compose UI thread. */
    fun holdKeyOnUiThread(keyCode: Int, repeats: Int) {
        keyEvents(keyCode, repeats).forEach { event ->
            runOnUiThread { activity.dispatchKeyEvent(event) }
            waitForIdle()
        }
    }

    override fun holdKey(keyCode: Int, repeats: Int) =
        dispatchKeyStream(keyEvents(keyCode, repeats = repeats))
    /** The older edit-flow helper sends both calls in one UI thread block. */
    override fun pressKeyPair(keyCode: Int) {
        runOnUiThread {
            activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0))
            activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0))
        }
        waitForIdle()
    }
    override fun pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    private fun keyEvents(keyCode: Int, repeats: Int) = buildList {
        repeat(repeats + 1) { index ->
            add(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, index))
        }
        add(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0))
    }
}

/** Keeps the reminder entry intent and externally-launched activity out of the test. */
class ReminderDeepLinkRobot :
    ComposeRobot<androidx.compose.ui.test.junit4.ComposeTestRule>(createEmptyComposeRule()), CalendarKeyInput {
    private var scenario: ActivityScenario<MainActivity>? = null
    fun launchReminder(
        event: EventDetail,
        actions: (EventDetailRobot<ReminderDeepLinkRobot>) -> Unit,
    ) = launchIntent(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).apply {
        putExtra(ReminderIntentExtras.EXTRA_EVENT_ID, event.eventId)
        putExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, event.instanceStartMillis)
        putExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, event.instanceEndMillis)
    }, actions)

    fun launchMissingReminder(
        eventId: Long,
        actions: (EventDetailRobot<ReminderDeepLinkRobot>) -> Unit,
    ) = launchIntent(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).apply {
        putExtra(ReminderIntentExtras.EXTRA_EVENT_ID, eventId)
        putExtra(ReminderIntentExtras.EXTRA_INSTANCE_START, 0L)
        putExtra(ReminderIntentExtras.EXTRA_INSTANCE_END, 0L)
    }, actions)

    private fun launchIntent(
        intent: Intent,
        actions: (EventDetailRobot<ReminderDeepLinkRobot>) -> Unit,
    ) {
        ActivityScenario.launch<MainActivity>(intent).use { launched ->
            scenario = launched
            actions(EventDetailRobot(this))
        }
    }

    override fun pressKey(keyCode: Int) = error("This deep link scenario sends Back only")
    override fun pressKeyPair(keyCode: Int) = error("This deep link scenario sends Back only")
    override fun holdKey(keyCode: Int, repeats: Int) = error("This deep link scenario sends Back only")
    override fun dispatchKeyStream(events: List<KeyEvent>) = error("Deep link scenario keys are explicit")
    override fun pressBack() {
        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }
}

enum class CalendarPermissions { ALL, READ_ONLY, DENIED }

/** Preserves Hilt before permissions before activity for all full-screen flows. */
class CalendarFlowHarness(test: Any, permissions: CalendarPermissions) : TestRule {
    val hilt = HiltAndroidRule(test)
    val robot = CalendarAppRobot()

    private val permissionsRule = object : ExternalResource() {
        override fun before() {
            val permissionSet = when (permissions) {
                CalendarPermissions.ALL -> listOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
                CalendarPermissions.READ_ONLY -> listOf(Manifest.permission.READ_CALENDAR)
                CalendarPermissions.DENIED -> emptyList()
            }
            if (permissionSet.isNotEmpty()) {
                Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
                    .grantPermissions(*permissionSet.toTypedArray())
            }
        }
    }

    override fun apply(base: Statement, description: Description): Statement =
        hilt.apply(permissionsRule.apply(robot.apply(base, description), description), description)
}
