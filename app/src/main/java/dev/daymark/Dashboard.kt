package dev.daymark

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter

val orange
    @Composable get() = MaterialTheme.colorScheme.tertiary
val mint
    @Composable get() = MaterialTheme.colorScheme.secondary
val lilac
    @Composable get() = MaterialTheme.colorScheme.primary
val muted
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val coal
    @Composable get() = MaterialTheme.colorScheme.surface
val curve = RoundedCornerShape(26.dp)

fun Long.date(): LocalDate = LocalDate.ofEpochDay(this)

fun Long.label(pattern: String) = date().format(DateTimeFormatter.ofPattern(pattern))

// Broad, diffuse colour behind the scrollable content keeps the translucent
// surfaces legible without taking a bitmap snapshot on every scroll frame.
fun Modifier.daylight(light: Boolean) = drawBehind {
    fun haze(x: Float, y: Float, r: Float, color: Color) {
        drawRect(
            Brush.radialGradient(
                listOf(color, Color.Transparent),
                Offset(size.width * x, size.height * y),
                size.width * r,
            )
        )
    }
    haze(.94f, .14f, .95f, Color(if (light) 0x425D91EF else 0x463B397E))
    haze(-.1f, .38f, .84f, Color(if (light) 0x3DFFA566 else 0x384E2A1D))
    haze(.74f, 1f, .9f, Color(if (light) 0x383DCCAC else 0x352B685B))
}

@Composable
fun Modifier.glass(tint: Color, shape: Shape = curve): Modifier {
    val light = coal == Color.White
    val rim =
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (light) .96f else .32f),
                Color.White.copy(alpha = if (light) .48f else .045f),
                tint.copy(alpha = .17f),
            )
        )
    val frost =
        if (light) listOf(Color(0xEFFFFFFF), Color(0x9FFFFFFF))
        else listOf(Color(0xC52F2E37), Color(0xA311121A))
    return clip(shape)
        .background(Brush.linearGradient(frost))
        .drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(tint.copy(alpha = if (light) .12f else .27f), Color.Transparent),
                    Offset(size.width * .97f, 0f),
                    size.maxDimension * .85f,
                )
            )
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = if (light) .27f else .042f), Color.Transparent),
                    endY = size.height * .64f,
                )
            )
        }
        .border(1.dp, rim, shape)
}

@Composable
fun Panel(tint: Color, modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.glass(tint).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        content = body,
    )
}

@Composable
fun Caption(value: String, color: Color = muted) =
    Text(
        value,
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = .3.sp,
    )

@Composable
fun Title(value: String) =
    Text(
        value,
        fontSize = 23.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-.6).sp,
    )

