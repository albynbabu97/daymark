package dev.daymark

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

open class SummaryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val ticket = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                context.updateWidgets(context.history())
            } finally {
                ticket.finish()
            }
        }
    }
}

class QuickWidget : SummaryWidget()

class StreakWidget : SummaryWidget()

class WeekWidget : SummaryWidget()

internal data class Card(
    val heading: String,
    val value: String,
    val detail: String,
    val destination: Int = 0,
    val check: Task? = null,
)

internal fun History.card(provider: Class<*>, counters: List<Counter>): Card {
    val tasks = tasks(today)
    val done = tasks.count { it.state == "Done" }
    return when (provider) {
        QuickWidget::class.java -> {
            val next =
                tasks.filter { it.state == "Open" }.minByOrNull { it.slot.ifEmpty { "24:00" } }
            if (next == null) Card("CHECK-IN", "Nothing pending", "View today")
            else
                Card(
                    "CHECK-IN",
                    next.h.name,
                    next.slot.ifEmpty { "Any time" } + "  ·  " + next.h.kind,
                    check = next,
                )
        }
        StreakWidget::class.java -> {
            val best =
                (habits.filterNot { it.archived }.map { it.name to streak(it).first.toLong() } +
                        counters.map { it.name to (today - it.since).coerceAtLeast(0) })
                    .maxByOrNull { it.second }
            if (best == null) Card("STREAKS", "Start a streak", "Open Streaks", 2)
            else
                Card(
                    "LONGEST STREAK",
                    "${best.second} " + if (best.second == 1L) "day" else "days",
                    best.first,
                    2,
                )
        }
        WeekWidget::class.java -> {
            val week = (today - 6..today).flatMap { tasks(it) }
            Card(
                "LAST 7 DAYS",
                if (week.isEmpty()) "No activity" else "${week.percent()}% complete",
                "${week.count { it.state=="Done" }} done  ·  ${week.count { it.state=="Missed" }} missed",
                4,
            )
        }
        else ->
            Card(
                "TODAY",
                if (tasks.isEmpty()) "No habits today" else "$done of ${tasks.size} done",
                if (tasks.isEmpty()) "Tap to add a habit"
                else
                    "${tasks.count { it.state=="Open" }} open  ·  ${tasks.count { it.state=="Missed" }} missed",
            )
    }
}

internal fun Context.renderWidget(data: Card): RemoteViews {
    val card = if (locked) Card("DAYMARK", "Locked", "Tap to unlock") else data
    val light = preferences.getBoolean("light", false)
    val accent = Color.parseColor(if (light) "#613697" else "#D2BBFF")
    val open =
        Intent(this, MainActivity::class.java)
            .putExtra("destination", card.destination)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return RemoteViews(packageName, R.layout.summary).apply {
        setInt(
            R.id.widgetRoot,
            "setBackgroundResource",
            if (light) R.drawable.widget_light else R.drawable.widget_dark,
        )
        setTextViewText(R.id.heading, card.heading)
        setTextViewText(R.id.summary, card.value)
        setTextViewText(R.id.detail, card.detail)
        setTextColor(R.id.heading, accent)
        setTextColor(R.id.summary, if (light) Color.BLACK else Color.WHITE)
        setTextColor(R.id.detail, Color.parseColor(if (light) "#514D5C" else "#D6D1DD"))
        setOnClickPendingIntent(
            R.id.widgetRoot,
            PendingIntent.getActivity(
                this@renderWidget,
                10 + card.destination,
                open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        setViewVisibility(R.id.check, if (card.check == null) View.GONE else View.VISIBLE)
        setTextColor(R.id.check, Color.parseColor(if (light) "#006747" else "#64E7AE"))
        setOnClickPendingIntent(R.id.check, card.check?.let { signal(it, "Done") })
    }
}

private val widgetMutex = Mutex()

internal suspend fun Context.updateWidgets(h: History) =
    widgetMutex.withLock {
        val manager = AppWidgetManager.getInstance(this)
        for (type in
            listOf(
                SummaryWidget::class.java,
                QuickWidget::class.java,
                WeekWidget::class.java,
                StreakWidget::class.java,
            )) {
            val component = ComponentName(this, type)
            if (manager.getAppWidgetIds(component).isEmpty()) continue
            val counters =
                if (type == StreakWidget::class.java) database().store().counters().first()
                else emptyList()
            manager.updateAppWidget(component, renderWidget(h.card(type, counters)))
        }
    }
