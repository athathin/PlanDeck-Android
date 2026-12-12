package com.athathin.plandeck.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    explicitNulls = false
}

const val DEFAULT_PORT = 47850

// ---------- the connection ----------

/** GET /api/info (also the answer to "where is PlanDeck?"). */
@Serializable
data class PcInfo(
    val app: String = "",
    val api: Int = 0,
    val pc: String = "",
    val version: String? = null,
    val port: Int = DEFAULT_PORT,
    val fingerprint: String? = null,
)

@Serializable
data class PairAnswer(val token: String, val pc: String = "")

@Serializable
data class ErrorAnswer(val error: String = "")

/** The paired PC: its name, the addresses it was reached at (the last good one first), its certificate and our token. */
@Serializable
data class SavedPc(
    val name: String,
    val hosts: List<String>,
    val port: Int,
    val fingerprint: String,
    val token: String,
)

/** A PlanDeck found on the Wi-Fi ("where is PlanDeck?"). */
data class FoundPc(val host: String, val info: PcInfo)

/** The PC no longer knows this phone (it was removed there): pair again. */
class NotPairedException : IOException("This phone isn't paired with PlanDeck on that PC any more.")

/** The PC answered, with an error to show as it is. */
class PcException(message: String) : IOException(message)

/** No address of the PC answered. */
class UnreachableException : IOException("Can't reach the PC.")

// ---------- dates as the PC writes them ----------

/** "2026-12-10T18:00:00" (the PC may add fractions and its offset: the local time is what counts, as on the PC). */
object DateTimeText : KSerializer<LocalDateTime> {
    private val out = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    override val descriptor = PrimitiveSerialDescriptor("PlanDateTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDateTime) = encoder.encodeString(out.format(value))
    override fun deserialize(decoder: Decoder): LocalDateTime = parse(decoder.decodeString())

    fun parse(text: String): LocalDateTime {
        val local = text.trim().removeSuffix("Z").replace(Regex("[+-]\\d\\d:\\d\\d$"), "")
        return LocalDateTime.parse(local)
    }
}

/** "2026-12-10". */
object DateText : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("PlanDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString().take(10))
}

/** "16:00:00" (always with seconds: the PC's TimeOnly wants them). */
object TimeText : KSerializer<LocalTime> {
    private val out = DateTimeFormatter.ofPattern("HH:mm:ss")
    override val descriptor = PrimitiveSerialDescriptor("PlanTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(out.format(value))
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}

// ---------- the plan (see PlanDeck's Services/Model.cs and Phone/Snapshot.cs) ----------

object Frequency {
    const val NONE = 0
    const val DAILY = 1
    const val WEEKLY = 2
    const val MONTHLY = 3
    const val YEARLY = 4
}

/** How something repeats. Days are the PC's numbers: 0 = Sunday … 6 = Saturday. */
@Serializable
data class Repeat(
    val every: Int = Frequency.NONE,
    val interval: Int = 1,
    val days: List<Int> = emptyList(),
    /** Monthly on the nth weekday (1..5, -1 = last) of [days][0]. */
    val weekOfMonth: Int? = null,
    @Serializable(DateText::class) val until: LocalDate? = null,
    val count: Int? = null,
) {
    val repeats get() = every != Frequency.NONE
}

@Serializable
data class TaskList(val id: String, val name: String = "")

/** A small step inside a task. */
@Serializable
data class Step(val id: String = newId(), val title: String = "", val done: Boolean = false)

@Serializable
data class TaskItem(
    val id: String = newId(),
    val listId: String = "",
    val title: String = "",
    val notes: String = "",
    @Serializable(DateText::class) val due: LocalDate? = null,
    @Serializable(TimeText::class) val remindAt: LocalTime? = null,
    val repeat: Repeat? = null,
    val important: Boolean = false,
    val steps: List<Step> = emptyList(),
    val done: Boolean = false,
    @Serializable(DateTimeText::class) val doneAt: LocalDateTime? = null,
    @Serializable(DateTimeText::class) val created: LocalDateTime? = null,
)

@Serializable
data class Note(
    val id: String = newId(),
    val text: String = "",
    val color: String = "Yellow",
    val pinned: Boolean = false,
    @Serializable(DateTimeText::class) val created: LocalDateTime? = null,
    @Serializable(DateTimeText::class) val updated: LocalDateTime? = null,
    /** Shown as a sticky on the PC's desktop (only the PC changes that). */
    val onDesktop: Boolean = false,
) {
    val title: String get() = text.lineSequence().firstOrNull()?.trim()?.ifEmpty { null } ?: "Empty note"
    val body: String get() = text.substringAfter('\n', "").trim()
}

@Serializable
data class CalEvent(
    val id: String = newId(),
    val title: String = "",
    @Serializable(DateTimeText::class) val start: LocalDateTime,
    /** Exclusive; an all-day event runs midnight to midnight. */
    @Serializable(DateTimeText::class) val end: LocalDateTime,
    val allDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    val color: String = "Purple",
    val repeat: Repeat? = null,
    val skip: List<@Serializable(DateTimeText::class) LocalDateTime> = emptyList(),
    /** Minutes before the start; for all-day events a negative number is minutes after midnight on the day. */
    val remindMinutes: Int? = null,
    val uid: String? = null,
    @Serializable(DateTimeText::class) val replacesStart: LocalDateTime? = null,
) {
    val length: Duration
        get() = if (end > start) Duration.between(start, end) else if (allDay) Duration.ofDays(1) else Duration.ZERO
}

/** GET /api/plan: everything the phone shows. */
@Serializable
data class PlanAnswer(
    val revision: String = "",
    val pc: String = "",
    val lists: List<TaskList> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val notes: List<Note> = emptyList(),
    val events: List<CalEvent> = emptyList(),
)

/** One change made on the phone, sent to the PC with POST /api/changes (see Snapshot.Apply on the PC). */
@Serializable
data class Op(
    val op: String,
    val task: TaskItem? = null,
    val note: Note? = null,
    val event: CalEvent? = null,
    val list: TaskList? = null,
    val id: String? = null,
    val done: Boolean? = null,
    @Serializable(DateTimeText::class) val start: LocalDateTime? = null,
    /** The id of a repeating task's next copy, made when it is ticked off (the PC uses the same one). */
    val nextId: String? = null,
)

@Serializable
data class Changes(val ops: List<Op>)

/** One time an event happens. */
data class Occurrence(val event: CalEvent, val start: LocalDateTime, val end: LocalDateTime) {
    val allDay get() = event.allDay
}

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

/** The PC's weekday number (0 = Sunday) of a [DayOfWeek]. */
val DayOfWeek.pcNumber: Int get() = value % 7

fun pcDay(n: Int): DayOfWeek = DayOfWeek.of(if (n % 7 == 0) 7 else n % 7)

/** A backup file (Settings › Backup, and the weekly copy in Downloads/PlanDeck). */
@Serializable
data class Backup(val app: String = "PlanDeck", val version: Int = 1, val plan: PlanAnswer)
