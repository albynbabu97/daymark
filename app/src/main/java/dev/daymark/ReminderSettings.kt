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

internal fun Context.testReminder() {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.canRemind())
        manager.notify(
            2,
            NotificationCompat.Builder(this, "due")
                .setSmallIcon(R.drawable.logo)
                .setContentTitle("Daymark")
                .setContentText("Test reminder · Notifications are working.")
                .setTimeoutAfter(60000)
                .setAutoCancel(true)
                .build(),
        )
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
        if (enabled) Button({ testReminder() }) { Text("Send test notification") }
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
