package com.crowleysimon.calendar.testing.robots

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.core.view.WindowInsetsCompat
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Every Compose-test primitive belongs here, never in a test class. */
open class ComposeRobot<R : ComposeTestRule>(
    protected val composeRule: R,
) : TestRule, ScreenInteractions {
    final override fun apply(base: Statement, description: Description): Statement =
        composeRule.apply(base, description)

    override fun setContent(windowInsets: WindowInsetsCompat?, content: @Composable () -> Unit) {
        check(composeRule is ComposeContentTestRule) { "Isolated content requires createComposeRule" }
        composeRule.setContent {
            if (windowInsets == null) content() else DeviceConfigurationOverride(
                DeviceConfigurationOverride.OverriddenWindowInsets(windowInsets),
                content = content,
            )
        }
    }

    override fun waitForIdle() = composeRule.waitForIdle()
    override fun waitUntil(condition: () -> Boolean) = composeRule.waitUntil(condition = condition)
    override fun waitUntil(timeoutMillis: Long, condition: () -> Boolean) =
        composeRule.waitUntil(timeoutMillis = timeoutMillis, condition = condition)
    override fun <T> runOnIdle(action: () -> T): T = composeRule.runOnIdle(action)
    override fun <T> runOnUiThread(action: () -> T): T = composeRule.runOnUiThread(action)

    override fun awaitText(text: String, substring: Boolean, timeoutMillis: Long) {
        waitUntil(timeoutMillis) { textExists(text, substring) }
    }
    override fun awaitTextGone(text: String, substring: Boolean, timeoutMillis: Long) {
        waitUntil(timeoutMillis) { !textExists(text, substring) }
    }
    override fun assertTextDisplayed(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
    }
    override fun assertTextAbsent(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertDoesNotExist()
    }
    override fun textExists(text: String, substring: Boolean): Boolean =
        composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    override fun textCount(text: String, substring: Boolean): Int =
        composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().size
    override fun assertTagDisplayed(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }
    override fun assertTagFocused(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsFocused()
    }
    override fun assertTagAbsent(tag: String) {
        composeRule.onNodeWithTag(tag).assertDoesNotExist()
    }
    override fun assertTextSelected(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertIsSelected()
    }
    override fun assertTextNotSelected(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertIsNotSelected()
    }
    override fun assertTagSelected(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsSelected()
    }
    override fun assertTagNotSelected(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsNotSelected()
    }
    override fun clickText(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).performClick()
    }
    override fun clickTag(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
    }
    override fun scrollToText(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).performScrollTo()
    }
    override fun enterText(text: String, fieldIndex: Int?) {
        field(fieldIndex).performTextInput(text)
    }
    override fun replaceText(text: String, fieldIndex: Int?) {
        field(fieldIndex).performTextReplacement(text)
    }
    override fun assertFieldFocused(index: Int?) {
        field(index).assertIsFocused()
    }
    override fun pressKey(key: Key) {
        composeRule.onNode(isFocused()).performKeyInput { pressKey(key) }
    }
    override fun pressKeyOnTag(tag: String, key: Key) {
        composeRule.onNodeWithTag(tag).performKeyInput { pressKey(key) }
    }
    override fun pressKeyOnField(key: Key, fieldIndex: Int?) {
        field(fieldIndex).performKeyInput { pressKey(key) }
    }
    override fun pressKeyOnText(text: String, key: Key, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).performKeyInput { pressKey(key) }
    }
    override fun awaitCombinedText(first: String, second: String, timeoutMillis: Long) {
        waitUntil(timeoutMillis) {
            composeRule.onAllNodes(hasText(first) and hasText(second)).fetchSemanticsNodes().isNotEmpty()
        }
    }
    override fun tagBounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun field(index: Int?): SemanticsNodeInteraction = if (index == null) {
        composeRule.onNode(hasSetTextAction())
    } else {
        composeRule.onAllNodes(hasSetTextAction())[index]
    }
    override fun captureRootPixels(): PixelMap = composeRule.onRoot().captureToImage().toPixelMap()
}

/** The Compose owner used by isolated calendar screen and component tests. */
class ScreenTestHarness : ComposeRobot<ComposeContentTestRule>(createComposeRule())
