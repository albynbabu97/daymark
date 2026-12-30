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
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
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
    for (habit in
        h.habits.filter {
            !it.archived &&
                it.times.isNotEmpty() &&
                it.paused?.split(",")?.none { span ->
                    span.endsWith(":") && span.substringBefore(":").toLong() <= today
                } != false
        }) {
        for (slot in habit.slots()) {
            val first = maxOf(h.today, habit.start)
            for (day in first..minOf(first + 3700, habit.end ?: Long.MAX_VALUE)) {
                if (!habit.due(day)) continue
                val at = LocalDate.ofEpochDay(day).atTime(LocalTime.parse(slot)).atZone(now.zone)
                if (at <= now) continue
                val task = h.tasks(day, listOf(habit)).firstOrNull { it.slot == slot } ?: continue
                if (task.state != "Open") continue
                yield(task to at)
                break
            }
        }
    }
}

private val alarmLock = Any()

private fun Task.batchKey() = "due/$day/$slot"

private fun Task.notificationKey() = "${h.id}/$slot/$day"

private fun Context.batchSignal(task: Task, action: String = "ring") =
    PendingIntent.getBroadcast(
        this,
        0,
        Intent(this, Reminder::class.java)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .setAction(action)
            .setData(Uri.parse("daymark://batch/${task.day}/${task.slot}")),
        flags,
    )

internal fun Context.scheduleAlerts(h: History, now: ZonedDateTime = ZonedDateTime.now()) {
    val alarms = getSystemService(AlarmManager::class.java)
    val upcoming = h.upcoming(now).distinctBy { it.first.batchKey() }.toList()
    synchronized(alarmLock) {
        val armed =
            preferences
                .getStringSet("armed", emptySet())
                .orEmpty()
                .filter { it.startsWith("due/${h.today}/") }
                .toMutableSet()
        for ((task, at) in upcoming) {
            alarms.scheduleReminder(at.toInstant().toEpochMilli(), batchSignal(task))
            armed.add(task.batchKey())
        }
        preferences.edit().putStringSet("armed", armed).apply()
        upcoming
            .minOfOrNull { it.second.toInstant().toEpochMilli() }
            ?.let { armBackup(nextJob, it) }
        ensureRecovery(upcoming.isNotEmpty() || armed.isNotEmpty())
    }
}

private fun Context.postDue(tasks: List<Task>, kind: String, tag: String, silent: Boolean = false) {
    if (tasks.isEmpty()) return
    val manager = getSystemService(NotificationManager::class.java)
    if (!manager.canRemind()) return
    val copy = copyFor(tasks, kind)
    val ongoing = tasks.any { it.h.persistent == true }
    val n =
        NotificationCompat.Builder(this, "due")
            .setSmallIcon(R.drawable.logo)
            .setContentTitle(copy.title)
            .setContentText(copy.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.text))
            .setContentIntent(openApp())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setTimeoutAfter(86400000)
            .setSilent(silent)
    if (!locked) {
        if (tasks.size == 1)
            for (label in listOf("Done", "10 min", "Missed")) n.addAction(
                0,
                label,
                signal(tasks.first(), label),
            )
        else n.addAction(0, "Check in", openApp())
    }
    manager.notify(tag, 1, n.build())
    if (!silent && ongoing) {
        val operation =
            if (tag == tasks.first().batchKey()) batchSignal(tasks.first(), "repeat")
            else signal(tasks.first(), "repeat")
        getSystemService(AlarmManager::class.java)
            .scheduleReminder(System.currentTimeMillis() + 1800000, operation)
    }
}

private fun Context.deliverBatch(tasks: List<Task>) {
    if (tasks.isEmpty()) return
    synchronized(alarmLock) {
        val key = tasks.first().batchKey()
        val sent = preferences.getStringSet("delivered", emptySet()).orEmpty()
        if (key in sent || !getSystemService(NotificationManager::class.java).canRemind()) return
        postDue(tasks, "ring", key)
        preferences
            .edit()
            .putStringSet(
                "delivered",
                sent.filter { it.startsWith("due/${tasks.first().day}/") }.toSet() + key,
            )
            .putLong("lastReminder", System.currentTimeMillis())
            .apply()
    }
}

internal fun Context.reconcile(h: History, now: ZonedDateTime = ZonedDateTime.now()) {
    val manager = getSystemService(NotificationManager::class.java)
    val open = h.tasks(h.today).filter { it.state == "Open" && !it.h.archived }
    val singles = open.map { it.notificationKey() }.toSet()
    val batches = open.filter { it.slot.isNotBlank() }.groupBy { it.batchKey() }
    val armed = preferences.getStringSet("armed", emptySet()).orEmpty()
    for ((key, tasks) in batches) {
        if (key !in armed) continue
        val time = h.today.date().atTime(LocalTime.parse(tasks.first().slot)).atZone(now.zone)
        if (Duration.between(time, now).toMillis() in 0..7200000L) deliverBatch(tasks)
    }
    for (active in manager.activeNotifications.filter { it.id == 1 }) {
        val tag = active.tag ?: continue
        val batch = batches[tag]
        if (batch == null) {
            if (tag !in singles) manager.cancel(tag, 1)
        } else if (
            active.notification.extras.getString(Notification.EXTRA_TEXT) !=
                copyFor(batch, "ring").text
        ) {
            postDue(batch, "ring", tag, silent = true)
        }
    }
}

