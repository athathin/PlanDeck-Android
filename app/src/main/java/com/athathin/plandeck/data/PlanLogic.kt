package com.athathin.plandeck.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * What the phone does with the plan: the phone's changes on top of what the PC last sent (the same rules as the PC's
 * Snapshot.Apply, so the screen shows at once what the PC will have), and what is on a day.
 */
object PlanLogic {
    /** The plan as the phone shows it: what the PC sent with the changes not sent yet on top. */
    fun apply(plan: PlanAnswer, ops: List<Op>): PlanAnswer {
        if (ops.isEmpty()) return plan
        val lists = plan.lists.toMutableList()
        val tasks = plan.tasks.toMutableList()
        val notes = plan.notes.toMutableList()
        val events = plan.events.toMutableList()

        fun tick(i: Int, done: Boolean, nextId: String?) {
            val t = tasks[i]
            if (t.done == done) return
            tasks[i] = t.copy(done = done, doneAt = if (done) LocalDateTime.now().withNano(0) else null)
            val rule = t.repeat
            if (!done || rule == null || !rule.repeats) return
            val due = t.due ?: LocalDate.now()
            val nextDue = Repeats.nextDue(due, rule) ?: return
            tasks[i] = tasks[i].copy(repeat = null)
            val left = rule.count?.let { if (it > 1) it - 1 else null }
            if (tasks.none { it.id == nextId })
                tasks += t.copy(id = nextId ?: newId(), due = nextDue, done = false, doneAt = null, repeat = rule.copy(count = left), created = null,
                                steps = t.steps.map { Step(title = it.title) })
        }

        for (op in ops) when (op.op) {
            "putTask" -> op.task?.let { t ->
                val fixed = t.copy(listId = if (lists.any { it.id == t.listId }) t.listId else lists.firstOrNull()?.id.orEmpty(),
                                   title = t.title.trim().ifEmpty { "Untitled task" })
                val i = tasks.indexOfFirst { it.id == t.id }
                if (i >= 0) {
                    val wasDone = tasks[i].done
                    tasks[i] = fixed.copy(done = wasDone, doneAt = tasks[i].doneAt)
                    tick(i, fixed.done, op.nextId)
                } else {
                    tasks += fixed.copy(done = false, doneAt = null)
                    tick(tasks.size - 1, fixed.done, op.nextId)
                }
            }
            "doneTask" -> {
                val i = tasks.indexOfFirst { it.id == op.id }
                if (i >= 0 && op.done != null) tick(i, op.done, op.nextId)
            }
            "deleteTask" -> tasks.removeAll { it.id == op.id }
            "putNote" -> op.note?.let { n ->
                val i = notes.indexOfFirst { it.id == n.id }
                if (i >= 0) notes[i] = n.copy(onDesktop = notes[i].onDesktop, created = notes[i].created) else notes += n
            }
            "deleteNote" -> notes.removeAll { it.id == op.id }
            "putEvent" -> op.event?.let { e ->
                val fixed = e.copy(title = e.title.trim().ifEmpty { "(No title)" }, end = if (e.end < e.start) e.start else e.end)
                val i = events.indexOfFirst { it.id == e.id }
                if (i >= 0) events[i] = fixed.copy(uid = events[i].uid, replacesStart = events[i].replacesStart) else events += fixed
            }
            "deleteEvent" -> events.removeAll { it.id == op.id }
            "skipEvent" -> {
                val i = events.indexOfFirst { it.id == op.id }
                if (i >= 0 && op.start != null && op.start !in events[i].skip) events[i] = events[i].copy(skip = events[i].skip + op.start)
            }
            "putList" -> op.list?.let { l ->
                val i = lists.indexOfFirst { it.id == l.id }
                if (i >= 0) lists[i] = l else lists += l
            }
        }
        return plan.copy(lists = lists, tasks = tasks, notes = notes, events = events)
    }

    /** Every time an event happens on [day] (all-day ones first), in order. */
    fun onDay(plan: PlanAnswer, day: LocalDate): List<Occurrence> =
        between(plan, day.atStartOfDay(), day.plusDays(1).atStartOfDay())

    fun between(plan: PlanAnswer, from: LocalDateTime, to: LocalDateTime): List<Occurrence> =
        (plan.events.flatMap { Repeats.between(it, from, to) } + extras(from, to)).sortedWith(compareBy({ !it.allDay }, { it.start }, { it.event.title }))

    /** Shown in the calendar but not part of the plan: public holidays, birthdays from the phone's contacts (set at start). */
    @Volatile
    var extras: (LocalDateTime, LocalDateTime) -> List<Occurrence> = { _, _ -> emptyList() }

    /** A holiday or a birthday: shown, never changed. */
    fun isExtra(e: CalEvent) = e.id.startsWith("holiday:") || e.id.startsWith("birthday:")

