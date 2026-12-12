package com.athathin.plandeck.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** What quick add understood: the title left over, and the day and times found in the text. */
data class Parsed(val title: String, val date: LocalDate?, val start: LocalTime?, val end: LocalTime?)

/**
 * Finds a day and a time in a line ("dentist tomorrow 3pm", "pay rent on 1/1", "call mum fri 18:00-18:30") and takes them out of
 * the title: the same rules as the PC's Services/QuickParse.cs (Java's regex wants a few of its patterns split in two).
 */
object QuickParse {
    private val O = setOf(RegexOption.IGNORE_CASE)
    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val TIME = """\d{1,2}(?::[0-5]\d)?\s*(?:[ap]\.?m\.?)?"""
    private const val MON = """jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"""

    private val range = Regex("""\b(?:from\s+|at\s+)?(?<a>$TIME)\s*(?:-|–|to|until|till)\s*(?<b>$TIME)(?![\w/.])""", O)
    private val amPm = Regex("""\b(?:at\s+|@\s*)?(?<h>\d{1,2})(?::(?<m>[0-5]\d))?\s*(?<ap>[ap])\.?m\.?(?!\w)""", O)
    private val clock = Regex("""(?<![\d/.:])(?:\bat\s+|@\s*)?(?<h>[01]?\d|2[0-3]):(?<m>[0-5]\d)(?![\d:])""", O)
    private val atHour = Regex("""\b(?:at|@)\s*(?<h>[01]?\d|2[0-3])\b(?![/.:]\d)""", O)
    private val noon = Regex("""\b(?:at\s+)?(?<w>noon|midday|midnight)\b""", O)
    private val isoDate = Regex("""(?<![\d/.])(?:\b(?:on|by|due)\s+)?(?<y>\d{4})-(?<m>\d{1,2})-(?<d>\d{1,2})(?![\d/.])""", O)
    // the PC's one number-date pattern, as three: 1/2(/2027), 1.2.2027, and "on 1.2"
    private val slashDate = Regex("""(?<![\d/.:])(?:\b(?:on|by|due)\s+)?(?<a>\d{1,2})/(?<b>\d{1,2})(?:/(?<y>\d{2}|\d{4}))?(?![\d/:])(?!\.\d)""", O)
    private val dotDate = Regex("""(?<![\d/.:])(?:\b(?:on|by|due)\s+)?(?<a>\d{1,2})\.(?<b>\d{1,2})\.(?<y>\d{2}|\d{4})(?![\d/:])(?!\.\d)""", O)
    private val onDotDate = Regex("""\b(?:on|by|due)\s+(?<a>\d{1,2})\.(?<b>\d{1,2})(?![\d/:])(?!\.\d)""", O)
    private val dayMonth = Regex("""\b(?:(?:on|by|due)\s+)?(?<d>\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?(?<mon>$MON)\b(?:\s+(?<y>\d{4}))?""", O)
    private val monthDay = Regex("""\b(?:on\s+|by\s+|due\s+)?(?<mon>$MON)\s+(?<d>\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s+(?<y>\d{4}))?""", O)
    private val relative = Regex("""\b(?:by\s+|due\s+)?(?<w>day after tomorrow|today|tonight|tomorrow|tmrw|tmr)\b""", O)
    private val inN = Regex("""\bin\s+(?<n>\d{1,3}|a|an|one|two|three)\s+(?<u>days?|weeks?|months?)\b""", O)
    private val weekday = Regex("""\b(?:on\s+|by\s+|due\s+)?(?<next>next\s+|this\s+)?(?<w>mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)\b""", O)
    private val spaces = Regex("""\s{2,}""")

