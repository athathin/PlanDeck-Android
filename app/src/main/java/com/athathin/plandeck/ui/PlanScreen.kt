package com.athathin.plandeck.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.Alarms
import com.athathin.plandeck.Connection
import com.athathin.plandeck.Editing
import com.athathin.plandeck.MainActivity
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.Page
import com.athathin.plandeck.data.Note
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** The paired app: the page, the bar of pages below, the editor on top. */
@Composable
fun PlanScreen(vm: MainViewModel) {
    val plan by vm.plan.collectAsState()
    val extras by vm.extras.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    Scaffold(
        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
        contentWindowInsets = WindowInsets(0),
        containerColor = Pd.Background,
        topBar = { TopBar(vm) },
        bottomBar = {
            NavigationBar(containerColor = Pd.Panel, tonalElevation = 0.dp) {
                for ((p, icon) in listOf(Page.Today to Icons.Filled.Today, Page.Calendar to Icons.Filled.CalendarMonth,
                                         Page.Tasks to Icons.Filled.TaskAlt, Page.Notes to Icons.AutoMirrored.Filled.StickyNote2)) {
                    NavigationBarItem(
                        selected = vm.page == p, onClick = { vm.page = p },
                        icon = { Icon(icon, contentDescription = null) }, label = { Text(p.name) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Pd.Text, selectedTextColor = Pd.Text,
                                                                  indicatorColor = Pd.Accent.copy(alpha = 0.35f),
                                                                  unselectedIconColor = Pd.Muted, unselectedTextColor = Pd.Muted),
                    )
                }
            }
        },
        floatingActionButton = { AddButton(vm) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (vm.page) {
                // holidays and birthdays aren't in the plan: worked out again when they change
                Page.Today -> key(extras) { TodayPage(vm, plan) }
                Page.Calendar -> key(extras) { CalendarPage(vm, plan) }
                Page.Tasks -> TasksPage(vm, plan)
                Page.Notes -> NotesPage(vm, plan)
            }
        }
    }

    when (val e = vm.editing) {
        is Editing.Task -> TaskEditor(vm, plan, e)
        is Editing.Event -> EventEditor(vm, e)
        is Editing.NoteText -> NoteEditor(vm, e)
        null -> {}
    }
    if (vm.showSettings) SettingsDialog(vm)
    vm.quickAdd?.let { QuickAddDialog(vm, it) }
    if (vm.showSearch) SearchDialog(vm)
}

@Composable
private fun TopBar(vm: MainViewModel) {
    val pending by vm.pendingCount.collectAsState()
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(vm.page.name, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Pd.Text, modifier = Modifier.weight(1f))
        if (vm.pc != null) StatusChip(vm, pending)
        IconButton(onClick = { vm.showSearch = true }) { Icon(Icons.Filled.Search, contentDescription = "Search", tint = Pd.Muted) }
        IconButton(onClick = { vm.showSettings = true }) { Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Pd.Muted) }
    }
}

@Composable
private fun StatusChip(vm: MainViewModel, pending: Int) {
        val (color, text) = when (vm.connection) {
            Connection.Online -> Pd.Good to if (pending > 0) "Sending…" else vm.pc?.name.orEmpty()
            Connection.Connecting -> Pd.Muted to "Connecting…"
            Connection.Offline -> Pd.Star to if (pending > 0) "Offline · $pending waiting" else "Offline"
        }
        Row(
            Modifier.clip(RoundedCornerShape(50)).clickable { vm.showSettings = true }.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(text, color = Pd.Muted, fontSize = 12.sp, maxLines = 1)
        }
}

/** + : what it adds depends on the page (Today asks). */
@Composable
private fun AddButton(vm: MainViewModel) {
    var menu by remember { mutableStateOf(false) }
    val plan = vm.plan.value
    fun task() { vm.editing = com.athathin.plandeck.Editing.Task(newTask(plan, vm.taskList), isNew = true) }
    fun event(day: LocalDate = LocalDate.now()) { vm.editing = com.athathin.plandeck.Editing.Event(newEvent(day), isNew = true) }
    fun note() { vm.editing = com.athathin.plandeck.Editing.NoteText(Note(), isNew = true) }
    Box {
        FloatingActionButton(
            onClick = {
                when (vm.page) {
                    Page.Today -> menu = true
                    Page.Calendar -> event(vm.calendarDay)
                    Page.Tasks -> task()
                    Page.Notes -> note()
                }
            },
            containerColor = Pd.Accent, contentColor = Color.White, shape = RoundedCornerShape(18.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Add") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            MenuItem("Quick add (in words)", Icons.Filled.Bolt) { menu = false; vm.quickAdd = "" }
            MenuItem("Task", Icons.Filled.TaskAlt) { menu = false; task() }
            MenuItem("Event", Icons.Filled.Event) { menu = false; event() }
            MenuItem("Note", Icons.AutoMirrored.Filled.StickyNote2) { menu = false; note() }
        }
    }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) =
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)

