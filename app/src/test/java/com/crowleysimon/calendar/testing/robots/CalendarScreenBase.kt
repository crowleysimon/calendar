package com.crowleysimon.calendar.testing.robots

import android.view.KeyEvent

/** Screen facade with explicit defaults for Kotlin interface delegation. */
open class CalendarScreenRobot<I : ScreenInteractions>(
    protected val mechanics: I,
) : ScreenInteractions by mechanics {
    private val keys: CalendarKeyInput?
        get() = mechanics as? CalendarKeyInput

    fun pressKey(keyCode: Int) = activityKeys().pressKey(keyCode)
    fun pressKeyPair(keyCode: Int) = activityKeys().pressKeyPair(keyCode)
    fun holdKey(keyCode: Int, repeats: Int) = activityKeys().holdKey(keyCode, repeats)
    fun dispatchKeyStream(events: List<KeyEvent>) = activityKeys().dispatchKeyStream(events)
    fun pressBack() = activityKeys().pressBack()

    private fun activityKeys(): CalendarKeyInput = keys ?: error("Hardware input requires MainActivity")

    fun setContent(content: @androidx.compose.runtime.Composable () -> Unit) =
        mechanics.setContent(content = content)
    fun awaitText(text: String) = mechanics.awaitText(text)
    fun awaitText(text: String, substring: Boolean) = mechanics.awaitText(text, substring)
    fun awaitTextGone(text: String) = mechanics.awaitTextGone(text)
    fun awaitTextGone(text: String, substring: Boolean) = mechanics.awaitTextGone(text, substring)
    fun assertTextDisplayed(text: String) = mechanics.assertTextDisplayed(text)
    fun assertTextAbsent(text: String) = mechanics.assertTextAbsent(text)
    fun textExists(text: String) = mechanics.textExists(text)
    fun textCount(text: String) = mechanics.textCount(text)
    fun assertFieldFocused() = mechanics.assertFieldFocused(null)
    fun assertTextSelected(text: String) = mechanics.assertTextSelected(text)
    fun assertTextNotSelected(text: String) = mechanics.assertTextNotSelected(text)
    fun clickText(text: String) = mechanics.clickText(text)
    fun scrollToText(text: String) = mechanics.scrollToText(text)
    fun enterText(text: String) = mechanics.enterText(text)
    fun replaceText(text: String) = mechanics.replaceText(text)
    fun pressKeyOnField(key: androidx.compose.ui.input.key.Key) = mechanics.pressKeyOnField(key, null)
    fun pressKeyOnText(text: String, key: androidx.compose.ui.input.key.Key) =
        mechanics.pressKeyOnText(text, key, substring = false)
    fun awaitCombinedText(first: String, second: String) = mechanics.awaitCombinedText(first, second)
}
