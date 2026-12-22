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
            onNodeWithText("Light").assertIsSelected()
            onNodeWithText("Dark").performClick()
            onNodeWithText("Dark").assertIsSelected()
            activityRule.scenario.recreate()
            onNodeWithContentDescription("Settings").performClick()
            onNodeWithText("Dark").assertIsSelected()
            onNodeWithText("Light").performClick()
            onNodeWithText("Light").assertIsSelected()
        }
    }

    @Test
    fun launcherPreviewsAndPrivacy() {
        val a = compose.activity
        val ids =
            listOf(
                R.xml.widget_today,
                R.xml.widget_week,
                R.xml.widget_quick,
                R.xml.widget_streak,
                R.xml.widget_ring,
                R.xml.widget_flame,
                R.xml.widget_fire,
                R.xml.widget_tick,
                R.xml.widget_chart,
            )
        val images =
            ids.map { id ->
                a.resources.getXml(id).use { parser ->
                    while (parser.next() == org.xmlpull.v1.XmlPullParser.START_DOCUMENT) continue
                    assertEquals("appwidget-provider", parser.name)
                    val ns = "http://schemas.android.com/apk/res/android"
                    val layout = parser.getAttributeResourceValue(ns, "previewLayout", 0)
                    val image = parser.getAttributeResourceValue(ns, "previewImage", 0)
                    assertNotNull(a.getDrawable(image))
                    compose.runOnIdle { assertNotNull(a.layoutInflater.inflate(layout, null)) }
                    image
                }
            }
        assertEquals(9, images.distinct().size)
        val sample = Card("Longest streak", "18 days", "Read before bed", 2)
        try {
            a.preferences.edit().putBoolean("lock", true).apply()
            compose.runOnIdle {
                fun view() = a.renderWidget(sample).apply(a, FrameLayout(a))
                assertEquals("18 days", view().findViewById<TextView>(R.id.summary).text.toString())
                assertEquals(
                    "Current best",
                    view().findViewById<TextView>(R.id.detail).text.toString(),
                )
                a.preferences.edit().putString("widgetMode", "Full").apply()
                assertEquals(
                    sample.detail,
                    view().findViewById<TextView>(R.id.detail).text.toString(),
                )
                a.preferences.edit().putString("widgetMode", "Private").apply()
                assertEquals("Daymark", view().findViewById<TextView>(R.id.summary).text.toString())
            }
        } finally {
            a.preferences.edit().remove("lock").remove("widgetMode").apply()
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
                    it.action == "widgetDone"
                }
            assertEquals(Reminder::class.java.name, sent.component?.className)
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                a.preferences.edit().putBoolean("lock", true).apply()
                Reminder().process(a, sent)
                assertTrue(a.history().tasks(h.start).any { it.h.id == h.id && it.state == "Open" })
                a.preferences.edit().putString("widgetMode", "Full").apply()
                Reminder().process(a, sent)
                assertTrue(a.history().tasks(h.start).any { it.h.id == h.id && it.state == "Done" })
            }
            compose.runOnIdle {
                a.preferences
                    .edit()
                    .putString("widgetMode", "Summary")
                    .putBoolean("light", true)
                    .apply()
                val locked = a.renderWidget(card).apply(a, FrameLayout(a))
                assertEquals(
                    "Habit pending",
                    locked.findViewById<TextView>(R.id.summary).text.toString(),
                )
                assertEquals(View.GONE, locked.findViewById<View>(R.id.check).visibility)
            }
        } finally {
            a.preferences.edit().remove("widgetMode").remove("lock").remove("light").apply()
            runBlocking {
                a.database().store().apply {
                    clear(h.id)
                    remove(h)
                }
            }
        }
    }

    @Test
    fun compactTilesRenderAndRespectPrivacy() {
        val a = compose.activity
        val habit = Habit(name = "Walk", start = 10, times = "11:15")
        val h = History(listOf(habit), emptyList(), 10)
        val counters = listOf(Counter(name = "Read", since = 2))
        try {
            compose.runOnIdle {
                val expected =
                    mapOf(
                        Tile.RING to "0%",
                        Tile.TICK to "Walk",
                        Tile.FLAME to "8",
                        Tile.CHART to "0%",
                    )
                for ((tile, value) in expected) {
                    val card = h.card(tile.provider, counters)
                    val root = FrameLayout(a)
                    a.preferences.edit().putBoolean("lock", false).apply()
                    val view = a.renderWidget(card, tile).apply(a, root)
                    assertEquals(value, view.findViewById<TextView>(R.id.summary).text.toString())
                    assertEquals(View.VISIBLE, view.findViewById<View>(R.id.check).visibility)
                    a.preferences
                        .edit()
                        .putBoolean("lock", true)
                        .putString("widgetMode", "Private")
                        .apply()
                    val hidden = a.renderWidget(card, tile).apply(a, root)
                    assertNotEquals(
                        value,
                        hidden.findViewById<TextView>(R.id.summary).text.toString(),
                    )
                    assertEquals(View.GONE, hidden.findViewById<View>(R.id.check).visibility)
                }
                assertTrue(
                    a.getDrawable(R.mipmap.daymark)
                        is android.graphics.drawable.AdaptiveIconDrawable
                )
            }
        } finally {
            a.preferences.edit().remove("lock").remove("widgetMode").apply()
        }
    }
}
