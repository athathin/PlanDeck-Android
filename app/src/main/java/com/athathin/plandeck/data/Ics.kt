package com.athathin.plandeck.data

import java.io.InputStream
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream

/**
 * Reads calendar files (.ics, Google Calendar's export, also its .zip of several) into events: the same rules as the PC's
 * Services/Ics.cs. Rare repeat rules keep their first time only ("simplified").
 */
object Ics {
    private val colors = listOf("Purple", "Blue", "Teal", "Green", "Yellow", "Orange", "Red", "Pink", "Gray")

    class Read(val events: List<CalEvent>, val simplified: Int)

    fun read(input: InputStream, zip: Boolean): Read {
        if (!zip) return parse(input.readBytes().toString(Charsets.UTF_8), "Blue")
        val all = mutableListOf<Pair<String, String>>()
        ZipInputStream(input).use { z ->
            while (true) {
                val entry = z.nextEntry ?: break
                if (entry.name.endsWith(".ics", true)) all += entry.name to z.readBytes().toString(Charsets.UTF_8)
            }
        }
        var simplified = 0
        val events = mutableListOf<CalEvent>()
        all.sortedBy { it.first }.forEachIndexed { i, (_, text) ->
            val r = parse(text, colors[(i + 1) % colors.size])
            events += r.events
            simplified += r.simplified
        }
        return Read(events, simplified)
    }

    private class Building(var e: CalEvent, var hasEnd: Boolean = false, var duration: Duration? = null, var cancelled: Boolean = false)

    private const val CANCELLED = "\u0000cancelled"

    fun parse(text: String, color: String): Read {
        var simplified = 0
        val events = mutableListOf<CalEvent>()
        var b: Building? = null
        var inAlarm = false
        val epoch = LocalDateTime.of(1, 1, 1, 0, 0)
        for (line in unfold(text)) {
            val (name, prms, value) = split(line)
            if (name == "BEGIN" && value.equals("VEVENT", true)) {
                b = Building(CalEvent(start = epoch, end = epoch, color = color))
                inAlarm = false
                continue
            }
            val x = b ?: continue
            if (name == "BEGIN" && value.equals("VALARM", true)) { inAlarm = true; continue }
            if (name == "END" && value.equals("VALARM", true)) { inAlarm = false; continue }
            if (name == "END" && value.equals("VEVENT", true)) {
                var e = x.e
                if (!x.hasEnd) e = e.copy(end = x.duration?.let { e.start.plus(it) } ?: if (e.allDay) e.start.plusDays(1) else e.start)
                if (e.end < e.start) e = e.copy(end = e.start)
                if (e.title.isEmpty()) e = e.copy(title = "(No title)")
                b = null
                if (x.cancelled && e.replacesStart == null) continue
                if (x.cancelled) e = e.copy(title = CANCELLED)
                events += e
                continue
            }
            if (inAlarm) {
                if (name == "TRIGGER" && x.e.remindMinutes == null && !prms.containsKey("VALUE")) {
                    val t = duration(value)
                    if (t != null && (t.isNegative || t.isZero)) x.e = x.e.copy(remindMinutes = (-t.toMinutes()).toInt())
                }
                continue
            }
            when (name) {
                "SUMMARY" -> x.e = x.e.copy(title = unescape(value).trim())
                "DESCRIPTION" -> x.e = x.e.copy(notes = unescape(value).trim())
                "LOCATION" -> x.e = x.e.copy(location = unescape(value).trim())
                "UID" -> x.e = x.e.copy(uid = value.trim())
                "STATUS" -> x.cancelled = value.equals("CANCELLED", true)
                "DTSTART" -> time(value, prms)?.let { (t, day) -> x.e = x.e.copy(start = t, allDay = day) }
                "DTEND" -> time(value, prms)?.let { (t, _) -> x.e = x.e.copy(end = t); x.hasEnd = true }
                "DURATION" -> x.duration = duration(value)
                "RRULE" -> {
                    val (r, exact) = rule(value, x.e.start)
                    x.e = x.e.copy(repeat = r)
                    if (!exact) simplified++
                }
                "EXDATE" -> for (part in value.split(',').filter { it.isNotBlank() })
                    time(part, prms)?.let { (t, _) -> x.e = x.e.copy(skip = x.e.skip + t) }
                "RECURRENCE-ID" -> time(value, prms)?.let { (t, _) -> x.e = x.e.copy(replacesStart = t) }
            }
        }

        // a moved or cancelled repeat skips its time in the series (the moved one stays an event of its own)
        for (moved in events.filter { it.replacesStart != null }) {
            val i = events.indexOfFirst { it.uid == moved.uid && it.replacesStart == null }
            if (i >= 0 && moved.replacesStart !in events[i].skip) events[i] = events[i].copy(skip = events[i].skip + moved.replacesStart!!)
        }
        events.removeAll { it.title == CANCELLED }
        for (i in events.indices) if (events[i].allDay)
            events[i] = events[i].copy(skip = events[i].skip.map { it.toLocalDate().atStartOfDay() }.distinct())
        return Read(events.filter { it.start != epoch }, simplified)
    }

