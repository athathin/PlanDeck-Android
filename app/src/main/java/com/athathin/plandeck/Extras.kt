package com.athathin.plandeck

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.athathin.plandeck.data.CalEvent
import com.athathin.plandeck.data.Holidays
import com.athathin.plandeck.data.Occurrence
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.Text
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import java.time.format.DateTimeFormatter

/** What the calendar shows besides the plan: public holidays and birthdays from the phone's contacts. Never saved in the plan. */
object Extras {
    @Volatile
    private var birthdays: List<Pair<String, MonthDay>> = emptyList()

    fun canReadContacts(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Set up at start, and again when the settings change. */
    fun install(context: Context) {
        val app = context.applicationContext
        // the contacts are read off the main thread; the widgets and the app redraw when they are in
        Thread { reloadBirthdays(app) }.start()
        PlanLogic.extras = { from, to ->
            val repo = Repo.get(app)
            Holidays.between(repo.holidays, from, to) + if (repo.birthdays) birthdaysBetween(from, to) else emptyList()
        }
    }

    /** Reads the birthdays again (when they are turned on or off); the calendar and widgets follow if they changed. */
    fun reloadBirthdays(context: Context) {
        val repo = Repo.get(context)
        val now = if (repo.birthdays && canReadContacts(context)) runCatching { read(context) }.getOrDefault(emptyList()) else emptyList()
        if (now != birthdays) {
            birthdays = now
            repo.extrasChanged()
        }
    }

    private fun read(context: Context): List<Pair<String, MonthDay>> {
        val out = mutableListOf<Pair<String, MonthDay>>()
        val cursor = context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
            null,
        ) ?: return out
        cursor.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val day = monthDay(it.getString(1) ?: continue) ?: continue
                out += name to day
            }
        }
        return out.distinct()
    }

    /** "1990-05-12", "--05-12", "19900512": the month and day. */
    fun monthDay(s: String): MonthDay? {
        val digits = s.trim()
        Regex("""(\d{4}|-)-?(\d{2})-?(\d{2})""").find(digits)?.let { m ->
            return runCatching { MonthDay.of(m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
        }
        return null
    }

    private fun birthdaysBetween(from: LocalDateTime, to: LocalDateTime): List<Occurrence> {
        val out = mutableListOf<Occurrence>()
        for (year in from.year..to.year) for ((name, md) in birthdays) {
            if (!md.isValidYear(year)) continue
            val start = md.atYear(year).atStartOfDay()
            if (start >= to || start.plusDays(1) <= from) continue
            val e = CalEvent(id = "birthday:$name:$md", title = "$name's birthday", start = start, end = start.plusDays(1), allDay = true, color = "Pink")
            out += Occurrence(e, start, e.end)
        }
        return out
    }
}

/** The morning summary: today's events and the tasks due (overdue ones too), once a day at the chosen time. */
object Morning {
    fun dueNow(repo: Repo, now: LocalDateTime): Boolean {
        if (!repo.morningOn || repo.morningShown == now.toLocalDate().toString()) return false
        val at = now.toLocalDate().atStartOfDay().plusMinutes(repo.morningAt.toLong())
        return now >= at && now <= at.plusHours(3)
    }

    /** When the next summary is due (for the alarm), or null. */
    fun next(repo: Repo, now: LocalDateTime): LocalDateTime? {
        if (!repo.morningOn) return null
        val today = now.toLocalDate().atStartOfDay().plusMinutes(repo.morningAt.toLong())
        return if (today > now && repo.morningShown != now.toLocalDate().toString()) today else today.plusDays(1)
    }

    fun text(repo: Repo, now: LocalDateTime): Pair<String, String> {
        val today = now.toLocalDate()
        val plan = repo.plan.value
        val events = PlanLogic.onDay(plan, today)
        val tasks = PlanLogic.dueOn(plan, today, today)
        val parts = listOfNotNull(
            events.size.takeIf { it > 0 }?.let { if (it == 1) "1 event" else "$it events" },
            tasks.size.takeIf { it > 0 }?.let { if (it == 1) "1 task" else "$it tasks" },
        )
        val title = if (parts.isEmpty()) "Good morning: nothing planned today" else "Good morning: ${parts.joinToString(", ")} today"
        val lines = events.take(4).map { (if (it.allDay) "All day" else Text.time(it.start)) + "  " + it.event.title } +
            tasks.take(4).map { (if (it.due!! < today) "Overdue  " else "Task  ") + it.title }
        return title to (if (lines.isEmpty()) Text.longDay(today) else lines.joinToString("\n"))
    }
}

/** A copy of the plan in Downloads/PlanDeck once a week (the last five are kept), so a lost or reset phone isn't a lost plan. */
object Backups {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun weekly(context: Context) {
        val repo = Repo.get(context)
        if (!repo.autoBackup || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (System.currentTimeMillis() - repo.lastBackup < 7 * 86_400_000L) return
        if (repo.plan.value.let { it.tasks.isEmpty() && it.notes.isEmpty() && it.events.isEmpty() }) return
        runCatching {
            write(context, "PlanDeck backup ${stamp.format(LocalDate.now())}.json", repo.backupText())
            repo.lastBackup = System.currentTimeMillis()
            prune(context)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun write(context: Context, name: String, text: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PlanDeck")
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
    }

    /** Only the five newest weekly copies stay (only the app's own files are seen). */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun prune(context: Context) {
        val resolver = context.contentResolver
        val ids = mutableListOf<Long>()
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?", arrayOf("PlanDeck backup %"),
            "${MediaStore.Downloads.DATE_ADDED} DESC",
        )?.use { while (it.moveToNext()) ids += it.getLong(0) }
        for (id in ids.drop(5)) resolver.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id), null, null)
    }
}
