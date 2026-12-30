package dev.daymark

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationCompat
import androidx.lifecycle.*

internal fun AlarmManager.precise() = Build.VERSION.SDK_INT < 31 || canScheduleExactAlarms()

internal fun AlarmManager.scheduleReminder(at: Long, operation: PendingIntent) {
    if (precise()) {
        try {
            setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            return
        } catch (_: SecurityException) {
            // Special access may change between checking it and setting the alarm.
        }
    }
    setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
}

internal fun NotificationManager.reminderChannel(): NotificationChannel {
    val existing = getNotificationChannel("due")
    if (existing != null) return existing
    val channel = NotificationChannel("due", "Reminders", NotificationManager.IMPORTANCE_HIGH)
    createNotificationChannel(channel)
    return channel
}

internal fun NotificationManager.canRemind() =
    areNotificationsEnabled() && reminderChannel().importance != NotificationManager.IMPORTANCE_NONE

private val probeLock = Any()

internal fun Context.scheduleProbe() =
    synchronized(probeLock) {
        val due = System.currentTimeMillis() + 60000L
        val intent =
            Intent(this, Reminder::class.java)
                .setAction("probe")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra("due", due)
        val operation =
            PendingIntent.getBroadcast(
                this,
                23,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
            )
        val alarm = getSystemService(AlarmManager::class.java)
        val trigger = android.os.SystemClock.elapsedRealtime() + 60000L
        preferences
            .edit()
            .putLong("probeDue", due)
            .remove("probeSource")
            .remove("probeReceived")
            .apply()
        getSystemService(NotificationManager::class.java).cancel(4)
        val exact =
            alarm.precise() &&
                try {
                    alarm.setExactAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        trigger,
                        operation,
                    )
                    true
                } catch (_: SecurityException) {
                    false
                }
        if (!exact)
            alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, operation)
        val backup = armBackup(probeJob, due)
        preferences.edit().putBoolean("probeExact", exact).putBoolean("probeBackup", backup).apply()
    }

internal fun Context.deliverProbe(due: Long, source: String) =
    synchronized(probeLock) {
        if (
            due <= 0L ||
                due != preferences.getLong("probeDue", 0L) ||
                preferences.contains("probeSource")
        )
            return@synchronized
        val now = System.currentTimeMillis()
        val status =
            when {
                now - due > 3600000L -> "Expired"
                !getSystemService(NotificationManager::class.java).canRemind() ->
                    "Notifications blocked"
                else -> {
                    testReminder(source)
                    source
                }
            }
        preferences.edit().putLong("probeReceived", now).putString("probeSource", status).apply()
    }

internal fun Context.testReminder(source: String? = null) {
    val manager = getSystemService(NotificationManager::class.java)
    val scheduled = source != null
    if (manager.canRemind())
        manager.notify(
            if (scheduled) 4 else 2,
            NotificationCompat.Builder(this, "due")
                .setSmallIcon(R.drawable.logo)
                .setContentTitle(
                    if (scheduled) "Daymark · Test delivered 🎯" else "Daymark · Hello there 👋"
                )
                .setContentText(
                    if (scheduled) "Your one-minute test arrived via $source."
                    else "Ping! Notifications work. Try the one-minute alarm next."
                )
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setTimeoutAfter(if (scheduled) 3600000L else 60000L)
                .setAutoCancel(true)
                .build(),
        )
}

@Composable
private fun MainActivity.ProbeStatus(revision: Int) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val due = remember(revision) { preferences.getLong("probeDue", 0) }
    if (due == 0L) return
    val source = preferences.getString("probeSource", null)
    LaunchedEffect(due, source, revision) {
        do {
            now = System.currentTimeMillis()
            if (source != null || now > due + 3600000L) break
            kotlinx.coroutines.delay(if (now < due + 15000L) 1000L else 5000L)
        } while (true)
    }
    val seconds = (due - now + 999L) / 1000L
    Caption(
        when {
            source != null ->
                "Last test · $source · " +
                    java.text.DateFormat.getTimeInstance()
                        .format(java.util.Date(preferences.getLong("probeReceived", 0)))
            seconds > 0 ->
                "Test in ${seconds}s · " +
                    (if (preferences.getBoolean("probeExact", false)) "Precise alarm"
                    else "Approximate alarm") +
                    (if (preferences.getBoolean("probeBackup", false)) " + backup" else "")
            else -> "No delivery confirmed yet. Check precise alarms and background battery access."
        }
    )
    if (source == "Backup job" || (source == null && seconds <= 0)) {
        OutlinedButton({
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName"),
                )
            )
        }) {
            Text("Open app settings")
        }
    }
}

