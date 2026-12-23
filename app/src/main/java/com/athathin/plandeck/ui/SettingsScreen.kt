package com.athathin.plandeck.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.Alarms
import com.athathin.plandeck.Connection
import com.athathin.plandeck.Extras
import com.athathin.plandeck.MainActivity
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.data.Holidays
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.Text
import com.athathin.plandeck.updates.DeckSettings
import com.athathin.plandeck.updates.Kit
import com.athathin.plandeck.updates.SettingsPage
import java.text.DateFormat
import java.time.LocalTime
import java.util.Date

/** PlanDeck's settings, laid out like every Deck app's: its own sections, then Appearance, System and Support. */
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val own = listOf(
        SettingsPage("PC", Icons.Filled.Computer, if (vm.pc == null) "Connect to PlanDeck on your PC" else "Connection, sync, disconnect") { PcPage(vm) },
        SettingsPage("Reminders", Icons.Filled.Alarm, "Notifications, exact times, morning summary") { RemindersPage() },
        SettingsPage("Calendar", Icons.Filled.CalendarMonth, "Holidays, birthdays, import a calendar") { CalendarPage(vm) },
        SettingsPage("Backup", Icons.Filled.Save, "Save, restore, weekly copy") { BackupPage() },
    )
    DeckSettings(pages = own, onClose = { vm.showSettings = false })
}

