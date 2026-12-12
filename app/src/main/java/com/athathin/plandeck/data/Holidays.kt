package com.athathin.plandeck.data

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

/**
 * Public holidays, worked out on the phone (no internet): the same rules as the PC's Services/Holidays.cs. National ones only.
 * Shown in the calendar as all-day items that can't be changed; never saved in the plan.
 */
object Holidays {
    val countries = listOf(
        "" to "None", "GR" to "Greece", "CY" to "Cyprus", "GB" to "United Kingdom", "IE" to "Ireland", "US" to "United States",
        "DE" to "Germany", "FR" to "France", "IT" to "Italy", "ES" to "Spain", "NL" to "Netherlands"
    )

    /** The phone's country, when it is one of [countries]. */
    fun default(): String {
        val c = Locale.getDefault().country.uppercase()
        return if (c.isNotEmpty() && countries.any { it.first == c }) c else ""
    }

    fun between(country: String, from: LocalDateTime, to: LocalDateTime): List<Occurrence> {
        if (country.isEmpty()) return emptyList()
        val out = mutableListOf<Occurrence>()
        for (year in from.year..to.year) for ((day, name) in forYear(country, year)) {
            val start = day.atStartOfDay()
            if (start >= to || start.plusDays(1) <= from) continue
            val e = CalEvent(id = "holiday:$country:$day:$name", title = name, start = start, end = start.plusDays(1), allDay = true, color = "Gray")
            out += Occurrence(e, start, e.end)
        }
        return out
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<Pair<LocalDate, String>>>()

    /** The holidays of a year, in order (worked out once per country and year). */
    fun forYear(country: String, year: Int): List<Pair<LocalDate, String>> = cache.getOrPut("$country$year") { compute(country, year) }

    private fun compute(country: String, year: Int): List<Pair<LocalDate, String>> {
        val list = mutableListOf<Pair<LocalDate, String>>()
        fun add(d: LocalDate, name: String) { list += d to name }
        fun fixed(m: Int, d: Int, name: String) = add(LocalDate.of(year, m, d), name)
        fun nth(m: Int, day: DayOfWeek, n: Int) = Repeats.nthWeekday(YearMonth.of(year, m), day, n)!!
        val we = westernEaster(year)
        val oe = orthodoxEaster(year)
        when (country) {
            "GR" -> {
                fixed(1, 1, "New Year's Day"); fixed(1, 6, "Epiphany"); add(oe.minusDays(48), "Clean Monday")
                fixed(3, 25, "Independence Day"); add(oe.minusDays(2), "Good Friday"); add(oe, "Easter Sunday"); add(oe.plusDays(1), "Easter Monday")
                fixed(5, 1, "Labour Day"); add(oe.plusDays(50), "Whit Monday"); fixed(8, 15, "Assumption of Mary"); fixed(10, 28, "Ochi Day")
                fixed(12, 25, "Christmas Day"); fixed(12, 26, "Synaxis of the Mother of God")
            }
            "CY" -> {
                fixed(1, 1, "New Year's Day"); fixed(1, 6, "Epiphany"); add(oe.minusDays(48), "Green Monday"); fixed(3, 25, "Greek Independence Day")
                fixed(4, 1, "Cyprus National Day"); add(oe.minusDays(2), "Good Friday"); add(oe, "Easter Sunday"); add(oe.plusDays(1), "Easter Monday")
                add(oe.plusDays(2), "Easter Tuesday"); fixed(5, 1, "Labour Day"); add(oe.plusDays(50), "Whit Monday"); fixed(8, 15, "Assumption of Mary")
                fixed(10, 1, "Independence Day"); fixed(10, 28, "Ochi Day"); fixed(12, 24, "Christmas Eve"); fixed(12, 25, "Christmas Day")
                fixed(12, 26, "Boxing Day")
            }
            "GB" -> {
                substitute(list, LocalDate.of(year, 1, 1), "New Year's Day")
                add(we.minusDays(2), "Good Friday"); add(we.plusDays(1), "Easter Monday")
                add(nth(5, MONDAY, 1), "Early May bank holiday"); add(nth(5, MONDAY, -1), "Spring bank holiday")
                add(nth(8, MONDAY, -1), "Summer bank holiday")
                substitute(list, LocalDate.of(year, 12, 25), "Christmas Day"); substitute(list, LocalDate.of(year, 12, 26), "Boxing Day")
            }
            "IE" -> {
                fixed(1, 1, "New Year's Day")
                val feb1 = LocalDate.of(year, 2, 1)
                add(if (feb1.dayOfWeek == FRIDAY) feb1 else nth(2, MONDAY, 1), "St Brigid's Day")
                fixed(3, 17, "St Patrick's Day"); add(we.plusDays(1), "Easter Monday"); add(nth(5, MONDAY, 1), "May bank holiday")
                add(nth(6, MONDAY, 1), "June bank holiday"); add(nth(8, MONDAY, 1), "August bank holiday")
                add(nth(10, MONDAY, -1), "October bank holiday"); fixed(12, 25, "Christmas Day"); fixed(12, 26, "St Stephen's Day")
            }
            "US" -> {
                fixed(1, 1, "New Year's Day"); add(nth(1, MONDAY, 3), "Martin Luther King Jr. Day")
                add(nth(2, MONDAY, 3), "Presidents' Day"); add(nth(5, MONDAY, -1), "Memorial Day")
                fixed(6, 19, "Juneteenth"); fixed(7, 4, "Independence Day"); add(nth(9, MONDAY, 1), "Labor Day")
                add(nth(10, MONDAY, 2), "Columbus Day"); fixed(11, 11, "Veterans Day")
                add(nth(11, THURSDAY, 4), "Thanksgiving"); fixed(12, 25, "Christmas Day")
            }
            "DE" -> {
                fixed(1, 1, "New Year's Day"); add(we.minusDays(2), "Good Friday"); add(we.plusDays(1), "Easter Monday"); fixed(5, 1, "Labour Day")
                add(we.plusDays(39), "Ascension Day"); add(we.plusDays(50), "Whit Monday"); fixed(10, 3, "German Unity Day")
                fixed(12, 25, "Christmas Day"); fixed(12, 26, "Second Day of Christmas")
            }
            "FR" -> {
                fixed(1, 1, "New Year's Day"); add(we.plusDays(1), "Easter Monday"); fixed(5, 1, "Labour Day"); fixed(5, 8, "Victory in Europe Day")
                add(we.plusDays(39), "Ascension Day"); add(we.plusDays(50), "Whit Monday"); fixed(7, 14, "Bastille Day"); fixed(8, 15, "Assumption of Mary")
                fixed(11, 1, "All Saints' Day"); fixed(11, 11, "Armistice Day"); fixed(12, 25, "Christmas Day")
            }
            "IT" -> {
                fixed(1, 1, "New Year's Day"); fixed(1, 6, "Epiphany"); add(we, "Easter Sunday"); add(we.plusDays(1), "Easter Monday")
                fixed(4, 25, "Liberation Day"); fixed(5, 1, "Labour Day"); fixed(6, 2, "Republic Day"); fixed(8, 15, "Ferragosto")
                fixed(11, 1, "All Saints' Day"); fixed(12, 8, "Immaculate Conception"); fixed(12, 25, "Christmas Day"); fixed(12, 26, "St Stephen's Day")
            }
            "ES" -> {
                fixed(1, 1, "New Year's Day"); fixed(1, 6, "Epiphany"); add(we.minusDays(2), "Good Friday"); fixed(5, 1, "Labour Day")
                fixed(8, 15, "Assumption of Mary"); fixed(10, 12, "National Day"); fixed(11, 1, "All Saints' Day"); fixed(12, 6, "Constitution Day")
                fixed(12, 8, "Immaculate Conception"); fixed(12, 25, "Christmas Day")
            }
            "NL" -> {
                fixed(1, 1, "New Year's Day"); add(we, "Easter Sunday"); add(we.plusDays(1), "Easter Monday")
                val kings = LocalDate.of(year, 4, 27)
                add(if (kings.dayOfWeek == SUNDAY) kings.minusDays(1) else kings, "King's Day"); fixed(5, 5, "Liberation Day")
                add(we.plusDays(39), "Ascension Day"); add(we.plusDays(49), "Whit Sunday"); add(we.plusDays(50), "Whit Monday")
                fixed(12, 25, "Christmas Day"); fixed(12, 26, "Second Day of Christmas")
            }
        }
        return list.sortedBy { it.first }
    }

    private fun substitute(list: MutableList<Pair<LocalDate, String>>, day: LocalDate, name: String) {
        list += day to name
        if (day.dayOfWeek != SATURDAY && day.dayOfWeek != SUNDAY) return
        var sub = day.plusDays(1)
        while (sub.dayOfWeek == SATURDAY || sub.dayOfWeek == SUNDAY || list.any { it.first == sub }) sub = sub.plusDays(1)
        list += sub to "$name (substitute day)"
    }

    fun westernEaster(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30; val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        return LocalDate.of(y, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1)
    }

    fun orthodoxEaster(y: Int): LocalDate {
        val a = y % 4; val b = y % 7; val c = y % 19; val d = (19 * c + 15) % 30; val e = (2 * a + 4 * b - d + 34) % 7
        return LocalDate.of(y, (d + e + 114) / 31, (d + e + 114) % 31 + 1).plusDays((y / 100 - y / 400 - 2).toLong())
    }
}
