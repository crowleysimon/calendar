package com.crowleysimon.calendar.testing.robots

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.PixelMap
import androidx.core.view.WindowInsetsCompat

/** The screen-facing vocabulary; implementation remains in [ComposeRobot]. */
interface ScreenInteractions {
    fun setContent(windowInsets: WindowInsetsCompat? = null, content: @Composable () -> Unit)
    fun waitForIdle()
    fun waitUntil(condition: () -> Boolean)
    fun waitUntil(timeoutMillis: Long, condition: () -> Boolean)
    fun <T> runOnIdle(action: () -> T): T
    fun <T> runOnUiThread(action: () -> T): T
    fun awaitText(text: String, substring: Boolean = true, timeoutMillis: Long = 5_000)
    fun awaitTextGone(text: String, substring: Boolean = true, timeoutMillis: Long = 5_000)
    fun assertTextDisplayed(text: String, substring: Boolean = false)
    fun assertTextAbsent(text: String, substring: Boolean = false)
    fun textExists(text: String, substring: Boolean = false): Boolean
    fun awaitCombinedText(first: String, second: String, timeoutMillis: Long = 5_000)
    fun textCount(text: String, substring: Boolean = false): Int
    fun assertTagDisplayed(tag: String)
    fun assertTagAbsent(tag: String)
    fun assertTagFocused(tag: String)
    fun assertFieldFocused(index: Int? = null)
    fun assertTextSelected(text: String, substring: Boolean = false)
    fun assertTextNotSelected(text: String, substring: Boolean = false)
    fun assertTagSelected(tag: String)
    fun assertTagNotSelected(tag: String)
    fun clickText(text: String, substring: Boolean = false)
    fun clickTag(tag: String)
    fun scrollToText(text: String, substring: Boolean = false)
    fun enterText(text: String, fieldIndex: Int? = null)
    fun replaceText(text: String, fieldIndex: Int? = null)
    fun pressKey(key: Key)
    fun pressKeyOnTag(tag: String, key: Key)
    fun pressKeyOnField(key: Key, fieldIndex: Int? = null)
    fun pressKeyOnText(text: String, key: Key, substring: Boolean = false)
    fun tagBounds(tag: String): androidx.compose.ui.geometry.Rect
    fun captureRootPixels(): PixelMap
}
