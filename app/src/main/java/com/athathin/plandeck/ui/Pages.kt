package com.athathin.plandeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.CalendarView
import com.athathin.plandeck.Editing
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.Checklist
import com.athathin.plandeck.data.Note
import com.athathin.plandeck.data.Occurrence
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.QuickParse
import com.athathin.plandeck.data.Repeats
import com.athathin.plandeck.data.TaskItem
import com.athathin.plandeck.data.Text
import java.time.DayOfWeek
import kotlin.math.abs
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val pagePadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)

// ---------- Today ----------

@Composable
fun TodayPage(vm: MainViewModel, plan: PlanAnswer) {
    val today = LocalDate.now()
    val now = LocalDateTime.now()
    val events = remember(plan, today) { PlanLogic.onDay(plan, today) }
    val tasks = remember(plan, today) { PlanLogic.dueOn(plan, today) }
    val tomorrow = remember(plan, today) { PlanLogic.onDay(plan, today.plusDays(1)) to PlanLogic.dueOn(plan, today.plusDays(1), today) }
    val coming = remember(plan, today) {
        PlanLogic.between(plan, today.plusDays(2).atStartOfDay(), today.plusDays(8).atStartOfDay()).filter { !PlanLogic.routine(it.event) }.take(12)
    }

    LazyColumn(contentPadding = pagePadding) {
        item {
            Text(Text.longDay(today), color = Pd.Muted, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        }
        if (events.isEmpty() && tasks.isEmpty()) item { Empty("Nothing planned today") }
        items(events, key = { "e" + it.event.id + it.start }) { EventRow(it, past = !it.allDay && it.end <= now) { openEvent(vm, it) } }
        if (tasks.isNotEmpty()) item { SectionTitle("Tasks") }
        items(tasks, key = { "t" + it.id }) { TaskRow(vm, plan, it, today) }

        if (tomorrow.first.isNotEmpty() || tomorrow.second.isNotEmpty()) {
            item { SectionTitle("Tomorrow") }
            items(tomorrow.first, key = { "te" + it.event.id + it.start }) { EventRow(it) { openEvent(vm, it) } }
            items(tomorrow.second, key = { "tt" + it.id }) { TaskRow(vm, plan, it, today) }
        }
        if (coming.isNotEmpty()) {
            item { SectionTitle("Coming up") }
            items(coming, key = { "c" + it.event.id + it.start }) { EventRow(it, showDay = true) { openEvent(vm, it) } }
        }
    }
}

fun openEvent(vm: MainViewModel, o: Occurrence) {
    if (PlanLogic.isExtra(o.event)) {
        vm.message = if (o.event.id.startsWith("birthday:")) "${o.event.title}: from your contacts." else "${o.event.title}: a public holiday (Settings › Calendar)."
        return
    }
    vm.editing = Editing.Event(o.event, isNew = false, occurrence = if (o.event.repeat?.repeats == true) o.start else null)
}

@Composable
fun EventRow(o: Occurrence, showDay: Boolean = false, past: Boolean = false, onClick: () -> Unit) {
    val e = o.event
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Pd.Panel).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(Palette.strongColor(e.color).copy(alpha = if (past) 0.4f else 1f)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, color = if (past) Pd.Faint else Pd.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = listOfNotNull(
                if (showDay) Text.day(o.start.toLocalDate()) else null,
                Text.span(o),
                e.location.ifEmpty { null },
            ).joinToString("  ·  ")
            Text(detail, color = Pd.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (e.repeat?.repeats == true) Icon(Icons.Filled.Repeat, contentDescription = "Repeats", tint = Pd.Faint, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun TaskRow(vm: MainViewModel, plan: PlanAnswer, t: TaskItem, today: LocalDate = LocalDate.now(), showList: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Pd.Panel)
            .clickable { vm.editing = Editing.Task(t, isNew = false) }.padding(start = 2.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.tick(t) }) {
            if (t.done) Icon(Icons.Filled.CheckCircle, contentDescription = "Done: ${t.title}", tint = Pd.Accent)
            else Icon(Icons.Outlined.Circle, contentDescription = "Tick off ${t.title}", tint = Pd.Muted)
        }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(t.title, color = if (t.done) Pd.Faint else Pd.Text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                 textDecoration = if (t.done) TextDecoration.LineThrough else null)
            val late = !t.done && t.due != null && t.due < today
            val detail = listOfNotNull(
                t.due?.let { (if (late) "Overdue · " else "") + Text.day(it, today) + (t.remindAt?.let { r -> " " + Text.time(r) } ?: "") },
                if (t.repeat?.repeats == true) Repeats.describe(t.repeat) else null,
                if (t.steps.isNotEmpty()) "${t.steps.count { it.done }} of ${t.steps.size} steps" else null,
                if (showList && plan.lists.size > 1) plan.lists.firstOrNull { it.id == t.listId }?.name else null,
                if (t.notes.isNotBlank()) t.notes.lineSequence().first().take(60) else null,
            ).joinToString("  ·  ")
            if (detail.isNotEmpty()) Text(detail, color = if (late) Pd.Bad else Pd.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { vm.star(t) }) {
            if (t.important) Icon(Icons.Filled.Star, contentDescription = "Important: ${t.title}", tint = Pd.Star)
            else Icon(Icons.Outlined.StarOutline, contentDescription = "Mark important", tint = Pd.Faint)
        }
    }
}

// ---------- Calendar ----------

@Composable
fun CalendarPage(vm: MainViewModel, plan: PlanAnswer) {
    val month = vm.calendarMonth
    val selected = vm.calendarDay
    val today = LocalDate.now()
    val gridStart = month.atDay(1).let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
    val weeks = ((month.atEndOfMonth().toEpochDay() - gridStart.toEpochDay()) / 7 + 1).toInt()
    val byDay = remember(plan, month) {
        val map = HashMap<LocalDate, MutableList<Occurrence>>()
        for (o in PlanLogic.between(plan, gridStart.atStartOfDay(), gridStart.plusDays(weeks * 7L).atStartOfDay())) {
            var d = o.start.toLocalDate()
            val last = if (o.end > o.start) o.end.minusNanos(1).toLocalDate() else d
            while (d <= last) {
                map.getOrPut(d) { mutableListOf() } += o
                d = d.plusDays(1)
            }
        }
        map
    }
    val tasksByDay = remember(plan) { plan.tasks.filter { !it.done && it.due != null }.groupBy { it.due!! } }
    val dayEvents = remember(plan, selected) { PlanLogic.onDay(plan, selected) }
    val dayTasks = remember(plan, selected) { plan.tasks.filter { it.due == selected }.sortedBy { it.done } }

    when (vm.calendarView) {
        CalendarView.Week -> { WeekList(vm, plan); return }
        CalendarView.Year -> { YearGrid(vm, plan); return }
        CalendarView.Month -> {}
    }
    LazyColumn(contentPadding = pagePadding, modifier = Modifier.swipe { d ->
        vm.calendarDay = selected.plusDays(d)
        vm.calendarMonth = YearMonth.from(vm.calendarDay)
    }) {
        item { CalendarHeader(vm, Text.month(month), "month", month != YearMonth.now() || selected != today) { vm.calendarMonth = month.plusMonths(it) } }
        item {
            Column(Modifier.swipe { vm.calendarMonth = month.plusMonths(it) }.clip(RoundedCornerShape(14.dp)).background(Pd.Panel).padding(6.dp)) {
                Row {
                    for (d in DayOfWeek.entries) Text(Text.weekdayShort(d).take(2), color = Pd.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                                                       textAlign = TextAlign.Center)
                }
                for (w in 0 until weeks) Row {
                    for (i in 0 until 7) {
                        val day = gridStart.plusDays(w * 7L + i)
                        DayCell(day, inMonth = YearMonth.from(day) == month, today = day == today, selected = day == selected,
                                events = byDay[day].orEmpty(), tasks = tasksByDay[day]?.size ?: 0, modifier = Modifier.weight(1f)) {
                            vm.calendarDay = day
                            if (YearMonth.from(day) != month) vm.calendarMonth = YearMonth.from(day)
                        }
                    }
                }
            }
        }
        item { SectionTitle(Text.day(selected, today) + if (Text.day(selected, today).length < 10) "  ·  " + Text.dayMonthYear(selected) else "") }
        if (dayEvents.isEmpty() && dayTasks.isEmpty()) item { Empty("Nothing on this day") }
        items(dayEvents, key = { "e" + it.event.id + it.start }) { EventRow(it) { openEvent(vm, it) } }
        items(dayTasks, key = { "t" + it.id }) { TaskRow(vm, plan, it, today) }
    }
}

/**
 * Swiping sideways steps through time: left = next (+1), right = previous (-1). Vertical scrolling still works; an inner
 * swipe area (the month grid inside the day list) wins over an outer one.
 */
fun Modifier.swipe(step: (Long) -> Unit): Modifier = composed {
    // the gesture lives on between swipes: it always calls the latest step (which knows the current day/month)
    val current by rememberUpdatedState(step)
    pointerInput(Unit) {
        val far = 64.dp.toPx()
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = { if (abs(total) > far) current(if (total < 0) 1 else -1) },
            onDragCancel = { total = 0f },
        ) { change, amount ->
            change.consume()
            total += amount
        }
    }
}

