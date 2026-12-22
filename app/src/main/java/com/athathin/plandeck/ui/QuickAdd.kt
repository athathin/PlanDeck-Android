package com.athathin.plandeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.Editing
import com.athathin.plandeck.MainActivity
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.Note
import com.athathin.plandeck.data.QuickParse
import com.athathin.plandeck.data.Text
import java.time.LocalDateTime

/**
 * Quick add: one line in plain words ("dentist tomorrow 3pm", "pay rent on the 1st", "call mum fri 18:00"), typed or spoken,
 * as a task, an event or a note. Shows what it understood before adding.
 */
@Composable
fun QuickAddDialog(vm: MainViewModel, initial: String) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    // a share with several lines is most likely a note
    var kind by remember { mutableStateOf(if (initial.contains('\n') || initial.length > 120) "Note" else "Task") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(vm.spoken) { vm.spoken?.let { text = (text.trimEnd() + " " + it).trim(); vm.spoken = null } }

    val now = LocalDateTime.now()
    val parsed = remember(text) { QuickParse.parse(text.trim(), now) }
    val preview = when (kind) {
        "Event" -> {
            val (start, end, allDay) = QuickParse.eventTimes(parsed, now)
            "Event “${parsed.title.ifEmpty { "…" }}”, " + Text.day(start.toLocalDate()) + if (allDay) ", all day" else ", " + Text.time(start) + " – " + Text.time(end)
        }
        "Note" -> "Note “${text.trim().lineSequence().firstOrNull().orEmpty().take(40)}”"
        else -> "Task “${parsed.title.ifEmpty { "…" }}”" + (parsed.date?.let { ", due " + Text.day(it) } ?: "") + (parsed.start?.let { ", reminder at " + Text.time(it) } ?: "")
    }

    fun add() {
        val t = text.trim()
        if (t.isEmpty()) return
        val plan = vm.plan.value
        when (kind) {
            "Event" -> {
                val (start, end, allDay) = QuickParse.eventTimes(parsed, now)
                vm.saveEvent(CalEvent(title = parsed.title.ifEmpty { t }, start = start, end = end, allDay = allDay, remindMinutes = if (allDay) null else 15))
                vm.message = "Event added: " + Text.day(start.toLocalDate())
            }
            "Note" -> {
                vm.saveNote(Note(text = t, created = now.withNano(0)))
                vm.message = "Note added."
            }
            else -> {
                vm.saveTask(newTask(plan, null).copy(title = parsed.title.ifEmpty { t }, due = parsed.date, remindAt = parsed.start))
                vm.message = "Task added" + (parsed.date?.let { ": " + Text.day(it) } ?: ".")
            }
        }
        vm.quickAdd = null
    }

    AlertDialog(
        onDismissRequest = { vm.quickAdd = null },
        containerColor = Pd.Panel,
        title = { Text("Quick add") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in listOf("Task", "Event", "Note")) ListChip(k, kind == k) { kind = k }
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("dentist tomorrow 3pm") },
                    singleLine = kind != "Note", minLines = if (kind == "Note") 3 else 1,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (kind == "Note") ImeAction.Default else ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    trailingIcon = {
                        IconButton(onClick = { (context as? MainActivity)?.listen() }) { Icon(Icons.Filled.Mic, contentDescription = "Speak", tint = Pd.Accent) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (text.isNotBlank()) Text(preview, color = Pd.Muted, fontSize = 13.sp)
                else Text("Write the day and time in words: today, tomorrow, fri, next mon, 3/1, 12 May, in 2 weeks, 9am, 18:30, 2-3pm.",
                          color = Pd.Faint, fontSize = 12.5.sp)
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = ::add) { Text("Add") } },
        dismissButton = {
            TextButton(onClick = {
                // the full editor, filled in with what was understood
                val t = text.trim()
                val plan = vm.plan.value
                vm.editing = when (kind) {
                    "Event" -> QuickParse.eventTimes(parsed, now).let { (s, e, a) -> Editing.Event(CalEvent(title = parsed.title, start = s, end = e, allDay = a, remindMinutes = if (a) null else 15), isNew = true) }
                    "Note" -> Editing.NoteText(Note(text = t), isNew = true)
                    else -> Editing.Task(newTask(plan, null).copy(title = parsed.title, due = parsed.date, remindAt = parsed.start), isNew = true)
                }
                vm.quickAdd = null
            }) { Text("More…") }
        },
    )
}

/** Search everything: tasks (done ones too), notes and events. */
@Composable
fun SearchDialog(vm: MainViewModel) {
    var query by remember { mutableStateOf("") }
    val plan by vm.plan.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val q = query.trim()
    val results = remember(plan, q) {
        if (q.length < 2) emptyList() else buildList {
            for (t in plan.tasks.sortedBy { it.done }) if (t.title.contains(q, true) || t.notes.contains(q, true) || t.steps.any { it.title.contains(q, true) })
                add(Triple("Task" + if (t.done) " · done" else t.due?.let { " · " + Text.day(it) } ?: "", t.title) { vm.editing = Editing.Task(t, isNew = false) })
            for (n in plan.notes.sortedByDescending { it.updated }) if (n.text.contains(q, true))
                add(Triple("Note", n.title) { vm.editing = Editing.NoteText(n, isNew = false) })
            for (e in plan.events.sortedByDescending { it.start }) if (e.title.contains(q, true) || e.location.contains(q, true) || e.notes.contains(q, true))
                add(Triple("Event · " + Text.dayMonthYear(e.start.toLocalDate()) + if (e.repeat?.repeats == true) " · repeats" else "", e.title) {
                    vm.editing = Editing.Event(e, isNew = false)
                })
        }.take(60)
    }
    AlertDialog(
        onDismissRequest = { vm.showSearch = false },
        containerColor = Pd.Panel,
        title = { Text("Search") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Tasks, notes, events") },
                                  shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().focusRequester(focus))
                if (q.length >= 2 && results.isEmpty()) Text("Nothing has that.", color = Pd.Muted, modifier = Modifier.padding(top = 12.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                    items(results) { (kind, title, open) ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.showSearch = false; open() }
                                   .background(Pd.Background).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(title, color = Pd.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(kind, color = Pd.Muted, fontSize = 12.sp)
                        }
                        Spacer(Modifier.padding(2.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.showSearch = false }) { Text("Close") } },
    )
}
