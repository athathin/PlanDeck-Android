package com.athathin.plandeck.data

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString

/**
 * The phone's plan. On its own (no PC) it is simply the plan, changed in place. Connected to a PC it is what the PC last sent,
 * plus the changes made on the phone that the PC doesn't have yet (sent the next time it can be reached). Everything the app,
 * the widgets and the reminders show comes from [plan]. Kept in the app's private storage.
 */
class Repo private constructor(context: Context) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences("plandeck", Context.MODE_PRIVATE)
    private val lock = Any()
    private val sending = Mutex()

    private var server: PlanAnswer = withAList(load("plan", PlanAnswer.serializer()) ?: PlanAnswer())
    private var pending: List<Op> = load("pending", ListSerializer(Op.serializer())) ?: emptyList()
    /** Bumped when the PC's answer to the phone's changes arrives: an older long poll's answer is then stale. */
    @Volatile
    var epoch = 0
        private set

    private val _plan = MutableStateFlow(PlanLogic.apply(server, pending))
    /** The plan as the phone shows it. */
    val plan: StateFlow<PlanAnswer> = _plan.asStateFlow()

    private val _extras = MutableStateFlow(0)
    /** Bumped when what the calendar shows besides the plan changes (holidays, birthdays): the pages work it out again. */
    val extras: StateFlow<Int> = _extras.asStateFlow()

    fun extrasChanged() {
        _extras.value++
        Changed.notify(app)
    }

    private val _pendingCount = MutableStateFlow(pending.size)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    /** The connected PC (null = the phone on its own). Set by [attach] and [detach]; here only its addresses are updated. */
    @Volatile
    private var savedPc: SavedPc? = load("pc", SavedPc.serializer())
    var pc: SavedPc?
        get() = savedPc
        set(value) {
            if (value == null) return
            savedPc = value
            prefs.edit().putString("pc", json.encodeToString(value)).apply()
        }

    /**
     * Joins a PC: its plan becomes the phone's, and what was made on the phone that the PC doesn't have goes to it (lists matched
     * by name, so the phone's "Tasks" joins the PC's). What both have stays as the PC has it.
     */
    fun attach(saved: SavedPc, pcPlan: PlanAnswer) {
        synchronized(lock) {
            val mine = PlanLogic.apply(server, pending)
            pending = joinOps(mine, pcPlan)
            server = pcPlan
            savedPc = saved
            prefs.edit().putString("pc", json.encodeToString(saved)).putLong("lastSync", System.currentTimeMillis()).apply()
            epoch++
            publish()
        }
        Changed.notify(app)
    }

    /** Leaves the PC: the phone keeps the plan as it shows it now and goes on on its own. */
    fun detach() {
        synchronized(lock) {
            server = withAList(PlanLogic.apply(server, pending).copy(revision = "", pc = ""))
            pending = emptyList()
            savedPc = null
            prefs.edit().remove("pc").remove("lastSync").apply()
            epoch++
            publish()
        }
        Changed.notify(app)
    }

    /** When the PC last answered (null = never). */
    val lastSync: Long? get() = prefs.getLong("lastSync", 0L).takeIf { it > 0 }

    val revision: String get() = synchronized(lock) { server.revision }

    /** A change made on the phone: made at once; with a PC, sent to it as soon as it can be reached. */
    fun change(vararg ops: Op) {
        synchronized(lock) {
            if (pc == null) server = PlanLogic.apply(server, ops.toList()) else pending = pending + ops
            publish()
        }
        Changed.notify(app)
    }

    /** What the PC sent (a long poll answered, or the app was opened). */
    fun received(answer: PlanAnswer, sinceEpoch: Int) {
        synchronized(lock) {
            if (sinceEpoch != epoch || pc == null) return
            server = answer
            publish()
        }
        prefs.edit().putLong("lastSync", System.currentTimeMillis()).apply()
        Changed.notify(app)
    }

    /** Sends the changes not sent yet (one sender at a time). Throws when the PC can't be reached; they stay for next time. */
    suspend fun sendPending(api: PlanApi) = sending.withLock {
        val ops = synchronized(lock) { pending }
        if (ops.isEmpty()) return@withLock
        val answer = api.send(ops)
        synchronized(lock) {
            // changes made while these were on their way stay pending
            pending = pending.drop(ops.size)
            server = answer
            epoch++
            publish()
        }
        prefs.edit().putLong("lastSync", System.currentTimeMillis()).apply()
        Changed.notify(app)
    }

    /** Brings the phone up to date with the PC: sends its changes, then asks for the plan. For the background sync. */
    suspend fun syncOnce(api: PlanApi) {
        sendPending(api)
        val since = epoch
        received(api.plan(null), since)
    }

    private fun publish() {
        _plan.value = PlanLogic.apply(server, pending)
        _pendingCount.value = pending.size
        prefs.edit().putString("plan", json.encodeToString(server)).putString("pending", json.encodeToString(pending)).apply()
    }

    // ---------- reminders already shown, snoozed ones, and when the phone last looked ----------

    private val stringMap = MapSerializer(String.serializer(), Long.serializer())

    var fired: Map<String, Long>
        get() = load("fired", stringMap) ?: emptyMap()
        set(value) = prefs.edit().putString("fired", json.encodeToString(stringMap, value)).apply()

    var snoozed: Map<String, Long>
        get() = load("snoozed", stringMap) ?: emptyMap()
        set(value) = prefs.edit().putString("snoozed", json.encodeToString(stringMap, value)).apply()

    var lastCheck: LocalDateTime?
        get() = prefs.getString("lastCheck", null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        set(value) = prefs.edit().putString("lastCheck", value?.toString()).apply()

    var notificationsAsked: Boolean
        get() = prefs.getBoolean("notificationsAsked", false)
        set(value) = prefs.edit().putBoolean("notificationsAsked", value).apply()

    // ---------- settings ----------

    /** Public holidays shown in the calendar ("" = none); the phone's country at first. */
    var holidays: String
        get() = prefs.getString("holidays", null) ?: Holidays.default()
        set(value) { prefs.edit().putString("holidays", value).apply(); extrasChanged() }

    /** Birthdays from the phone's contacts in the calendar. */
    var birthdays: Boolean
        get() = prefs.getBoolean("birthdays", false)
        set(value) = prefs.edit().putBoolean("birthdays", value).apply()

    var morningOn: Boolean
        get() = prefs.getBoolean("morningOn", true)
        set(value) = prefs.edit().putBoolean("morningOn", value).apply()

    /** Minutes after midnight. */
    var morningAt: Int
        get() = prefs.getInt("morningAt", 8 * 60)
        set(value) = prefs.edit().putInt("morningAt", value).remove("morningShown").apply()

    var morningShown: String?
        get() = prefs.getString("morningShown", null)
        set(value) = prefs.edit().putString("morningShown", value).apply()

    var autoBackup: Boolean
        get() = prefs.getBoolean("autoBackup", true)
        set(value) = prefs.edit().putBoolean("autoBackup", value).apply()

    /** When the last weekly copy was made (millis). */
    var lastBackup: Long
        get() = prefs.getLong("lastBackup", 0L)
        set(value) = prefs.edit().putLong("lastBackup", value).apply()

    /** A note widget's note id. */
    fun widgetNote(widget: Int): String? = prefs.getString("widgetNote$widget", null)
    fun setWidgetNote(widget: Int, id: String?) = prefs.edit().apply { if (id == null) remove("widgetNote$widget") else putString("widgetNote$widget", id) }.apply()

    // ---------- backup ----------

    /** The whole plan as a backup file's text. */
    fun backupText(): String = json.encodeToString(Backup(plan = plan.value.copy(revision = "", pc = "")))

    /** Puts a backup back: what it has that the plan doesn't is added (nothing is removed or overwritten). Returns how many items. */
    fun restore(text: String): Int {
        val b = runCatching { json.decodeFromString(Backup.serializer(), text) }.getOrNull()
            ?: runCatching { Backup(plan = json.decodeFromString(PlanAnswer.serializer(), text)) }.getOrNull()
            ?: throw IllegalArgumentException("This isn't a PlanDeck backup.")
        val ops = joinOps(b.plan, plan.value)
        if (ops.isNotEmpty()) change(*ops.toTypedArray())
        return ops.count { it.op != "putList" && it.op != "doneTask" }
    }

    private fun <T> load(key: String, serializer: kotlinx.serialization.KSerializer<T>): T? =
        prefs.getString(key, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    companion object {
        /** A plan always has a list to put tasks in. */
        fun withAList(plan: PlanAnswer) = if (plan.lists.isNotEmpty()) plan else plan.copy(lists = listOf(TaskList(newId(), "Tasks")))

        /** The ops that give the PC what only the phone has (see [attach]). */
        fun joinOps(mine: PlanAnswer, pcPlan: PlanAnswer): List<Op> {
            val ops = mutableListOf<Op>()
            val listIds = HashMap<String, String>()
            for (l in mine.lists) {
                val same = pcPlan.lists.firstOrNull { it.id == l.id } ?: pcPlan.lists.firstOrNull { it.name.trim().equals(l.name.trim(), ignoreCase = true) }
                if (same != null) listIds[l.id] = same.id
                else {
                    ops += Op("putList", list = l)
                    listIds[l.id] = l.id
                }
            }
            val tasks = pcPlan.tasks.map { it.id }.toHashSet()
            for (t in mine.tasks) if (t.id !in tasks) {
                // a done task is sent as not done first: the PC then ticks it (a repeating one already has its next copy here)
                ops += Op("putTask", task = t.copy(listId = listIds[t.listId] ?: t.listId, done = false, repeat = if (t.done) null else t.repeat))
                if (t.done) ops += Op("doneTask", id = t.id, done = true)
            }
            val notes = pcPlan.notes.map { it.id }.toHashSet()
            for (n in mine.notes) if (n.id !in notes) ops += Op("putNote", note = n)
            val events = pcPlan.events.map { it.id }.toHashSet()
            for (e in mine.events) if (e.id !in events) ops += Op("putEvent", event = e)
            return ops
        }

        @Volatile
        private var instance: Repo? = null

        fun get(context: Context): Repo = instance ?: synchronized(this) { instance ?: Repo(context).also { instance = it } }
    }
}

/** Something in the plan changed: the widgets, the reminders and the background sync follow (set by the app at start). */
object Changed {
    @Volatile
    var listener: ((Context) -> Unit)? = null

    fun notify(context: Context) = listener?.invoke(context.applicationContext) ?: Unit
}
