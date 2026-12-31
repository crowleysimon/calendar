package com.crowleysimon.calendar.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement

class AgendaRobot(private val app: CalendarAppRobot) {
    fun showDay() = app.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    fun showMonth() {
        app.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        app.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    }
    fun selectEvent(title: String): EventDetailRobot = EventDetailRobot(app).also {
        app.composeRule.onNodeWithText(title, substring = true).performClick()
    }
    fun openFirstEvent(): EventDetailRobot = EventDetailRobot(app).also { app.pressKey(KeyEvent.KEYCODE_DPAD_CENTER) }
    fun openActions(): ActionsRobot = ActionsRobot(app).also { app.pressKey(KeyEvent.KEYCODE_STAR) }
    fun openActionsWithKeyPair(): ActionsRobot = ActionsRobot(app).also { app.pressKeyPair(KeyEvent.KEYCODE_STAR) }
    fun createEvent(): EventEditorRobot = EventEditorRobot(app).also { app.pressKey(KeyEvent.KEYCODE_CALL) }
    fun createEventWithKeyPair(): EventEditorRobot = EventEditorRobot(app).also { app.pressKeyPair(KeyEvent.KEYCODE_CALL) }
    fun assertEventDisplayed(title: String) =
        app.composeRule.onNodeWithText(title, substring = true).assertIsDisplayed()
    fun assertEventAbsent(title: String) =
        app.composeRule.onNodeWithText(title, substring = true).assertDoesNotExist()
    fun assertCreateHintHidden() {
        app.composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        app.composeRule.onNodeWithText("New").assertDoesNotExist()
    }
}

class EventDetailRobot(private val app: CalendarAppRobot) {
    fun assertLocation(text: String, substring: Boolean = false) =
        app.composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
    fun assertReadOnly() =
        app.composeRule.onNodeWithText("Read-only calendar", substring = true).assertIsDisplayed()
    fun openEditor(): EventEditorRobot = EventEditorRobot(app).also { app.pressKey(KeyEvent.KEYCODE_CALL) }
    fun openEditorWithKeyPair(): EventEditorRobot = EventEditorRobot(app).also { app.pressKeyPair(KeyEvent.KEYCODE_CALL) }
    fun openActions(): ActionsRobot = ActionsRobot(app).also { app.pressKey(KeyEvent.KEYCODE_STAR) }
    fun openActionsWithKeyPair(): ActionsRobot = ActionsRobot(app).also { app.pressKeyPair(KeyEvent.KEYCODE_STAR) }
}

class EventEditorRobot(private val app: CalendarAppRobot) {
    fun enterTitle(title: String) {
        app.composeRule.onAllNodes(hasSetTextAction())[0].performTextInput(title)
        app.waitForIdle()
    }
    fun replaceTitle(title: String) {
        app.composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement(title)
        app.waitForIdle()
    }
    fun focusTitle() = app.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
    fun focusNextRow() = app.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
    fun focusNextRowWithKeyPair() = app.pressKeyPair(KeyEvent.KEYCODE_DPAD_DOWN)
    fun save() = app.pressKey(KeyEvent.KEYCODE_CALL)
    fun saveWithKeyPair() = app.pressKeyPair(KeyEvent.KEYCODE_CALL)
    fun openAndCancelStartDatePicker() {
        app.composeRule.onNodeWithText("Start date", substring = true).performClick()
        app.waitForIdle()
        app.composeRule.onNodeWithText("Cancel", substring = true).performClick()
        app.waitForIdle()
    }
    fun discardConfirmation(): DiscardDialogRobot = DiscardDialogRobot(app)
}

class SearchRobot(private val app: CalendarAppRobot) {
    fun type(query: String) {
        app.composeRule.onNode(hasSetTextAction()).performTextInput(query)
    }
    fun replace(query: String) {
        app.composeRule.onNode(hasSetTextAction()).performTextReplacement(query)
    }
    fun selectResult(text: String): EventDetailRobot = EventDetailRobot(app).also {
        app.composeRule.onNodeWithText(text, substring = true).performClick()
    }
    fun moveToResults() = app.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
    fun openSelectedResult(): EventDetailRobot = EventDetailRobot(app).also {
        app.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
    }
}

class ActionsRobot(private val app: CalendarAppRobot) {
    fun openSearch(): SearchRobot = SearchRobot(app).also { app.pressKey(KeyEvent.KEYCODE_1) }
    fun openSearchWithClick(): SearchRobot = SearchRobot(app).also {
        app.composeRule.onNodeWithText("Search", substring = true).performClick()
    }
    fun openCalendars(): CalendarsRobot = CalendarsRobot(app).also { app.pressKey(KeyEvent.KEYCODE_2) }
    fun openJumpPicker() = app.pressKey(KeyEvent.KEYCODE_3)
    fun openSettings(): SettingsRobot = SettingsRobot(app).also { app.pressKey(KeyEvent.KEYCODE_4) }
    fun openSettingsWithClick(): SettingsRobot = SettingsRobot(app).also {
        app.composeRule.onNodeWithText("Settings", substring = true).performClick()
    }
    fun openDeleteConfirmation(): DeleteDialogRobot = DeleteDialogRobot(app).also {
        app.composeRule.onNodeWithText("Delete event", substring = true).performClick()
    }
    fun deleteConfirmation(): DeleteDialogRobot = DeleteDialogRobot(app)
}

class CalendarsRobot(private val app: CalendarAppRobot) {
    fun toggleVisibility(number: Int) = app.pressKey(KeyEvent.KEYCODE_0 + number)
    fun setDefault() = app.holdKey(KeyEvent.KEYCODE_STAR, 3)
    fun awaitDefault(calendar: String) = app.waitUntil {
        app.composeRule.onAllNodes(hasText(calendar) and hasText("Visible · Default"))
            .fetchSemanticsNodes().isNotEmpty()
    }
    fun assertReadOnly() = app.composeRule.onNodeWithText("Visible · Read-only").assertIsDisplayed()
}

class SettingsRobot(private val app: CalendarAppRobot) {
    fun cycleRight() = app.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    fun cycleLeft() = app.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
    fun moveToSetting(index: Int) = repeat(index) { app.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    fun selectSetting(number: Int) = app.pressKey(KeyEvent.KEYCODE_0 + number)
    fun openLicences() = app.pressKey(KeyEvent.KEYCODE_6)
    fun openLicencesWithClick() = app.composeRule.onNodeWithText("Open-source licences", substring = true).performClick()
}

class DiscardDialogRobot(private val app: CalendarAppRobot) {
    fun assertVisible() = app.composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
    fun cancel() {
        app.composeRule.onNodeWithText("Cancel").performClick()
        app.waitForIdle()
    }
    fun confirm() {
        app.composeRule.onNodeWithText("Discard").performClick()
        app.waitForIdle()
    }
}

class DeleteDialogRobot(private val app: CalendarAppRobot) {
    fun assertVisible(recurring: Boolean) = app.composeRule
        .onNodeWithText(if (recurring) "Delete entire recurring series?" else "Delete event?")
        .assertIsDisplayed()
    fun cancel() {
        app.composeRule.onNodeWithText("Cancel").performClick()
        app.waitForIdle()
    }
    fun confirm() {
        app.composeRule.onNodeWithText("Delete").performClick()
        app.waitForIdle()
    }
}
