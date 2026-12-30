package com.crowleysimon.calendar

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.awaitTextGone
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.testing.pressBack
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.ui.nav.Navigator
import com.crowleysimon.calendar.ui.nav.Screen
import dagger.hilt.android.testing.HiltAndroidRule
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
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantPermissionsRule = grantAllCalendarPermissionsRule()

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        hiltRule.inject()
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
        composeRule.awaitText("Dentist Checkup")
    }

    @Test
    fun focusingPrefilledFieldWithoutTypingDoesNotMarkDraftDirty() {
        // Open the seeded event's Detail screen, then Edit.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Clinic A")
        assertTrue(navigator.current is Screen.Detail)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("Edit event")
        assertTrue(navigator.current is Screen.Edit)

        // OK focuses the prefilled Title field and selects its text without typing.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitForIdle()

        // Back must leave Edit without a discard dialog since the text did not change.
        composeRule.pressBack()
        composeRule.waitForIdle()
        assertTrue(navigator.current is Screen.Detail)
        assertTrue(
            composeRule.onAllNodesWithText("Discard changes?", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun blankTitleValidationBlocksSaveThenRecoversOnceTitleEntered() {
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        // Leave title IME focus without typing, then press Call to attempt save.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)

        // Must stay on Edit and show the validation error.
        assertTrue(navigator.current is Screen.Edit)
        composeRule.awaitText("Enter a title to save")

        // Type a valid title, leave IME focus, and save.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Recovered Event")
        composeRule.waitForIdle()
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)

        composeRule.awaitText("Recovered Event")
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun backWithoutChangesClosesEditImmediatelyWithoutDialog() {
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        composeRule.pressBack()
        composeRule.awaitText("Dentist Checkup")
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun backWithUnsavedChangesShowsDiscardDialogAndCancelKeepsDraft() {
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Unsaved Draft")
        composeRule.waitForIdle()
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)

        // Back opens Discard confirmation dialog.
        composeRule.pressBack()
        composeRule.awaitText("Discard changes?")
        composeRule.onNodeWithText("Your edits will not be saved.").assertIsDisplayed()

        // Cancel dismisses dialog and keeps draft on Edit screen.
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.awaitTextGone("Discard changes?")
        assertTrue(navigator.current is Screen.Edit)
        composeRule.onNodeWithText("Unsaved Draft").assertIsDisplayed()

        // Back again and confirm Discard returns to Home without saving.
        composeRule.pressBack()
        composeRule.awaitText("Discard changes?")
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()

        assertEquals(Screen.Home, navigator.current)
        composeRule.awaitText("Dentist Checkup")
        assertTrue(
            composeRule.onAllNodesWithText("Unsaved Draft", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun callWithDiscardDialogOpenDoesNotSaveDraftAndKeepsDialog() {
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")
        assertTrue(navigator.current is Screen.Edit)

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Unsaved Draft")
        composeRule.waitForIdle()
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)

        // Back opens the discard confirmation dialog.
        composeRule.pressBack()
        composeRule.awaitText("Discard changes?")

        // Call behind the modal must not fall through to the Edit Save action.
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.waitForIdle()

        assertTrue("Call behind discard dialog must not save", navigator.current is Screen.Edit)
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertNull(
            "No event should be saved while discard dialog is open",
            runBlocking { repository.getEventDetail(100L, 0L, 0L) },
        )
    }

    @Test
    fun creatingAllDayRecurringEventWithSecondaryCalendarAndReminderViaKeypad() {
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("New event")

        // Type title, then Down moves focus to All-day row.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Annual Offsite")
        composeRule.waitForIdle()
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // All-day

        // Toggle All-day On via D-pad Right -> Start time / End time rows disappear.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("On")
        assertTrue(
            composeRule.onAllNodesWithText("Start time", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        // Step down through Start date, End date, to Calendar; Right switches Personal -> Work.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Start date
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // End date
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Calendar
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Work")

        // Step down to Repeat; Right 4 times: None -> Daily -> Weekly -> Monthly -> Yearly.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Repeat
        repeat(4) { composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
        composeRule.awaitText("Yearly")

        // Step down to Reminder; Right cycles to "Day of (09:00)".
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Reminder
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.awaitText("Day of (09:00)")

        // Save via Call.
        composeRule.pressKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitText("Annual Offsite")
        assertEquals(Screen.Home, navigator.current)
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }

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
        // Open Detail via OK, then Actions via *.
        composeRule.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Clinic A")
        assertTrue(navigator.current is Screen.Detail)

        composeRule.pressKey(KeyEvent.KEYCODE_STAR)
        composeRule.awaitText("Delete event")
        assertTrue(navigator.current is Screen.Actions)

        // Shortcut 2 opens Delete confirmation (non-recurring wording).
        composeRule.pressKey(KeyEvent.KEYCODE_2)
        composeRule.awaitText("Delete event?")
        composeRule.onNodeWithText("This removes the event from your calendar.").assertIsDisplayed()

        // Cancel keeps the event and stays on Actions.
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.awaitTextGone("Delete event?")
        assertTrue(navigator.current is Screen.Actions)
        assertNotNull(runBlocking { repository.getEventDetail(10L, 0L, 0L) })

        // Confirm Delete removes the event, reschedules reminders, and returns to Home.
        composeRule.pressKey(KeyEvent.KEYCODE_2)
        composeRule.awaitText("Delete event?")
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()

        assertEquals(Screen.Home, navigator.current)
        composeRule.awaitText("No upcoming events")
        assertNull(runBlocking { repository.getEventDetail(10L, 0L, 0L) })
        composeRule.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }
}
