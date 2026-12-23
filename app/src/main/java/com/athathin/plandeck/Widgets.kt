package com.athathin.plandeck

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.athathin.plandeck.data.Checklist
import com.athathin.plandeck.data.Op
import com.athathin.plandeck.data.PlanAnswer
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.Text
import com.athathin.plandeck.ui.Palette
import java.time.LocalDate
import java.time.LocalDateTime

/** The home screen widgets: drawn from the plan kept on the phone, so they show with the PC off too. */
object Widgets {
    const val TODAY = "today"
    const val TASKS = "tasks"
    const val NOTE = "note"

    /** Redraws the ones on the home screen. */
    fun draw(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        for ((kind, provider) in listOf(TODAY to TodayWidget::class.java, TASKS to TasksWidget::class.java, NOTE to NoteWidget::class.java)) {
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            if (ids.isEmpty()) continue
            for (id in ids) manager.updateAppWidget(id, views(context, kind, id))
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }
    }

    private fun views(context: Context, kind: String, widgetId: Int): RemoteViews {
        val repo = Repo.get(context)
        val plan = repo.plan.value
        val today = LocalDate.now()
        val v = RemoteViews(context.packageName, R.layout.widget)
        if (kind == TODAY) {
            v.setTextViewText(R.id.widget_title, Text.weekdayLong(today.dayOfWeek))
            v.setTextViewText(R.id.widget_subtitle, Text.longDay(today).substringAfter(' ') + summary(plan, today))
            v.setTextViewText(R.id.widget_empty, "Nothing planned today")
        } else if (kind == NOTE) {
            val note = repo.widgetNote(widgetId)?.let { id -> plan.notes.firstOrNull { it.id == id } }
            v.setTextViewText(R.id.widget_title, note?.title ?: "Note")
            v.setTextViewText(R.id.widget_subtitle, note?.let { PlanLogic.checklistCount(it.text) ?: it.updated?.let { u -> Text.day(u.toLocalDate()) } }.orEmpty())
            v.setTextViewText(R.id.widget_empty, if (note == null) "This note is gone. Long-press the widget to pick another." else "")
            val opens = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, "notes").putExtra(MainActivity.EXTRA_OPEN, note?.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(context, 10 + widgetId * 4, opens, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.widget_head, pi)
            v.setOnClickPendingIntent(R.id.widget_add, pi)
        } else {
            val open = PlanLogic.openTasks(plan).size
            v.setTextViewText(R.id.widget_title, "Tasks")
            v.setTextViewText(R.id.widget_subtitle, if (open == 0) "All done" else "$open open")
            v.setTextViewText(R.id.widget_empty, "No open tasks")
        }
        // the heading opens the app on that page, + adds
        if (kind != NOTE) {
            v.setOnClickPendingIntent(R.id.widget_head, open(context, kind, null, 10 + widgetId * 4))
            v.setOnClickPendingIntent(R.id.widget_add, open(context, kind, if (kind == TODAY) "event" else "task", 11 + widgetId * 4))
        }

        val service = Intent(context, WidgetRows::class.java).putExtra(WidgetRows.KIND, kind)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))   // one list per widget
        @Suppress("DEPRECATION")
        v.setRemoteAdapter(R.id.widget_list, service)
        v.setEmptyView(R.id.widget_list, R.id.widget_empty)
        // a row: ticks its task off, or opens the app (RowActivity does either and is never seen)
        val template = PendingIntent.getActivity(context, 12 + widgetId * 4, Intent(context, RowActivity::class.java),
                                                 PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        v.setPendingIntentTemplate(R.id.widget_list, template)
        return v
    }

    private fun summary(plan: PlanAnswer, today: LocalDate): String {
        val events = PlanLogic.onDay(plan, today).size
        val tasks = PlanLogic.dueOn(plan, today).size
        val parts = listOfNotNull(
            events.takeIf { it > 0 }?.let { if (it == 1) "1 event" else "$it events" },
            tasks.takeIf { it > 0 }?.let { if (it == 1) "1 task" else "$it tasks" },
        )
        return if (parts.isEmpty()) "" else "  ·  " + parts.joinToString(", ")
    }

    private fun open(context: Context, page: String, add: String?, code: Int): PendingIntent =
        PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, page).putExtra(MainActivity.EXTRA_ADD, add)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.draw(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.draw(context)
}

