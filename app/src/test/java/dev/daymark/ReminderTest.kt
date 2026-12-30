package dev.daymark

import android.app.*
import java.time.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderTest {
    private val app
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun nextAlertSkipsCheckedAndUntimedSlots() {
        val now = ZonedDateTime.parse("2026-01-06T07:30:00+05:30")
        val today = now.toLocalDate().toEpochDay()
        val h = Habit(name = "Walk", start = today, times = "08:00,14:15")
        val history =
            History(
                listOf(h, Habit(name = "Untimed", start = today), h.copy(archived = true)),
                listOf(Mark(h.id, today, "08:00", "Done")),
                today,
            )
        val times = history.upcoming(now).map { it.second }.sorted().toList()
        assertEquals(
            listOf(now.withHour(14).withMinute(15), now.plusDays(1).withHour(8).withMinute(0)),
            times,
        )
    }

    @Test
    fun blockedNotificationsSkipTestAlert() {
        val manager = app.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(false)
        try {
            assertFalse(manager.canRemind())
            app.testReminder()
            assertTrue(manager.activeNotifications.none { it.id == 2 })
        } finally {
            shadowOf(manager).setNotificationsEnabled(true)
        }
    }

    @Test
    fun exactAndFallbackSchedules() {
        val alarms = app.getSystemService(AlarmManager::class.java)
        val tomorrow = LocalDate.now().plusDays(1)
        val h = Habit(name = "Reading", times = "08:30", start = tomorrow.toEpochDay())
        for (exact in listOf(false, true)) {
            ShadowAlarmManager.setCanScheduleExactAlarms(exact)
            runBlocking(Dispatchers.IO) {
                app.refresh(History(listOf(h), emptyList(), h.start - 1))
            }
            val alarm =
                shadowOf(alarms).scheduledAlarms.single {
                    shadowOf(it.operation).savedIntent.action == "ring"
                }
            assertEquals(exact, alarm.windowLengthMs == 0L)
            assertEquals(
                tomorrow.atTime(8, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                alarm.triggerAtMs,
            )
        }
    }

    @Test
    fun deliverySnoozeCompletionAndStaleAlarm() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val notifications = app.getSystemService(NotificationManager::class.java)
        val h = Habit(name = "Read", times = "00:00")
        val receiver = Reminder()
        runBlocking(Dispatchers.IO) {
            val dao = app.database().store()
            dao.save(h)
            try {
                val task = app.history().tasks(h.start).first { it.h == h }
                val ring = shadowOf(app.signal(task, "ring")).savedIntent
                receiver.process(app, ring)
                val alert = notifications.activeNotifications.single { it.id == 1 }.notification
                assertTrue(
                    alert.extras.getString(Notification.EXTRA_TEXT)!!.contains("Time for Read")
                )
                assertEquals(
                    listOf("Done", "10 min", "Missed"),
                    alert.actions.map { it.title.toString() },
                )
                receiver.process(app, shadowOf(alert.actions[1].actionIntent).savedIntent)
                assertTrue(notifications.activeNotifications.none { it.id == 1 })
                val snooze =
                    shadowOf(app.getSystemService(AlarmManager::class.java))
                        .scheduledAlarms
                        .single { shadowOf(it.operation).savedIntent.action == "later" }
                assertTrue(snooze.triggerAtMs - System.currentTimeMillis() in 590000L..600000L)
                receiver.process(app, shadowOf(snooze.operation).savedIntent)
                assertTrue(notifications.activeNotifications.any { it.id == 1 })
                dao.save(task.mark("Done"))
                app.refresh(app.history())
                receiver.process(app, ring)
                assertTrue(notifications.activeNotifications.none { it.id == 1 })
                app.testReminder()
                assertTrue(notifications.activeNotifications.any { it.id == 2 })
            } finally {
                dao.clear(h.id)
                dao.remove(h)
                notifications.cancelAll()
            }
        }
    }

    @Test
    fun personalizedCopyAndPrivacy() {
        val tasks =
            listOf("Vitamin C", "Omega 3", "Walk").map {
                Task(Habit(name = it), 1, "09:00", "Open")
            }
        val custom = "Hi {name}, time for {habits} at {time}!"
        assertEquals(
            "Hi Albyn, time for Vitamin C at 09:00!",
            reminderCopy(tasks.take(1), "Albyn", custom, false, "ring").text,
        )
        assertTrue(
            reminderCopy(tasks.take(2), "Albyn", custom, false, "ring")
                .text
                .startsWith("Hi Albyn, time for Vitamin C and Omega 3")
        )
        assertTrue(
            reminderCopy(tasks, "Albyn", "", false, "ring")
                .text
                .contains("Vitamin C, Omega 3, and Walk")
        )
        for (kind in listOf("ring", "later", "repeat")) {
            val private = reminderCopy(tasks, "Albyn", custom, true, kind)
            assertFalse(private.toString().contains("Albyn"))
            assertFalse(private.toString().contains("Vitamin"))
        }
    }

    @Test
    fun oneAlarmForTwoHabitsAndRecoveryDoesNotDoubleNotify() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(NotificationManager::class.java)
        val alarms = app.getSystemService(AlarmManager::class.java)
        val receiver = Reminder()
        val today = LocalDate.now()
        val day = today.toEpochDay()
        val habits = listOf("Vitamin C", "Omega 3").map { Habit(name = it, times = "09:00") }
        runBlocking(Dispatchers.IO) {
            val dao = app.database().store()
            try {
                habits.forEach { dao.save(it) }
                val h = app.history()
                val before = today.atTime(8, 55).atZone(ZoneId.systemDefault())
                app.scheduleAlerts(h, before)
                val operation =
                    shadowOf(alarms)
                        .scheduledAlarms
                        .single { shadowOf(it.operation).savedIntent.action == "ring" }
                        .operation
                val intent = shadowOf(operation).savedIntent
                assertEquals("batch", intent.data!!.host)
                app.preferences.edit().putString("nickname", "Albyn").apply()
                app.reconcile(h, before)
                assertTrue(manager.activeNotifications.none { it.id == 1 })
                app.reconcile(h, before.plusMinutes(15))
                val notification = manager.activeNotifications.single { it.id == 1 }.notification
                assertTrue(
                    notification.extras.getString(Notification.EXTRA_TITLE)!!.contains("Albyn")
                )
                val body = notification.extras.getString(Notification.EXTRA_TEXT)!!
                habits.forEach { assertTrue(body.contains(it.name)) }
                assertEquals("Check in", notification.actions.single().title.toString())
                dao.save(Mark(habits.first().id, day, "09:00", "Done"))
                app.reconcile(app.history(), before.plusMinutes(20))
                val remaining = manager.activeNotifications.single { it.id == 1 }.notification
                assertEquals(3, remaining.actions.size)
                assertFalse(
                    remaining.extras.getString(Notification.EXTRA_TEXT)!!.contains("Vitamin C")
                )
                manager.cancelAll()
                receiver.process(app, intent)
                assertTrue(manager.activeNotifications.none { it.id == 1 })
            } finally {
                for (habit in habits) {
                    dao.clear(habit.id)
                    dao.remove(habit)
                }
                app.preferences
                    .edit()
                    .remove("nickname")
                    .remove("armed")
                    .remove("delivered")
                    .apply()
                manager.cancelAll()
            }
        }
    }

    @Test
    fun scheduledProbeUsesTheAlarmReceiver() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.scheduleProbe()
        val alarm =
            shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single {
                shadowOf(it.operation).savedIntent.action == "probe"
            }
        assertTrue(alarm.triggerAtMs - android.os.SystemClock.elapsedRealtime() in 55000L..60000L)
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        val intent = shadowOf(alarm.operation).savedIntent
        assertTrue(intent.flags and android.content.Intent.FLAG_RECEIVER_FOREGROUND != 0)
        val job =
            app.getSystemService(android.app.job.JobScheduler::class.java).getPendingJob(probeJob)!!
        assertEquals(intent.getLongExtra("due", 0), job.extras.getLong("due"))
        Reminder().onReceive(app, intent)
        app.deliverProbe(job.extras.getLong("due"), "Backup job")
        assertEquals("Alarm", app.preferences.getString("probeSource", null))
        assertTrue(
            app.getSystemService(NotificationManager::class.java).activeNotifications.any {
                it.id == 4
            }
        )
    }

    @Test
    fun backupTestPostsOnceAndIgnoresStaleAlarms() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.scheduleProbe()
        val due = app.preferences.getLong("probeDue", 0L)
        app.deliverProbe(due - 1, "Alarm")
        assertFalse(app.preferences.contains("probeSource"))
        app.deliverProbe(due, "Backup job")
        app.deliverProbe(due, "Alarm")
        assertEquals("Backup job", app.preferences.getString("probeSource", null))
        val alert =
            app.getSystemService(NotificationManager::class.java).activeNotifications.single {
                it.id == 4
            }
        assertTrue(
            alert.notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("Backup job")
        )
    }
}