    /** True when the phone writes dates month first (3/4 = March 4). */
    val monthFirst: Boolean by lazy {
        runCatching {
            DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, Locale.getDefault())
                .trimStart().startsWith("M", ignoreCase = true)
        }.getOrDefault(false)
    }

    private fun MatchResult.g(name: String): String = runCatching { groups[name]?.value }.getOrNull().orEmpty()
    private fun cut(s: String, m: MatchResult) = s.substring(0, m.range.first) + " " + s.substring(m.range.last + 1)

    fun parse(text: String, now: LocalDateTime = LocalDateTime.now(), dayFirst: Boolean = !monthFirst): Parsed {
        val today = now.toLocalDate()
        var date: LocalDate? = null
        var start: LocalTime? = null
        var end: LocalTime? = null
        var s = " $text "

        range.find(s)?.let { r ->
            val b = clockOf(r.g("b"), null, true)
            if (b != null && (hasMark(r.g("a")) || hasMark(r.g("b")))) {
                var first = clockOf(r.g("a"), meridiem(r.g("b")), true)
                if (first != null && first > b && meridiem(r.g("a")) == null && first.hour >= 12) first = first.minusHours(12)
                if (first != null) {
                    start = first
                    end = b
                    s = cut(s, r)
                }
            }
        }
        if (start == null) {
            val ap = amPm.find(s)
            val ck = clock.find(s)
            val nn = noon.find(s)
            val at = atHour.find(s)
            when {
                ap != null && hour12(ap.g("h").toInt(), ap.g("m"), ap.g("ap")) != null -> {
                    start = hour12(ap.g("h").toInt(), ap.g("m"), ap.g("ap")); s = cut(s, ap)
                }
                ck != null -> { start = LocalTime.of(ck.g("h").toInt(), ck.g("m").toInt()); s = cut(s, ck) }
                nn != null -> { start = if (nn.g("w").equals("midnight", true)) LocalTime.MIDNIGHT else LocalTime.NOON; s = cut(s, nn) }
                at != null -> {
                    // "at 3" means the afternoon; "at 9" the morning
                    val h = at.g("h").toInt()
                    start = LocalTime.of(if (h in 1..7) h + 12 else h, 0); s = cut(s, at)
                }
            }
        }

        val iso = isoDate.find(s)
        if (iso != null && make(iso.g("y").toInt(), iso.g("m").toInt(), iso.g("d").toInt()) != null) {
            date = make(iso.g("y").toInt(), iso.g("m").toInt(), iso.g("d").toInt())
            s = cut(s, iso)
        } else {
            val nd = listOfNotNull(slashDate.find(s), dotDate.find(s), onDotDate.find(s)).minByOrNull { it.range.first }
            if (nd != null) {
                val x = nd.g("a").toInt()
                val y = nd.g("b").toInt()
                val (day, month) = if (dayFirst) x to y else y to x
                dated(day, month, nd.g("y"), today)?.let { date = it; s = cut(s, nd) }
            }
        }
        if (date == null) {
            val md = dayMonth.find(s) ?: monthDay.find(s)
            if (md != null) {
                val month = monthNames.indexOf(md.g("mon").take(3).lowercase()) + 1
                dated(md.g("d").toInt(), month, md.g("y"), today)?.let { date = it; s = cut(s, md) }
            }
        }
        if (date == null) relative.find(s)?.let { r ->
            val w = r.g("w").lowercase()
            date = when (w) {
                "day after tomorrow" -> today.plusDays(2)
                "today", "tonight" -> today
                else -> today.plusDays(1)
            }
            if (w == "tonight" && start == null) start = LocalTime.of(20, 0)
            s = cut(s, r)
        }
        if (date == null) inN.find(s)?.let { r ->
            val n = when (val t = r.g("n").lowercase()) { "a", "an", "one" -> 1; "two" -> 2; "three" -> 3; else -> t.toInt() }
            val u = r.g("u").lowercase()
            date = if (u.startsWith("day")) today.plusDays(n.toLong()) else if (u.startsWith("week")) today.plusWeeks(n.toLong()) else today.plusMonths(n.toLong())
            s = cut(s, r)
        }
        if (date == null) weekday.find(s)?.let { r ->
            val target = weekdayOf(r.g("w"))
            var ahead = (target.value - today.dayOfWeek.value + 7) % 7
            if (ahead == 0 && r.g("next").trim().equals("next", true)) ahead = 7
            date = today.plusDays(ahead.toLong())
            s = cut(s, r)
        }

        // a time with no day: today if it's still to come, else tomorrow
        if (date == null && start != null) date = if (start!! > now.toLocalTime()) today else today.plusDays(1)

        val title = s.replace(spaces, " ").trim().trim(',', ';', '-', '–').trim()
        return Parsed(title, date, start, end)
    }

    /** An event's times from the words: a day without a time is all day; a time without an end lasts an hour. */
    fun eventTimes(p: Parsed, now: LocalDateTime = LocalDateTime.now()): Triple<LocalDateTime, LocalDateTime, Boolean> {
        val day = p.date ?: now.toLocalDate()
        val s = p.start ?: return Triple(day.atStartOfDay(), day.plusDays(1).atStartOfDay(), true)
        val start = day.atTime(s)
        var end = p.end?.let { day.atTime(it) } ?: start.plusHours(1)
        if (end <= start) end = end.plusDays(1)
        return Triple(start, end, false)
    }

    private fun hasMark(t: String) = t.contains(':') || meridiem(t) != null

    private fun meridiem(t: String): String? {
        val x = t.lowercase().replace(".", "")
        return if (x.endsWith("am")) "a" else if (x.endsWith("pm")) "p" else null
    }

    private val bare = Regex("""^(?<h>\d{1,2})(?::(?<m>[0-5]\d))?\s*(?<ap>[ap])?\.?m?\.?$""", O)

    private fun clockOf(t: String, ap: String?, allowBare: Boolean): LocalTime? {
        val m = bare.find(t.trim()) ?: return null
        val mark = m.groups["ap"]?.value ?: ap
        val h = m.g("h").toInt()
        if (mark != null) return hour12(h, m.g("m"), mark)
        if (!allowBare || h > 23) return null
        return LocalTime.of(h, m.groups["m"]?.value?.toInt() ?: 0)
    }

    private fun hour12(h: Int, minutes: String, ap: String): LocalTime? {
        if (h !in 1..12) return null
        val pm = ap.startsWith("p", ignoreCase = true)
        return LocalTime.of(h % 12 + if (pm) 12 else 0, if (minutes.isNotEmpty()) minutes.toInt() else 0)
    }

    private fun make(y: Int, m: Int, d: Int): LocalDate? =
        if (m in 1..12 && y in 1900..9000 && d >= 1 && d <= YearMonth.of(y, m).lengthOfMonth()) LocalDate.of(y, m, d) else null

    private fun dated(day: Int, month: Int, year: String, today: LocalDate): LocalDate? {
        if (year.isNotEmpty()) {
            var y = year.toInt()
            if (y < 100) y += 2000
            return make(y, month, day)
        }
        val thisYear = make(today.year, month, day)
        if (thisYear != null) return if (thisYear >= today) thisYear else make(today.year + 1, month, day)
        return make(today.year + 1, month, day)
    }

    private fun weekdayOf(w: String): DayOfWeek = when (w.take(2).lowercase()) {
        "mo" -> DayOfWeek.MONDAY
        "tu" -> DayOfWeek.TUESDAY
        "we" -> DayOfWeek.WEDNESDAY
        "th" -> DayOfWeek.THURSDAY
        "fr" -> DayOfWeek.FRIDAY
        "sa" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }
}
