package dev.daymark

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlinx.coroutines.launch

private data class RunCard(
    val id: String,
    val name: String,
    val days: Long,
    val best: Long,
    val path: String,
    val manual: Counter? = null,
    val archived: Boolean = false,
)

private fun Long.durationText() = "$this " + if (this == 1L) "day" else "days"

@Composable
private fun RunIcon(run: RunCard) {
    LineMark(
        run.path,
        lilac,
        Modifier.size(38.dp).background(lilac.copy(alpha = .11f), CircleShape).padding(8.dp),
    )
}

@Composable
private fun Featured(run: RunCard, share: () -> Unit) {
    val target = milestones.firstOrNull { it > run.days }
    val fraction = if (target == null) 1f else run.days.toFloat() / target
    val progress = remember { Animatable(0f) }
    LaunchedEffect(run.id, fraction) {
        progress.snapTo(0f)
        progress.animateTo(fraction, tween(750))
    }
    val accent = lilac
    val night = coal != Color.White
    Panel(accent, Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RunIcon(run)
            Text(
                run.name,
                Modifier.weight(1f).padding(horizontal = 10.dp),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (run.days > 0)
                IconButton(share) { Icon(Icons.Default.Share, "Share streak for ${run.name}") }
        }
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()) {
                drawContext.canvas.nativeCanvas.trail(
                    size.width * .43f,
                    0f,
                    size.width * .57f,
                    size.height,
                    progress.value,
                    night,
                )
            }
            Column(Modifier.fillMaxWidth(.6f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        run.days.toString(),
                        fontSize =
                            when {
                                run.days > 999 -> 32.sp
                                run.days > 99 -> 42.sp
                                else -> 54.sp
                            },
                        fontWeight = FontWeight.Light,
                        lineHeight = 60.sp,
                    )
                    Text(
                        if (run.days == 1L) " day" else " days",
                        Modifier.padding(bottom = 7.dp),
                        fontSize = 18.sp,
                    )
                }
                Caption("Personal best · ${run.best.durationText()}")
            }
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(18.dp)) {
            val step = size.width / 30
            val width = minOf(step * .58f, size.height * .65f)
            repeat(30) { i ->
                val x = step * (i + .5f)
                drawLine(
                    if (i < kotlin.math.round(progress.value * 30)) accent
                    else accent.copy(alpha = .19f),
                    Offset(x, width / 2),
                    Offset(x, size.height - width / 2),
                    width,
                    StrokeCap.Round,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Caption(
                    if (target == null) "All milestones reached"
                    else "${(target-run.days).durationText()} to your next award"
                )
            }
            if (target != null) Caption("${run.days} / $target")
        }
    }
}

@Composable
fun Streaks(
    history: History,
    counters: List<Counter>,
    dao: Store,
    editing: Counter?,
    pageScroll: ScrollState,
    edit: (Counter?) -> Unit,
) {
    var award by remember { mutableStateOf<Award?>(null) }
    award?.let { AwardSheet(it) { award = null } }
    val scope = rememberCoroutineScope()
    val records =
        remember(history, counters) {
            history.habits.map { h ->
                val (days, best) = history.streak(h)
                RunCard(
                    "habit:" + h.id,
                    h.name,
                    days.toLong(),
                    best.toLong(),
                    habitPath(h.symbol()),
                    archived = h.archived,
                )
            } +
                counters.map { c ->
                    val days = history.today - c.since
                    RunCard("manual:" + c.id, c.name, days, maxOf(days, c.best), leaf, c)
                }
        }
    val active = records.filterNot { it.archived }.sortedByDescending { it.days }
    var selected by remember { mutableStateOf<String?>(null) }
    val featured = active.find { it.id == selected } ?: active.firstOrNull()
    if (featured != null) Featured(featured) { award = Award(featured.name, featured.days) }
    else
        Panel(lilac, Modifier.fillMaxWidth()) {
            Title("Start your first streak")
            Caption("Check in on a habit or tap + New to track a manual streak.")
        }
    Cabinet(history, records.map { it.name to it.best }.sortedByDescending { it.second }) {
        award = it
    }
    if (active.isNotEmpty()) {
        Title("My streaks")
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            active.forEach { run ->
                Row(
                    Modifier.fillMaxWidth()
                        .glass(lilac, RoundedCornerShape(17.dp))
                        .clickable {
                            selected = run.id
                            scope.launch { pageScroll.animateScrollTo(0) }
                        }
                        .semantics {
                            this.selected = featured?.id == run.id
                            contentDescription = "Feature " + run.name
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RunIcon(run)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(
                            run.name,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Caption(
                            (if (run.manual != null) "Manual · " else "") +
                                "Best ${run.best.durationText()}"
                        )
                    }
                    Text(run.days.durationText(), color = lilac, fontWeight = FontWeight.SemiBold)
                    if (run.manual != null)
                        IconButton({ edit(run.manual) }) {
                            Icon(
                                Icons.Default.Edit,
                                "Manage ${run.name}",
                                Modifier.size(18.dp),
                                tint = lilac,
                            )
                        }
                    else Text("  ›", fontSize = 24.sp, color = muted)
                }
            }
        }
    }
    editing?.let { c ->
        var name by remember { mutableStateOf(c.name) }
        var since by remember { mutableStateOf(c.since.date().toString()) }
        var confirm by remember { mutableStateOf("") }
        Sheet("Manual streak", { edit(null) }) {
            Field("Name", name) { name = it }
            DateControl("Since", since, Modifier.fillMaxWidth()) { since = it }
            val date = runCatching { LocalDate.parse(since).toEpochDay() }.getOrNull()
            Button(
                {
                    scope.launch { dao.save(c.copy(name = name, since = date!!)) }
                    edit(null)
                },
                enabled = name.isNotBlank() && date != null && date <= history.today,
            ) {
                Text("Save")
            }
            if (c in counters)
                listOf("Reset", "Delete").forEach { action ->
                    OutlinedButton({
                        if (confirm != action) confirm = action
                        else {
                            scope.launch {
                                if (action == "Reset")
                                    dao.save(
                                        c.copy(
                                            since = history.today,
                                            best = maxOf(c.best, history.today - c.since),
                                        )
                                    )
                                else dao.remove(c)
                            }
                            edit(null)
                        }
                    }) {
                        Text(if (confirm == action) "Confirm $action" else action)
                    }
                }
        }
    }
}

