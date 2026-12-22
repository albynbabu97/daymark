package dev.daymark

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.graphics.*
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

class FireWidget : SummaryWidget()

class RingWidget : SummaryWidget()

class FlameWidget : SummaryWidget()

class TickWidget : SummaryWidget()

class ChartWidget : SummaryWidget()

internal enum class Tile(val provider: Class<out SummaryWidget>, val layout: Int) {
    TODAY(SummaryWidget::class.java, R.layout.summary),
    STREAK(StreakWidget::class.java, R.layout.summary),
    QUICK(QuickWidget::class.java, R.layout.summary),
    WEEK(WeekWidget::class.java, R.layout.summary),
    FIRE(FireWidget::class.java, R.layout.widget_fire),
    RING(RingWidget::class.java, R.layout.widget_ring),
    FLAME(FlameWidget::class.java, R.layout.widget_flame),
    TICK(TickWidget::class.java, R.layout.widget_tick),
    CHART(ChartWidget::class.java, R.layout.widget_chart),
}

internal data class Card(
    val heading: String,
    val value: String,
    val detail: String,
    val destination: Int = 0,
    val check: Task? = null,
    val levels: List<Int> = emptyList(),
    val metric: String = "—",
)

internal fun History.card(provider: Class<*>, counters: List<Counter>): Card {
    val tasks = tasks(today)
    val done = tasks.count { it.state == "Done" }
    return when (provider) {
        TickWidget::class.java,
        QuickWidget::class.java -> {
            val next =
                tasks.filter { it.state == "Open" }.minByOrNull { it.slot.ifEmpty { "24:00" } }
            if (next == null) Card("Check-in", "Nothing pending", "View today")
            else
                Card(
                    "Check-in",
                    next.h.name,
                    next.slot.ifEmpty { "Any time" } + "  ·  " + next.h.kind,
                    check = next,
                )
        }
        FireWidget::class.java,
        FlameWidget::class.java,
        StreakWidget::class.java -> {
            val best =
                (habits.filterNot { it.archived }.map { it.name to streak(it).first.toLong() } +
                        counters.map { it.name to (today - it.since).coerceAtLeast(0) })
                    .maxByOrNull { it.second }
            if (best == null) Card("Streaks", "Start a streak", "Open Streaks", 2)
            else
                Card(
                    "Longest streak",
                    "${best.second} " + if (best.second == 1L) "day" else "days",
                    best.first,
                    2,
                    metric = best.second.toString(),
                )
        }
        ChartWidget::class.java,
        WeekWidget::class.java -> {
            val week = (today - 6..today).flatMap { tasks(it) }
            Card(
                "Last 7 days",
                if (week.isEmpty()) "No activity" else "${week.percent()}% complete",
                "${week.count { it.state=="Done" }} done  ·  ${week.count { it.state=="Missed" }} missed",
                4,
                metric = if (week.isEmpty()) "—" else "${week.percent()}%",
                levels = (today - 6..today).map { tasks(it).percent() },
            )
        }
        else ->
            Card(
                "Today",
                if (tasks.isEmpty()) "No habits today" else "$done of ${tasks.size} done",
                if (tasks.isEmpty()) "Tap to add a habit"
                else
                    "${tasks.count { it.state=="Open" }} open  ·  ${tasks.count { it.state=="Missed" }} missed",
                levels = listOf(tasks.percent()),
                metric = if (tasks.isEmpty()) "—" else "${tasks.percent()}%",
            )
    }
}

internal val Context.widgetMode: String
    get() = if (!locked) "Full" else preferences.getString("widgetMode", "Summary") ?: "Summary"

private fun Card.visible(mode: String): Card =
    when {
        mode == "Full" -> this
        mode == "Private" -> Card(heading, "Daymark", "Open app", destination)
        check != null -> Card(heading, "Habit pending", "Open to check in")
        destination == 2 && heading == "Longest streak" -> copy(detail = "Current best")
        else -> this
    }

