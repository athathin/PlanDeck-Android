package com.athathin.plandeck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.Alarms
import com.athathin.plandeck.Extras
import com.athathin.plandeck.MainActivity
import com.athathin.plandeck.MainViewModel
import com.athathin.plandeck.data.Holidays
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.Text
import java.text.DateFormat
import java.time.LocalTime
import java.util.Date

/** Settings: calendar extras, the morning summary, importing a calendar, backups. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSettings(vm: MainViewModel) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val repo = remember { Repo.get(context) }
    var holidays by remember { mutableStateOf(repo.holidays) }
    var birthdays by remember { mutableStateOf(repo.birthdays && Extras.canReadContacts(context)) }
    var morningOn by remember { mutableStateOf(repo.morningOn) }
    var morningAt by remember { mutableStateOf(repo.morningAt) }
    var autoBackup by remember { mutableStateOf(repo.autoBackup) }
    var countries by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    HorizontalDivider(color = Pd.Line)
    Text("Calendar", fontWeight = FontWeight.SemiBold, color = Pd.Text)
    Box {
        Row(Modifier.fillMaxWidth().clickable { countries = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Public holidays", color = Pd.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(Holidays.countries.firstOrNull { it.first == holidays }?.second ?: "None", color = Pd.AccentSoft, fontSize = 15.sp)
        }
        DropdownMenu(expanded = countries, onDismissRequest = { countries = false }) {
            for ((code, name) in Holidays.countries) DropdownMenuItem(text = { Text(name) }, onClick = {
                countries = false
                holidays = code
                repo.holidays = code
            })
        }
    }
    SettingSwitch("Birthdays from contacts", birthdays) { on ->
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
    OutlinedButton(onClick = { activity?.importCalendar() }) { Text("Import a calendar file (.ics, .zip)") }
    Text("From Google Calendar: calendar.google.com › Settings › Import & export › Export, then pick the .zip here.", color = Pd.Muted, fontSize = 12.5.sp)

    HorizontalDivider(color = Pd.Line)
    Text("Morning summary", fontWeight = FontWeight.SemiBold, color = Pd.Text)
    SettingSwitch("Today's plan as a notification", morningOn) { morningOn = it; repo.morningOn = it; Alarms.schedule(context) }
    if (morningOn) Row(Modifier.fillMaxWidth().clickable { pickTime = true }.padding(vertical = 6.dp)) {
        Text("At", color = Pd.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(Text.time(LocalTime.of(morningAt / 60, morningAt % 60)), color = Pd.AccentSoft, fontSize = 15.sp)
    }
    TextButton(onClick = { Alarms.showSummary(context) }) { Text("Show it now") }

    HorizontalDivider(color = Pd.Line)
    Text("Backup", fontWeight = FontWeight.SemiBold, color = Pd.Text)
    Text("A file with all your lists, tasks, notes and events. Restoring one adds what is missing; nothing is removed.", color = Pd.Muted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { activity?.exportBackup() }, modifier = Modifier.weight(1f)) { Text("Save", maxLines = 1) }
        OutlinedButton(onClick = { activity?.importBackup() }, modifier = Modifier.weight(1f)) { Text("Restore", maxLines = 1) }
    }
    SettingSwitch("A copy every week in Downloads/PlanDeck", autoBackup) { autoBackup = it; repo.autoBackup = it }
    repo.lastBackup.takeIf { it > 0 }?.let {
        Text("Last copy: " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)), color = Pd.Muted, fontSize = 12.5.sp)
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
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pd.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Pd.Accent))
    }
}