@Composable
fun Insights(history: History, open: (Long) -> Unit) {
    var range by remember { mutableStateOf("30") }
    Choices(listOf("7", "30", "90"), range) { range = it }
    val tasks =
        remember(history, range) {
            (history.today - range.toLong() + 1..history.today).flatMap { history.tasks(it) }
        }
    val missed = tasks.filter { it.state == "Missed" }
    val blue = lilac
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(range) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(650))
    }
    Panel(blue, Modifier.fillMaxWidth()) {
        Title("Adherence · $range days")
        Box(Modifier.fillMaxWidth().height(156.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val r = minOf(size.height, size.width / 2)
                val thickness = r * .29f
                val origin =
                    Offset(size.width / 2 - r + thickness / 2, size.height - r + thickness / 2)
                val bounds = Size(2 * r - thickness, 2 * r - thickness)
                val sweep = tasks.percent() * 1.8f * reveal.value
                for (i in 0..2) {
                    val start = i * 60f
                    val style = Stroke(width = thickness)
                    drawArc(
                        blue.copy(alpha = .14f),
                        180 + start,
                        58f,
                        false,
                        origin,
                        bounds,
                        style = style,
                    )
                    drawArc(
                        blue,
                        180 + start,
                        (sweep - start).coerceIn(0f, 58f),
                        false,
                        origin,
                        bounds,
                        style = style,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${tasks.percent()}%", fontSize = 36.sp, letterSpacing = (-1.4).sp)
                Caption("Completed")
            }
        }
        Caption(
            "${tasks.count { it.state=="Done" }} done   /   ${tasks.size} scheduled   /   ${missed.size} missed"
        )
    }
    Panel(blue, Modifier.fillMaxWidth()) {
        Title("Last seven days")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in history.today - 6..history.today) {
                val pct = history.tasks(d).percent()
                Column(
                    Modifier.weight(1f).clickable { open(d) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height(115.dp)
                            .clip(CircleShape)
                            .background(blue.copy(alpha = .05f))
                            .drawBehind {
                                val step = 7.dp.toPx()
                                var y = 0f
                                while (y < size.height + size.width) {
                                    drawLine(
                                        blue.copy(alpha = .22f),
                                        Offset(0f, y),
                                        Offset(size.width, y - size.width),
                                        3.dp.toPx(),
                                    )
                                    y += step
                                }
                            },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .fillMaxHeight(pct / 100f * reveal.value)
                                .background(blue, CircleShape)
                        )
                    }
                    Caption(d.label("EEE").take(2))
                }
            }
        }
    }
    if (tasks.isNotEmpty())
        Panel(blue, Modifier.fillMaxWidth()) {
            Title("By habit")
            tasks
                .groupBy { it.h }
                .forEach { (habit, group) ->
                    Caption("${habit.name}   ·   ${group.percent()}%", mint)
                    LinearProgressIndicator(
                        progress = { group.percent() / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = blue,
                    )
                }
        }
    Trends(history)
    Title("Missed check-ins")
    if (missed.isEmpty()) Caption("No misses in this period.")
    missed
        .asReversed()
        .groupBy { it.day }
        .forEach { (date, items) ->
            Row(
                Modifier.fillMaxWidth().glass(blue).clickable { open(date) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Caption(date.label("MMM"), blue)
                    Title(date.label("d"))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.forEach { item ->
                        Text(item.h.name + if (item.slot.isBlank()) "" else " · " + item.slot)
                    }
                }
                Text("›", fontSize = 24.sp, color = blue)
            }
        }
}
