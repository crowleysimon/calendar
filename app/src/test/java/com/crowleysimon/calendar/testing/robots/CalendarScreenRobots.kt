package com.crowleysimon.calendar.testing.robots

import android.view.KeyEvent

class AgendaRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun showDay() = keys.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    fun showMonth() {
        keys.pressKey(KeyEvent.KEYCODE_DPAD_UP)
        keys.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    }
    fun selectEvent(text: String) = EventDetailRobot(keys).also { clickText(text, true) }
    fun openFirstEvent() = EventDetailRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_1) }
    fun openActions() = ActionsRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_STAR) }
    fun openActionsWithKeyPair() = ActionsRobot(keys).also { keys.pressKeyPair(KeyEvent.KEYCODE_STAR) }
    fun createEvent() = EventEditorRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_CALL) }
    fun createEventWithKeyPair() = EventEditorRobot(keys).also { keys.pressKeyPair(KeyEvent.KEYCODE_CALL) }
}

class EventDetailRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun assertLocation(text: String, substring: Boolean = false) = assertTextDisplayed(text, substring)
    fun assertReadOnly() = assertTextDisplayed("Read-only calendar", true)
    fun openEditor() = EventEditorRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_CALL) }
    fun openEditorWithKeyPair() = EventEditorRobot(keys).also { keys.pressKeyPair(KeyEvent.KEYCODE_CALL) }
    fun holdCall(repeats: Int) = keys.holdKey(KeyEvent.KEYCODE_CALL, repeats)
    fun openActions() = ActionsRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_STAR) }
    fun openActionsWithKeyPair() = ActionsRobot(keys).also { keys.pressKeyPair(KeyEvent.KEYCODE_STAR) }
}

class EventEditorRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun enterTitle(title: String) {
        enterText(title, 0)
        waitForIdle()
    }
    fun replaceTitle(title: String) {
        replaceText(title, 0)
        waitForIdle()
    }
    fun focusTitle() = keys.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
    fun focusNextRow() = keys.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
    fun focusNextRowWithKeyPair() = keys.pressKeyPair(KeyEvent.KEYCODE_DPAD_DOWN)
    fun save() = keys.pressKey(KeyEvent.KEYCODE_CALL)
    fun saveWithKeyPair() = keys.pressKeyPair(KeyEvent.KEYCODE_CALL)
    fun discardConfirmation() = DiscardDialogRobot(keys)
}

class SearchRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun type(query: String) = enterText(query)
    fun replace(query: String) = replaceText(query)
    fun erase() = clickText("Erase")
    fun selectResult(text: String) = EventDetailRobot(keys).also { clickText(text, true) }
    fun moveToResults() = keys.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
    fun openSelectedResult() = EventDetailRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_DPAD_CENTER) }
}

class ActionsRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun openSearch() = SearchRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_1) }
    fun openSearchWithClick() = SearchRobot(keys).also { clickText("Search", true) }
    fun openCalendars() = CalendarsRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_2) }
    fun openJumpPicker() = keys.pressKey(KeyEvent.KEYCODE_3)
    fun openSettings() = SettingsRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_4) }
    fun openSettingsWithClick() = SettingsRobot(keys).also { clickText("Settings", true) }
    fun openDeleteConfirmation() = clickText("Delete event", true)
    fun deleteConfirmation() = DeleteDialogRobot(keys)
}

class CalendarsRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun toggleVisibility(number: Int) = keys.pressKey(numberKey(number))
    fun toggleWithRightArrow() = keys.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    fun setDefault() = keys.holdKey(KeyEvent.KEYCODE_STAR, 3)
    fun awaitDefault(calendar: String) = awaitCombinedText(calendar, "Visible · Default")
    fun assertReadOnly() = assertTextDisplayed("Visible · Read-only")
}

class SettingsRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun cycleRight() = keys.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    fun cycleLeft() = keys.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
    fun moveToSetting(index: Int) = repeat(index) { keys.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    fun selectSetting(number: Int) = keys.pressKey(numberKey(number))
    fun openLicences() = LicencesRobot(keys).also { keys.pressKey(KeyEvent.KEYCODE_6) }
    fun openLicencesWithClick() = LicencesRobot(keys).also { clickText("Open-source licences", true) }
}

class LicencesRobot<I : CalendarKeyInput>(keys: I) : CalendarScreenRobot<I>(keys)
class PermissionRobot<I : CalendarKeyInput>(private val keys: I) : CalendarScreenRobot<I>(keys) {
    fun attemptCreation() = keys.pressKey(KeyEvent.KEYCODE_CALL)
    fun attemptActions() = keys.pressKey(KeyEvent.KEYCODE_STAR)
}

class HomeScreenRobot<I : ScreenInteractions>(keys: I) : CalendarScreenRobot<I>(keys) {
    fun pressMonthOk() = pressKeyOnTag("month-grid", androidx.compose.ui.input.key.Key.DirectionCenter)
    fun clickMonthHeader() = clickTag("month-header")
    fun pressMonthRight() =
        pressKeyOnTag("month-header", androidx.compose.ui.input.key.Key.DirectionRight)
}

class DiscardDialogRobot<I : ScreenInteractions>(keys: I) : CalendarScreenRobot<I>(keys) {
    fun assertVisible() = assertTextDisplayed("Discard changes?")
    fun cancel() { clickText("Cancel"); waitForIdle() }
    fun confirm() { clickText("Discard"); waitForIdle() }
}

class DeleteDialogRobot<I : ScreenInteractions>(keys: I) : CalendarScreenRobot<I>(keys) {
    fun assertVisible(recurring: Boolean) =
        assertTextDisplayed(if (recurring) "Delete entire recurring series?" else "Delete event?")
    fun cancel() { clickText("Cancel"); waitForIdle() }
    fun confirm() { clickText("Delete"); waitForIdle() }
}

private fun numberKey(number: Int) = KeyEvent.KEYCODE_0 + number
