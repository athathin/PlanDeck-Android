package com.athathin.plandeck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.athathin.plandeck.Editing
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.CustomRemind
import com.athathin.plandeck.data.Frequency
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.Repeat
import com.athathin.plandeck.data.Repeats
import com.athathin.plandeck.data.Step
import com.athathin.plandeck.data.Text
import com.athathin.plandeck.data.pcNumber
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** A whole-screen editor with a bar on top (×, the title, Save). */
@Composable
private fun EditorFrame(title: String, onClose: () -> Unit, onSave: (() -> Unit)?, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(color = Pd.Background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = Pd.Muted) }
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Pd.Text, modifier = Modifier.weight(1f))
                    actions()
                    if (onSave != null) Button(onClick = onSave, modifier = Modifier.padding(end = 8.dp)) { Text("Save") }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 40.dp)) { content() }
            }
        }
    }
}

/** While an editor is open, something else opening (a widget's button) saves it first. */
@Composable
private fun SaveWhenReplaced(vm: MainViewModel, save: () -> Unit) {
    val latest by rememberUpdatedState(save)
    DisposableEffect(Unit) {
        val mine = { latest() }
        vm.saveOpenEditor = mine
        onDispose { if (vm.saveOpenEditor === mine) vm.saveOpenEditor = null }
    }
}

/** The first field of something new: ready to type in, with the keyboard up. */
@Composable
private fun Modifier.typeAtOnce(isNew: Boolean): Modifier {
    val focus = remember { FocusRequester() }
    if (isNew) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    return focusRequester(focus)
}

/** A row that shows a setting and opens its choices. */
@Composable
private fun Field(label: String, value: String, onClick: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pd.Muted, fontSize = 14.sp, modifier = Modifier.width(110.dp))
        Text(value, color = Pd.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** [Field] with a menu of choices. */
@Composable
private fun <T> Choice(label: String, value: String, options: List<Pair<String, T>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Field(label, value, onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((text, v) in options) DropdownMenuItem(text = { Text(text) }, onClick = { open = false; onPick(v) })
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pd.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Pd.Accent))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state, showModeToggle = false) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, Text.use24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pd.Panel,
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Custom…" in the reminder list (not a real number of minutes). */
private const val CUSTOM = Int.MIN_VALUE

