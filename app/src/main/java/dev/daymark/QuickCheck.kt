package dev.daymark

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.room.withTransaction
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

internal val Task.quickKey
    get() = "${h.id}/$day/$slot"

internal fun History.pending(time: LocalTime) =
    tasks(today)
        .filter {
            it.state == "Open" &&
                !it.h.archived &&
                (it.slot.isEmpty() || !LocalTime.parse(it.slot).isAfter(time))
        }
        .sortedBy { it.slot.ifEmpty { "24:00" } }

internal fun History.skippable(t: Task) =
    tasks(t.day, listOf(t.h)).none { it.amount > 0 || it.state == "Frozen" }

internal data class QuickEdit(val task: Task, val before: Mark?, val after: Mark?)

internal suspend fun Context.recordQuick(t: Task, action: String): QuickEdit? =
    database().withTransaction {
        val data = history()
        if (t !in data.pending(LocalTime.now())) return@withTransaction null
        val before = data.progress(t.h, t.day, t.slot)
        val dao = database().store()
        when (action) {
            "Skip" -> {
                if (!data.skippable(t)) return@withTransaction null
                dao.save(t.h.skipDay(t.day))
                QuickEdit(t, before, null)
            }
            "Done",
            "Missed" -> {
                val after = t.mark(action)
                dao.save(after)
                QuickEdit(t, before, after)
            }
            else -> error("Unknown check-in")
        }
    }

internal suspend fun Context.undoQuick(edit: QuickEdit): Boolean =
    database().withTransaction {
        val data = history()
        val t = edit.task
        val dao = database().store()
        if (edit.after == null) {
            if (t.h.skipDay(t.day) !in data.habits) return@withTransaction false
            dao.save(t.h)
        } else {
            if (t.h !in data.habits || data.progress(t.h, t.day, t.slot) != edit.after)
                return@withTransaction false
            if (edit.before == null) dao.remove(edit.after) else dao.save(edit.before)
        }
        true
    }

internal data class Deck(val data: History, val cards: List<Task>)

internal suspend fun Context.deck(): Deck =
    database().withTransaction {
        val data = history()
        Deck(data, data.pending(LocalTime.now()))
    }

private fun Modifier.frost(surface: Color, front: Boolean): Modifier {
    val shape = RoundedCornerShape(if (front) 28.dp else 21.dp)
    val light = surface == Color.White
    return drawWithCache {
            val radius = if (front) 28.dp.toPx() else 21.dp.toPx()
            val shadow =
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (light) 0xff233c5a.toInt() else 0xff000000.toInt()
                    setShadowLayer(
                        if (front) 13.dp.toPx() else 8.dp.toPx(),
                        0f,
                        5.dp.toPx(),
                        if (light) 0x36233c5a else 0x66000000,
                    )
                }
            val mask =
                android.graphics.Path().apply {
                    addRoundRect(
                        0f,
                        0f,
                        size.width,
                        size.height,
                        radius,
                        radius,
                        android.graphics.Path.Direction.CW,
                    )
                }
            onDrawBehind {
                val canvas = drawContext.canvas.nativeCanvas
                canvas.save()
                canvas.clipOutPath(mask)
                canvas.drawPath(mask, shadow)
                canvas.restore()
            }
        }
        .background(
            Brush.linearGradient(
                listOf(
                    surface.copy(alpha = if (front) .96f else .86f),
                    surface.copy(alpha = if (front) .76f else .65f),
                    surface.copy(alpha = .92f),
                )
            ),
            shape,
        )
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (light) .98f else .28f),
                    Color.White.copy(alpha = .09f),
                )
            ),
            shape,
        )
}

private fun Task.timeLabel() =
    if (slot.isBlank()) "Any time"
    else LocalTime.parse(slot).format(DateTimeFormatter.ofPattern("hh:mm a"))