    /** The ops that put [imported] into [plan]: the same calendar id (and moved time) updates the event there, keeping its color. */
    fun ops(plan: PlanAnswer, imported: List<CalEvent>): Triple<List<Op>, Int, Int> {
        fun key(e: CalEvent) = e.uid + "|" + e.replacesStart
        val byKey = plan.events.filter { it.uid != null }.associateBy(::key).toMutableMap()
        var added = 0
        var updated = 0
        val ops = imported.map { e ->
            val old = if (e.uid != null) byKey[key(e)] else null
            val put = if (old != null) { updated++; e.copy(id = old.id, color = old.color) } else { added++; e }
            if (put.uid != null) byKey[key(put)] = put
            Op("putEvent", event = put)
        }
        return Triple(ops, added, updated)
    }

    // ---------- the file's pieces ----------

    fun unfold(text: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if (raw.isNotEmpty() && (raw[0] == ' ' || raw[0] == '\t')) { current.append(raw, 1, raw.length); continue }
            if (current.isNotEmpty()) out += current.toString()
            current.clear().append(raw)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }

    fun split(line: String): Triple<String, Map<String, String>, String> {
        val prms = sortedMapOf<String, String>(String.CASE_INSENSITIVE_ORDER)
        var quoted = false
        var colon = -1
        for (i in line.indices) {
            if (line[i] == '"') quoted = !quoted
            else if (line[i] == ':' && !quoted) { colon = i; break }
        }
        if (colon < 0) return Triple(line.uppercase(), prms, "")
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        quoted = false
        for (c in line.substring(0, colon)) {
            if (c == '"') { quoted = !quoted; continue }
            if (c == ';' && !quoted) { parts += sb.toString(); sb.clear(); continue }
            sb.append(c)
        }
        parts += sb.toString()
        for (p in parts.drop(1)) {
            val eq = p.indexOf('=')
            if (eq > 0) prms[p.substring(0, eq)] = p.substring(eq + 1)
        }
        return Triple(parts[0].uppercase(), prms, line.substring(colon + 1))
    }

    fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                val n = s[++i]
                sb.append(if (n == 'n' || n == 'N') '\n' else n)
            } else sb.append(s[i])
            i++
        }
        return sb.toString()
    }

    private val dayFormat = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val timeFormat = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    /** A date or date-time in the phone's time: a day, UTC ("…Z"), with TZID (that zone), or floating. */
    fun time(value: String, prms: Map<String, String>, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDateTime, Boolean>? {
        val v = value.trim()
        if (v.length == 8) return runCatching { LocalDate.parse(v, dayFormat).atStartOfDay() to true }.getOrNull()
        val t = runCatching { LocalDateTime.parse(v.trimEnd('Z'), timeFormat) }.getOrNull() ?: return null
        if (v.endsWith('Z')) return t.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime() to false
        val tzid = prms["TZID"]?.trim('"', '/')
        if (tzid != null) runCatching { ZoneId.of(tzid) }.getOrNull()?.let { from ->
            if (from != zone) return t.atZone(from).withZoneSameInstant(zone).toLocalDateTime() to false
        }
        return t to false
    }

    fun duration(value: String): Duration? {
        var v = value.trim().uppercase()
        val negative = v.startsWith('-')
        v = v.trimStart('-', '+')
        if (!v.startsWith('P')) return null
        var total = Duration.ZERO
        var number = 0L
        var any = false
        for (c in v.substring(1)) {
            if (c.isDigit()) { number = number * 10 + (c - '0'); any = true; continue }
            total = when (c) {
                'W' -> total.plusDays(7 * number)
                'D' -> total.plusDays(number)
                'H' -> total.plusHours(number)
                'M' -> total.plusMinutes(number)
                'S' -> total.plusSeconds(number)
                'T' -> total
                else -> return null
            }
            number = 0
        }
        if (!any) return null
        return if (negative) total.negated() else total
    }

    private val dayCodes = mapOf("SU" to 0, "MO" to 1, "TU" to 2, "WE" to 3, "TH" to 4, "FR" to 5, "SA" to 6)

    /** An RRULE as a [Repeat], and whether all of it was kept (when not: no repeat). */
    fun rule(value: String, start: LocalDateTime): Pair<Repeat?, Boolean> {
        val parts = value.split(';').map { it.split('=', limit = 2) }.filter { it.size == 2 }
            .associate { it[0].trim().uppercase() to it[1].trim().uppercase() }
        val every = when (parts["FREQ"]) {
            "DAILY" -> Frequency.DAILY; "WEEKLY" -> Frequency.WEEKLY; "MONTHLY" -> Frequency.MONTHLY; "YEARLY" -> Frequency.YEARLY
            else -> return null to false
        }
        var r = Repeat(every = every)
        var exact = true
        parts["INTERVAL"]?.toIntOrNull()?.takeIf { it > 0 }?.let { r = r.copy(interval = it) }
        parts["COUNT"]?.toIntOrNull()?.takeIf { it > 0 }?.let { r = r.copy(count = it) }
        parts["UNTIL"]?.let { u -> time(u, emptyMap())?.let { r = r.copy(until = it.first.toLocalDate()) } }
        parts["BYDAY"]?.let { byDay ->
            val codes = byDay.split(',').filter { it.isNotEmpty() }
            val c0 = codes.firstOrNull().orEmpty()
            val nth = if (c0.length > 2) c0.dropLast(2).toIntOrNull() else null
            val setPos = parts["BYSETPOS"]?.toIntOrNull()
            when {
                every == Frequency.WEEKLY -> {
                    val days = codes.mapNotNull { dayCodes[it] }
                    if (days.size != codes.size) exact = false
                    r = r.copy(days = days)
                }
                every == Frequency.MONTHLY && codes.size == 1 && nth != null && dayCodes[c0.takeLast(2)] != null && nth in -1..5 && nth != 0 ->
                    r = r.copy(days = listOf(dayCodes[c0.takeLast(2)]!!), weekOfMonth = nth)
                every == Frequency.MONTHLY && codes.size == 1 && dayCodes[c0] != null && setPos != null && setPos in -1..5 && setPos != 0 ->
                    r = r.copy(days = listOf(dayCodes[c0]!!), weekOfMonth = setPos)
                every == Frequency.DAILY && codes.isNotEmpty() && codes.all { it in dayCodes } -> {
                    r = r.copy(every = Frequency.WEEKLY, days = codes.map { dayCodes[it]!! })
                    if (r.interval != 1) exact = false
                }
                else -> exact = false
            }
        }
        parts["BYMONTHDAY"]?.let { if (it.toIntOrNull() != start.dayOfMonth) exact = false }
        parts["BYMONTH"]?.let { if (it.toIntOrNull() != start.monthValue) exact = false }
        if (listOf("BYHOUR", "BYMINUTE", "BYYEARDAY", "BYWEEKNO").any { it in parts }) exact = false
        if ("BYSETPOS" in parts && r.weekOfMonth == null) exact = false
        return (if (exact) r else null) to exact
    }
}