    /** "2 of 5 done" for a note with checklist items (☐ / ☑ at a line's start), or null. */
    fun checklistCount(text: String): String? {
        var open = 0
        var ticked = 0
        for (line in text.lineSequence()) {
            val t = line.trimStart()
            if (t.startsWith(Checklist.OPEN)) open++ else if (t.startsWith(Checklist.TICKED)) ticked++
        }
        return if (open + ticked == 0) null else "$ticked of ${open + ticked} done"
    }

    /** Open tasks due on [day] (with the overdue ones when it is today). */
    fun dueOn(plan: PlanAnswer, day: LocalDate, today: LocalDate = LocalDate.now()): List<TaskItem> =
        plan.tasks.filter { !it.done && it.due != null && (it.due == day || day == today && it.due < today) }
            .sortedWith(compareBy({ it.due }, { it.remindAt == null }, { it.remindAt }, { !it.important }, { it.title.lowercase() }))

    /** Open tasks in the order the phone lists them: overdue and due first, then important, then the rest (newest first). */
    fun openTasks(plan: PlanAnswer, listId: String? = null): List<TaskItem> =
        plan.tasks.filter { !it.done && (listId == null || it.listId == listId) }
            .sortedWith(compareBy<TaskItem>({ it.due == null }, { it.due }, { !it.important }).thenByDescending { it.created })

    /** Daily and weekday events (commute, gym) left out of "Coming up", as on the PC's Today page. */
    fun routine(e: CalEvent): Boolean {
        val r = e.repeat ?: return false
        return r.every == Frequency.DAILY && r.interval <= 1 || r.every == Frequency.WEEKLY && r.interval <= 1 && r.days.size >= 5
    }

    // ---------- reminders ----------

    data class Reminder(val key: String, val at: LocalDateTime, val title: String, val detail: String, val taskId: String? = null, val eventId: String? = null)

    private val keyTime = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    fun eventKey(e: CalEvent, start: LocalDateTime) = "e|${e.id}|${keyTime.format(start)}"
    fun taskKey(t: TaskItem, at: LocalDateTime) = "t|${t.id}|${keyTime.format(at)}"

    /** The reminders with a time in (from, to], in order (the same keys as the PC uses). */
    fun reminders(plan: PlanAnswer, from: LocalDateTime, to: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): List<Reminder> {
        val list = mutableListOf<Reminder>()
        for (e in plan.events) {
            val minutes = e.remindMinutes ?: continue
            for (o in Repeats.between(e, from.plusMinutes(minutes.toLong()), to.plusMinutes(minutes.toLong()).plusSeconds(1))) {
                val at = o.start.minusMinutes(minutes.toLong())
                if (at <= from || at > to) continue
                list += forEvent(o, at, now)
            }
        }
        for (t in plan.tasks) {
            if (t.done || t.due == null || t.remindAt == null) continue
            val at = t.due.atTime(t.remindAt)
            if (at <= from || at > to) continue
            list += forTask(t, at, plan)
        }
        return list.sortedBy { it.at }
    }

    /** A snoozed reminder from its key, shown again now (null when its event or task is gone or done). */
    fun find(plan: PlanAnswer, key: String, now: LocalDateTime = LocalDateTime.now()): Reminder? {
        val parts = key.split('|')
        if (parts.size != 3) return null
        val time = runCatching { LocalDateTime.parse(parts[2]) }.getOrNull() ?: return null
        if (parts[0] == "e") plan.events.firstOrNull { it.id == parts[1] }?.let { return forEvent(Occurrence(it, time, time.plus(it.length)), now, now).copy(key = key) }
        if (parts[0] == "t") plan.tasks.firstOrNull { it.id == parts[1] && !it.done }?.let { return forTask(it, now, plan).copy(key = key) }
        return null
    }

    private fun forEvent(o: Occurrence, at: LocalDateTime, now: LocalDateTime): Reminder {
        val e = o.event
        val day = Text.day(o.start.toLocalDate(), now.toLocalDate())
        var detail = if (o.allDay) "$day, all day" else "$day ${Text.span(o)}"
        if (!o.allDay && o.start > now) detail += "  ·  in ${Text.until(Duration.between(now, o.start))}"
        if (e.location.isNotEmpty()) detail += "  ·  ${e.location}"
        return Reminder(eventKey(e, o.start), at, e.title, detail, eventId = e.id)
    }

    private fun forTask(t: TaskItem, at: LocalDateTime, plan: PlanAnswer): Reminder {
        var detail = "Task" + (t.due?.let { ", due " + Text.day(it).lowercase() } ?: "")
        plan.lists.firstOrNull { it.id == t.listId }?.let { if (plan.lists.size > 1) detail += "  ·  ${it.name}" }
        return Reminder(taskKey(t, at), at, t.title, detail, taskId = t.id)
    }
}
