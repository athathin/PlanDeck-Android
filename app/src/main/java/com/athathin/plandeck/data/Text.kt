package com.athathin.plandeck.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The wording of days and times (English, like the PC app; the clock follows the phone's 24-hour setting). */
object Text {
    @Volatile
    var use24Hour: Boolean = true

    private val en = Locale.ENGLISH
    private val dayMonth = DateTimeFormatter.ofPattern("EEE d MMM", en)
    private val dayMonthYearF = DateTimeFormatter.ofPattern("d MMM yyyy", en)
    private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", en)
    private val h24 = DateTimeFormatter.ofPattern("HH:mm", en)
    private val h12 = DateTimeFormatter.ofPattern("h:mm a", en)

    fun time(t: LocalTime): String = if (use24Hour) h24.format(t) else h12.format(t).replace(":00 ", " ").lowercase(en)
    fun time(t: LocalDateTime): String = time(t.toLocalTime())

    /** "Today", "Tomorrow", "Yesterday", "Saturday" (this week), else "Sat 19 Dec" (with the year when it isn't this one). */
    fun day(d: LocalDate, today: LocalDate = LocalDate.now()): String = when {
        d == today -> "Today"
        d == today.plusDays(1) -> "Tomorrow"
        d == today.minusDays(1) -> "Yesterday"
        d > today && d < today.plusDays(7) -> weekdayLong(d.dayOfWeek)
        d.year != today.year -> dayMonth.format(d) + " " + d.year
        else -> dayMonth.format(d)
    }

    fun longDay(d: LocalDate): String = longDay.format(d)
    fun dayMonthYear(d: LocalDate): String = dayMonthYearF.format(d)
    fun weekdayShort(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, en)
    fun weekdayLong(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, en)
    fun month(m: YearMonth): String = m.month.getDisplayName(TextStyle.FULL, en) + if (m.year != LocalDate.now().year) " ${m.year}" else ""

    /** "09:00 – 10:30", or "All day". */
    fun span(o: Occurrence): String = if (o.allDay) {
        val days = Duration.between(o.start, o.end).toDays()
        if (days > 1) "All day · $days days" else "All day"
    } else if (o.end > o.start) {
        if (o.end.toLocalDate() == o.start.toLocalDate()) "${time(o.start)} – ${time(o.end)}" else "${time(o.start)} – ${day(o.end.toLocalDate())} ${time(o.end)}"
    } else time(o.start)

    /** "in 25 min", "in 2 h 10 min". */
    fun until(span: Duration): String {
        val minutes = maxOf(1L, (span.seconds + 59) / 60)
        if (minutes < 60) return "$minutes min"
        val h = minutes / 60
        val m = minutes % 60
        return if (h >= 24) "${(h + 12) / 24} days" else if (m == 0L) "$h h" else "$h h $m min"
    }

    /** The reminder setting of an event, in words. */
    fun remind(minutes: Int?, allDay: Boolean): String = when {
        minutes == null -> "No reminder"
        allDay && minutes <= 0 -> "On the day at " + time(LocalTime.MIDNIGHT.plusMinutes((-minutes).toLong()))
        allDay -> CustomRemind.splitAllDay(minutes).let { (days, at) -> (if (days == 1) "The day before at " else "$days days before at ") + time(at) }
        minutes == 0 -> "At the start"
        minutes % 10080 == 0 -> (minutes / 10080).let { if (it == 1) "1 week before" else "$it weeks before" }
        minutes % 1440 == 0 -> (minutes / 1440).let { if (it == 1) "1 day before" else "$it days before" }
        minutes % 60 == 0 -> (minutes / 60).let { if (it == 1) "1 hour before" else "$it hours before" }
        else -> "$minutes minutes before"
    }
}
