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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
val curve = RoundedCornerShape(22.dp)

fun Long.date(): LocalDate = LocalDate.ofEpochDay(this)

fun Long.label(pattern: String) = date().format(DateTimeFormatter.ofPattern(pattern))

fun Modifier.daylight(light: Boolean, hour: Int) = drawBehind {
    val w = size.width
    val h = size.height
    val base =
        if (light) listOf(Color(0xFFE3ECFF), Color(0xFFF2F6FC), Color(0xFFDCE9F3))
        else listOf(Color(0xFF101C32), Color(0xFF090F1A), Color(0xFF0F1B2C))
    drawRect(Brush.verticalGradient(base))
    fun wash(x: Float, y: Float, tone: Color, r: Float) {
        drawRect(
            Brush.radialGradient(listOf(tone, tone.copy(alpha = 0f)), Offset(w * x, h * y), r * w)
        )
    }
    val glow =
        when (hour) {
            in 5..11 -> if (light) Color(0xFFFFDDA2) else Color(0x885F4732)
            in 12..16 -> if (light) Color(0x997CDCCC) else Color(0x66307580)
            in 17..20 -> if (light) Color(0xFFFFBBA9) else Color(0x995D3357)
            else -> if (light) Color(0xFFB7C6F3) else Color(0x99443E97)
        }
    wash(.92f, .03f, glow, .96f)
    if (hour >= 21 || hour < 5)
        repeat(44) { i ->
            drawCircle(
                Color.White.copy(alpha = .45f),
                1.dp.toPx(),
                Offset(w * ((i * 37) % 101) / 101, h * ((i * i * 11) % 97) / 310),
            )
        }
    wash(.05f, .45f, if (light) Color(0x66BEB4FF) else Color(0x553B438B), .85f)
    wash(.9f, .95f, if (light) Color(0x88B0D7FF) else Color(0x55295481), .95f)
}

internal val tabBarBodyHeight = 56.dp

