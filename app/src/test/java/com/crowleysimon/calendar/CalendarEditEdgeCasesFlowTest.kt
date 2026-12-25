package com.crowleysimon.calendar

import android.view.KeyEvent
import com.crowleysimon.calendar.testing.AWAIT_TIMEOUT_MS
import com.crowleysimon.calendar.testing.CalendarTestFixtures
import com.crowleysimon.calendar.testing.FakeCalendarRepository
import com.crowleysimon.calendar.testing.FakeReminderScheduler
import com.crowleysimon.calendar.testing.awaitText
import com.crowleysimon.calendar.testing.awaitTextGone
import com.crowleysimon.calendar.testing.grantAllCalendarPermissionsRule
import com.crowleysimon.calendar.testing.pressBack
import com.crowleysimon.calendar.testing.pressKey
import com.crowleysimon.calendar.testing.robots.CalendarAppRobot
import com.crowleysimon.calendar.testing.robots.CalendarNavigatorRobot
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
    val robot = CalendarAppRobot()

    @Inject
    lateinit var repository: FakeCalendarRepository

    @Inject
    lateinit var reminderScheduler: FakeReminderScheduler

    @Inject
    lateinit var navigator: Navigator

    private val navigation by lazy { CalendarNavigatorRobot(navigator) }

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
        robot.awaitText("Dentist Checkup")
    }

    @Test
    fun focusingPrefilledFieldWithoutTypingDoesNotMarkDraftDirty() {
        // Open the seeded event's Detail screen, then Edit.
        robot.pressKey(KeyEvent.KEYCODE_1)
        robot.awaitText("Clinic A")
        navigation.assertDetail()
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("Edit event")
        navigation.assertEdit()

        // OK focuses the prefilled Title field and selects its text without typing.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        robot.waitForIdle()

        // Back must leave Edit without a discard dialog since the text did not change.
        robot.pressBack()
        robot.waitForIdle()
        navigation.assertDetail()
        assertTrue(!robot.editor.textExists("Discard changes?", substring = true))
    }

    @Test
    fun blankTitleValidationBlocksSaveThenRecoversOnceTitleEntered() {
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()

        // Leave title IME focus without typing, then press Call to attempt save.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_CALL)

        // Must stay on Edit and show the validation error.
        navigation.assertEdit()
        robot.awaitText("Enter a title to save")

        // Type a valid title, leave IME focus, and save.
        robot.editor.enterText(fieldIndex = 0, text ="Recovered Event")
        robot.waitForIdle()
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        robot.pressKey(KeyEvent.KEYCODE_CALL)

        robot.awaitText("Recovered Event")
        navigation.assertHome()
    }

    @Test
    fun backWithoutChangesClosesEditImmediatelyWithoutDialog() {
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()

        robot.pressBack()
        robot.awaitText("Dentist Checkup")
        navigation.assertHome()
    }

    @Test
    fun backWithUnsavedChangesShowsDiscardDialogAndCancelKeepsDraft() {
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")

        robot.editor.enterText(fieldIndex = 0, text ="Unsaved Draft")
        robot.waitForIdle()
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)

        // Back opens Discard confirmation dialog.
        robot.pressBack()
        robot.awaitText("Discard changes?")
        robot.editor.assertTextDisplayed("Your edits will not be saved.")

        // Cancel dismisses dialog and keeps draft on Edit screen.
        robot.editor.discardConfirmation().cancel()
        robot.awaitTextGone("Discard changes?")
        navigation.assertEdit()
        robot.editor.assertTextDisplayed("Unsaved Draft")

        // Back again and confirm Discard returns to Home without saving.
        robot.pressBack()
        robot.awaitText("Discard changes?")
        robot.editor.discardConfirmation().confirm()

        navigation.assertHome()
        robot.awaitText("Dentist Checkup")
        assertTrue(!robot.editor.textExists("Unsaved Draft", substring = true))
    }

    @Test
    fun callWithDiscardDialogOpenDoesNotSaveDraftAndKeepsDialog() {
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")
        navigation.assertEdit()

        robot.editor.enterText(fieldIndex = 0, text ="Unsaved Draft")
        robot.waitForIdle()
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)

        // Back opens the discard confirmation dialog.
        robot.pressBack()
        robot.awaitText("Discard changes?")

        // Call behind the modal must not fall through to the Edit Save action.
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.waitForIdle()

        assertTrue("Call behind discard dialog must not save", navigator.current is Screen.Edit)
        robot.editor.discardConfirmation().assertVisible()
        assertNull(
            "No event should be saved while discard dialog is open",
            runBlocking { repository.getEventDetail(100L, 0L, 0L) },
        )
    }

    @Test
    fun creatingAllDayRecurringEventWithSecondaryCalendarAndReminderViaKeypad() {
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("New event")

        // Type title, then Down moves focus to All-day row.
        robot.editor.enterText(fieldIndex = 0, text ="Annual Offsite")
        robot.waitForIdle()
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // All-day

        // Toggle All-day On via D-pad Right -> Start time / End time rows disappear.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("On")
        assertTrue(!robot.editor.textExists("Start time", substring = true))

        // Step down through Start date, End date, to Calendar; Right switches Personal -> Work.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Start date
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // End date
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Calendar
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Work")

        // Step down to Repeat; Right 4 times: None -> Daily -> Weekly -> Monthly -> Yearly.
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Repeat
        repeat(4) { robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
        robot.awaitText("Yearly")

        // Step down to Reminder; Right cycles to "Day of (09:00)".
        robot.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) // Reminder
        robot.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        robot.awaitText("Day of (09:00)")

        // Save via Call.
        robot.pressKey(KeyEvent.KEYCODE_CALL)
        robot.awaitText("Annual Offsite")
        navigation.assertHome()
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
        robot.pressKey(KeyEvent.KEYCODE_1)
        robot.awaitText("Clinic A")
        navigation.assertDetail()

        robot.pressKey(KeyEvent.KEYCODE_STAR)
        robot.awaitText("Delete event")
        navigation.assertActions()

        // Shortcut 2 opens Delete confirmation (non-recurring wording).
        robot.pressKey(KeyEvent.KEYCODE_2)
        robot.awaitText("Delete event?")
        robot.actions.deleteConfirmation().assertVisible(recurring = false)
        robot.editor.assertTextDisplayed("This removes the event from your calendar.")

        // Cancel keeps the event and stays on Actions.
        robot.actions.deleteConfirmation().cancel()
        robot.awaitTextGone("Delete event?")
        navigation.assertActions()
        assertNotNull(runBlocking { repository.getEventDetail(10L, 0L, 0L) })

        // Confirm Delete removes the event, reschedules reminders, and returns to Home.
        robot.pressKey(KeyEvent.KEYCODE_2)
        robot.awaitText("Delete event?")
        robot.actions.deleteConfirmation().clickText("Delete")
        robot.waitForIdle()

        navigation.assertHome()
        robot.awaitText("No upcoming events")
        assertNull(runBlocking { repository.getEventDetail(10L, 0L, 0L) })
        robot.waitUntil(AWAIT_TIMEOUT_MS) { reminderScheduler.rescheduleCount > 0 }
    }
}