private fun Card.graphic(accent: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(156, 156, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(3f, 3f)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 5f
        }
    when {
        check != null -> {
            canvas.drawCircle(26f, 26f, 24f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(
                Path().apply {
                    moveTo(16f, 26f)
                    lineTo(23f, 33f)
                    lineTo(36f, 19f)
                },
                paint,
            )
        }
        levels.size == 1 -> {
            paint.style = Paint.Style.STROKE
            paint.alpha = 48
            canvas.drawCircle(26f, 26f, 23f, paint)
            paint.alpha = 255
            canvas.drawArc(3f, 3f, 49f, 49f, -90f, 3.6f * levels.first(), false, paint)
        }
        levels.size == 7 ->
            levels.forEachIndexed { index, value ->
                val x = 2.5f + index * 7.8f
                paint.alpha = if (value == 0) 70 else 255
                canvas.drawLine(x, 45f, x, 44f - 37f * value / 100f, paint)
            }
        else -> {
            canvas.drawPath(
                Path().apply {
                    moveTo(24f, 1f)
                    cubicTo(43f, 17f, 55f, 43f, 30f, 50f)
                    cubicTo(5f, 54f, 0f, 30f, 13f, 16f)
                    lineTo(16f, 28f)
                    quadTo(28f, 19f, 24f, 1f)
                },
                paint,
            )
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            canvas.drawOval(20f, 31f, 33f, 47f, paint)
        }
    }
    return bitmap
}

internal fun Context.renderWidget(data: Card, tile: Tile = Tile.TODAY): RemoteViews {
    val card = data.visible(widgetMode)
    val light = preferences.getBoolean("light", true)
    val accent =
        Color.parseColor(
            when (card.destination) {
                2 -> if (light) "#A7470C" else "#FFAD70"
                4 -> if (light) "#235F9B" else "#9BC9FF"
                else ->
                    if (card.levels.isNotEmpty()) {
                        if (light) "#006747" else "#76E9C0"
                    } else if (light) "#246796" else "#A2D7F2"
            }
        )
    val open =
        Intent(this, MainActivity::class.java)
            .putExtra("destination", card.destination)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val privateMode = widgetMode == "Private"
    if (tile == Tile.FIRE) {
        val count = if (privateMode) null else card.metric.toLongOrNull() ?: 0L
        return RemoteViews(packageName, tile.layout).apply {
            setImageViewBitmap(R.id.widgetRoot, fireBitmap(count))
            setContentDescription(
                R.id.widgetRoot,
                if (count == null) "Open streaks" else "Longest current streak, $count days",
            )
            setOnClickPendingIntent(
                R.id.widgetRoot,
                PendingIntent.getActivity(
                    this@renderWidget,
                    12,
                    open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
    }
    return RemoteViews(packageName, tile.layout).apply {
        setInt(
            R.id.widgetRoot,
            "setBackgroundResource",
            if (light) R.drawable.widget_light else R.drawable.widget_dark,
        )
        val value =
            when {
                privateMode && tile.layout != R.layout.summary ->
                    when (tile) {
                        Tile.RING -> "Today"
                        Tile.FLAME -> "Streak"
                        Tile.CHART -> "Week"
                        else -> "Open"
                    }
                tile == Tile.RING || tile == Tile.FLAME || tile == Tile.CHART -> card.metric
                tile == Tile.TICK && card.check == null ->
                    if (card.value == "Habit pending") "Pending" else "All clear"
                else -> card.value
            }
        setTextViewText(R.id.summary, value)
        setTextColor(R.id.summary, if (light) Color.BLACK else Color.WHITE)
        if (tile.layout == R.layout.summary || tile == Tile.CHART) {
            setTextViewText(R.id.heading, card.heading)
            setTextColor(R.id.heading, accent)
        }
        if (tile != Tile.RING) {
            val detail =
                when {
                    privateMode -> "Open app"
                    tile == Tile.FLAME ->
                        if (card.metric == "1") "day"
                        else if (card.metric == "—") "Start" else "days"
                    tile == Tile.TICK -> card.check?.slot?.ifEmpty { "Any time" } ?: "Open app"
                    else -> card.detail
                }
            setTextViewText(R.id.detail, detail)
            setTextColor(R.id.detail, Color.parseColor(if (light) "#514D5C" else "#D6D1DD"))
        }
        setContentDescription(R.id.widgetRoot, "${card.heading}, ${card.value}, ${card.detail}")
        setOnClickPendingIntent(
            R.id.widgetRoot,
            PendingIntent.getActivity(
                this@renderWidget,
                10 + card.destination,
                open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        val showGraphic =
            card.check != null ||
                card.levels.isNotEmpty() ||
                (card.destination == 2 && card.value != "Daymark")
        setViewVisibility(R.id.check, if (showGraphic) View.VISIBLE else View.GONE)
        setImageViewBitmap(R.id.check, if (showGraphic) card.graphic(accent) else null)
        setContentDescription(R.id.check, card.check?.let { "Mark ${it.h.name} done" })
        setOnClickPendingIntent(R.id.check, card.check?.let { signal(it, "widgetDone") })
    }
}

private val widgetMutex = Mutex()

internal suspend fun Context.updateWidgets(h: History) =
    widgetMutex.withLock {
        val manager = AppWidgetManager.getInstance(this)
        for (tile in Tile.entries) {
            val component = ComponentName(this, tile.provider)
            if (manager.getAppWidgetIds(component).isEmpty()) continue
            val counters =
                if (tile == Tile.STREAK || tile == Tile.FLAME || tile == Tile.FIRE)
                    database().store().counters().first()
                else emptyList()
            manager.updateAppWidget(component, renderWidget(h.card(tile.provider, counters), tile))
        }
    }