class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.draw(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.draw(context)
    override fun onDeleted(context: Context, ids: IntArray) = ids.forEach { Repo.get(context).setWidgetNote(it, null) }
}

class TasksWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.draw(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.draw(context)
}

/** A row of buttons (quick add, task, speak, note, event): nothing of the plan in it, so it is drawn once. */
class AddWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(context.packageName, R.layout.add_widget)
        v.setOnClickPendingIntent(R.id.add_quick, adds(context, "quick", null))
        v.setOnClickPendingIntent(R.id.add_task, adds(context, "task", "tasks"))
        v.setOnClickPendingIntent(R.id.add_speak, adds(context, "speak", null))
        v.setOnClickPendingIntent(R.id.add_note, adds(context, "note", "notes"))
        v.setOnClickPendingIntent(R.id.add_event, adds(context, "event", "calendar"))
        manager.updateAppWidget(ids, v)
    }

    // (the action only keeps the five pending intents apart: extras don't)
    private fun adds(context: Context, what: String, page: String?): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction("com.athathin.plandeck.ADD_$what")
                .putExtra(MainActivity.EXTRA_ADD, what).putExtra(MainActivity.EXTRA_PAGE, page)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/** A tapped widget row: ticks its task (and closes at once, unseen), or opens the app. */
class RowActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = Repo.get(this)
        val task = intent.getStringExtra(WidgetRows.TICK)
        val note = intent.getStringExtra(WidgetRows.NOTE)
        if (note != null) {
            val line = intent.getIntExtra(WidgetRows.LINE, -1)
            repo.plan.value.notes.firstOrNull { it.id == note }?.let { n ->
                val text = Checklist.toggleLine(n.text, line)
                if (text != n.text) repo.change(Op("putNote", note = n.copy(text = text, updated = LocalDateTime.now().withNano(0))))
            }
        } else if (task != null) {
            repo.plan.value.tasks.firstOrNull { it.id == task }?.let { repo.change(Edits.tick(it, !it.done)) }
        } else {
            startActivity(Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_PAGE, intent.getStringExtra(MainActivity.EXTRA_PAGE))
                .putExtra(MainActivity.EXTRA_OPEN, intent.getStringExtra(MainActivity.EXTRA_OPEN))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

/** The rows of a widget's list. */
class WidgetRows : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext, intent.getStringExtra(KIND) ?: Widgets.TODAY,
                                                                                       intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))

    private data class Row(val header: String? = null, val title: String = "", val detail: String = "", val color: Int = 0,
                           val taskId: String? = null, val done: Boolean = false, val past: Boolean = false, val late: Boolean = false,
                           val open: String = "", val noteId: String? = null, val line: Int = -1, val plain: Boolean = false)

    private class Factory(private val context: Context, private val kind: String, private val widgetId: Int) : RemoteViewsFactory {
        private var rows: List<Row> = emptyList()

        override fun onCreate() {}
        override fun onDestroy() {}
        override fun getCount() = rows.size
        override fun getViewTypeCount() = 2
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
        override fun getLoadingView(): RemoteViews? = null

        override fun onDataSetChanged() {
            val plan = Repo.get(context).plan.value
            rows = when (kind) {
                Widgets.TODAY -> today(plan)
                Widgets.NOTE -> note(plan)
                else -> tasks(plan)
            }
        }

        /** A note's lines after the title: checklist items tick, the rest is text. */
        private fun note(plan: PlanAnswer): List<Row> {
            val id = Repo.get(context).widgetNote(widgetId) ?: return emptyList()
            val n = plan.notes.firstOrNull { it.id == id } ?: return emptyList()
            return n.text.split('\n').withIndex().drop(1).dropWhile { it.value.isBlank() }.take(80).map { (i, line) ->
                val t = line.trimStart()
                val box = t.firstOrNull()?.let(Checklist::isBox) == true
                if (box) Row(title = t.drop(1).trimStart(), noteId = n.id, line = i, done = t[0] == Checklist.TICKED,
                             past = t[0] == Checklist.TICKED, open = "notes")
                else Row(title = line, plain = true, noteId = n.id, open = "notes")
            }
        }

        private fun today(plan: PlanAnswer): List<Row> {
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val list = mutableListOf<Row>()
            fun day(d: LocalDate, heading: String?) {
                val events = PlanLogic.onDay(plan, d)
                val tasks = PlanLogic.dueOn(plan, d, today)
                if (events.isEmpty() && tasks.isEmpty()) return
                if (heading != null) list += Row(header = heading)
                for (o in events) {
                    val detail = listOfNotNull(Text.span(o), o.event.location.ifEmpty { null }).joinToString("  ·  ")
                    list += Row(title = o.event.title, detail = detail, color = Palette.strong(o.event.color), past = !o.allDay && o.end <= now,
                                open = "calendar")
                }
                for (t in tasks) {
                    val late = t.due!! < today
                    val detail = listOfNotNull(
                        if (late) "Overdue · " + Text.day(t.due) else null,
                        t.remindAt?.let { Text.time(it) },
                        if (t.important) "★ Important" else null,
                    ).joinToString("  ·  ")
                    list += Row(title = t.title, detail = detail, taskId = t.id, late = late, open = "tasks")
                }
            }
            day(today, null)
            day(today.plusDays(1), "Tomorrow")
            return list
        }

        private fun tasks(plan: PlanAnswer): List<Row> {
            val today = LocalDate.now()
            val many = plan.lists.size > 1
            return PlanLogic.openTasks(plan).take(60).map { t ->
                val detail = listOfNotNull(
                    t.due?.let { (if (it < today) "Overdue · " else "") + Text.day(it) + (t.remindAt?.let { r -> " " + Text.time(r) } ?: "") },
                    if (t.important) "★" else null,
                    if (many) plan.lists.firstOrNull { it.id == t.listId }?.name else null,
                ).joinToString("  ·  ")
                Row(title = t.title, detail = detail, taskId = t.id, late = t.due != null && t.due < today, open = "tasks")
            }
        }

        override fun getViewAt(position: Int): RemoteViews {
            val row = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_row)
            if (row.header != null) return RemoteViews(context.packageName, R.layout.widget_header).apply { setTextViewText(R.id.header, row.header) }
            val v = RemoteViews(context.packageName, R.layout.widget_row)
            v.setTextViewText(R.id.row_title, row.title)
            v.setTextColor(R.id.row_title, if (row.past) 0xFF6E7186.toInt() else 0xFFF2F2F7.toInt())
            v.setTextViewText(R.id.row_detail, row.detail)
            v.setTextColor(R.id.row_detail, if (row.late) 0xFFFF6B6B.toInt() else 0xFF9A9DB0.toInt())
            v.setViewVisibility(R.id.row_detail, if (row.detail.isEmpty()) View.GONE else View.VISIBLE)
            if (row.plain) {
                v.setViewVisibility(R.id.row_check, View.GONE)
                v.setViewVisibility(R.id.row_bar, View.GONE)
            } else if (row.noteId != null) {
                v.setViewVisibility(R.id.row_check, View.VISIBLE)
                v.setViewVisibility(R.id.row_bar, View.GONE)
                v.setImageViewResource(R.id.row_check, if (row.done) R.drawable.widget_checked else R.drawable.widget_check)
                v.setOnClickFillInIntent(R.id.row_check, Intent().putExtra(NOTE, row.noteId).putExtra(LINE, row.line))
            } else if (row.taskId != null) {
                v.setViewVisibility(R.id.row_check, View.VISIBLE)
                v.setViewVisibility(R.id.row_bar, View.GONE)
                v.setImageViewResource(R.id.row_check, if (row.done) R.drawable.widget_checked else R.drawable.widget_check)
                v.setOnClickFillInIntent(R.id.row_check, Intent().putExtra(TICK, row.taskId))
            } else {
                v.setViewVisibility(R.id.row_check, View.GONE)
                v.setViewVisibility(R.id.row_bar, View.VISIBLE)
                v.setInt(R.id.row_bar, "setColorFilter", if (row.past) Color.argb(110, Color.red(row.color), Color.green(row.color), Color.blue(row.color)) else row.color)
            }
            v.setOnClickFillInIntent(R.id.row, if (row.noteId != null && !row.plain) Intent().putExtra(NOTE, row.noteId).putExtra(LINE, row.line)
                                               else Intent().putExtra(MainActivity.EXTRA_PAGE, row.open).putExtra(MainActivity.EXTRA_OPEN, row.taskId ?: row.noteId))
            return v
        }
    }

    companion object {
        const val KIND = "kind"
        const val TICK = "tick"
        const val NOTE = "note"
        const val LINE = "line"
    }
}