@Composable
fun BottomTabs(labels: List<String>, icons: List<Int>, current: Int, select: (Int) -> Unit) {
    val surface = coal
    val accent = lilac
    val shadowPaint =
        remember(surface) {
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = surface.toArgb()
            }
        }
    val position by animateFloatAsState(current.toFloat(), tween(255), label = "Tab notch")
    Column(Modifier.fillMaxWidth()) {
        val centerY = 24.dp
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(top = 5.dp).height(tabBarBodyHeight + centerY)
        ) {
            // Mirror side insets so the first and last tabs stay equally far from the screen edges.
            val safe = WindowInsets.safeDrawing.asPaddingValues()
            val inset =
                maxOf(
                    10.dp,
                    safe.calculateStartPadding(LayoutDirection.Ltr),
                    safe.calculateEndPadding(LayoutDirection.Ltr),
                )
            val step = (maxWidth - inset * 2) / labels.size
            val radius = minOf(26.dp, step / 2)
            val centerX = inset + step * (position + .5f)
            val font =
                with(androidx.compose.ui.platform.LocalDensity.current) {
                    minOf(10.sp.toDp(), step * .19f).toSp()
                }
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val x =
                    if (layoutDirection == LayoutDirection.Ltr) centerX.toPx()
                    else w - centerX.toPx()
                val y = centerY.toPx()
                val r = radius.toPx()
                val shoulder = 7.dp.toPx()
                // The shoulder circles touch the notch externally and the top edge horizontally.
                val dx = kotlin.math.sqrt(r * r + 2 * r * shoulder)
                val angle = Math.toDegrees(kotlin.math.atan2(shoulder, dx).toDouble()).toFloat()
                val bar =
                    Path().apply {
                        moveTo(0f, y)
                        lineTo(x - dx, y)
                        arcTo(
                            Rect(Offset(x - dx, y + shoulder), shoulder),
                            -90f,
                            90f - angle,
                            false,
                        )
                        arcTo(Rect(Offset(x, y), r), 180f - angle, 2 * angle - 180f, false)
                        arcTo(
                            Rect(Offset(x + dx, y + shoulder), shoulder),
                            180f + angle,
                            90f - angle,
                            false,
                        )
                        lineTo(w, y)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                // Cast the shadow from the actual contour, including the moving notch.
                shadowPaint.setShadowLayer(
                    5.dp.toPx(),
                    0f,
                    -1.dp.toPx(),
                    if (surface == Color.White) 0x280D263E else 0x55000000,
                )
                drawContext.canvas.nativeCanvas.drawPath(bar.asAndroidPath(), shadowPaint)
                drawCircle(accent, r - 3.dp.toPx(), Offset(x, y))
            }
            Row(Modifier.fillMaxSize().padding(horizontal = inset)) {
                labels.forEachIndexed { i, label ->
                    val active = i == current
                    Box(
                        Modifier.weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .semantics {
                                selected = active
                                contentDescription = label
                            }
                            .clickable(role = Role.Tab) { select(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) {
                            Text(
                                label,
                                Modifier.offset(y = 23.dp),
                                maxLines = 1,
                                fontSize = font,
                                lineHeight = font * 1.15f,
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else
                            Column(
                                Modifier.offset(y = 12.dp).graphicsLayer {
                                    alpha = kotlin.math.abs(position - i).coerceIn(0f, 1f)
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    painterResource(icons[i]),
                                    null,
                                    Modifier.size(20.dp),
                                    tint = muted,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    label,
                                    maxLines = 1,
                                    fontSize = font,
                                    lineHeight = font * 1.15f,
                                    color = muted,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                    }
                }
            }
            val iconSize = minOf(24.dp, radius)
            Icon(
                painterResource(icons[current]),
                null,
                Modifier.offset(x = centerX - iconSize / 2, y = centerY - iconSize / 2)
                    .size(iconSize),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Spacer(
            Modifier.fillMaxWidth()
                .background(surface)
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
        )
    }
}

@Composable
fun Modifier.glass(tint: Color, shape: Shape = curve): Modifier =
    shadow(3.dp, shape, ambientColor = Color(0x30205F82), spotColor = Color(0x40205F82))
        .clip(shape)
        .background(coal)
        .border(1.dp, tint.copy(alpha = .06f), shape)

@Composable
fun Panel(tint: Color, modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.glass(tint).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = body,
    )
}

@Composable
fun Caption(value: String, color: Color = muted) =
    Text(value, color = color, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

@Composable
fun Title(value: String) =
    Text(
        value,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-.5).sp,
    )

@Composable
fun Week(day: Long, select: (Long) -> Unit) {
    val first = day - day.date().dayOfWeek.value + 1
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (d in first..first + 6) {
            val active = d == day
            val bg by animateColorAsState(if (active) lilac else coal, tween(230), label = "Date")
            val lift by animateDpAsState(if (active) 3.dp else 0.dp, tween(230), label = "Lift")
            Column(
                Modifier.weight(1f)
                    .offset(y = -lift)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { select(d) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(5.dp))
                Caption(
                    d.label("EEEEE").take(1),
                    if (active) MaterialTheme.colorScheme.onPrimary else muted,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 32.dp)
                        .background(if (active) coal else lilac.copy(alpha = .055f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(d.label("d"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

fun Habit.symbol(): String {
    symbolOverride
        ?.takeIf { it.isNotBlank() }
        ?.let {
            return it
        }
    val title = name.lowercase()
    return when {
        kind == "Skincare" -> "🧴"
        kind == "Supplement" -> "💊"
        "vitamin" in title -> "💊"
        "serum" in title -> "🧴"
        "run" in title || "jog" in title -> "🏃"
        "walk" in title || "steps" in title -> "👟"
        "water" in title || "hydrat" in title -> "💧"
        "sleep" in title -> "🌙"
        "read" in title || "study" in title -> "📚"
        "yoga" in title || "meditat" in title -> "🧘"
        "gym" in title || "train" in title || "workout" in title -> "🏋️"
        "journal" in title || "write" in title -> "📝"
        "bike" in title || "cycl" in title -> "🚴"
        "music" in title || "guitar" in title -> "🎵"
        else -> "🌱"
    }
}

@Composable
fun Dashboard(
    day: Long,
    tasks: List<Task>,
    add: () -> Unit,
    edit: (Habit) -> Unit,
    details: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Title("Activities")
        OutlinedButton(details, contentPadding = PaddingValues(horizontal = 14.dp)) {
            Text("View habits")
        }
    }
    val activities = tasks.map { it.h }.distinctBy { it.id }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        activities.forEach { habit ->
            val done = tasks.filter { it.h.id == habit.id }.all { it.state == "Done" }
            val scale by
                animateFloatAsState(
                    if (done) 1.12f else 1f,
                    spring(dampingRatio = .55f),
                    label = "Completion",
                )
            Column(
                Modifier.width(124.dp)
                    .heightIn(min = 112.dp)
                    .glass(lilac)
                    .clickable { edit(habit) }
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    habit.symbol(),
                    Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                    fontSize = 37.sp,
                    lineHeight = 48.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    habit.name,
                    maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (done) mint else LocalContentColor.current,
                )
            }
        }
        Column(
            Modifier.width(if (activities.isEmpty()) 180.dp else 105.dp)
                .heightIn(min = 112.dp)
                .glass(lilac)
                .clickable { add() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("+", fontSize = 32.sp, color = lilac)
            Caption(if (activities.isEmpty()) "Add your first habit" else "Add habit", lilac)
        }
    }
    val done = tasks.count { it.state == "Done" }
    val next =
        tasks
            .sortedBy { it.slot }
            .firstOrNull {
                it.state == "Open" &&
                    it.slot.isNotEmpty() &&
                    (day != LocalDate.now().toEpochDay() ||
                        it.slot >= LocalTime.now().toString().take(5))
            }
    val blue = lilac
    val fraction by animateFloatAsState(tasks.percent() / 100f, tween(550), label = "Day progress")
    Panel(blue, Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                progress = { fraction },
                modifier = Modifier.size(25.dp),
                color = blue,
                trackColor = blue.copy(alpha = .16f),
                strokeWidth = 4.dp,
            )
            Spacer(Modifier.width(9.dp))
            Title("Daily progress")
            Spacer(Modifier.weight(1f))
            Caption("${tasks.percent()}% complete", blue)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedContent(done, label = "Completed count") {
                Text("$it", fontSize = 41.sp, lineHeight = 46.sp, letterSpacing = (-1.8).sp)
            }
            Text(
                " / ${tasks.size} check-ins",
                Modifier.padding(bottom = 4.dp),
                color = muted,
                fontSize = 15.sp,
            )
        }
        Canvas(Modifier.fillMaxWidth().height(50.dp)) {
            val dx = size.width / 28
            for (i in 0..27) {
                val x = dx * (i + .5f)
                val tone = lerp(blue.copy(alpha = .22f), blue, (fraction * 28 - i).coerceIn(0f, 1f))
                drawLine(
                    tone,
                    Offset(x, dx * .32f),
                    Offset(x, size.height - dx * .32f),
                    dx * .58f,
                    StrokeCap.Round,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "${tasks.count { it.state=="Open" }} open",
                Modifier.background(blue, CircleShape).padding(horizontal = 13.dp, vertical = 6.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Text(
                if (next == null) "${tasks.count {it.state=="Missed"}} missed"
                else "Next  ${next.slot} · ${next.h.name}",
                Modifier.background(blue.copy(alpha = .08f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun Heat(history: History) {
    val end = history.today + 7 - history.today.date().dayOfWeek.value
    val days =
        remember(history) {
            (end - 111..end).map { if (it <= history.today) history.tasks(it) else emptyList() }
        }
    val all = days.flatten()
    val empty = if (coal == Color.White) Color(0xFFE6EFF3) else Color(0xFF273D4B)
    val heat = lilac
    Panel(lilac, Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Title("Consistency")
            Text(if (all.isEmpty()) "—" else "${all.percent()}%", color = lilac, fontSize = 21.sp)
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
            OutlinedButton({ select(date.minusMonths(1).toEpochDay()) }) {
                Text("‹", fontSize = 24.sp)
            }
            Text(day.label("MMMM yyyy"))
            OutlinedButton({ select(date.plusMonths(1).toEpochDay()) }) {
                Text("›", fontSize = 24.sp)
            }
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
                            val complete = items.isNotEmpty() && items.percent() == 100
                            val missed = items.any { it.state == "Missed" }
                            val blue = lilac
                            val fill by
                                animateColorAsState(
                                    if (complete) blue
                                    else blue.copy(alpha = if (day == d) .18f else .055f),
                                    tween(220),
                                    label = "Date fill",
                                )
                            Box(
                                Modifier.fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clickable { select(d) }
                                    .padding(2.dp)
                                    .border(
                                        if (day == d) 2.dp else 0.dp,
                                        if (day == d) blue else Color.Transparent,
                                        CircleShape,
                                    )
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(fill)
                                    .drawBehind {
                                        if (missed)
                                            for (k in 0..10) {
                                                val y = size.width * k / 5
                                                drawLine(
                                                    blue.copy(alpha = .23f),
                                                    Offset(0f, y),
                                                    Offset(size.width, y - size.width),
                                                    2.dp.toPx(),
                                                )
                                            }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    d.label("d"),
                                    fontSize = 13.sp,
                                    color =
                                        if (complete) MaterialTheme.colorScheme.onPrimary
                                        else LocalContentColor.current,
                                )
                                if (items.isNotEmpty() && !complete && !missed)
                                    Spacer(
                                        Modifier.align(Alignment.BottomCenter)
                                            .size(4.dp)
                                            .background(blue, CircleShape)
                                    )
                            }
                        }
                    }
                }
            }
        }
        Caption("Solid · complete    Striped · missed    Dot · scheduled")
    }
}

// The same horizon as the unlock screen, with the sun following local time.
@Composable
fun DayPortrait(hour: Int, minute: Int) {
    val night = hour !in 5..20
    val fraction = ((hour + minute / 60f - 5) / 16f).coerceIn(0f, 1f)
    val altitude by
        animateFloatAsState(
            if (night) .4f else kotlin.math.sin(fraction * Math.PI).toFloat(),
            tween(950),
            label = "Sun height",
        )
    val top by
        animateColorAsState(
            when (hour) {
                in 5..11 -> Color(0xFF649ACD)
                in 12..16 -> Color(0xFF1479B2)
                in 17..20 -> Color(0xFF62569C)
                else -> Color(0xFF101E48)
            },
            tween(1100),
            label = "Sky",
        )
    val horizon =
        when (hour) {
            in 5..11 -> Color(0xFFFFD99D)
            in 12..16 -> Color(0xFFB2EAE4)
            in 17..20 -> Color(0xFFFF9C68)
            else -> Color(0xFF5988B8)
        }
    Canvas(Modifier.size(46.dp).clip(CircleShape)) {
        val w = size.width
        drawRect(Brush.verticalGradient(listOf(top, horizon), endY = w * .76f))
        if (night)
            repeat(12) { i ->
                drawCircle(
                    Color.White.copy(alpha = .72f),
                    w * .011f,
                    Offset(w * ((i * 23) % 91) / 100, w * ((i * i * 13) % 45) / 100),
                )
            }
        val p =
            Offset(w * (if (night) .62f else .32f + .36f * fraction), w * (.57f - .31f * altitude))
        val orb = if (night) Color(0xFFFFFBE7) else Color(0xFFFFF3BB)
        drawCircle(
            Brush.radialGradient(listOf(orb.copy(alpha = .6f), Color.Transparent), p, w * .39f),
            w * .39f,
            p,
        )
        drawCircle(orb, w * .148f, p)
        for (i in 0..2) {
            val y = w * (.54f + i * .105f)
            val ridge =
                Path().apply {
                    moveTo(0f, y)
                    cubicTo(.22f * w, y - w * .16f, .44f * w, y + w * .29f, w, y - w * .1f)
                    lineTo(w, w)
                    lineTo(0f, w)
                    close()
                }
            drawPath(ridge, listOf(Color(0xAA5684AB), Color(0xFF28567B), Color(0xFF102E51))[i])
        }
    }
}