/** Week / Month / Year with Today (when away from it) and the arrows, then the title; [step] gets -1 or +1. */
@Composable
private fun CalendarHeader(vm: MainViewModel, title: String, unit: String, awayFromToday: Boolean, step: (Long) -> Unit) {
    // the arrows sit with Week / Month / Year: they step through those, not through days
    Row(verticalAlignment = Alignment.CenterVertically) {
        ViewSwitch(vm, Modifier.weight(1f))
        if (awayFromToday) TextButton(onClick = { vm.calendarMonth = YearMonth.now(); vm.calendarDay = LocalDate.now() }) { Text("Today") }
        IconButton(onClick = { step(-1) }) { Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous $unit", tint = Pd.Muted) }
        IconButton(onClick = { step(1) }) { Icon(Icons.Filled.ChevronRight, contentDescription = "Next $unit", tint = Pd.Muted) }
    }
    Text(title, color = Pd.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
         modifier = Modifier.fillMaxWidth().swipe(step).padding(start = 4.dp, top = 4.dp, bottom = 8.dp))
}

@Composable
private fun ViewSwitch(vm: MainViewModel, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (v in CalendarView.entries) ListChip(v.name, vm.calendarView == v) { vm.calendarView = v }
    }
}

/** Twelve small months; a day with something on it is tinted (stronger the more it has). A tap opens it in the month. */
@Composable
private fun YearGrid(vm: MainViewModel, plan: PlanAnswer) {
    val today = LocalDate.now()
    val year = vm.calendarMonth.year
    val busy = remember(plan, year) {
        val map = HashMap<LocalDate, Int>()
        val from = LocalDate.of(year, 1, 1)
        for (o in PlanLogic.between(plan, from.atStartOfDay(), from.plusYears(1).atStartOfDay())) {
            var d = maxOf(o.start.toLocalDate(), from)
            val last = if (o.end > o.start) o.end.minusNanos(1).toLocalDate() else o.start.toLocalDate()
            while (d <= last && d.year == year) { map.merge(d, 1, Int::plus); d = d.plusDays(1) }
        }
        for (t in plan.tasks) if (!t.done && t.due?.year == year) map.merge(t.due, 1, Int::plus)
        map
    }
    fun open(day: LocalDate) {
        vm.calendarDay = day
        vm.calendarMonth = YearMonth.from(day)
        vm.calendarView = CalendarView.Month
    }
    LazyColumn(contentPadding = pagePadding, modifier = Modifier.swipe { vm.calendarMonth = vm.calendarMonth.plusYears(it) }) {
        item { CalendarHeader(vm, year.toString(), "year", year != today.year) { vm.calendarMonth = vm.calendarMonth.plusYears(it) } }
        items((1..12).chunked(2), key = { "y$year-${it.first()}" }) { pair ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in pair) SmallMonth(YearMonth.of(year, m), busy, today, Modifier.weight(1f), ::open)
            }
        }
    }
}

