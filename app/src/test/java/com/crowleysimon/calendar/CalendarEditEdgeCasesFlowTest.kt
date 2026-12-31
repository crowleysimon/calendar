package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.robots.CalendarFlowHarness
import com.crowleysimon.calendar.testing.robots.CalendarPermissions
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class CalendarEditEdgeCasesFlowTest {

    @get:Rule(order = 0)
    val rule = CalendarFlowHarness(this, CalendarPermissions.ALL)

    val robot = rule.robot

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val personal = CalendarTestFixtures.personalCalendar(id = 1L, isPrimary = true)
    private val work = CalendarTestFixtures.workCalendar(id = 2L)

    @Before
    fun setUp() {
        rule.hilt.inject()
        reminderScheduler.reset()
        repository.seed(
            calendars = listOf(personal, work),
            events = listOf(
                CalendarTestFixtures.timedEvent(
                    eventId = 10L,
                    calendar = personal,
                    title = "Dentist Checkup",
                    location = "Clinic A",
                    rrule = null,
                ),
            ),
        )
        robot.awaitText("Dentist Checkup")
    }

    @Test
    fun focusingPrefilledFieldWithoutTypingDoesNotMarkDraftDirty() {
        // Open the seeded event's Detail screen, then Edit.
        val detail = robot.home.openFirstEvent()
        robot.awaitText("Clinic A")
        assertTrue(navigator.current is Screen.Detail)
        val editor = detail.openEditor()
        robot.awaitText("Edit event")
        assertTrue(navigator.current is Screen.Edit)

        // OK focuses the prefilled Title field and selects its text without typing.
        editor.focusTitle()
        robot.waitForIdle()

        // Back must leave Edit without a discard dialog since the text did not change.
        robot.pressBack()
        robot.waitForIdle()
        assertTrue(navigator.current is Screen.Detail)
        assertTrue(
            robot.composeRule.onAllNodesWithText("Discard changes?", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun blankTitleValidationBlocksSaveThenRecoversOnceTitleEntered() {
        val editor = robot.home.createEvent()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        // Leave title IME focus without typing, then press Call to attempt save.
        editor.focusNextRow()
        editor.save()

        // Must stay on Edit and show the validation error.
        assertTrue(navigator.current is Screen.Edit)
        robot.awaitText("Enter a title to save")

        // Type a valid title, leave IME focus, and save.
        editor.enterTitle("Recovered Event")
        editor.focusNextRow()
        editor.save()

        robot.awaitText("Recovered Event")
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun backWithoutChangesClosesEditImmediatelyWithoutDialog() {
        robot.home.createEvent()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        robot.pressBack()
        robot.awaitText("Dentist Checkup")
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun backWithUnsavedChangesShowsDiscardDialogAndCancelKeepsDraft() {
        val editor = robot.home.createEvent()
        robot.awaitText("New event")

        editor.enterTitle("Unsaved Draft")
        editor.focusNextRow()

        // Back opens Discard confirmation dialog.
        robot.pressBack()
        robot.awaitText("Discard changes?")
        robot.composeRule.onNodeWithText("Your edits will not be saved.").assertIsDisplayed()

        // Cancel dismisses dialog and keeps draft on Edit screen.
        editor.discardConfirmation().cancel()
        robot.awaitTextGone("Discard changes?")
        assertTrue(navigator.current is Screen.Edit)
        robot.composeRule.onNodeWithText("Unsaved Draft").assertIsDisplayed()

        // Back again and confirm Discard returns to Home without saving.
        robot.pressBack()
        robot.awaitText("Discard changes?")
        editor.discardConfirmation().confirm()

        assertEquals(Screen.Home, navigator.current)
        robot.awaitText("Dentist Checkup")
        assertTrue(
            robot.composeRule.onAllNodesWithText("Unsaved Draft", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun callWithDiscardDialogOpenDoesNotSaveDraftAndKeepsDialog() {
        val editor = robot.home.createEvent()
        robot.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        editor.enterTitle("Unsaved Draft")
        editor.focusNextRow()

        // Back opens the discard confirmation dialog.
        robot.pressBack()
        robot.awaitText("Discard changes?")

        // Call behind the modal must not fall through to the Edit Save action.
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.waitForIdle()

        assertTrue("Call behind discard dialog must not save", navigator.current is Screen.Edit)
        editor.discardConfirmation().assertVisible()
        assertNull(
            "No event should be saved while discard dialog is open",
            runBlocking { repository.getEventDetail(100L, 0L, 0L) },
        )
    }

    @Test
    fun creatingAllDayRecurringEventWithSecondaryCalendarAndReminderViaKeypad() {
        val editor = robot.home.createEvent()
        robot.awaitText("New event")

        // Type title, then Down moves focus to All-day row.
        editor.enterTitle("Annual Offsite")
        editor.focusNextRow() // All-day

        // Toggle All-day On via D-pad Right -> Start time / End time rows disappear.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("On")
        assertTrue(
            robot.composeRule.onAllNodesWithText("Start time", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        // Step down through Start date, End date, to Calendar; Right switches Personal -> Work.
        editor.focusNextRow() // Start date
        editor.focusNextRow() // End date
        editor.focusNextRow() // Calendar
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Work")

        // Step down to Repeat; Right 4 times: None -> Daily -> Weekly -> Monthly -> Yearly.
        editor.focusNextRow() // Repeat
        repeat(4) { robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
        robot.awaitText("Yearly")

        // Step down to Reminder; Right cycles to "Day of (09:00)".
        editor.focusNextRow() // Reminder
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Day of (09:00)")

        // Save via Call.
        editor.save()
        robot.awaitText("Annual Offsite")
        assertEquals(Screen.Home, navigator.current)
        robot.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }

        // Verify persisted fields in FakeCalendarRepository (created IDs start at 100L).
        val saved = runBlocking { repository.getEventDetail(100L, 0L, 0L) }
        assertNotNull("Created event must be persisted", saved)
        assertEquals("Annual Offsite", saved!!.title)
        assertTrue("Event must be all-day", saved.allDay)
        assertEquals(work.id, saved.calendarId)
        assertEquals("FREQ=YEARLY", saved.rrule)
        assertEquals(listOf(0), saved.reminders.map { it.minutesBefore })
    }

    @Test
    fun deletingNonRecurringEventSupportsCancelAndConfirm() {
        // Open Detail via shortcut 1, then Actions via *.
        val detail = robot.home.openFirstEvent()
        robot.awaitText("Clinic A")
        assertTrue(navigator.current is Screen.Detail)

        detail.openActions()
        robot.awaitText("Delete event")
        assertTrue(navigator.current is Screen.Actions)

        // Shortcut 2 opens Delete confirmation (non-recurring wording).
        robot.pressKey(KeyEvent.KEYCODE_2)
        robot.awaitText("Delete event?")
        robot.actions.deleteConfirmation().assertVisible(recurring = false)
        robot.composeRule.onNodeWithText("This removes the event from your calendar.").assertIsDisplayed()

        // Cancel keeps the event and stays on Actions.
        robot.actions.deleteConfirmation().cancel()
        robot.awaitTextGone("Delete event?")
        assertTrue(navigator.current is Screen.Actions)
        assertNotNull(runBlocking { repository.getEventDetail(10L, 0L, 0L) })

        // Confirm Delete removes the event, reschedules reminders, and returns to Home.
        robot.pressKey(KeyEvent.KEYCODE_2)
        robot.awaitText("Delete event?")
        robot.actions.deleteConfirmation().confirm()
        robot.waitForIdle()

        assertEquals(Screen.Home, navigator.current)
        robot.awaitText("No upcoming events")
        assertNull(runBlocking { repository.getEventDetail(10L, 0L, 0L) })
        robot.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }
}
