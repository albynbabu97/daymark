package dev.daymark

import android.app.*
import android.appwidget.*
import android.content.*
import android.net.Uri
import androidx.core.app.NotificationCompat
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

val Context.preferences
    get() = getSharedPreferences("privacy", Context.MODE_PRIVATE)
val Context.locked
    get() = preferences.getBoolean("lock", false)
private const val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

private fun Context.openApp() =
    PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)

internal fun Context.signal(t: Task, action: String) =
    PendingIntent.getBroadcast(
        this,
        0,
        Intent(this, Reminder::class.java)
            .setAction(action)
            .setData(
                Uri.parse("daymark://task/${t.h.id}/${t.slot.ifEmpty { "untimed" }}/${t.day}")
            ),
        flags,
    )

suspend fun Context.history(): History {
    val dao = database().store()
    return History(dao.habits().first(), dao.marks().first(), LocalDate.now().toEpochDay())
}

internal fun History.upcoming(now: ZonedDateTime = ZonedDateTime.now()) = sequence {
    val h = this@upcoming
    for (habit in h.habits.filter { !it.archived && it.times.isNotEmpty() }) {
        for (slot in habit.slots()) {
            val first = maxOf(h.today, habit.start)
            for (day in first..minOf(first + 3700, habit.end ?: Long.MAX_VALUE)) {
                if (!habit.due(day)) continue
                val at = LocalDate.ofEpochDay(day).atTime(LocalTime.parse(slot)).atZone(now.zone)
                if (at <= now) continue
                val task = h.tasks(day, listOf(habit)).first { it.slot == slot }
                if (task.state != "Open") continue
                yield(task to at)
                break
            }
        }
    }
}

internal fun Context.scheduleAlerts(h: History) {
    val alarms = getSystemService(AlarmManager::class.java)
    for ((task, at) in h.upcoming()) alarms.scheduleReminder(
        at.toInstant().toEpochMilli(),
        signal(task, "ring"),
    )
}

suspend fun Context.refresh(h: History) {
    scheduleAlerts(h)
    // Retire displayed alerts as soon as the user checks in, edits or archives the habit.
    val manager = getSystemService(NotificationManager::class.java)
    val open =
        h.tasks(h.today)
            .filter { it.state == "Open" && !it.h.archived }
            .map { it.notificationKey() }
            .toSet()
    manager.activeNotifications
        .filter { it.id == 1 && it.tag != null && it.tag !in open }
        .forEach { manager.cancel(it.tag, it.id) }
    updateWidgets(h)
}

private fun Task.notificationKey() = "${h.id}/$slot/$day"

class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val ticket = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                process(c, i)
            } finally {
                ticket.finish()
            }
        }
    }

    internal suspend fun process(c: Context, i: Intent) {
        val parts = i.data?.pathSegments
        if (parts?.size == 3) {
            val history = c.history()
            val task =
                history.tasks(history.today).find {
                    it.h.id == parts[0] &&
                        it.slot.ifEmpty { "untimed" } == parts[1] &&
                        it.day.toString() == parts[2] &&
                        it.state == "Open" &&
                        !it.h.archived
                }
            if (task != null) handle(c, task, i.action)
        }
        c.refresh(c.history())
    }

    private suspend fun handle(c: Context, t: Task, action: String?) {
        val manager = c.getSystemService(NotificationManager::class.java)
        val key = t.notificationKey()
        manager.cancel(key, 1)
        if (action == "ring" || action == "later") {
            val n =
                NotificationCompat.Builder(c, "due")
                    .setSmallIcon(R.drawable.logo)
                    .setContentTitle(if (c.locked) "Daymark" else t.h.name)
                    .setContentText(
                        if (c.locked) "A habit is due"
                        else "${t.slot}  •  ${t.h.note.ifBlank { t.h.kind }}"
                    )
                    .setContentIntent(c.openApp())
                    .setAutoCancel(true)
                    .setTimeoutAfter(86400000)
            if (!c.locked)
                for (label in listOf("Done", "10 min", "Missed")) n.addAction(
                    0,
                    label,
                    c.signal(t, label),
                )
            if (manager.canRemind()) manager.notify(key, 1, n.build())
        } else if (action == "widgetDone") {
            if (c.widgetMode == "Full") c.database().store().save(t.mark("Done"))
        } else if (!c.locked) {
            when (action) {
                "10 min" ->
                    c.getSystemService(AlarmManager::class.java)
                        .scheduleReminder(System.currentTimeMillis() + 600000, c.signal(t, "later"))
                "Done",
                "Missed" -> c.database().store().save(t.mark(action))
            }
        }
    }
}
