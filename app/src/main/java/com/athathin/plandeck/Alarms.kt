package com.athathin.plandeck

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.athathin.plandeck.data.Op
import com.athathin.plandeck.data.PlanLogic
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.TaskItem
import com.athathin.plandeck.data.newId
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reminders on the phone, worked out from its own copy of the plan (so they come with the PC off and away from home): one alarm
 * at the next reminder (or midnight, when the widgets turn to the next day); when it rings, every reminder due since the last
 * look is shown once. A reminder missed while the phone was off shows when it starts again, up to a day back, like on the PC.
 */
class Alarms : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = Repo.get(context)
        when (intent.action) {
            DONE -> {
                val id = intent.getStringExtra(EXTRA_TASK) ?: return
                repo.plan.value.tasks.firstOrNull { it.id == id }?.let { repo.change(Edits.tick(it, true)) }
                NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION, 0))
            }
            SNOOZE -> {
                val key = intent.getStringExtra(EXTRA_KEY) ?: return
                val minutes = intent.getIntExtra(EXTRA_MINUTES, 10)
                repo.snoozed = repo.snoozed + (key to System.currentTimeMillis() + minutes * 60_000L)
                NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION, 0))
                schedule(context)
            }
            else -> {
                check(context)
                Widgets.draw(context)
            }
        }
    }

    companion object {
        private const val CHECK = "com.athathin.plandeck.CHECK"
        private const val DONE = "com.athathin.plandeck.DONE"
        private const val SNOOZE = "com.athathin.plandeck.SNOOZE"
        private const val EXTRA_TASK = "task"
        private const val EXTRA_KEY = "key"
        private const val EXTRA_MINUTES = "minutes"
        private const val EXTRA_NOTIFICATION = "notification"
        const val CHANNEL = "reminders"

        /** Shows the reminders due since the last look, then sets the alarm for the next one. */
        @Synchronized
        fun check(context: Context) {
            val repo = Repo.get(context)
            val now = LocalDateTime.now()
            val last = repo.lastCheck
            if (last != null) {
                val from = maxOf(last, now.minusDays(1)).minusMinutes(1)
                val fired = repo.fired
                val snoozed = repo.snoozed
                val plan = repo.plan.value
                val due = PlanLogic.reminders(plan, from, now, now).filter { it.key !in fired && it.key !in snoozed }.toMutableList()
                val nowMillis = System.currentTimeMillis()
                val back = snoozed.filter { it.value <= nowMillis }.keys
                for (key in back) PlanLogic.find(plan, key, now)?.let { due += it }
                due.forEach { show(context, it) }
                if (due.isNotEmpty() || back.isNotEmpty()) {
                    val old = nowMillis - 3 * 86_400_000L
                    repo.fired = (fired + due.map { it.key to nowMillis }).filterValues { it > old }
                    repo.snoozed = snoozed - back - due.map { it.key }.toSet()
                }
            }
            repo.lastCheck = now
            if (Morning.dueNow(repo, now)) {
                repo.morningShown = now.toLocalDate().toString()
                val (title, detail) = Morning.text(repo, now)
                show(context, PlanLogic.Reminder("summary|${now.toLocalDate()}", now, title, detail), summary = true)
            }
            schedule(context)
        }

        /** The one alarm: at the next reminder, a snoozed one coming back, or midnight. */
        fun schedule(context: Context) {
            val repo = Repo.get(context)
            val now = LocalDateTime.now()
            val fired = repo.fired
            var next = LocalDate.now().plusDays(1).atStartOfDay().plusSeconds(5)
            PlanLogic.reminders(repo.plan.value, now, now.plusDays(2), now).firstOrNull { it.key !in fired }?.let { if (it.at < next) next = it.at }
            Morning.next(repo, now)?.let { if (it < next) next = it }
            val at = minOf(next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                           repo.snoozed.values.minOrNull() ?: Long.MAX_VALUE)
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            val pending = PendingIntent.getBroadcast(context, 1, Intent(context, Alarms::class.java).setAction(CHECK),
                                                     PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
            if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }

        fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Events and tasks, at their reminder time"
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }

        fun canNotify(context: Context): Boolean =
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()

        /** The morning summary now (Settings › "Show it now"). */
        fun showSummary(context: Context) {
            val now = LocalDateTime.now()
            val (title, detail) = Morning.text(Repo.get(context), now)
            show(context, PlanLogic.Reminder("summary|test", now, title, detail), summary = true)
        }

        private fun show(context: Context, r: PlanLogic.Reminder, summary: Boolean = false) {
            if (!canNotify(context)) return
            val id = r.key.hashCode()
            val open = PendingIntent.getActivity(
                context, id, Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_PAGE, if (r.taskId != null) "tasks" else "today")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF7C5CFF.toInt())
                .setContentTitle(r.title)
                .setContentText(r.detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(r.detail))
                .setCategory(if (r.taskId != null) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_EVENT)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(System.currentTimeMillis())
                .setAutoCancel(true)
                .setContentIntent(open)
            if (r.taskId != null) builder.addAction(0, "Done", action(context, DONE, id, 0) { putExtra(EXTRA_TASK, r.taskId) })
            if (!summary) {
                builder.addAction(0, "Snooze 10 min", action(context, SNOOZE, id, 1) { putExtra(EXTRA_KEY, r.key).putExtra(EXTRA_MINUTES, 10) })
                builder.addAction(0, "1 hour", action(context, SNOOZE, id, 2) { putExtra(EXTRA_KEY, r.key).putExtra(EXTRA_MINUTES, 60) })
            }
            try {
                NotificationManagerCompat.from(context).notify(id, builder.build())
            } catch (_: SecurityException) {
            }
        }

        /** A button of notification [notification]; [code] tells the buttons apart. */
        private fun action(context: Context, action: String, notification: Int, code: Int, extras: Intent.() -> Unit): PendingIntent {
            val intent = Intent(context, Alarms::class.java).setAction(action).apply(extras).putExtra(EXTRA_NOTIFICATION, notification)
            return PendingIntent.getBroadcast(context, notification * 4 + code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

/** After a restart, an app update or a clock change: the alarm again (Android forgets alarms then). */
class Boot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Alarms.check(context)
        Widgets.draw(context)
        Background.schedule(context)
    }
}

/** The changes the app makes, written once. */
object Edits {
    /** Ticks a task off or on; a repeating one gets its next copy under an id the phone chooses (the PC uses it too). */
    fun tick(task: TaskItem, done: Boolean) =
        Op("doneTask", id = task.id, done = done, nextId = if (done && task.repeat?.repeats == true) newId() else null)
}
