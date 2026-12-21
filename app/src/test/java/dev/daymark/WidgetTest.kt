package dev.daymark

import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun switchAndRestore() {
        with(compose) {
            onNodeWithContentDescription("Settings").performClick()
            onNodeWithText("Dark").assertIsSelected()
            onNodeWithText("Light").performClick()
            onNodeWithText("Light").assertIsSelected()
            activityRule.scenario.recreate()
            onNodeWithContentDescription("Settings").performClick()
            onNodeWithText("Light").assertIsSelected()
            onNodeWithText("Dark").performClick()
            onNodeWithText("Dark").assertIsSelected()
        }
    }

    @Test
    fun summaries() {
        val h = Habit(name = "Walk", start = 10, times = "08:00,18:00")
        val data = History(listOf(h), listOf(Mark(h.id, 10, "08:00", "Done")), 10)
        assertEquals("1 of 2 done", data.card(SummaryWidget::class.java, emptyList()).value)
        assertEquals("18:00", data.card(QuickWidget::class.java, emptyList()).check?.slot)
        assertEquals("50% complete", data.card(WeekWidget::class.java, emptyList()).value)
        assertEquals(
            "8 days",
            data.card(StreakWidget::class.java, listOf(Counter(name = "Read", since = 2))).value,
        )
    }

    @Test
    fun untimedCheckAndLock() {
        val a = compose.activity
        val h = Habit(name = "Stretch")
        try {
            val card = runBlocking {
                a.database().store().save(h)
                a.history().card(QuickWidget::class.java, emptyList())
            }
            compose.runOnIdle {
                val root = FrameLayout(a)
                val widget = a.renderWidget(card).apply(a, root)
                assertEquals("Stretch", widget.findViewById<TextView>(R.id.summary).text.toString())
                assertTrue(widget.findViewById<View>(R.id.check).performClick())
            }
            // Robolectric records explicit PendingIntent broadcasts without routing
            // them to manifest receivers. Exercise the receiver with the captured intent.
            val sent =
                org.robolectric.Shadows.shadowOf(a.application).broadcastIntents.last {
                    it.action == "Done"
                }
            assertEquals(Reminder::class.java.name, sent.component?.className)
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                Reminder().process(a, sent)
                assertTrue(a.history().tasks(h.start).any { it.h.id == h.id && it.state == "Done" })
            }
            compose.runOnIdle {
                a.preferences.edit().putBoolean("lock", true).putBoolean("light", true).apply()
                val locked = a.renderWidget(card).apply(a, FrameLayout(a))
                assertEquals("Locked", locked.findViewById<TextView>(R.id.summary).text.toString())
                assertEquals(View.GONE, locked.findViewById<View>(R.id.check).visibility)
            }
        } finally {
            a.preferences.edit().remove("lock").remove("light").apply()
            runBlocking {
                a.database().store().apply {
                    clear(h.id)
                    remove(h)
                }
            }
        }
    }
}
