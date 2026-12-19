package com.athathin.plandeck

import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.CustomRemind
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.Text
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/** Reminders of one's own ("Custom…"): the same minutes as the PC's CustomRemind. */
class CustomRemindTest {
    @Test
    fun timedReminderInItsBiggestUnit() {
        assertEquals(90 to 0, CustomRemind.split(90))
        assertEquals(2 to 1, CustomRemind.split(120))
        assertEquals(3 to 2, CustomRemind.split(3 * 1440))
        assertEquals(2 to 3, CustomRemind.split(2 * 10080))
        assertEquals("2 weeks before", Text.remind(2 * 10080, false))
        assertEquals("3 days before", Text.remind(3 * 1440, false))
        assertEquals("90 minutes before", Text.remind(90, false))
    }

    @Test
    fun allDayReminderDaysBeforeAtATime() {
        assertEquals(-450, CustomRemind.allDay(0, LocalTime.of(7, 30)))
        assertEquals(900, CustomRemind.allDay(1, LocalTime.of(9, 0)))
        assertEquals(3240, CustomRemind.allDay(3, LocalTime.of(18, 0)))
        assertEquals(0 to LocalTime.of(7, 30), CustomRemind.splitAllDay(-450))
        assertEquals(3 to LocalTime.of(18, 0), CustomRemind.splitAllDay(3240))
        assertEquals(1 to LocalTime.MIDNIGHT, CustomRemind.splitAllDay(1440))
        // was "The day before at …" for every reminder before the day
        assertEquals("3 days before at " + Text.time(LocalTime.of(18, 0)), Text.remind(3240, true))
        assertEquals("The day before at " + Text.time(LocalTime.of(18, 0)), Text.remind(360, true))
    }

    @Test
    fun customReminderComesDue() {
        val start = LocalDateTime.of(2027, 1, 20, 15, 0)
        val e = CalEvent(id = "e1", title = "Trip", start = start, end = start.plusHours(1), remindMinutes = 10 * 1440 + 180)
        val due = PlanLogic.reminders(PlanAnswer(events = listOf(e)), LocalDateTime.of(2027, 1, 10, 11, 59), LocalDateTime.of(2027, 1, 10, 12, 0, 5))
        assertEquals(listOf("e|e1|2027-01-20T15:00"), due.map { it.key })
    }
}
