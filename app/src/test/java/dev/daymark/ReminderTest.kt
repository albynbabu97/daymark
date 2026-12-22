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
                assertEquals("Read", alert.extras.getString(Notification.EXTRA_TITLE))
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
}
