package com.crowleysimon.calendar.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecurrenceRulesTest {
    @Test
    fun simpleRrulesRoundTrip() {
        assertEquals(RecurrenceOption.NONE, RecurrenceRules.fromRrule(null))
        assertEquals(RecurrenceOption.NONE, RecurrenceRules.fromRrule(""))
        assertEquals(RecurrenceOption.DAILY, RecurrenceRules.fromRrule("FREQ=DAILY"))
        assertEquals(RecurrenceOption.WEEKLY, RecurrenceRules.fromRrule("FREQ=WEEKLY"))
        assertEquals(RecurrenceOption.MONTHLY, RecurrenceRules.fromRrule("FREQ=MONTHLY"))
        assertEquals(RecurrenceOption.YEARLY, RecurrenceRules.fromRrule("FREQ=YEARLY"))

        assertNull(RecurrenceRules.toRrule(RecurrenceOption.NONE, null))
        assertEquals("FREQ=WEEKLY", RecurrenceRules.toRrule(RecurrenceOption.WEEKLY, null))
    }

    @Test
    fun complexRruleParsesAsCustomAndPreservesVerbatim() {
        val complex = "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE,FR"
        assertEquals(RecurrenceOption.CUSTOM, RecurrenceRules.fromRrule(complex))
        assertEquals(complex, RecurrenceRules.toRrule(RecurrenceOption.CUSTOM, complex))
        assertEquals("WEEKLY", RecurrenceRules.frequencyToken(complex))
    }
}