@Composable
private fun SettingsDialog(vm: MainViewModel) {
    val context = LocalContext.current
    val pending by vm.pendingCount.collectAsState()
    var confirmUnpair by remember { mutableStateOf(false) }
    val notifications = Alarms.canNotify(context)
    val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    AlertDialog(
        onDismissRequest = { vm.showSettings = false },
        containerColor = Pd.Panel,
        title = { Text("PlanDeck") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PC", fontWeight = FontWeight.SemiBold, color = Pd.Text)
                val pc = vm.pc?.name
                if (pc == null) {
                    Text("Your plan is kept on this phone. Connect to PlanDeck on your PC to have the same notes, tasks and calendar on both.",
                         color = Pd.Muted, fontSize = 13.sp)
                    OutlinedButton(onClick = { vm.showSettings = false; vm.showPairing = true }) { Text("Connect to a PC") }
                } else {
                    Text(
                        when (vm.connection) {
                            Connection.Online -> "Connected to PlanDeck on $pc."
                            Connection.Connecting -> "Connecting to PlanDeck on $pc…"
                            Connection.Offline -> "Can't reach PlanDeck on $pc. Everything still works here; changes go to the PC the next time the phone is on the same Wi-Fi."
                        },
                        color = Pd.Text, fontSize = 14.sp,
                    )
                    vm.lastSync?.let { Text("Last in step: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)), color = Pd.Muted, fontSize = 13.sp) }
                    if (pending > 0) Text("$pending change${if (pending == 1) "" else "s"} waiting to be sent.", color = Pd.Star, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.syncNow() }) { Text("Sync now") }
                        TextButton(onClick = { confirmUnpair = true }) { Text("Disconnect", color = Pd.Bad) }
                    }
                }
                HorizontalDivider(color = Pd.Line)
                Text("Reminders", fontWeight = FontWeight.SemiBold, color = Pd.Text)
                if (notifications) Text("Notifications are on: reminders come at their time, also with the PC off.", color = Pd.Muted, fontSize = 13.sp)
                else {
                    Text("Notifications are off, so reminders can't show.", color = Pd.Bad, fontSize = 13.sp)
                    OutlinedButton(onClick = { (context as? MainActivity)?.requestNotifications() }) { Text("Turn on notifications") }
                }
                if (!exact) {
                    Text("Reminders may come a few minutes late. Allow alarms for exact times.", color = Pd.Star, fontSize = 13.sp)
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
                    }) { Text("Allow exact alarms") }
                }
                Text("Widgets: long-press the home screen › Widgets › PlanDeck (Today, Tasks, Note). Long-press the app icon for quick add, a new task or a new event.",
                     color = Pd.Muted, fontSize = 13.sp)
                MoreSettings(vm)
                com.athathin.plandeck.updates.UpdatesSection()
            }
        },
        confirmButton = { TextButton(onClick = { vm.showSettings = false }) { Text("Close") } },
    )

    if (confirmUnpair) AlertDialog(
        onDismissRequest = { confirmUnpair = false },
        containerColor = Pd.Panel,
        title = { Text("Disconnect from ${vm.pc?.name ?: "the PC"}?") },
        text = {
            Text(
                "The phone keeps your plan and goes on on its own; changes stop going between the phone and the PC." +
                    if (pending > 0) " $pending change${if (pending == 1) " hasn't" else "s haven't"} reached the PC yet: it stays here only." else "",
            )
        },
        confirmButton = { TextButton(onClick = { confirmUnpair = false; vm.unpair() }) { Text("Disconnect", color = Pd.Bad) } },
        dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Cancel") } },
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, color: Color = Pd.AccentSoft) =
    Text(text.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
         modifier = modifier.padding(top = 18.dp, bottom = 6.dp))

@Composable
fun Empty(text: String) = Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
    Text(text, color = Pd.Muted)
}
