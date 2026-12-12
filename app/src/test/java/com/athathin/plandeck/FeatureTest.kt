package com.athathin.plandeck

import com.athathin.plandeck.data.Checklist
import com.athathin.plandeck.data.Frequency
import com.athathin.plandeck.data.Holidays
import com.athathin.plandeck.data.Ics
import com.athathin.plandeck.data.Note
import com.athathin.plandeck.data.Op
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.QuickParse
import com.athathin.plandeck.data.Repeat
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.Step
import com.athathin.plandeck.data.TaskItem
import com.athathin.plandeck.data.TaskList
import com.athathin.plandeck.data.json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class FeatureTest {
    // Thursday 10 December 2026, 10:00 (as the PC's tests)
    private val now = LocalDateTime.of(2026, 12, 10, 10, 0)
    private fun p(text: String, dayFirst: Boolean = true) = QuickParse.parse(text, now, dayFirst)

    @Test
    fun quickParseMatchesThePc() {
        val cases = listOf(
            arrayOf("dentist tomorrow 3pm", "dentist", "2026-12-11", "15:00"),
            arrayOf("call mum at 18:30 today", "call mum", "2026-12-10", "18:30"),
            arrayOf("pay rent on 1/1", "pay rent", "2027-01-01", null),
            arrayOf("party 24/12 at 9", "party", "2026-12-24", "09:00"),
            arrayOf("meeting fri 10:15", "meeting", "2026-12-11", "10:15"),
            arrayOf("gym next thursday 7am", "gym", "2026-12-17", "07:00"),
            arrayOf("gym thursday", "gym", "2026-12-10", null),
            arrayOf("taxes due 2027-04-30", "taxes", "2027-04-30", null),
            arrayOf("anniversary on March 3rd", "anniversary", "2027-03-03", null),
            arrayOf("flight 5 jan 2027 06:40", "flight", "2027-01-05", "06:40"),
            arrayOf("renew passport in 2 weeks", "renew passport", "2026-12-24", null),
            arrayOf("lunch at noon", "lunch", "2026-12-10", "12:00"),
            arrayOf("call Nick at 3", "call Nick", "2026-12-10", "15:00"),
            arrayOf("pay bills on 24.12", "pay bills", "2026-12-24", null),
            arrayOf("trip 3.1.2027", "trip", "2027-01-03", null),
            arrayOf("chat 15:30 with Anna", "chat with Anna", "2026-12-10", "15:30"),
            arrayOf("standup 9:30", "standup", "2026-12-11", "09:30"),
        )
        for ((text, title, day, time) in cases) {
            val r = p(text!!)
            assertEquals(text, title, r.title)
            assertEquals(text, LocalDate.parse(day), r.date)
            assertEquals(text, time?.let { LocalTime.parse(it) }, r.start)
        }
        for (plain in listOf("buy milk", "read chapter 3", "version 2.5 notes")) {
            val r = p(plain)
            assertEquals(plain, r.title)
            assertNull(r.date)
            assertNull(r.start)
        }
        val range = p("dinner with Maria fri 8-10pm")
        assertEquals(Triple("dinner with Maria", LocalTime.of(20, 0), LocalTime.of(22, 0)), Triple(range.title, range.start, range.end))
        assertEquals(LocalDate.of(2027, 3, 4), p("thing 3/4", dayFirst = false).date)
        val (s, e, allDay) = QuickParse.eventTimes(p("workshop 14:00-16:30 tomorrow"), now)
        assertEquals(Triple(LocalDateTime.of(2026, 12, 11, 14, 0), LocalDateTime.of(2026, 12, 11, 16, 30), false), Triple(s, e, allDay))
    }

    @Test
    fun holidaysMatchThePc() {
        assertEquals(LocalDate.of(2026, 4, 12), Holidays.orthodoxEaster(2026))
        assertEquals(LocalDate.of(2027, 5, 2), Holidays.orthodoxEaster(2027))
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.westernEaster(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.westernEaster(2027))
        val gr = Holidays.forYear("GR", 2027)
        assertTrue(LocalDate.of(2027, 3, 15) to "Clean Monday" in gr)
        assertEquals(13, gr.size)
        assertTrue(LocalDate.of(2027, 12, 28) to "Boxing Day (substitute day)" in Holidays.forYear("GB", 2027))
        assertTrue(LocalDate.of(2027, 11, 25) to "Thanksgiving" in Holidays.forYear("US", 2027))
        val xmas = Holidays.between("GR", LocalDateTime.of(2026, 12, 25, 0, 0), LocalDateTime.of(2026, 12, 26, 0, 0))
        assertEquals("Christmas Day", xmas.single().event.title)
        assertTrue(PlanLogic.isExtra(xmas[0].event))
    }

    @Test
    fun checklists() {
        val text = "Shopping\n☐ milk\n☑ eggs\n  ☐ bread\nnotes"
        assertEquals("1 of 3 done", PlanLogic.checklistCount(text))
        assertEquals("Shopping\n☑ milk\n☑ eggs\n  ☐ bread\nnotes", Checklist.toggleLine(text, 1))
        assertEquals(text, Checklist.toggleLine(text, 4))
        val (items, caret) = Checklist.toggleItems("List\na\nb", 5, 8)
        assertEquals("List\n☐ a\n☐ b", items)
        assertEquals(items.length, caret)
        assertEquals("List\na\nb", Checklist.toggleItems(items, 5, items.length).first)
    }

    @Test
    fun stepsGoAcrossAndRepeatOpen() {
        val plan = PlanAnswer(lists = listOf(TaskList("l1", "Tasks")), tasks = listOf(
            TaskItem(id = "t1", listId = "l1", title = "Trip", due = LocalDate.of(2026, 12, 10), repeat = Repeat(Frequency.WEEKLY, days = listOf(4)),
                     steps = listOf(Step("s1", "Pack", true), Step("s2", "Passport")))))
        val after = PlanLogic.apply(plan, listOf(Op("doneTask", id = "t1", done = true, nextId = "t2")))
        val next = after.tasks.single { it.id == "t2" }
        assertEquals(listOf("Pack", "Passport"), next.steps.map { it.title })
        assertTrue(next.steps.none { it.done })
        assertTrue(json.encodeToString(PlanAnswer.serializer(), plan).contains("\"steps\":[{\"id\":\"s1\""))
    }

    @Test
    fun calendarFiles() {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:abc@google
            SUMMARY:Team sync\, weekly
            DTSTART;TZID=Europe/Athens:20261214T100000
            DTEND;TZID=Europe/Athens:20261214T103000
            RRULE:FREQ=WEEKLY;BYDAY=MO,WE
            EXDATE;TZID=Europe/Athens:20261216T100000
            BEGIN:VALARM
            TRIGGER:-PT10M
            END:VALARM
            END:VEVENT
            BEGIN:VEVENT
            UID:abc@google
            RECURRENCE-ID;TZID=Europe/Athens:20261221T100000
            SUMMARY:Team sync (moved)
            DTSTART;TZID=Europe/Athens:20261221T120000
            DTEND;TZID=Europe/Athens:20261221T123000
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:Holiday
            DTSTART;VALUE=DATE:20261224
            DTEND;VALUE=DATE:20261226
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val r = Ics.parse(ics, "Blue")
        assertEquals(3, r.events.size)
        val series = r.events[0]
        assertEquals("Team sync, weekly", series.title)
        assertEquals(10, series.remindMinutes)
        assertEquals(listOf(1, 3), series.repeat!!.days)
        assertTrue(LocalDateTime.of(2026, 12, 21, 10, 0).atZone(ZoneId.of("Europe/Athens")).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime() in series.skip)
        assertTrue(r.events[2].allDay)
        assertEquals(LocalDateTime.of(2026, 12, 26, 0, 0), r.events[2].end)
        // importing twice updates instead of adding again (an event without a calendar id can't be matched: as on the PC)
        val (first, added, _) = Ics.ops(PlanAnswer(), r.events)
        assertEquals(3, added)
        val plan = PlanLogic.apply(PlanAnswer(lists = listOf(TaskList("l", "Tasks"))), first)
        val (_, again, updated) = Ics.ops(plan, Ics.parse(ics, "Blue").events)
        assertEquals(1, again)
        assertEquals(2, updated)
    }

    @Test
    fun backupPutsBackOnlyWhatIsMissing() {
        val mine = PlanAnswer(lists = listOf(TaskList("l1", "Tasks")), notes = listOf(Note("n1", "Kept")))
        val backup = mine.copy(notes = mine.notes + Note("n2", "Lost note"), tasks = listOf(TaskItem(id = "t9", listId = "l1", title = "Lost task")))
        val ops = Repo.joinOps(backup, mine)
        assertEquals(listOf("putTask", "putNote"), ops.map { it.op })
    }
}