/** A reminder of one's own: so many minutes/hours/days/weeks before, or for an all-day event, so many days before at a time. */
@Composable
private fun CustomRemindDialog(current: Int?, allDay: Boolean, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val (startDays, startAt) = CustomRemind.splitAllDay(current ?: -540)
    val (startAmount, startUnit) = CustomRemind.split(if (current != null && current > 0) current else 15)
    var amount by remember { mutableStateOf((if (allDay) startDays else startAmount).toString()) }
    var unit by remember { mutableIntStateOf(startUnit) }
    var at by remember { mutableStateOf(startAt) }
    var unitOpen by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Pd.Panel,
        title = { Text("Custom reminder") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(4); problem = null }, singleLine = true,
                                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(76.dp))
                    if (allDay) {
                        Text("days before, at", color = Pd.Text, modifier = Modifier.padding(horizontal = 8.dp))
                        TextButton(onClick = { pickTime = true }) { Text(Text.time(at), fontSize = 15.sp) }
                    } else {
                        Box {
                            TextButton(onClick = { unitOpen = true }) { Text(CustomRemind.units[unit].first + " ▾", fontSize = 15.sp) }
                            DropdownMenu(expanded = unitOpen, onDismissRequest = { unitOpen = false }) {
                                CustomRemind.units.forEachIndexed { i, (name, _) -> DropdownMenuItem(text = { Text(name) }, onClick = { unit = i; unitOpen = false; problem = null }) }
                            }
                        }
                        Text("before", color = Pd.Text)
                    }
                }
                if (allDay) Text("0 days before is on the day itself.", color = Pd.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                problem?.let { Text(it, color = Pd.Bad, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = amount.toIntOrNull()
                val minutes = n?.let { if (allDay) it.toLong() * 1440 else it.toLong() * CustomRemind.units[unit].second }
                when {
                    n == null -> problem = "Type a whole number, like 3."
                    minutes!! > CustomRemind.MAX_MINUTES -> problem = "A reminder can be up to a year before."
                    else -> { onPick(if (allDay) CustomRemind.allDay(n, at) else minutes.toInt()); onDismiss() }
                }
            }) { Text("Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickTime) TimeDialog(at, { at = it }) { pickTime = false }
}

/** The repeat choices for something on [day], with the current rule kept when it is one the list doesn't have. */
private fun repeatOptions(day: LocalDate, current: Repeat?): List<Pair<String, Repeat?>> {
    val simple = listOf<Pair<String, Repeat?>>(
        "Doesn't repeat" to null,
        "Every day" to Repeat(Frequency.DAILY),
        "Every weekday" to Repeat(Frequency.WEEKLY, days = listOf(1, 2, 3, 4, 5)),
        "Every week on ${Text.weekdayLong(day.dayOfWeek)}" to Repeat(Frequency.WEEKLY, days = listOf(day.dayOfWeek.pcNumber)),
        "Every 2 weeks on ${Text.weekdayLong(day.dayOfWeek)}" to Repeat(Frequency.WEEKLY, interval = 2, days = listOf(day.dayOfWeek.pcNumber)),
        "Every month on the ${day.dayOfMonth}${suffix(day.dayOfMonth)}" to Repeat(Frequency.MONTHLY),
        "Every year" to Repeat(Frequency.YEARLY),
    )
    return if (current?.repeats == true && simple.none { it.second == current }) listOf(Repeats.describe(current) to current) + simple else simple
}

private fun suffix(n: Int) = if (n in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

/** A weekly rule follows the day when it was on the old day only (a "every Monday" event moved to Tuesday). */
private fun followDay(rule: Repeat?, old: LocalDate, new: LocalDate): Repeat? =
    if (rule?.every == Frequency.WEEKLY && rule.days == listOf(old.dayOfWeek.pcNumber)) rule.copy(days = listOf(new.dayOfWeek.pcNumber)) else rule

// ---------- task ----------

@Composable
fun TaskEditor(vm: MainViewModel, plan: PlanAnswer, editing: Editing.Task) {
    val original = editing.task
    var title by remember { mutableStateOf(original.title) }
    var notes by remember { mutableStateOf(original.notes) }
    var listId by remember { mutableStateOf(original.listId) }
    var due by remember { mutableStateOf(original.due) }
    var remind by remember { mutableStateOf(original.remindAt) }
    var repeat by remember { mutableStateOf(original.repeat) }
    var important by remember { mutableStateOf(original.important) }
    val steps = remember { androidx.compose.runtime.mutableStateListOf(*original.steps.toTypedArray()) }
    var newStep by remember { mutableStateOf("") }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val close = { vm.editing = null }

    fun save() {
        if (title.isBlank()) { if (editing.isNew) close(); return }
        val task = original.copy(title = title.trim(), notes = notes.trim(), listId = listId, due = due, remindAt = if (due == null) null else remind,
                                 repeat = if (due == null) null else repeat, important = important,
                                 steps = (steps + listOfNotNull(newStep.trim().ifEmpty { null }?.let { Step(title = it) }))
                                     .filter { it.title.isNotBlank() }.map { it.copy(title = it.title.trim()) })
        if (editing.isNew || task != original) vm.saveTask(task)
        close()
    }

    SaveWhenReplaced(vm, ::save)
    EditorFrame(if (editing.isNew) "New task" else "Task", onClose = close, onSave = ::save, actions = {
        if (!editing.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Pd.Muted) }
    }) {
        OutlinedTextField(title, { title = it }, placeholder = { Text("Title") }, singleLine = false, textStyle = TextStyle(fontSize = 18.sp, color = Pd.Text),
                          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth().typeAtOnce(editing.isNew))
        // steps
        for ((i, step) in steps.withIndex()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { steps[i] = step.copy(done = !step.done) }) {
                    if (step.done) Icon(Icons.Filled.CheckCircle, contentDescription = "Step done: ${step.title}", tint = Pd.Accent)
                    else Icon(Icons.Outlined.Circle, contentDescription = "Tick step: ${step.title}", tint = Pd.Muted)
                }
                TextField(step.title, { steps[i] = step.copy(title = it) }, singleLine = true, modifier = Modifier.weight(1f),
                          textStyle = TextStyle(fontSize = 15.sp, color = if (step.done) Pd.Faint else Pd.Text),
                          colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                                            unfocusedIndicatorColor = Color.Transparent))
                IconButton(onClick = { steps.removeAt(i) }) { Icon(Icons.Filled.Close, contentDescription = "Remove step", tint = Pd.Faint) }
            }
        }
        TextField(newStep, { newStep = it }, singleLine = true, placeholder = { Text("+  Add a step") },
                  keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                  keyboardActions = KeyboardActions(onDone = {
                      if (newStep.isNotBlank()) { steps += Step(title = newStep.trim()); newStep = "" }
                  }),
                  colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent),
                  modifier = Modifier.fillMaxWidth().padding(start = 40.dp))
        Spacer(Modifier.height(8.dp))
        SwitchRow("★  Important", important) { important = it }
        HorizontalDivider(color = Pd.Line, modifier = Modifier.padding(vertical = 4.dp))
        if (plan.lists.size > 1) Choice("List", plan.lists.firstOrNull { it.id == listId }?.name ?: "", plan.lists.map { it.name to it.id }) { listId = it }
        Field("Due", due?.let { Text.day(it) + if (Text.day(it).length < 10) "  ·  " + Text.dayMonthYear(it) else "" } ?: "No due date", onClick = { pickDate = true }) {
            if (due != null) IconButton(onClick = { due = null; remind = null; repeat = null }) { Icon(Icons.Filled.Close, contentDescription = "No due date", tint = Pd.Faint) }
        }
        val quick = LocalDate.now()
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 110.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((text, day) in listOf("Today" to quick, "Tomorrow" to quick.plusDays(1), "Next week" to quick.plusDays((8 - quick.dayOfWeek.value).toLong())))
                SmallChip(text, due == day) { repeat = followDay(repeat, due ?: day, day); due = day }
        }
        if (due != null) {
            Field("Remind me", remind?.let { "At " + Text.time(it) } ?: "No reminder", onClick = { pickTime = true }) {
                if (remind != null) IconButton(onClick = { remind = null }) { Icon(Icons.Filled.Close, contentDescription = "No reminder", tint = Pd.Faint) }
            }
            Choice("Repeat", Repeats.describe(repeat), repeatOptions(due!!, repeat)) { repeat = it }
        }
        HorizontalDivider(color = Pd.Line, modifier = Modifier.padding(vertical = 4.dp))
        OutlinedTextField(notes, { notes = it }, placeholder = { Text("Notes") }, minLines = 3,
                          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        if (!editing.isNew) {
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { vm.tick(original); close() }) { Text(if (original.done) "Mark as not done" else "Mark as done") }
        }
    }

    if (pickDate) DateDialog(due ?: LocalDate.now(), { d -> repeat = followDay(repeat, due ?: d, d); due = d }) { pickDate = false }
    if (pickTime) TimeDialog(remind ?: LocalTime.of(9, 0), { remind = it }) { pickTime = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Pd.Panel,
        title = { Text("Delete this task?") }, text = { Text(original.title) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteTask(original); close() }) { Text("Delete", color = Pd.Bad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun SmallChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(text, color = if (selected) Pd.Text else Pd.Muted, fontSize = 13.sp,
         modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Pd.Accent.copy(alpha = 0.35f) else Pd.Panel)
             .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp))
}