@Composable
private fun QuickIcon(task: Task, large: Boolean) {
    val size = if (large) 112.dp else 34.dp
    val symbol = task.h.symbol()
    Box(
        Modifier.size(size)
            .background(
                Brush.linearGradient(listOf(lilac.copy(alpha = .07f), lilac.copy(alpha = .2f))),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (
            task.h.symbolOverride.isNullOrBlank() &&
                symbol in listOf("👟", "🏃", "💊", "💧", "🧴", "🌱", "📚")
        )
            LineMark(habitPath(symbol), lilac, Modifier.fillMaxSize(.6f))
        else Text(symbol, fontSize = if (large) 42.sp else 18.sp)
        if (large)
            Canvas(Modifier.matchParentSize()) {
                val w = this.size.width
                drawLine(
                    Color(0xff55718a),
                    androidx.compose.ui.geometry.Offset(.9f * w, .45f * w),
                    androidx.compose.ui.geometry.Offset(.9f * w, .72f * w),
                    2.dp.toPx(),
                )
                drawPath(
                    Path().apply {
                        moveTo(.9f * w, .45f * w)
                        lineTo(1.06f * w, .51f * w)
                        lineTo(.9f * w, .57f * w)
                        close()
                    },
                    Color(0xffff923e),
                )
            }
    }
}

@Composable
private fun CardStack(deck: Deck, step: Int, busy: Boolean, act: (Task, String) -> Unit) {
    val t = deck.cards.first()
    val skip = deck.data.skippable(t)
    Column(verticalArrangement = Arrangement.spacedBy((-20).dp)) {
        Column(
            Modifier.fillMaxWidth().zIndex(3f).frost(coal, true).padding(17.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.background(lilac.copy(alpha = .1f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LineMark(
                            "M12 2 A10 10 0 1 1 11.99 2 M12 6 V12 L16 14",
                            lilac,
                            Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Caption(t.timeLabel(), lilac)
                    }
                }
                Spacer(Modifier.weight(1f))
                Caption("$step of ${step+deck.cards.size-1}")
            }
            QuickIcon(t, true)
            Text(
                t.h.name,
                fontSize = 25.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Caption(
                listOfNotNull(
                        t.h.note.takeIf { it.isNotBlank() },
                        t.h.instructions?.takeIf { it.isNotBlank() },
                        if (t.h.goal > 1) "${t.amount} / ${t.h.goal} ${t.h.unit.orEmpty()}"
                        else null,
                    )
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { t.h.kind }
            )
            Button(
                { act(t, "Done") },
                Modifier.fillMaxWidth().heightIn(min = 50.dp),
                enabled = !busy,
            ) {
                Icon(Icons.Default.Check, null)
                Spacer(Modifier.width(8.dp))
                Text("Mark done", fontSize = 16.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (skip)
                    OutlinedButton(
                        { act(t, "Skip") },
                        Modifier.weight(1f).heightIn(min = 46.dp),
                        enabled = !busy,
                        contentPadding = PaddingValues(6.dp),
                    ) {
                        LineMark(
                            "M4 19 V15 Q4 8 11 8 H20 M15 3 L20 8 L15 13",
                            lilac,
                            Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Skip day")
                    }
                OutlinedButton(
                    { act(t, "Missed") },
                    Modifier.weight(1f).heightIn(min = 46.dp),
                    enabled = !busy,
                    contentPadding = PaddingValues(6.dp),
                ) {
                    LineMark("M12 2 A10 10 0 1 1 11.99 2 M7 12 H17", orange, Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Mark missed")
                }
            }
            if (skip && t.h.slots().size > 1)
                Caption("Skip day skips every alert for this habit today.")
        }
        deck.cards.drop(1).take(2).forEachIndexed { i, item ->
            Row(
                Modifier.fillMaxWidth()
                    .zIndex(2f - i)
                    .padding(horizontal = (10 + i * 9).dp)
                    .frost(coal, false)
                    .padding(start = 14.dp, end = 14.dp, top = 30.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickIcon(item, false)
                Text(
                    item.h.name,
                    Modifier.weight(1f).padding(horizontal = 9.dp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Caption(item.timeLabel())
            }
        }
    }
}

@Composable
internal fun MainActivity.QuickCheck(
    initial: Deck,
    light: Boolean,
    now: LocalDateTime,
    close: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(initial) }
    var last by remember { mutableStateOf<QuickEdit?>(null) }
    var busy by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(1) }
    val done = current.cards.isEmpty()
    LaunchedEffect(resumeCount) {
        if (!busy && !done && resumeCount > 0) {
            val latest = deck()
            if (!busy && current.cards != latest.cards) current = latest
        }
    }
    val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun change(t: Task?, action: String) {
        if (busy || (t == null && last == null) || (t != null && t != current.cards.firstOrNull()))
            return
        busy = true
        scope.launch {
            try {
                if (t == null) {
                    if (undoQuick(last!!)) step = maxOf(1, step - 1)
                    else toast("Check-in already changed")
                    last = null
                } else {
                    last = recordQuick(t, action)
                    if (last != null) {
                        step++
                        if (preferences.getBoolean("haptic", true))
                            feedback.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                            )
                    } else toast("Schedule updated")
                }
                current = deck()
            } finally {
                busy = false
            }
        }
    }
    BackHandler { if (!busy) close() }
    LaunchedEffect(done, busy) {
        if (done && !busy) {
            delay(4500)
            close()
        }
    }
    val period =
        when (now.hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..21 -> "Evening"
            else -> "Night"
        }
    Column(
        Modifier.fillMaxSize()
            .daylight(light, now.hour)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.icon_mark),
                null,
                Modifier.size(40.dp).background(Color(0xff174f82), CircleShape),
            )
            Text("  Daymark", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 20.sp)
            if (!done) OutlinedButton(close, enabled = !busy) { Text("Later") }
        }
        Column {
            Text(
                "$period check-in",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 34.sp,
            )
            val count = current.cards.size
            Caption(
                if (done) "All caught up" else "$count check-in${if(count==1)"" else "s"} due now"
            )
        }
        AnimatedContent(
            current,
            contentKey = { it.cards.firstOrNull()?.quickKey },
            transitionSpec = {
                (slideInVertically(tween(290)) { it / 5 } + fadeIn(tween(240)))
                    .togetherWith(slideOutHorizontally(tween(225)) { -it } + fadeOut(tween(200)))
                    .using(SizeTransform(clip = false))
            },
            label = "Advance check-in",
        ) { shown ->
            if (shown.cards.isEmpty()) {
                val scale = remember { Animatable(.55f) }
                LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = .44f)) }
                Column(
                    Modifier.fillMaxWidth().frost(coal, true).padding(34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        null,
                        Modifier.size(80.dp).graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                        },
                        tint = mint,
                    )
                    Title("Check-ins saved")
                }
            } else CardStack(shown, step, busy) { t, action -> change(t, action) }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val previous = last
            if (previous != null)
                OutlinedButton({ change(null, "Undo") }, enabled = !busy) {
                    Text(
                        "Undo · ${previous.task.h.name}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            else if (!done) Caption("Skipping keeps your streak intact.")
            TextButton(close, enabled = !busy) { Text("Go to Today   →") }
        }
    }
}