@Composable
private fun SmallMonth(month: YearMonth, busy: Map<LocalDate, Int>, today: LocalDate, modifier: Modifier, onDay: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Pd.Panel).padding(8.dp)) {
        Text(month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
             color = if (YearMonth.from(today) == month) Pd.AccentSoft else Pd.Text,
             modifier = Modifier.clickable { onDay(if (YearMonth.from(today) == month) today else first) }.padding(start = 2.dp, bottom = 4.dp))
        for (w in 0 until (offset + month.lengthOfMonth() + 6) / 7) Row {
            for (i in 0 until 7) {
                val n = w * 7 + i - offset + 1
                Box(Modifier.weight(1f).aspectRatio(1f).padding(1.dp), contentAlignment = Alignment.Center) {
                    if (n in 1..month.lengthOfMonth()) {
                        val day = month.atDay(n)
                        val count = busy[day] ?: 0
                        val isToday = day == today
                        Box(
                            Modifier.fillMaxSize().clip(CircleShape)
                                .background(if (isToday) Pd.Accent else if (count > 0) Pd.Accent.copy(alpha = minOf(0.25f + count * 0.15f, 0.7f)) else Color.Transparent)
                                .clickable { onDay(day) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(n.toString(), fontSize = 9.5.sp, color = if (isToday) Color.White else if (count > 0) Pd.Text else Pd.Muted,
                                 fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}

/** The week of the picked day, day by day: events and the tasks due (Monday first). */
@Composable
private fun WeekList(vm: MainViewModel, plan: PlanAnswer) {
    val today = LocalDate.now()
    val first = vm.calendarDay.minusDays((vm.calendarDay.dayOfWeek.value - 1).toLong())
    val last = first.plusDays(6)
    val days = remember(plan, first) {
        (0L..6L).map { first.plusDays(it) }.map { d -> Triple(d, PlanLogic.onDay(plan, d), plan.tasks.filter { it.due == d }.sortedBy { it.done }) }
    }
    LazyColumn(contentPadding = pagePadding, modifier = Modifier.swipe {
        vm.calendarDay = vm.calendarDay.plusWeeks(it)
        vm.calendarMonth = YearMonth.from(vm.calendarDay)
    }) {
        item {
            val title = if (first.month == last.month) "${first.dayOfMonth} – ${Text.dayMonthYear(last)}" else "${Text.dayMonthYear(first)} – ${Text.dayMonthYear(last)}"
            CalendarHeader(vm, title, "week", today !in first..last) {
                vm.calendarDay = vm.calendarDay.plusWeeks(it)
                vm.calendarMonth = YearMonth.from(vm.calendarDay)
            }
        }
        for ((day, events, tasks) in days) {
            item(key = "h$day") {
                SectionTitle(Text.weekdayLong(day.dayOfWeek) + "  ·  " + Text.dayMonthYear(day),
                             color = if (day == today) Pd.AccentSoft else Pd.Muted,
                             modifier = Modifier.clickable { vm.calendarDay = day })
            }
            if (events.isEmpty() && tasks.isEmpty()) item(key = "n$day") {
                Text("Nothing planned", color = Pd.Faint, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
            }
            items(events, key = { "e$day" + it.event.id + it.start }) { EventRow(it) { openEvent(vm, it) } }
            items(tasks, key = { "t$day" + it.id }) { TaskRow(vm, plan, it, today) }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, inMonth: Boolean, today: Boolean, selected: Boolean, events: List<Occurrence>, tasks: Int,
                    modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.aspectRatio(0.82f).padding(2.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) Pd.Accent.copy(alpha = 0.28f) else Color.Transparent)
            .clickable(onClick = onClick).padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (today) Pd.Accent else Color.Transparent), contentAlignment = Alignment.Center) {
            Text(day.dayOfMonth.toString(), fontSize = 13.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                 color = if (today) Color.White else if (inMonth) Pd.Text else Pd.Faint)
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (o in events.distinctBy { it.event.id }.take(3)) Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.strongColor(o.event.color)))
            if (tasks > 0 && events.size < 3) Box(Modifier.size(5.dp).border(1.dp, Pd.Muted, CircleShape))
        }
    }
}

// ---------- Tasks ----------

@Composable
fun TasksPage(vm: MainViewModel, plan: PlanAnswer) {
    val choice = vm.taskList
    val today = LocalDate.now()
    var newTitle by remember { mutableStateOf("") }
    var showDone by remember { mutableStateOf(false) }
    var addingList by remember { mutableStateOf(false) }
    if (choice != null && !choice.startsWith("*") && plan.lists.none { it.id == choice }) vm.taskList = null

    val shown = remember(plan, choice) {
        val open = PlanLogic.openTasks(plan)
        when (choice) {
            null -> open
            "*important" -> open.filter { it.important }
            "*planned" -> open.filter { it.due != null }
            else -> open.filter { it.listId == choice }
        }
    }
    val done = remember(plan, choice) {
        plan.tasks.filter { it.done && (choice == null || choice.startsWith("*") || it.listId == choice) }
            .sortedByDescending { it.doneAt }.take(50)
    }

    LazyColumn(contentPadding = pagePadding) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ListChip("All", choice == null) { vm.taskList = null }
                ListChip("★ Important", choice == "*important") { vm.taskList = "*important" }
                ListChip("Planned", choice == "*planned") { vm.taskList = "*planned" }
                for (l in plan.lists) ListChip(l.name, choice == l.id) { vm.taskList = l.id }
                ListChip("+ List", false) { addingList = true }
            }
        }
        item {
            fun add() {
                if (newTitle.isBlank()) return
                // "pay rent friday 9am": the day and time become the due day and the reminder
                val p = QuickParse.parse(newTitle.trim())
                val base = newTask(plan, choice)
                vm.saveTask(base.copy(title = p.title.ifEmpty { newTitle.trim() }, due = p.date ?: base.due, remindAt = p.start))
                newTitle = ""
            }
            OutlinedTextField(
                value = newTitle, onValueChange = { newTitle = it },
                placeholder = { Text("Add a task (\"call mum fri 6pm\")") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                trailingIcon = { if (newTitle.isNotBlank()) IconButton(onClick = { add() }) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Add", tint = Pd.Accent) } },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, tint = Pd.Muted) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            )
        }
        if (shown.isEmpty()) item { Empty(if (done.isEmpty()) "No tasks here yet" else "All done") }
        items(shown, key = { it.id }) { TaskRow(vm, plan, it, today, showList = choice == null || choice.startsWith("*")) }
        if (done.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { showDone = !showDone }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Completed (${done.size})", color = Pd.Muted)
                    Icon(if (showDone) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = Pd.Muted,
                         modifier = Modifier.padding(top = 12.dp))
                }
            }
            if (showDone) items(done, key = { "d" + it.id }) { TaskRow(vm, plan, it, today) }
        }
    }

    if (addingList) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingList = false },
            containerColor = Pd.Panel,
            title = { Text("New list") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("Name") },
                                  keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { vm.taskList = vm.addList(name); addingList = false }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { addingList = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ListChip(text: String, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected = selected, onClick = onClick, label = { Text(text) },
    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Pd.Accent.copy(alpha = 0.35f), selectedLabelColor = Pd.Text, labelColor = Pd.Muted),
)

// ---------- Notes ----------

@Composable
fun NotesPage(vm: MainViewModel, plan: PlanAnswer) {
    var query by remember { mutableStateOf("") }
    val notes = remember(plan, query) {
        plan.notes.filter { query.isBlank() || it.text.contains(query.trim(), ignoreCase = true) }
            .sortedWith(compareBy<Note> { !it.pinned }.thenByDescending { it.updated })
    }
    Column(Modifier.fillMaxSize()) {
        if (plan.notes.size > 6) OutlinedTextField(
            value = query, onValueChange = { query = it }, placeholder = { Text("Search notes") }, singleLine = true,
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        )
        if (notes.isEmpty()) Empty(if (plan.notes.isEmpty()) "No notes yet" else "No note has that")
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(160.dp),
            contentPadding = pagePadding,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalItemSpacing = 10.dp,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(notes, key = { it.id }) { n ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.tintColor(n.color))
                        .clickable { vm.editing = Editing.NoteText(n, isNew = false) },
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Palette.strongColor(n.color)))
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Text(n.title, color = Pd.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2,
                                 overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (n.pinned) Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = Pd.Muted, modifier = Modifier.size(14.dp))
                            if (n.onDesktop) Icon(Icons.Filled.DesktopWindows, contentDescription = "On the PC's desktop", tint = Pd.Muted,
                                                  modifier = Modifier.padding(start = 4.dp).size(14.dp))
                        }
                        NoteLines(n) { i -> vm.saveNote(n.copy(text = Checklist.toggleLine(n.text, i))) }
                        val foot = listOfNotNull(n.updated?.let { Text.day(it.toLocalDate()) }, PlanLogic.checklistCount(n.text)).joinToString("  ·  ")
                        if (foot.isNotEmpty()) Text(foot, color = Pd.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

/** A note card's text after the title; checklist lines tick when tapped. */
@Composable
fun NoteLines(n: Note, maxLines: Int = 9, onTick: (Int) -> Unit) {
    val lines = n.text.split('\n').withIndex().drop(1).dropWhile { it.value.isBlank() }.toList()
    if (lines.isEmpty()) return
    Column(Modifier.padding(top = 4.dp)) {
        for ((i, line) in lines.take(maxLines)) {
            val t = line.trimStart()
            val box = t.firstOrNull()?.let(Checklist::isBox) == true
            if (box) {
                val ticked = t[0] == Checklist.TICKED
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onTick(i) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (ticked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, contentDescription = if (ticked) "Untick" else "Tick",
                         tint = if (ticked) Pd.Accent else Pd.Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t.drop(1).trimStart(), color = if (ticked) Pd.Faint else Pd.Text.copy(alpha = 0.85f), fontSize = 13.sp,
                         textDecoration = if (ticked) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            } else Text(line, color = Pd.Text.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (lines.size > maxLines) Text("…", color = Pd.Muted, fontSize = 13.sp)
    }
}

// ---------- new items ----------

/** A new task for the chosen list (Planned: due today; Important: starred). */
fun newTask(plan: PlanAnswer, choice: String?): TaskItem {
    val list = plan.lists.firstOrNull { it.id == choice }?.id ?: plan.lists.firstOrNull()?.id.orEmpty()
    return TaskItem(listId = list, important = choice == "*important", due = if (choice == "*planned") LocalDate.now() else null,
                    created = LocalDateTime.now().withNano(0))
}

/** A new event on [day]: the next whole hour today, 9:00 on another day, an hour long, reminded 15 minutes before. */
fun newEvent(day: LocalDate): CalEvent {
    val now = LocalDateTime.now()
    val start = if (day == now.toLocalDate()) now.withMinute(0).withSecond(0).withNano(0).plusHours(1).let { if (it.toLocalDate() != day) day.atTime(23, 0) else it }
                else day.atTime(LocalTime.of(9, 0))
    return CalEvent(start = start, end = start.plusHours(1), remindMinutes = 15)
}