// ---------- event ----------

@Composable
fun EventEditor(vm: MainViewModel, editing: Editing.Event) {
    val original = editing.event
    // a repeating event opened from one of its times shows that time; a change of time moves every time by as much
    val shownStart = editing.occurrence ?: original.start
    val shift = Duration.between(original.start, shownStart)
    var title by remember { mutableStateOf(original.title) }
    var allDay by remember { mutableStateOf(original.allDay) }
    var start by remember { mutableStateOf(shownStart) }
    var end by remember { mutableStateOf(original.end.plus(shift)) }
    var location by remember { mutableStateOf(original.location) }
    var notes by remember { mutableStateOf(original.notes) }
    var color by remember { mutableStateOf(original.color) }
    var repeat by remember { mutableStateOf(original.repeat) }
    var remind by remember { mutableStateOf(original.remindMinutes) }
    var pick by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val close = { vm.editing = null }
    val repeating = original.repeat?.repeats == true && !editing.isNew
    // an all-day event's end is the midnight after its last day: the last day is shown
    val endShown = if (allDay && end > start && end.toLocalTime() == LocalTime.MIDNIGHT) end.minusDays(1) else end

    fun save() {
        if (title.isBlank() && editing.isNew) { close(); return }
        var s = start
        var e = end
        if (allDay) {
            s = s.toLocalDate().atStartOfDay()
            // the end is the midnight after the last day
            e = if (e.toLocalTime() == LocalTime.MIDNIGHT && e.toLocalDate() > s.toLocalDate()) e.toLocalDate().atStartOfDay() else maxOf(e.toLocalDate(), s.toLocalDate()).plusDays(1).atStartOfDay()
        }
        if (e < s) e = s
        // back from the time shown to the series' own first time
        val back = Duration.between(shownStart, s)
        val seriesStart = if (repeating) original.start.plus(back) else s
        val length = Duration.between(s, e)
        val event = original.copy(title = title.trim(), allDay = allDay, start = seriesStart, end = seriesStart.plus(length), location = location.trim(),
                                  notes = notes.trim(), color = color, repeat = repeat, remindMinutes = remind,
                                  skip = if (repeating) original.skip.map { it.plus(back) } else original.skip)
        if (editing.isNew || event != original) vm.saveEvent(event)
        close()
    }

    SaveWhenReplaced(vm, ::save)
    EditorFrame(if (editing.isNew) "New event" else "Event", onClose = close, onSave = ::save, actions = {
        if (!editing.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Pd.Muted) }
    }) {
        OutlinedTextField(title, { title = it }, placeholder = { Text("Title") }, textStyle = TextStyle(fontSize = 18.sp, color = Pd.Text),
                          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth().typeAtOnce(editing.isNew))
        if (repeating) Text("Changes apply to every time it repeats.", color = Pd.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        Spacer(Modifier.height(8.dp))
        SwitchRow("All day", allDay) {
            allDay = it
            if (it && remind != null && remind!! > 0) remind = -540
            if (!it && remind != null && remind!! < 0) remind = 15
            if (!it && start.toLocalTime() == LocalTime.MIDNIGHT) { start = start.withHour(9); end = start.plusHours(1) }
        }
        Field("Starts", Text.day(start.toLocalDate()) + "  ·  " + Text.dayMonthYear(start.toLocalDate()), onClick = { pick = "startDate" }) {
            if (!allDay) TextButton(onClick = { pick = "startTime" }) { Text(Text.time(start), fontSize = 15.sp) }
        }
        Field("Ends", Text.day(endShown.toLocalDate()) + "  ·  " + Text.dayMonthYear(endShown.toLocalDate()), onClick = { pick = "endDate" }) {
            if (!allDay) TextButton(onClick = { pick = "endTime" }) { Text(Text.time(end), fontSize = 15.sp) }
        }
        Choice("Repeat", Repeats.describe(repeat), repeatOptions(start.toLocalDate(), repeat)) { repeat = it }
        val reminders: List<Pair<String, Int?>> = (if (allDay) listOf(null, -540, -480, -420, 360, 420).map { Text.remind(it, true) to it }
                                                   else listOf(null, 0, 5, 10, 15, 30, 60, 120, 1440).map { Text.remind(it, false) to it }) +
                                                  ("Custom…" to CUSTOM)
        Choice("Reminder", Text.remind(remind, allDay), reminders) { if (it == CUSTOM) pick = "remind" else remind = it }
        HorizontalDivider(color = Pd.Line, modifier = Modifier.padding(vertical = 4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (name in Palette.names) Box(
                Modifier.size(30.dp).clip(CircleShape).background(Palette.strongColor(name))
                    .border(if (name == color) 3.dp else 0.dp, if (name == color) Pd.Text else Color.Transparent, CircleShape)
                    .clickable { color = name },
            )
        }
        OutlinedTextField(location, { location = it }, placeholder = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { notes = it }, placeholder = { Text("Notes") }, minLines = 3,
                          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }

    when (pick) {
        "startDate" -> DateDialog(start.toLocalDate(), { d ->
            val length = Duration.between(start, end)
            repeat = followDay(repeat, start.toLocalDate(), d)
            start = d.atTime(start.toLocalTime()); end = start.plus(length)
        }) { pick = null }
        "endDate" -> DateDialog(endShown.toLocalDate(), { d ->
            end = if (allDay) d.plusDays(1).atStartOfDay() else d.atTime(end.toLocalTime())
            if (end < start) end = if (allDay) start.toLocalDate().plusDays(1).atStartOfDay() else start
        }) { pick = null }
        "startTime" -> TimeDialog(start.toLocalTime(), { t ->
            val length = Duration.between(start, end)
            start = start.toLocalDate().atTime(t); end = start.plus(length)
        }) { pick = null }
        "remind" -> CustomRemindDialog(remind, allDay, { remind = it }) { pick = null }
        "endTime" -> TimeDialog(end.toLocalTime(), { t ->
            end = end.toLocalDate().atTime(t)
            if (end < start) end = end.plusDays(1)
        }) { pick = null }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Pd.Panel,
        title = { Text(if (repeating) "Delete a repeating event" else "Delete this event?") },
        text = { Text(if (repeating) "${original.title} repeats. Delete only this time, or every time?" else original.title) },
        confirmButton = {
            Row {
                if (repeating && editing.occurrence != null)
                    TextButton(onClick = { confirmDelete = false; vm.skipEvent(original, editing.occurrence); close() }) { Text("Only this time", color = Pd.Bad) }
                TextButton(onClick = { confirmDelete = false; vm.deleteEvent(original); close() }) { Text(if (repeating) "Every time" else "Delete", color = Pd.Bad) }
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

// ---------- note ----------

/**
 * Checklists while typing: Enter on an item starts the next one (on an empty item it ends the list), and tapping just at an
 * item's box ticks it.
 */
private fun checklistEdit(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val cl = com.athathin.plandeck.data.Checklist
    val caret = new.selection.start
    // one newline typed
    if (new.text.length == old.text.length + 1 && new.selection.collapsed && caret > 0 && new.text[caret - 1] == '\n' &&
        new.text.removeRange(caret - 1, caret) == old.text) {
        val lineStart = new.text.lastIndexOf('\n', caret - 2) + 1
        val line = new.text.substring(lineStart, caret - 1)
        val t = line.trimStart()
        if (t.isNotEmpty() && cl.isBox(t[0])) {
            return if (t.length <= 2 && t.drop(1).isBlank()) {
                // an empty item: the list ends there
                val s = new.text.removeRange(lineStart, caret)
                TextFieldValue(s, TextRange(lineStart))
            } else {
                val s = new.text.substring(0, caret) + "${cl.OPEN} " + new.text.substring(caret)
                TextFieldValue(s, TextRange(caret + 2))
            }
        }
    }
    // a tap right on a box (same text, the caret moved next to it)
    if (new.text == old.text && new.selection.collapsed && new.selection != old.selection && new.composition == null) {
        val at = listOf(caret, caret - 1).firstOrNull { it in new.text.indices && cl.isBox(new.text[it]) &&
            new.text.substring(new.text.lastIndexOf('\n', it - 1) + 1, it).isBlank() }
        if (at != null) {
            val line = new.text.substring(0, at).count { it == '\n' }
            return new.copy(text = cl.toggleLine(new.text, line), selection = old.selection)
        }
    }
    return new
}

@Composable
fun NoteEditor(vm: MainViewModel, editing: Editing.NoteText) {
    val original = editing.note
    var value by remember { mutableStateOf(TextFieldValue(original.text)) }
    var color by remember { mutableStateOf(original.color) }
    var pinned by remember { mutableStateOf(original.pinned) }
    var colors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // closing saves (as on the PC, notes have no Save button); an empty new note is dropped
    // (the text is read here, not above: Compose keeps the first ::close it gets, which would save the text the note opened with)
    fun close() {
        val text = value.text
        val changed = text != original.text || color != original.color || pinned != original.pinned
        if (editing.isNew && text.isBlank()) Unit
        else if (changed) vm.saveNote(original.copy(text = text.trimEnd(), color = color, pinned = pinned,
                                                    created = original.created ?: LocalDateTime.now().withNano(0)))
        vm.editing = null
    }

    SaveWhenReplaced(vm, ::close)
    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = ::close)
        Surface(color = Palette.tintColor(color), modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(Palette.strongColor(color)))
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Done", tint = Pd.Text) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val (changed, caret) = com.athathin.plandeck.data.Checklist.toggleItems(value.text, value.selection.min, value.selection.max)
                        value = TextFieldValue(changed, TextRange(caret))
                    }) { Icon(Icons.Filled.Checklist, contentDescription = "Checklist", tint = Pd.Muted) }
                    if (original.onDesktop) Text("On the PC's desktop", color = Pd.Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
                    IconButton(onClick = { pinned = !pinned }) {
                        Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, contentDescription = if (pinned) "Unpin" else "Pin", tint = if (pinned) Pd.Text else Pd.Muted)
                    }
                    Box {
                        IconButton(onClick = { colors = true }) { Box(Modifier.size(22.dp).clip(CircleShape).background(Palette.strongColor(color))) }
                        DropdownMenu(expanded = colors, onDismissRequest = { colors = false }) {
                            for (name in Palette.names) DropdownMenuItem(
                                text = { Text(name) },
                                leadingIcon = { Box(Modifier.size(18.dp).clip(CircleShape).background(Palette.strongColor(name))) },
                                onClick = { color = name; colors = false },
                            )
                        }
                    }
                    if (!editing.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Pd.Muted) }
                }
                TextField(
                    value = value, onValueChange = { value = checklistEdit(value, it) },
                    placeholder = { Text("Write a note… (the first line is its title)") },
                    textStyle = TextStyle(fontSize = 16.sp, color = Pd.Text, lineHeight = 23.sp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                                      focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                                      cursorColor = Palette.strongColor(color)),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp).typeAtOnce(editing.isNew),
                )
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Pd.Panel,
        title = { Text("Delete this note?") },
        text = { Text(if (original.onDesktop) "It also goes from the PC's desktop." else original.title) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteNote(original); vm.editing = null }) { Text("Delete", color = Pd.Bad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}
