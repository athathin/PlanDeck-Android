package com.athathin.plandeck

import android.app.Application
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.FoundPc
import com.athathin.plandeck.data.Ics
import com.athathin.plandeck.data.NotPairedException
import com.athathin.plandeck.data.Note
import com.athathin.plandeck.data.Op
import com.athathin.plandeck.data.PairingLink
import com.athathin.plandeck.data.PcException
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.PlanApi
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.SavedPc
import com.athathin.plandeck.data.TaskItem
import com.athathin.plandeck.data.TaskList
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Connection { Connecting, Online, Offline }

enum class Page { Today, Calendar, Tasks, Notes }

enum class CalendarView { Week, Month, Year }

/** What the app is editing (a dialog over the page). */
sealed interface Editing {
    data class Task(val task: TaskItem, val isNew: Boolean) : Editing
    data class Event(val event: CalEvent, val isNew: Boolean, val occurrence: LocalDateTime? = null) : Editing
    data class NoteText(val note: Note, val isNew: Boolean) : Editing
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repo.get(app)

    var pc by mutableStateOf(repo.pc)
        private set
    val plan: StateFlow<PlanAnswer> = repo.plan
    val pendingCount: StateFlow<Int> = repo.pendingCount
    val extras: StateFlow<Int> = repo.extras
    var connection by mutableStateOf(Connection.Connecting)
        private set
    var lastSync by mutableStateOf(repo.lastSync)
        private set

    var page by mutableStateOf(Page.Today)
    var editing by mutableStateOf<Editing?>(null)
    /** Saves what the open editor has (set by the editor while it is open). */
    var saveOpenEditor: (() -> Unit)? = null
    var showSettings by mutableStateOf(false)
    /** "Connect to a PC" is open. */
    var showPairing by mutableStateOf(false)
    /** The chosen list on the Tasks page: null = all, "*important", "*planned", or a list's id. */
    var taskList by mutableStateOf<String?>(null)
    /** The day picked on the Calendar page (+ adds an event on it). */
    var calendarDay by mutableStateOf(LocalDate.now())
    var calendarMonth by mutableStateOf(YearMonth.now())
    /** What the Calendar shows. */
    var calendarView by mutableStateOf(CalendarView.Month)
    /** Quick add is open with this text (from a share, a shortcut or the + menu). */
    var quickAdd by mutableStateOf<String?>(null)
    var showSearch by mutableStateOf(false)
    /** What the speech recognizer heard (Quick add picks it up). */
    var spoken by mutableStateOf<String?>(null)

    // ---------- import and backup ----------

    fun importCalendar(read: Ics.Read) {
        val (ops, added, updated) = Ics.ops(repo.plan.value, read.events)
        if (ops.isNotEmpty()) change(*ops.toTypedArray())
        message = when {
            ops.isEmpty() -> "No events in that file."
            else -> listOfNotNull(
                if (added > 0) "$added added" else null,
                if (updated > 0) "$updated updated" else null,
                if (read.simplified > 0) "${read.simplified} with an unusual repeat kept as one time" else null,
            ).joinToString(", ").replaceFirstChar { it.uppercase() } + "."
        }
    }

    fun restore(text: String) {
        message = try {
            val n = repo.restore(text)
            kick()
            if (n == 0) "Nothing new in that backup: you have all of it." else "$n item${if (n == 1) "" else "s"} put back from the backup."
        } catch (e: IllegalArgumentException) {
            e.message
        }
    }

    fun backupText() = repo.backupText()

    var pairBusy by mutableStateOf(false)
        private set
    var pairError by mutableStateOf<String?>(null)
    var found by mutableStateOf<List<FoundPc>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    /** A short note at the bottom. */
    var message by mutableStateOf<String?>(null)

    private var api: PlanApi? = null
    private var sync: Job? = null
    private var visible = false

    // ---------- keeping in step with the PC ----------

    /** The app is on screen: send what changed here, then keep in step (the PC answers as soon as something changes). */
    fun start() {
        visible = true
        restartSync()
    }

    fun stop() {
        visible = false
        sync?.cancel()
        sync = null
    }

