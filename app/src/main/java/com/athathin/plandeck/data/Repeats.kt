package com.athathin.plandeck.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** When repeating events and tasks happen: the same rules as PlanDeck's Services/Repeats.cs on the PC. */
object Repeats {
    /**
     * The starts of something first starting at [first], in order, following [rule] (only the first when there is none). Starts
     * before [near] may be jumped over (never with a count, which needs every one counted). Months without the day are left out.
     */
    fun starts(first: LocalDateTime, rule: Repeat?, near: LocalDateTime? = null): Sequence<LocalDateTime> = sequence {
        if (rule == null || !rule.repeats) {
            yield(first)
            return@sequence
        }
        val interval = maxOf(1, rule.interval).toLong()
        var count = 0
        val jump = if (rule.count == null && near != null && near > first) near else null
        fun over(s: LocalDateTime) = rule.until != null && s.toLocalDate() > rule.until
        fun counted(): Boolean = rule.count != null && ++count >= rule.count

        when (rule.every) {
            Frequency.DAILY -> {
                var k = if (jump != null) maxOf(0L, ChronoUnit.DAYS.between(first, jump) / interval - 1) else 0L
                while (true) {
                    val s = first.plusDays(k * interval)
                    if (over(s) || s.year > 9000) return@sequence
                    yield(s)
                    if (counted()) return@sequence
                    k++
                }
            }
            Frequency.WEEKLY -> {
                val days = if (rule.days.isNotEmpty()) rule.days.distinct().map(::pcDay).sortedBy { mondayFirst(it) } else listOf(first.dayOfWeek)
                val weekStart = first.toLocalDate().minusDays(mondayFirst(first.dayOfWeek).toLong()).atStartOfDay()
                var k = if (jump != null) maxOf(0L, ChronoUnit.DAYS.between(weekStart, jump) / 7 / interval - 1) else 0L
                while (true) {
                    val week = weekStart.plusDays(7 * k * interval)
                    if (week.year > 9000) return@sequence
                    for (d in days) {
                        val s = week.plusDays(mondayFirst(d).toLong()).with(first.toLocalTime())
                        if (s < first) continue
                        if (over(s)) return@sequence
                        yield(s)
                        if (counted()) return@sequence
                    }
                    k++
                }
            }
            else -> {
                val step = if (rule.every == Frequency.MONTHLY) interval else 12 * interval
                var k = 0L
                if (jump != null) {
                    val months = (jump.year - first.year) * 12L + jump.monthValue - first.monthValue
                    k = maxOf(0L, months / step - 1)
                }
                val firstMonth = YearMonth.from(first)
                while (true) {
                    val month = firstMonth.plusMonths(minOf(k * step, 100000L))
                    if (month.year > 9000) return@sequence
                    val day: LocalDate? = if (rule.every == Frequency.MONTHLY && rule.weekOfMonth != null)
                        nthWeekday(month, rule.days.firstOrNull()?.let(::pcDay) ?: first.dayOfWeek, rule.weekOfMonth)
                    else if (first.dayOfMonth <= month.lengthOfMonth()) month.atDay(first.dayOfMonth) else null
                    k++
                    if (day == null) continue
                    val s = day.atTime(first.toLocalTime())
                    if (s < first) continue
                    if (over(s)) return@sequence
                    yield(s)
                    if (counted()) return@sequence
                }
            }
        }
    }

    /** The times an event happens that overlap [from, to), in order (skipped repeats left out). */
    fun between(e: CalEvent, from: LocalDateTime, to: LocalDateTime): List<Occurrence> {
        val length = e.length
        val skip = e.skip.toHashSet()
        val list = mutableListOf<Occurrence>()
        for (s in starts(e.start, e.repeat, from.minus(length))) {
            if (s >= to) break
            val end = s.plus(length)
            if (end <= from && !(length == Duration.ZERO && s == from)) continue
            if (s in skip) continue
            list += Occurrence(e, s, end)
        }
        return list
    }

    /**
     * The next due day of a repeating task after [due] (null when the rule has ended). [due] may be off the rule (an every-Monday
     * task put off to Wednesday): the next Monday then.
     */
    fun nextDue(due: LocalDate, rule: Repeat): LocalDate? =
        if (rule.count != null && rule.count <= 1) null
        else starts(due.atStartOfDay(), rule).map { it.toLocalDate() }.firstOrNull { it > due }

    /** The nth (1..5, or -1 = last) [day] of a month, or null when there isn't one. */
    fun nthWeekday(month: YearMonth, day: DayOfWeek, nth: Int): LocalDate? {
        if (nth < 0) {
            val last = month.atEndOfMonth()
            return last.minusDays(((last.dayOfWeek.pcNumber - day.pcNumber + 7) % 7).toLong())
        }
        val first = month.atDay(1)
        val d = first.plusDays(((day.pcNumber - first.dayOfWeek.pcNumber + 7) % 7 + 7L * (nth - 1)).toLong())
        return if (d.month == first.month) d else null
    }

    /** Monday = 0 … Sunday = 6. */
    fun mondayFirst(d: DayOfWeek) = d.value - 1

    /** "Every 2 weeks on Mon, Thu until 5 Mar 2027". */
    fun describe(r: Repeat?): String {
        if (r == null || !r.repeats) return "Doesn't repeat"
        val unit = when (r.every) { Frequency.DAILY -> "day"; Frequency.WEEKLY -> "week"; Frequency.MONTHLY -> "month"; else -> "year" }
        var text = if (r.interval <= 1) "Every $unit" else "Every ${r.interval} ${unit}s"
        val weekdays = r.days.size == 5 && 6 !in r.days && 0 !in r.days
        if (r.every == Frequency.WEEKLY && weekdays) text = if (r.interval <= 1) "Every weekday" else "Every ${r.interval} weeks on weekdays"
        else if (r.every == Frequency.WEEKLY && r.days.isNotEmpty())
            text += " on " + r.days.map(::pcDay).sortedBy { mondayFirst(it) }.joinToString(", ") { Text.weekdayShort(it) }
        if (r.every == Frequency.MONTHLY && r.weekOfMonth != null && r.days.isNotEmpty()) {
            val nth = r.weekOfMonth
            val which = if (nth < 0) "last" else when (nth) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${nth}th" }
            text += " on the $which ${Text.weekdayLong(pcDay(r.days[0]))}"
        }
        if (r.until != null) text += " until " + Text.dayMonthYear(r.until)
        else if (r.count != null) text += ", ${r.count} times"
        return text
    }
}
