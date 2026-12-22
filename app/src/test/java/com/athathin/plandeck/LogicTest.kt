package com.athathin.plandeck

import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.Frequency
import com.athathin.plandeck.data.Op
import com.athathin.plandeck.data.PairingLink
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.Repeat
import com.athathin.plandeck.data.Repeats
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

class LogicTest {
    private fun at(text: String) = LocalDateTime.parse(text)

    @Test
    fun readsThePcsJson() {
        val text = """
            {"revision":"abc","pc":"PC","lists":[{"id":"l1","name":"Tasks"}],
             "tasks":[{"id":"t1","listId":"l1","title":"Bins","notes":"","due":"2026-12-10","remindAt":"20:00:00","repeat":{"every":2,"interval":1,"days":[4]},
                       "important":false,"done":false,"created":"2026-12-01T09:15:42.1234567+02:00"}],
             "notes":[{"id":"n1","text":"Shop\nmilk","color":"Yellow","pinned":true,"created":"2026-12-01T09:00:00","updated":"2026-12-02T10:00:00Z","onDesktop":true}],
             "events":[{"id":"e1","title":"Gym","start":"2026-12-01T18:00:00","end":"2026-12-01T19:00:00","allDay":false,"location":"","notes":"",
                        "color":"Teal","skip":["2026-12-08T18:00:00"],"remindMinutes":30,"uid":"x@google"}],
             "unknown":1}
        """.trimIndent()
        val plan = json.decodeFromString<PlanAnswer>(text)
        assertEquals(LocalTime.of(20, 0), plan.tasks[0].remindAt)
        assertEquals(at("2026-12-01T09:15:42.1234567"), plan.tasks[0].created)
        assertEquals(listOf(4), plan.tasks[0].repeat!!.days)
        assertEquals("Shop", plan.notes[0].title)
        assertEquals("milk", plan.notes[0].body)
        assertEquals(at("2026-12-08T18:00"), plan.events[0].skip[0])
    }

    @Test
    fun writesWhatThePcReads() {
        val op = Op("putTask", task = TaskItem(id = "t1", listId = "l1", title = "Call", due = LocalDate.of(2026, 12, 11), remindAt = LocalTime.of(18, 30)))
        val text = json.encodeToString(Op.serializer(), op)
        assertTrue(text, text.contains("\"remindAt\":\"18:30:00\""))
        assertTrue(text, text.contains("\"due\":\"2026-12-11\""))
        val ev = Op("skipEvent", id = "e1", start = at("2026-12-03T18:30"))
        assertTrue(json.encodeToString(Op.serializer(), ev).contains("\"start\":\"2026-12-03T18:30:00\""))
    }

    @Test
    fun weeklyOnDaysWithJump() {
        // Mon/Thu from Tue 1 Dec 2026 (the first start itself isn't on a chosen day and is left out, as on the PC)
        val rule = Repeat(Frequency.WEEKLY, days = listOf(1, 4))
        val starts = Repeats.starts(at("2026-12-01T18:00"), rule).take(4).toList()
        assertEquals(listOf(at("2026-12-03T18:00"), at("2026-12-07T18:00"), at("2026-12-10T18:00"), at("2026-12-14T18:00")), starts)
        val near = Repeats.starts(at("2026-12-01T18:00"), rule, at("2027-06-01T00:00")).first { it >= at("2027-06-01T00:00") }
        assertEquals(at("2027-06-03T18:00"), near)
    }

    @Test
    fun monthlySkipsShortMonthsAndNthWeekday() {
        val starts = Repeats.starts(at("2027-01-31T10:00"), Repeat(Frequency.MONTHLY)).take(3).toList()
        assertEquals(listOf(at("2027-01-31T10:00"), at("2027-03-31T10:00"), at("2027-05-31T10:00")), starts)
        // the last Friday
        val last = Repeats.starts(at("2026-12-25T09:00"), Repeat(Frequency.MONTHLY, days = listOf(5), weekOfMonth = -1)).take(2).toList()
        assertEquals(listOf(at("2026-12-25T09:00"), at("2027-01-29T09:00")), last)
        assertEquals("Every month on the last Friday", Repeats.describe(Repeat(Frequency.MONTHLY, days = listOf(5), weekOfMonth = -1)))
    }

    @Test
    fun untilAndCount() {
        assertEquals(3, Repeats.starts(at("2026-12-01T08:00"), Repeat(Frequency.DAILY, until = LocalDate.of(2026, 12, 3))).count())
        assertEquals(5, Repeats.starts(at("2026-12-01T08:00"), Repeat(Frequency.DAILY, count = 5), at("2027-01-01T00:00")).count())
        assertNull(Repeats.nextDue(LocalDate.of(2026, 12, 3), Repeat(Frequency.DAILY, until = LocalDate.of(2026, 12, 3))))
        assertNull(Repeats.nextDue(LocalDate.of(2026, 12, 3), Repeat(Frequency.DAILY, count = 1)))
        // an every-Thursday task put off to Friday comes back the next Thursday, not the one after
        val due = Repeats.nextDue(LocalDate.of(2026, 12, 4), Repeat(Frequency.WEEKLY, days = listOf(4)))
        assertEquals(LocalDate.of(2026, 12, 10), due)
    }

