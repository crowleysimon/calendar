package com.crowleysimon.calendar.data

/** A distinguishable repository outcome; UI must keep dirty editor state on every failure. */
enum class CalendarWriteFailure {
    NOT_FOUND,
    DENIED,
    PROVIDER,
    PARTIAL_RECOVERED,
    PARTIAL_UNRECOVERED,
}

class CalendarWriteException(
    val failure: CalendarWriteFailure,
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
