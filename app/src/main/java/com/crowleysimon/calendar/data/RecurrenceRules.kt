package com.crowleysimon.calendar.data

object RecurrenceRules {
    fun fromRrule(rrule: String?): RecurrenceOption {
        val trimmed = rrule?.trim()?.uppercase().orEmpty()
        if (trimmed.isEmpty()) return RecurrenceOption.NONE
        val parts = trimmed.split(';').filter { it.isNotBlank() }
        if (parts.size == 1) {
            return when (parts.first()) {
                "FREQ=DAILY" -> RecurrenceOption.DAILY
                "FREQ=WEEKLY" -> RecurrenceOption.WEEKLY
                "FREQ=MONTHLY" -> RecurrenceOption.MONTHLY
                "FREQ=YEARLY" -> RecurrenceOption.YEARLY
                else -> RecurrenceOption.CUSTOM
            }
        }
        return RecurrenceOption.CUSTOM
    }

    /**
     * Converts a chosen [RecurrenceOption] back into an RFC 5545 RRULE string.
     * When [option] is [RecurrenceOption.CUSTOM], [existingRawRrule] is
     * preserved verbatim so complex synced rules are never clobbered on edit.
     */
    fun toRrule(option: RecurrenceOption, existingRawRrule: String?): String? = when (option) {
        RecurrenceOption.NONE -> null
        RecurrenceOption.DAILY -> "FREQ=DAILY"
        RecurrenceOption.WEEKLY -> "FREQ=WEEKLY"
        RecurrenceOption.MONTHLY -> "FREQ=MONTHLY"
        RecurrenceOption.YEARLY -> "FREQ=YEARLY"
        RecurrenceOption.CUSTOM -> existingRawRrule?.takeIf { it.isNotBlank() }
    }

    /** Extracts the primary FREQ token for human-readable summaries. */
    fun frequencyToken(rrule: String?): String? {
        val trimmed = rrule?.trim()?.uppercase().orEmpty()
        if (trimmed.isEmpty()) return null
        return trimmed.split(';')
            .firstOrNull { it.startsWith("FREQ=") }
            ?.substringAfter("FREQ=")
    }
}
