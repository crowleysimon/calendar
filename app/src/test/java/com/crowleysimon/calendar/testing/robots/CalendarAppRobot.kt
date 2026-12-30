package com.crowleysimon.calendar.testing.robots

import android.Manifest
import android.app.Application
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.calendar.MainActivity
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.awaitText as ruleAwaitText
import com.crowleysimon.calendar.testing.awaitTextGone as ruleAwaitTextGone
import com.crowleysimon.calendar.testing.dispatchKeyStream
import com.crowleysimon.calendar.testing.held
import com.crowleysimon.calendar.testing.pressBack as rulePressBack
import dagger.hilt.android.testing.HiltAndroidRule
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows

typealias CalendarActivityRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** Owns the real MainActivity, lifecycle, hardware key dispatch, and screen robots. */
class CalendarAppRobot : TestRule {
    val composeRule: CalendarActivityRule = createAndroidComposeRule<MainActivity>()

    val home = AgendaRobot(this)
    val detail = EventDetailRobot(this)
    val actions = ActionsRobot(this)
    val editor = EventEditorRobot(this)
    val search = SearchRobot(this)
    val calendars = CalendarsRobot(this)
    val settings = SettingsRobot(this)

    val activity: MainActivity get() = composeRule.activity

    override fun apply(base: Statement, description: Description): Statement =
        composeRule.apply(base, description)

    fun recreateActivity() = composeRule.activityRule.scenario.recreate()

    fun waitForIdle() = composeRule.waitForIdle()

    fun waitUntil(timeoutMillis: Long = AWAIT_TIMEOUT_MS, condition: () -> Boolean) =
        composeRule.waitUntil(timeoutMillis = timeoutMillis, condition = condition)

    fun awaitText(text: String, substring: Boolean = true, timeoutMillis: Long = AWAIT_TIMEOUT_MS) =
        composeRule.ruleAwaitText(text, substring = substring, timeoutMs = timeoutMillis)

    fun awaitTextGone(text: String, substring: Boolean = true, timeoutMillis: Long = AWAIT_TIMEOUT_MS) =
        composeRule.ruleAwaitTextGone(text, substring = substring, timeoutMs = timeoutMillis)

    /** Dispatches a single key DOWN/UP pair via ActivityScenario with an idle boundary per event. */
    fun pressKey(keyCode: Int) = composeRule.dispatchKeyStream(held(keyCode, repeats = 0))

    /** Dispatches a held-key stream via ActivityScenario with an idle boundary per event. */
    fun holdKey(keyCode: Int, repeats: Int) = composeRule.dispatchKeyStream(held(keyCode, repeats = repeats))

    /** Legacy per-flow dispatch: each event is sent on the Compose UI thread. */
    fun holdKeyOnUiThread(keyCode: Int, repeats: Int) {
        held(keyCode, repeats).forEach { event ->
            composeRule.runOnUiThread { activity.dispatchKeyEvent(event) }
            waitForIdle()
        }
    }

    /** Legacy edit/tabs helper: sends DOWN and UP in a single UI thread block. */
    fun pressKeyPair(keyCode: Int) {
        composeRule.runOnUiThread {
            activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0))
            activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0))
        }
        waitForIdle()
    }

    fun pressBack() = composeRule.rulePressBack()

    fun backOnUiThread() {
        composeRule.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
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
                Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
                    .grantPermissions(*permissionSet.toTypedArray())
            }
        }
    }

    override fun apply(base: Statement, description: Description): Statement =
        hilt.apply(permissionsRule.apply(robot.apply(base, description), description), description)
}
