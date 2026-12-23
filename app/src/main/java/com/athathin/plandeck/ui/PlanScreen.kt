package com.athathin.plandeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.Connection
import com.athathin.plandeck.Editing
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.Page
import com.athathin.plandeck.data.Note
import java.time.LocalDate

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

    // keyed: one editor straight after another (from a widget) starts with its own text, not the last one's
    val editing = vm.editing
    key(editing) {
        when (editing) {
            is Editing.Task -> TaskEditor(vm, plan, editing)
            is Editing.Event -> EventEditor(vm, editing)
            is Editing.NoteText -> NoteEditor(vm, editing)
            null -> {}
        }
    }
    // Settings over the whole app (taps don't go through), with the messages at the bottom shown there too
    if (vm.showSettings) Box(Modifier.fillMaxSize().background(Pd.Background).clickable(interactionSource = null, indication = null) {}
                                 .windowInsetsPadding(WindowInsets.safeDrawing)) {
        SettingsScreen(vm)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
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
    fun task() { vm.editing = com.athathin.plandeck.Editing.Task(newTask(vm.plan.value, vm.taskList), isNew = true) }   // (the plan as it is when tapped)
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
fun SectionTitle(text: String, modifier: Modifier = Modifier, color: Color = Pd.AccentSoft) =
    Text(text.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
         modifier = modifier.padding(top = 18.dp, bottom = 6.dp))

@Composable
fun Empty(text: String) = Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
    Text(text, color = Pd.Muted)
}