    private fun restartSync() {
        sync?.cancel()
        val pc = pc ?: return
        if (!visible) return
        connection = Connection.Connecting
        val api = PlanApi(pc) { hosts -> savePc(pc.copy(hosts = hosts)) }
        this.api = api
        sync = viewModelScope.launch {
            var known: String? = null
            var failures = 0
            while (isActive) {
                try {
                    repo.sendPending(api)
                    val since = repo.epoch
                    val answer = api.plan(known)
                    repo.received(answer, since)
                    connection = Connection.Online
                    lastSync = repo.lastSync
                    failures = 0
                    known = repo.revision.ifEmpty { null }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: NotPairedException) {
                    forget()
                    message = "PlanDeck on ${pc.name} no longer knows this phone. Your plan stays here; connect again in Settings."
                    return@launch
                } catch (e: IOException) {
                    connection = Connection.Offline
                    known = null
                    failures++
                    delay(if (failures < 3) 2000L else 8000L)
                }
            }
        }
    }

    /** A change on the phone has to go out now, not after the current long poll. */
    private fun kick() {
        if (visible && pc != null) restartSync()
    }

    fun syncNow() {
        if (pc == null) return
        restartSync()
    }

    private fun savePc(saved: SavedPc) {
        if (pc?.fingerprint != saved.fingerprint) return
        pc = saved
        repo.pc = saved
    }

    // ---------- changes ----------

    private fun change(vararg ops: Op) {
        repo.change(*ops)
        kick()
    }

    fun saveTask(task: TaskItem) = change(Op("putTask", task = task))
    fun tick(task: TaskItem, done: Boolean = !task.done) = change(Edits.tick(task, done))
    fun star(task: TaskItem) = change(Op("putTask", task = task.copy(important = !task.important)))
    fun deleteTask(task: TaskItem) {
        change(Op("deleteTask", id = task.id))
        message = "Task deleted."
    }

    fun saveNote(note: Note) = change(Op("putNote", note = note.copy(updated = LocalDateTime.now().withNano(0))))
    fun deleteNote(note: Note) {
        change(Op("deleteNote", id = note.id))
        message = "Note deleted."
    }

    fun saveEvent(event: CalEvent) = change(Op("putEvent", event = event))
    fun deleteEvent(event: CalEvent) = change(Op("deleteEvent", id = event.id))
    /** Leaves one time of a repeating event out. */
    fun skipEvent(event: CalEvent, start: LocalDateTime) = change(Op("skipEvent", id = event.id, start = start))

    fun addList(name: String): String {
        val list = TaskList(com.athathin.plandeck.data.newId(), name.trim())
        change(Op("putList", list = list))
        return list.id
    }

    // ---------- pairing ----------

    fun pairWithLink(text: String?) {
        showPairing = true
        val link = PairingLink.parse(text)
        if (link == null) {
            pairError = "That isn't a PlanDeck pairing code. On the PC, open PlanDeck › Settings › Phone app › Pair a phone, and scan the code it shows."
            return
        }
        paired { PlanApi.pair(link, deviceName) }
    }

    fun pairWithCode(host: String, port: Int, code: String) {
        val digits = code.filter(Char::isDigit)
        if (digits.length != 6) {
            pairError = "The code has six digits."
            return
        }
        paired { PlanApi.pairWithCode(host.trim(), port, digits, deviceName) }
    }

    private fun paired(work: suspend () -> SavedPc) {
        if (pairBusy) return
        pairBusy = true
        pairError = null
        viewModelScope.launch {
            try {
                val saved = work()
                // the PC's plan, joined with what is on the phone (sent to the PC by the sync)
                val pcPlan = PlanApi(saved) { }.plan(null)
                if (pc != null && pc?.fingerprint != saved.fingerprint) repo.detach()
                repo.attach(saved, pcPlan)
                pc = saved
                showPairing = false
                lastSync = repo.lastSync
                message = "Connected to ${saved.name}."
                restartSync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: PcException) {
                pairError = e.message
            } catch (e: IOException) {
                pairError = "Can't reach the PC. Is the phone on the same Wi-Fi, and is PlanDeck running on the PC?"
            } catch (e: Exception) {
                pairError = "Pairing didn't work: ${e.message}"
            } finally {
                pairBusy = false
            }
        }
    }

    fun search() {
        if (searching) return
        searching = true
        viewModelScope.launch {
            found = withContext(Dispatchers.IO) { PlanApi.discover(timeoutMs = 2000) }
            searching = false
        }
    }

    /** Unpairs this phone (also on the PC, when it can be reached). The phone keeps its plan and goes on on its own. */
    fun unpair() {
        val api = api
        viewModelScope.launch {
            runCatching { api?.unpair() }
            forget()
        }
    }

    private fun forget() {
        sync?.cancel()
        sync = null
        api = null
        pc = null
        repo.detach()
        connection = Connection.Connecting
        showSettings = false
    }

    private val deviceName: String
        get() {
            val resolver = getApplication<Application>().contentResolver
            val name = runCatching { Settings.Global.getString(resolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            return name?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        }
}