@Composable
internal fun MainActivity.ReminderSettings(history: History, now: java.time.LocalDateTime) {
    val manager = getSystemService(NotificationManager::class.java)
    val alarms = getSystemService(AlarmManager::class.java)
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(this) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val allowed = remember(revision) { manager.areNotificationsEnabled() }
    val importance = remember(revision) { manager.reminderChannel().importance }
    val exact = remember(revision) { alarms.precise() }
    val next by
        produceState<String?>(null, revision, history, now) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    history
                        .upcoming()
                        .minByOrNull { it.second }
                        ?.second
                        ?.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm"))
                        ?: ""
                }
        }
    val enabled = allowed && importance != NotificationManager.IMPORTANCE_NONE
    fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName"),
                )
            )
        }
    }
    Panel(lilac, Modifier.fillMaxWidth()) {
        Title("Reminders")
        Caption(
            when {
                !allowed -> "Notifications are off for Daymark."
                !enabled -> "The Reminders channel is off."
                importance < NotificationManager.IMPORTANCE_DEFAULT ->
                    "Reminders are set to silent delivery."
                else ->
                    "Notifications are on. Set an alert time in each habit to receive reminders."
            }
        )
        next?.let {
            Caption(
                if (it.isEmpty())
                    "No upcoming reminders. Add a future alert time to an active habit."
                else "Next scheduled alert · $it"
            )
        }
        var template by remember {
            mutableStateOf(preferences.getString("reminderTemplate", "").orEmpty())
        }
        var customize by remember { mutableStateOf(false) }
        OutlinedButton({ customize = !customize }) {
            Text(if (customize) "Close message editor" else "Customize reminders")
        }
        if (customize) {
            Field("Reminder message", template) {
                template = it.take(200)
                preferences.edit().putString("reminderTemplate", template).apply()
            }
            Caption(
                "Use {name}, {habits} and {time}. Leave blank for playful greetings. Saved automatically."
            )
            val examples =
                listOf("Vitamin C", "Omega 3").map {
                    Task(Habit(name = it), history.today, "09:00", "Open")
                }
            var reveal by remember { mutableStateOf(!hideReminderDetails) }
            if (locked) {
                Text("Show personalized reminders while locked")
                Caption(
                    "Anyone who sees notifications could read your name, habit names and notes. Check-ins still require unlocking."
                )
                Switch(
                    reveal,
                    { enabledDetails ->
                        reveal = enabledDetails
                        preferences.edit().putBoolean("showReminderDetails", enabledDetails).apply()
                        if (!enabledDetails)
                            manager.activeNotifications
                                .filter { it.id == 1 }
                                .forEach { manager.cancel(it.tag, it.id) }
                    },
                )
            }
            val sample =
                reminderCopy(
                    examples,
                    preferences.getString("nickname", "").orEmpty(),
                    template,
                    locked && !reveal,
                    "ring",
                )
            Caption("Example · ${sample.title}")
            Text(sample.text)
            if (locked && !reveal) Caption("Your reminder details are hidden.")
            else Caption("Edit your greeting name under Personal touches.")
        }
        if (enabled) {
            Button({ testReminder() }) { Text("Send test notification") }
            OutlinedButton({
                scheduleProbe()
                revision++
                toast("Alarm scheduled. Leave Daymark and wait one minute.")
            }) {
                Text("Test alarm in 1 minute")
            }
            Caption(
                "This tests background delivery. Android can delay it without precise alarm access."
            )
            ProbeStatus(revision)
            listOf("lastReminder" to "Last reminder posted").forEach { (key, label) ->
                val stamp = remember(now, revision) { preferences.getLong(key, 0L) }
                if (stamp > 0)
                    Caption(
                        "$label · ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(java.util.Date(stamp))}"
                    )
            }
        }
        OutlinedButton({
            val intent =
                Intent(
                        if (allowed) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                        else Settings.ACTION_APP_NOTIFICATION_SETTINGS
                    )
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            if (allowed) intent.putExtra(Settings.EXTRA_CHANNEL_ID, "due")
            open(intent)
        }) {
            Text("Notification settings")
        }
        Caption(
            if (exact) "Precise alarms are available."
            else "Android may delay reminders. Allow alarms and reminders for more precise timing."
        )
        if (!exact && Build.VERSION.SDK_INT >= 31)
            OutlinedButton({
                open(
                    Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:$packageName"),
                    )
                )
            }) {
                Text("Allow precise alarms")
            }
    }
}
