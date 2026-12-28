package dev.daymark

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.room.withTransaction
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.abs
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

internal data class Deck(
    val data: History,
    val cards: List<Task>,
    val upcoming: Set<String> = emptySet(),
)

internal fun History.checkInDeck(time: LocalTime, preview: Boolean): Deck {
    val due = pending(time)
    if (!preview) return Deck(this, due)
    val later =
        tasks(today)
            .filter {
                it.state == "Open" &&
                    !it.h.archived &&
                    it.slot.isNotBlank() &&
                    LocalTime.parse(it.slot) > time
            }
            .sortedBy { it.slot }
    return Deck(this, due + later, later.map { it.quickKey }.toSet())
}

internal suspend fun Context.deck(preview: Boolean = false): Deck =
    database().withTransaction {
        val data = history()
        data.checkInDeck(LocalTime.now(), preview)
    }

private fun Modifier.frost(surface: Color, front: Boolean): Modifier {
    val shape = RoundedCornerShape(if (front) 18.dp else 14.dp)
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
private fun CheckCard(deck: Deck, t: Task, busy: Boolean, act: (Task, String) -> Unit) {
    val skip = deck.data.skippable(t)
    Column(
        Modifier.fillMaxWidth().frost(coal, true).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                    if (t.h.goal > 1) "${t.amount} / ${t.h.goal} ${t.h.unit.orEmpty()}" else null,
                )
                .distinct()
                .joinToString(" · ")
                .ifBlank { t.h.kind }
        )
        if (t.quickKey in deck.upcoming) {
            HorizontalDivider()
            Caption("Upcoming · Check in from ${t.timeLabel()}", lilac)
            return@Column
        }
        Button({ act(t, "Done") }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = !busy) {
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
}

@Composable
private fun BrowseCards(
    deck: Deck,
    pager: PagerState,
    busy: Boolean,
    leave: Float,
    act: (Task, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cards = deck.cards
    val index = pager.currentPage.coerceIn(cards.indices)
    fun move(to: Int) {
        if (!busy && to in cards.indices)
            scope.launch { pager.animateScrollToPage(to, animationSpec = spring(stiffness = 380f)) }
    }
    HorizontalPager(
        state = pager,
        key = { cards[it].quickKey },
        pageSpacing = 10.dp,
        userScrollEnabled = !busy,
        contentPadding =
            PaddingValues(horizontal = if (cards.size == 1) 17.dp else 36.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxWidth().testTag("Check-in cards"),
    ) { i ->
        val selected = i == index
        val task = cards[i]
        Box(
            Modifier.graphicsLayer {
                val distance =
                    abs((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceAtMost(1f)
                scaleY = 1f - .09f * distance
                alpha = (1f - .32f * distance) * (if (selected) 1f - leave else 1f)
                if (selected) translationX = -size.width * leave
            }
        ) {
            Box(if (selected) Modifier else Modifier.clearAndSetSemantics {}) {
                CheckCard(deck, task, busy || !selected || pager.isScrollInProgress, act)
            }
            if (!selected)
                Box(
                    Modifier.matchParentSize().clickable(
                        enabled = !busy,
                        onClickLabel = "Show ${task.h.name}",
                    ) {
                        move(i)
                    }
                )
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 30.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (cards.size > 1)
            FilledTonalIconButton({ move(index - 1) }, enabled = !busy && index > 0) {
                Icon(Icons.Default.KeyboardArrowLeft, "Previous check-in")
            }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (cards.size > 1) {
                val start = (index - 3).coerceIn(0, maxOf(0, cards.size - 7))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in start until minOf(cards.size, start + 7)) {
                        val width by
                            animateDpAsState(if (i == index) 16.dp else 7.dp, label = "Position")
                        Spacer(
                            Modifier.height(7.dp)
                                .width(width)
                                .background(
                                    if (i == index) lilac else muted.copy(alpha = .32f),
                                    CircleShape,
                                )
                        )
                    }
                }
                Caption("Swipe to browse")
            }
            Caption("${index+1} of ${cards.size}", lilac)
        }
        if (cards.size > 1)
            FilledTonalIconButton({ move(index + 1) }, enabled = !busy && index < cards.lastIndex) {
                Icon(Icons.Default.KeyboardArrowRight, "Next check-in")
            }
    }
}

@Composable
private fun AllCards(cards: List<Task>, index: Int, close: () -> Unit, choose: (Int) -> Unit) {
    Sheet(
        "All check-ins",
        close,
        footer = { OutlinedButton(close, Modifier.fillMaxWidth()) { Text("Back to cards") } },
    ) {
        Caption("${cards.size} pending")
        cards.forEachIndexed { i, task ->
            val active = i == index
            val shape = RoundedCornerShape(15.dp)
            Row(
                Modifier.fillMaxWidth()
                    .background(if (active) lilac.copy(alpha = .12f) else coal, shape)
                    .border(1.dp, if (active) lilac else muted.copy(alpha = .14f), shape)
                    .semantics { selected = active }
                    .clickable { choose(i) }
                    .padding(13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickIcon(task, false)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(task.h.name, fontWeight = FontWeight.SemiBold)
                    Caption(task.timeLabel())
                }
                Icon(Icons.Default.KeyboardArrowRight, null, tint = lilac)
            }
        }
        Caption("Tap a habit to open its card.")
    }
}

@Composable
internal fun MainActivity.QuickCheck(
    initial: Deck,
    light: Boolean,
    now: LocalDateTime,
    preview: Boolean,
    close: (Deck) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(initial) }
    var last by remember { mutableStateOf<QuickEdit?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Bind page keys and count to the same immutable list, including during undo.
    val cards = current.cards
    var startPage by remember { mutableIntStateOf(0) }
    val pager = key(cards) { rememberPagerState(initialPage = startPage) { cards.size } }
    var showAll by remember { mutableStateOf(false) }
    val leave = remember { Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }
            .collect { _ ->
                if (pager.isScrollInProgress && !busy && preferences.getBoolean("haptic", true))
                    haptic.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                    )
            }
    }
    val done = current.cards.isEmpty()
    LaunchedEffect(resumeCount, now.minute) {
        if (!busy && resumeCount > 0) {
            val prior = current
            val latest = deck(preview)
            if (
                !busy &&
                    current === prior &&
                    (current.cards != latest.cards || current.upcoming != latest.upcoming)
            ) {
                val focus = cards.getOrNull(pager.currentPage)?.quickKey
                startPage = latest.cards.indexOfFirst { it.quickKey == focus }.coerceAtLeast(0)
                current = latest
            }
        }
    }

    fun change(t: Task?, action: String) {
        if (
            busy ||
                pager.isScrollInProgress ||
                (t == null && last == null) ||
                (t != null && t != current.cards.getOrNull(pager.currentPage))
        )
            return
        val index = pager.currentPage
        val restoreKey = last?.task?.quickKey
        busy = true
        scope.launch {
            try {
                if (t == null) {
                    if (!undoQuick(last!!)) toast("Check-in already changed")
                    last = null
                } else {
                    last = recordQuick(t, action)
                    if (last != null) {
                        leave.animateTo(1f, tween(190))
                        if (preferences.getBoolean("haptic", true))
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                            )
                    } else toast("Schedule updated")
                }
                val updated = deck(preview)
                val next =
                    if (t == null) updated.cards.indexOfFirst { it.quickKey == restoreKey } else -1
                startPage =
                    if (next >= 0) next else index.coerceIn(0, maxOf(0, updated.cards.lastIndex))
                leave.snapTo(0f)
                current = updated
            } finally {
                busy = false
            }
        }
    }
    if (showAll && !done)
        AllCards(current.cards, pager.currentPage, { showAll = false }) { i ->
            showAll = false
            pager.requestScrollToPage(i)
        }
    BackHandler { if (!busy) close(current) }
    LaunchedEffect(done, busy) {
        if (done && !busy && last != null) {
            delay(4500)
            close(current)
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
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.icon_mark),
                null,
                Modifier.size(40.dp).background(Color(0xff174f82), CircleShape),
            )
            Text("  Daymark", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 20.sp)
            if (!done) OutlinedButton({ close(current) }, enabled = !busy) { Text("Later") }
        }
        Column(Modifier.padding(horizontal = 17.dp)) {
            Text(
                "$period check-in",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 34.sp,
            )
            val count = current.cards.size
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Caption(if (done) "All caught up" else "$count pending")
                }
                if (!done)
                    TextButton({ showAll = true }, enabled = !busy && !pager.isScrollInProgress) {
                        Icon(Icons.Default.List, null)
                        Spacer(Modifier.width(5.dp))
                        Text("View all")
                    }
            }
        }
        if (done) {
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
                Title(if (last == null) "No pending check-ins today" else "Check-ins saved")
            }
        } else key(pager) { BrowseCards(current, pager, busy, leave.value, ::change) }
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
            else if (!done && cards.getOrNull(pager.currentPage)?.quickKey !in current.upcoming)
                Caption("Skipping keeps your streak intact.")
            TextButton({ close(current) }, enabled = !busy) { Text("Go to Today   →") }
        }
    }
}
