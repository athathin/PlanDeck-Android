package com.athathin.plandeck.data

import java.time.LocalTime

/** A reminder of the user's own ("Custom…"): stored as minutes like the listed ones (the same as the PC's CustomRemind). */
object CustomRemind {
    /** The units a timed event's reminder can be given in, with their minutes. */
    val units = listOf("minutes" to 1, "hours" to 60, "days" to 1440, "weeks" to 10080)

    /** The longest reminder ahead of an event: a year. */
    const val MAX_MINUTES = 366 * 1440

    /** Minutes before a timed event in its biggest whole unit: 90 → (90, minutes), 120 → (2, hours). */
    fun split(minutes: Int): Pair<Int, Int> {
        for (u in units.indices.reversed()) if (u > 0 && minutes > 0 && minutes % units[u].second == 0) return minutes / units[u].second to u
        return maxOf(0, minutes) to 0
    }

    /** An all-day event's reminder: so many days before (0 = on the day) at a time. */
    fun allDay(daysBefore: Int, at: LocalTime): Int {
        val time = at.hour * 60 + at.minute
        return if (daysBefore <= 0) -time else daysBefore * 1440 - time
    }

    /** The other way round: -540 → (0, 09:00), 900 → (1, 09:00). */
    fun splitAllDay(minutes: Int): Pair<Int, LocalTime> {
        if (minutes <= 0) return 0 to LocalTime.MIDNIGHT.plusMinutes(minOf(-minutes, 1439).toLong())
        val days = (minutes + 1439) / 1440
        return days to LocalTime.MIDNIGHT.plusMinutes((days * 1440 - minutes).toLong())
    }
}