@Composable
fun Week(day: Long, select: (Long) -> Unit) {
    val first = day - day.date().dayOfWeek.value + 1
    Row(Modifier.fillMaxWidth()) {
        for (d in first..first + 6) {
            val active = d == day
            val bg by
                animateColorAsState(
                    if (active) orange else Color.Transparent,
                    label = "Selected date",
                )
            Column(
                Modifier.weight(1f)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { select(d) }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Caption(
                    d.label("EEE").take(2),
                    if (active) MaterialTheme.colorScheme.onTertiary else muted,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    d.label("d"),
                    color =
                        if (active) MaterialTheme.colorScheme.onTertiary
                        else MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun Dashboard(
    history: History,
    day: Long,
    tasks: List<Task>,
    add: () -> Unit,
    edit: (Habit) -> Unit,
) {
    val done = tasks.count { it.state == "Done" }
    val time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    val next =
        tasks.firstOrNull {
            it.state == "Open" && it.slot.isNotEmpty() && (day > history.today || it.slot >= time)
        }
    val fraction by
        animateFloatAsState(
            if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size,
            tween(550),
            label = "Completion",
        )
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Panel(orange, Modifier.weight(1.07f).fillMaxHeight()) {
            Caption("Routine", orange)
            AnimatedContent(tasks.size - done, label = "Remaining") {
                Text("$it", fontSize = 62.sp, lineHeight = 66.sp, fontWeight = FontWeight.Light)
            }
            Caption(if (day < history.today) "missed" else "remaining")
            Spacer(Modifier.weight(1f))
            tasks
                .filter { it.state != "Done" }
                .take(3)
                .forEach {
                    Text(
                        it.h.name,
                        Modifier.clickable { edit(it.h) },
                        maxLines = 1,
                        fontWeight = FontWeight.Medium,
                    )
                }
            FilledTonalButton(
                onClick = add,
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = orange,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
            ) {
                Text("Add habit")
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Panel(lilac, Modifier.fillMaxWidth().weight(1f, false)) {
                Caption("Up next", lilac)
                Title(next?.slot ?: "—")
                Text(next?.h?.name ?: "No more alerts", maxLines = 2, fontSize = 14.sp)
            }
            Panel(mint, Modifier.fillMaxWidth()) {
                Caption("Progress", mint)
                Box(contentAlignment = Alignment.Center) {
                    val ring = mint
                    Canvas(Modifier.size(90.dp).padding(6.dp)) {
                        val stroke = Stroke(8.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(ring.copy(alpha = .14f), style = stroke)
                        drawArc(
                            Brush.sweepGradient(listOf(ring, ring.copy(alpha = .68f), ring)),
                            -90f,
                            360f * fraction,
                            false,
                            style = stroke,
                        )
                    }
                    Text("$done / ${tasks.size}", fontWeight = FontWeight.Bold)
                }
                Caption("${tasks.percent()}% complete")
            }
        }
    }
    Heat(history)
}

@Composable
fun Heat(history: History) {
    val end = history.today + 7 - history.today.date().dayOfWeek.value
    val days =
        remember(history) {
            (end - 111..end).map { if (it <= history.today) history.tasks(it) else emptyList() }
        }
    val all = days.flatten()
    val empty = if (coal == Color.White) Color(0xFFE8DFDB) else Color(0xFF302925)
    val heat = if (coal == Color.White) Color(0xFFEA6226) else orange
    Panel(if (coal == Color.White) orange else Color(0xFF56301C), Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Title("Consistency")
            Text(if (all.isEmpty()) "—" else "${all.percent()}%", color = orange, fontSize = 21.sp)
        }
        Caption("Last 16 weeks   ·   ${all.count { it.state=="Done" }} check-ins")
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(16f / 7).semantics {
                contentDescription = "Weekly completion from Monday to Sunday"
            }
        ) {
            val step = size.width / 16
            days.forEachIndexed { i, tasks ->
                val color =
                    if (tasks.none { it.state == "Done" }) empty
                    else heat.copy(alpha = .24f + .0076f * tasks.percent())
                drawRoundRect(
                    color,
                    Offset(i / 7 * step, i % 7 * step),
                    Size(step * .79f, step * .79f),
                    CornerRadius(step * .21f),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Caption("Mon – Sun")
            Spacer(Modifier.weight(1f))
            Caption("Less")
            for (i in 0..4) Box(
                Modifier.size(10.dp)
                    .background(
                        if (i == 0) empty else heat.copy(alpha = i / 4f),
                        RoundedCornerShape(3.dp),
                    )
            )
            Caption("More")
        }
    }
}

@Composable
fun Month(history: History, day: Long, select: (Long) -> Unit) {
    val date = day.date()
    val start = date.withDayOfMonth(1)
    Panel(lilac, Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton({ select(date.minusMonths(1).toEpochDay()) }) { Text("‹", fontSize = 24.sp) }
            Text(day.label("MMMM yyyy"))
            TextButton({ select(date.plusMonths(1).toEpochDay()) }) { Text("›", fontSize = 24.sp) }
        }
        val first = start.toEpochDay() - start.dayOfWeek.value + 1
        Row {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Caption(it) }
            }
        }
        for (w in 0..5) {
            if ((first + w * 7).date().month != date.month && w > 0) break
            Row {
                for (i in 0..6) {
                    val d = first + w * 7 + i
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (d.date().month == date.month) {
                            val items = history.tasks(d)
                            val color =
                                when {
                                    items.isEmpty() -> Color.Transparent
                                    items.percent() == 100 -> mint
                                    items.any { it.state == "Missed" } -> orange
                                    else -> lilac
                                }
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(curve)
                                    .background(
                                        if (day == d) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    )
                                    .clickable { select(d) }
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(d.label("d"))
                                Spacer(Modifier.size(5.dp).background(color, CircleShape))
                            }
                        }
                    }
                }
            }
        }
        Caption("Green • complete    Orange • missed")
    }
}