@Composable
private fun PcPage(vm: MainViewModel) {
    val pending by vm.pendingCount.collectAsState()
    var confirmUnpair by remember { mutableStateOf(false) }
    val pc = vm.pc?.name

    Kit.Card {
        if (pc == null) {
            Kit.Title("Not connected")
            Kit.Note("Your plan is kept on this phone. Connect to PlanDeck on your PC to have the same notes, tasks and calendar on both.")
            Kit.SmallButton("Connect to a PC", Modifier.padding(top = 10.dp)) { vm.showSettings = false; vm.showPairing = true }
        } else {
            Kit.Title(
                when (vm.connection) {
                    Connection.Online -> "Connected to PlanDeck on $pc."
                    Connection.Connecting -> "Connecting to PlanDeck on $pc…"
                    Connection.Offline -> "Can't reach PlanDeck on $pc."
                },
            )
            if (vm.connection == Connection.Offline)
                Kit.Note("Everything still works here; changes go to the PC the next time the phone is on the same Wi-Fi.")
            vm.lastSync?.let { Kit.Note("Last in step: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))) }
            if (pending > 0) Text("$pending change${if (pending == 1) "" else "s"} waiting to be sent.", color = Pd.Star,
                                  fontSize = 13.sp,
                                  modifier = Modifier.padding(top = 2.dp))
            Kit.Buttons {
                Kit.SmallButton("Sync now") { vm.syncNow() }
                Kit.SmallButton("Disconnect", danger = true) { confirmUnpair = true }
            }
        }
    }

    if (confirmUnpair) AlertDialog(
        onDismissRequest = { confirmUnpair = false },
        containerColor = Pd.Panel,
        title = { Text("Disconnect from ${pc ?: "the PC"}?") },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindersPage() {
    val context = LocalContext.current
    val repo = remember { Repo.get(context) }
    val notifications = Alarms.canNotify(context)
    val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    var morningOn by remember { mutableStateOf(repo.morningOn) }
    var morningAt by remember { mutableIntStateOf(repo.morningAt) }
    var pickTime by remember { mutableStateOf(false) }

    Kit.Heading("Reminders")
    Kit.Card {
        Kit.Title("Notifications")
        if (notifications) Kit.Note("On: reminders come at their time, also with the PC off.")
        else {
            Kit.Note("Off, so reminders can't show.")
            Kit.SmallButton("Turn on notifications", Modifier.padding(top = 10.dp)) { (context as? MainActivity)?.requestNotifications() }
        }
    }
    if (!exact) Kit.Card {
        Kit.Title("Exact times")
        Kit.Note("Reminders may come a few minutes late. Allow alarms for exact times.")
        Kit.SmallButton("Allow exact alarms", Modifier.padding(top = 10.dp)) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
        }
    }

    Kit.Heading("Morning summary")
    Kit.SwitchCard("Today's plan as a notification", null, morningOn) { morningOn = it; repo.morningOn = it; Alarms.schedule(context) }
    Kit.Card {
        if (morningOn) {
            Kit.Title("At " + Text.time(LocalTime.of(morningAt / 60, morningAt % 60)))
            Kit.Buttons {
                Kit.SmallButton("Change time") { pickTime = true }
                Kit.SmallButton("Show it now") { Alarms.showSummary(context) }
            }
        } else {
            Kit.Note("Shows what's on today, every morning.")
            Kit.SmallButton("Show it now", Modifier.padding(top = 10.dp)) { Alarms.showSummary(context) }
        }
    }

    Kit.Heading("Widgets and shortcuts")
    Kit.Card {
        Kit.Note("Widgets: long-press the home screen › Widgets › PlanDeck (Today, Tasks, Note). Long-press the app icon for quick add, a new task or a new event.")
    }

    if (pickTime) {
        val state = rememberTimePickerState(morningAt / 60, morningAt % 60, Text.use24Hour)
        AlertDialog(
            onDismissRequest = { pickTime = false }, containerColor = Pd.Panel,
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    morningAt = state.hour * 60 + state.minute
                    repo.morningAt = morningAt
                    Alarms.schedule(context)
                    pickTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CalendarPage(vm: MainViewModel) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val repo = remember { Repo.get(context) }
    var holidays by remember { mutableStateOf(repo.holidays) }
    var birthdays by remember { mutableStateOf(repo.birthdays && Extras.canReadContacts(context)) }
    var countries by remember { mutableStateOf(false) }

    Kit.Heading("Shown in the calendar")
    Kit.Card {
        Kit.Title("Public holidays")
        Box {
            Kit.SmallButton(Holidays.countries.firstOrNull { it.first == holidays }?.second ?: "None", Modifier.padding(top = 10.dp)) { countries = true }
            DropdownMenu(expanded = countries, onDismissRequest = { countries = false }) {
                for ((code, name) in Holidays.countries) DropdownMenuItem(text = { Text(name) }, onClick = {
                    countries = false
                    holidays = code
                    repo.holidays = code
                })
            }
        }
    }
    Kit.SwitchCard("Birthdays from contacts", "Read on the phone only; never added to your plan.", birthdays) { on ->
        if (on && !Extras.canReadContacts(context)) activity?.askContacts { granted ->
            birthdays = granted
            repo.birthdays = granted
            Thread { Extras.reloadBirthdays(context.applicationContext) }.start()
            if (!granted) vm.message = "PlanDeck needs to read contacts to show their birthdays."
        } else {
            birthdays = on
            repo.birthdays = on
            Thread { Extras.reloadBirthdays(context.applicationContext) }.start()
        }
    }

    Kit.Heading("Import")
    Kit.Card {
        Kit.Title("A calendar file (.ics, .zip)")
        Kit.Note("From Google Calendar: calendar.google.com › Settings › Import & export › Export, then pick the .zip here.")
        Kit.SmallButton("Import a calendar file", Modifier.padding(top = 10.dp)) { activity?.importCalendar() }
    }
}

@Composable
private fun BackupPage() {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val repo = remember { Repo.get(context) }
    var autoBackup by remember { mutableStateOf(repo.autoBackup) }

    Kit.Card {
        Kit.Title("Backup file")
        Kit.Note("A file with all your lists, tasks, notes and events. Restoring one adds what is missing; nothing is removed.")
        Kit.Buttons {
            Kit.SmallButton("Save") { activity?.exportBackup() }
            Kit.SmallButton("Restore") { activity?.importBackup() }
        }
    }
    Kit.SwitchCard("A copy every week in Downloads/PlanDeck", repo.lastBackup.takeIf { it > 0 }?.let {
        "Last copy: " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
    }, autoBackup) { autoBackup = it; repo.autoBackup = it }
}