suspend fun Context.refresh(h: History) {
    scheduleAlerts(h)
    reconcile(h)
    careAlerts(h)
    updateWidgets(h)
}

class Reschedule : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val ticket = goAsync()
        val app = c.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.refresh(app.history())
            } finally {
                ticket.finish()
            }
        }
    }
}

class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == "probe") {
            c.applicationContext.deliverProbe(i.getLongExtra("due", 0L), "Alarm")
            return
        }
        val ticket = goAsync()
        val app = c.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                process(app, i)
            } finally {
                ticket.finish()
            }
        }
    }

    internal suspend fun process(c: Context, i: Intent) {
        if (i.action == "probe") {
            c.deliverProbe(i.getLongExtra("due", 0L), "Alarm")
            return
        }
        val parts = i.data?.pathSegments.orEmpty()
        val history = c.history()
        val open = history.tasks(history.today).filter { it.state == "Open" && !it.h.archived }
        if (i.data?.host == "batch" && parts.size == 2) {
            if (parts[0] == history.today.toString()) {
                val batch = open.filter { it.slot == parts[1] }
                if (i.action == "ring") c.deliverBatch(batch)
                else if (i.action == "repeat" && batch.any { it.h.persistent == true })
                    c.postDue(batch, "repeat", batch.first().batchKey())
            }
        } else if (parts.size == 3) {
            val task =
                open.find {
                    it.h.id == parts[0] &&
                        it.slot.ifEmpty { "untimed" } == parts[1] &&
                        it.day.toString() == parts[2]
                }
            if (task != null)
                when (i.action) {
                    "ring" -> c.deliverBatch(open.filter { it.slot == task.slot })
                    "later" -> c.postDue(listOf(task), "later", task.notificationKey())
                    "repeat" ->
                        if (task.h.persistent == true) {
                            val manager = c.getSystemService(NotificationManager::class.java)
                            if (manager.activeNotifications.any { it.tag == task.batchKey() }) {
                                val group = open.filter { it.slot == task.slot }
                                c.postDue(group, "repeat", task.batchKey())
                            } else c.postDue(listOf(task), "repeat", task.notificationKey())
                        }
                    "widgetDone" ->
                        if (c.widgetMode == "Full") c.database().store().save(task.mark("Done"))
                    "10 min" -> if (!c.locked) c.snooze(task)
                    "Done",
                    "Missed" -> if (!c.locked) c.database().store().save(task.mark(i.action!!))
                }
        }
        c.refresh(c.history())
    }
}

private fun Context.careAlerts(history: History) {
    val alarms = getSystemService(AlarmManager::class.java)
    val manager = getSystemService(NotificationManager::class.java)
    val care =
        history.habits.filter { it.kind != "Habit" && !it.archived && !it.pausedOn(history.today) }
    val keys = care.map { "care-" + it.id }.toSet()
    manager.activeNotifications
        .filter { it.id == 3 && it.tag !in keys }
        .forEach { manager.cancel(it.tag, 3) }
    for (h in care) {
        val warning = history.warning(h)
        val key = "care-${h.id}"
        if (warning == null) {
            if (preferences.contains(key)) preferences.edit().remove(key).apply()
            manager.cancel(key, 3)
        } else if (preferences.getString(key, null) != warning && manager.canRemind()) {
            manager.notify(
                key,
                3,
                NotificationCompat.Builder(this, "due")
                    .setSmallIcon(R.drawable.logo)
                    .setContentTitle(if (locked) "Daymark" else "A little heads-up · ${h.name} 🌿")
                    .setContentText(if (locked) "Time for a little supply check 🌿" else warning)
                    .setAutoCancel(true)
                    .setContentIntent(openApp())
                    .build(),
            )
            preferences.edit().putString(key, warning).apply()
        }
        val expiry = h.expiry ?: continue
        val whenDue = if (expiry - history.today > 7) expiry - 7 else expiry
        if (whenDue > history.today)
            alarms.scheduleReminder(
                whenDue
                    .date()
                    .atTime(9, 0)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli(),
                signal(Task(h, whenDue, "", "Open"), "care"),
            )
    }
}

internal fun Context.snooze(t: Task) {
    val manager = getSystemService(NotificationManager::class.java)
    manager.cancel(t.notificationKey(), 1)
    val grouped =
        manager.activeNotifications.any {
            it.tag == t.batchKey() && it.notification.actions?.size == 1
        }
    if (!grouped) manager.cancel(t.batchKey(), 1)
    getSystemService(AlarmManager::class.java).apply {
        cancel(signal(t, "repeat"))
        if (!grouped) cancel(batchSignal(t, "repeat"))
        scheduleReminder(System.currentTimeMillis() + 600000, signal(t, "later"))
    }
}
