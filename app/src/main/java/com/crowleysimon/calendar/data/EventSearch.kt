package com.crowleysimon.calendar.data

import java.util.Locale

object EventSearch {
    fun filter(instances: List<EventInstance>, query: String): List<EventInstance> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return emptyList()
        return instances.filter { event ->
            event.title.lowercase(Locale.ROOT).contains(needle) ||
                event.location.lowercase(Locale.ROOT).contains(needle) ||
                event.description.lowercase(Locale.ROOT).contains(needle)
        }.sortedWith(
            compareBy<EventInstance>(
                { it.startMillis },
                { it.title.lowercase(Locale.ROOT) },
                { it.eventId },
            ),
        )
    }
}