    @Test
    fun betweenLeavesSkipsOutAndKeepsAllDay() {
        val gym = CalEvent(id = "e1", title = "Gym", start = at("2026-12-01T18:00"), end = at("2026-12-01T19:00"),
                           repeat = Repeat(Frequency.WEEKLY), skip = listOf(at("2026-12-08T18:00")))
        val times = Repeats.between(gym, at("2026-12-01T00:00"), at("2026-12-31T00:00")).map { it.start.dayOfMonth }
        assertEquals(listOf(1, 15, 22, 29), times)
        val trip = CalEvent(title = "Trip", start = at("2026-12-10T00:00"), end = at("2026-12-13T00:00"), allDay = true)
        assertEquals(1, Repeats.between(trip, at("2026-12-12T00:00"), at("2026-12-13T00:00")).size)
        assertEquals(0, Repeats.between(trip, at("2026-12-13T00:00"), at("2026-12-14T00:00")).size)
    }

    @Test
    fun changesShowAtOnceAndTickingMakesTheNextCopyOnce() {
        val plan = PlanAnswer(lists = listOf(TaskList("l1", "Tasks")),
                              tasks = listOf(TaskItem(id = "t1", listId = "l1", title = "Bins", due = LocalDate.of(2026, 12, 10), repeat = Repeat(Frequency.WEEKLY))))
        val tick = Op("doneTask", id = "t1", done = true, nextId = "t1next")
        val after = PlanLogic.apply(plan, listOf(tick, tick))
        assertEquals(2, after.tasks.size)
        val next = after.tasks.single { !it.done }
        assertEquals("t1next" to LocalDate.of(2026, 12, 17), next.id to next.due)
        assertNull(after.tasks.single { it.done }.repeat)

        val added = PlanLogic.apply(plan, listOf(Op("putTask", task = TaskItem(id = "t2", listId = "gone", title = "  Call  "))))
        assertEquals("l1" to "Call", added.tasks.last().listId to added.tasks.last().title)
    }

    @Test
    fun remindersMatchThePcsKeys() {
        val plan = PlanAnswer(
            events = listOf(CalEvent(id = "e1", title = "Dentist", start = at("2026-12-17T11:00"), end = at("2026-12-17T11:45"), remindMinutes = 60),
                            CalEvent(id = "e2", title = "Birthday", start = at("2026-12-18T00:00"), end = at("2026-12-19T00:00"), allDay = true, remindMinutes = -540)),
            tasks = listOf(TaskItem(id = "t1", title = "Bins", due = LocalDate.of(2026, 12, 17), remindAt = LocalTime.of(20, 0))),
        )
        val list = PlanLogic.reminders(plan, at("2026-12-17T00:00"), at("2026-12-19T00:00"), at("2026-12-17T00:00"))
        assertEquals(listOf("e|e1|2026-12-17T11:00", "t|t1|2026-12-17T20:00", "e|e2|2026-12-18T00:00"), list.map { it.key })
        assertEquals(listOf(at("2026-12-17T10:00"), at("2026-12-17T20:00"), at("2026-12-18T09:00")), list.map { it.at })
        // the window is (from, to]
        assertEquals(0, PlanLogic.reminders(plan, at("2026-12-17T10:00"), at("2026-12-17T19:59")).size)
    }

    @Test
    fun joiningAPcSendsOnlyWhatThePhoneAloneHas() {
        val mine = PlanAnswer(
            lists = listOf(TaskList("p1", "Tasks"), TaskList("p2", "Holiday")),
            tasks = listOf(TaskItem(id = "a", listId = "p1", title = "Mine"), TaskItem(id = "b", listId = "p2", title = "Pack"),
                           TaskItem(id = "c", listId = "p1", title = "Done here", done = true), TaskItem(id = "shared", listId = "p1", title = "Old title")),
            notes = listOf(com.athathin.plandeck.data.Note(id = "n", text = "Phone note")),
            events = listOf(CalEvent(id = "e", title = "Flight", start = at("2026-12-20T07:00"), end = at("2026-12-20T10:00"))),
        )
        val pc = PlanAnswer(lists = listOf(TaskList("l1", "tasks")), tasks = listOf(TaskItem(id = "shared", listId = "l1", title = "PC title")))
        val ops = com.athathin.plandeck.data.Repo.joinOps(mine, pc)
        assertEquals(listOf("putList", "putTask", "putTask", "putTask", "doneTask", "putNote", "putEvent"), ops.map { it.op })
        val joined = PlanLogic.apply(pc, ops)
        assertEquals(listOf("l1", "p2"), joined.lists.map { it.id })            // "Tasks" joined the PC's "tasks"
        assertEquals("l1", joined.tasks.single { it.id == "a" }.listId)
        assertEquals("PC title", joined.tasks.single { it.id == "shared" }.title) // what both have stays as the PC has it
        assertTrue(joined.tasks.single { it.id == "c" }.done)
        assertEquals(4, joined.tasks.size)
    }

    @Test
    fun pairingLink() {
        val fp = "A".repeat(43)
        val link = PairingLink.parse("plandeck://pair?v=1&pc=DESK&hosts=192.168.1.20,10.0.0.5&port=47850&fp=$fp&s=secret")!!
        assertEquals(listOf("192.168.1.20", "10.0.0.5"), link.hosts)
        assertNull(PairingLink.parse("homedeck://pair?v=1&pc=DESK&hosts=1.2.3.4&port=47840&fp=$fp&s=x"))
    }
}
