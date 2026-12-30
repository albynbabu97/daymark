package dev.daymark

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*

val milestones = listOf(7, 14, 21, 30, 50, 100, 365)

@Composable
private fun Metric(title: String, value: String, detail: String) {
    Column(
        Modifier.fillMaxWidth()
            .background(lilac.copy(alpha = .075f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Caption(title)
        Text(
            value,
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.SemiBold,
            color = lilac,
        )
        Caption(detail)
    }
}

@Composable
private fun PairMetrics(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { first() }
        Box(Modifier.weight(1f)) { second() }
    }
}

@Composable
internal fun Detail(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = muted)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Medals(best: Long, selected: Int?, pick: (Int) -> Unit) {
    val goals =
        if (selected != null) milestones
        else
            milestones
                .drop((milestones.count { it <= best } - 3).coerceIn(0, milestones.size - 4))
                .take(4)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        goals.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { goal ->
                    val won = best >= goal
                    val shade = if (coal == Color.White) lilac else Color.Black
                    val lift = remember(goal) { Animatable(1f) }
                    LaunchedEffect(won) {
                        if (won) {
                            lift.snapTo(.89f)
                            lift.animateTo(1f, spring(dampingRatio = .53f))
                        }
                    }
                    Column(
                        Modifier.weight(1f)
                            .clickable { pick(goal) }
                            .semantics {
                                stateDescription = if (won) "Earned" else "Locked"
                                this.selected = goal == selected
                            }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.sizeIn(maxWidth = 62.dp, maxHeight = 62.dp)
                                .aspectRatio(1f)
                                .scale(lift.value)
                                .then(
                                    if (goal == selected) Modifier.border(1.dp, lilac, CircleShape)
                                    else Modifier
                                )
                                .padding(4.dp)
                                .drawBehind {
                                    if (won) {
                                        val radius = size.minDimension / 2
                                        val offset = center + Offset(0f, 2.dp.toPx())
                                        drawCircle(
                                            Brush.radialGradient(
                                                0f to shade.copy(alpha = .25f),
                                                .78f to shade.copy(alpha = .22f),
                                                1f to Color.Transparent,
                                                center = offset,
                                                radius = radius + 5.dp.toPx(),
                                            ),
                                            radius + 5.dp.toPx(),
                                            offset,
                                        )
                                    }
                                }
                                .background(
                                    if (won) lilac else muted.copy(alpha = .38f),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (won)
                                LineMark(
                                    badgePath(goal),
                                    MaterialTheme.colorScheme.onPrimary,
                                    Modifier.fillMaxSize(.74f),
                                )
                            else
                                Icon(
                                    Icons.Default.Lock,
                                    null,
                                    Modifier.fillMaxSize(.5f),
                                    tint = coal,
                                )
                        }
                        Caption("$goal days")
                    }
                }
                if (row.size < 4) Spacer(Modifier.weight((4 - row.size).toFloat()))
            }
        }
    }
}

@Composable
internal fun Cabinet(history: History, records: List<Pair<String, Long>>, share: (Award) -> Unit) {
    val best = records.firstOrNull()?.second ?: 0L
    var selected by remember { mutableStateOf<Int?>(null) }
    Panel(lilac, Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Title("Milestones") }
            TextButton({ selected = milestones.lastOrNull { it <= best } ?: milestones.first() }) {
                Text("View all")
                Text("  ›", fontSize = 18.sp)
            }
        }
        Medals(best, null) { selected = it }
    }
    selected?.let { goal ->
        Sheet("Achievements", { selected = null }) {
            Medals(best, goal) { selected = it }
            val winners = records.filter { it.second >= goal }
            Title("$goal-day milestone")
            if (winners.isEmpty()) Caption("${goal-best} more days to reach this milestone.")
            else Caption("Choose a streak to share its award.")
            winners.forEach { (name, days) ->
                Row(
                    Modifier.fillMaxWidth()
                        .background(lilac.copy(alpha = .065f), RoundedCornerShape(16.dp))
                        .clickable {
                            selected = null
                            share(Award(name, goal.toLong()))
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, fontWeight = FontWeight.SemiBold)
                        Caption("Best $days days")
                    }
                    Icon(Icons.Default.Share, "Share $goal days for $name", tint = lilac)
                }
            }
            val date = history.today.date()
            val monday = date.minusDays(date.dayOfWeek.value - 1L)
            val month = date.withDayOfMonth(1)
            fun result(start: LocalDate, end: LocalDate): String {
                val tasks =
                    (start.toEpochDay() until end.toEpochDay()).flatMap { history.tasks(it) }
                return when {
                    tasks.isEmpty() -> "—"
                    tasks.percent() == 100 -> "Earned"
                    else -> "${tasks.percent()}%"
                }
            }
            HorizontalDivider()
            Title("Perfect periods")
            PairMetrics(
                {
                    Metric(
                        "Perfect week",
                        result(monday.minusWeeks(1), monday),
                        monday.minusWeeks(1).toEpochDay().label("MMM d") +
                            " – " +
                            monday.minusDays(1).toEpochDay().label("MMM d"),
                    )
                },
                {
                    Metric(
                        "Perfect month",
                        result(month.minusMonths(1), month),
                        month.minusMonths(1).toEpochDay().label("MMMM yyyy"),
                    )
                },
            )
            var showRecords by remember { mutableStateOf(false) }
            OutlinedButton({ showRecords = !showRecords }, Modifier.fillMaxWidth()) {
                Text(if (showRecords) "Hide records" else "All personal bests")
            }
            AnimatedVisibility(showRecords) {
                Column { records.forEach { (name, days) -> Detail(name, "$days days") } }
            }
            Caption("Complete every check-in on a scheduled day. Rest days keep your run intact.")
            Caption("Freeze a missed day in Calendar to protect your streak without earning a day.")
        }
    }
}

private fun List<Task>.score() = if (isEmpty()) "—" else "${percent()}%"

@Composable
fun Trends(history: History) {
    var filter by remember { mutableStateOf<String?>(null) }
    val selected = history.habits.find { it.id == filter }
    var choosing by remember { mutableStateOf(false) }
    var usage by remember(selected) { mutableStateOf(false) }
    var details by remember(selected) { mutableStateOf(false) }
    val view =
        remember(history, selected) {
            if (selected == null) history
            else History(listOf(selected), history.marks, history.today)
        }
    val end = view.today
    val days = remember(view) { (end - 59..end).associateWith { view.tasks(it) } }
    fun period(n: Int, offset: Int = 0) =
        (end - offset - n + 1..end - offset).flatMap { days[it].orEmpty() }
    val week = period(7)
    val prior = period(7, 7)
    val month = period(30)
    val previous = period(30, 30)
    val entries = month.filter { it.state == "Done" }.takeLast(10).asReversed()
    Panel(lilac, Modifier.fillMaxWidth()) {
        Title("Weekly report")
        OutlinedButton(
            { choosing = true },
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Text(
                selected?.name ?: "All habits",
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Default.ArrowDropDown, null)
        }
        PairMetrics(
            {
                Metric(
                    "Last 7 days",
                    week.score(),
                    "${week.count{it.state=="Done"}} of ${week.size} done",
                )
            },
            {
                Metric(
                    "Previous 7 days",
                    prior.score(),
                    "${prior.count{it.state=="Done"}} of ${prior.size} done",
                )
            },
        )
        if (selected != null) {
            val (current, best) = remember(view) { view.streak(selected) }
            Detail("Current streak", "$current days")
            Detail("Personal best", "$best days")
        }
        HorizontalDivider()
        OutlinedButton({ details = !details }, Modifier.fillMaxWidth()) {
            Text(if (details) "Hide monthly trends" else "Monthly trends", Modifier.weight(1f))
            Icon(
                if (details) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                null,
            )
        }
        AnimatedVisibility(details) {
            Column {
                Detail("Last 30 days", month.score())
                Detail("Previous 30 days", previous.score())
                val groups = month.groupBy { it.day.label("EEEE") }.mapValues { it.value.percent() }
                val high = groups.values.maxOrNull()
                val low = groups.values.minOrNull()
                if (high != null && low != null) {
                    if (high == low)
                        Detail(
                            if (groups.size == 1) groups.keys.first() else "All tracked weekdays",
                            "$high%",
                        )
                    else {
                        for ((title, pct) in listOf("Strongest" to high, "Lowest" to low)) {
                            val names = groups.filterValues { it == pct }.keys.toList()
                            Detail(
                                title,
                                names.first() +
                                    (if (names.size > 1) " +${names.size-1}" else "") +
                                    " · $pct%",
                            )
                        }
                    }
                }
                val logged =
                    month
                        .filter { it.state == "Done" }
                        .mapNotNull { view.progress(it.h, it.day, it.slot)?.logged }
                        .map { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).hour }
                logged
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.let { Detail("Most check-ins", "%02d:00–%02d:59".format(it.key, it.key)) }
            }
        }
        if (selected != null && selected.kind != "Habit") {
            OutlinedButton({ usage = true }, Modifier.fillMaxWidth()) {
                Text("Usage history", Modifier.weight(1f))
                Icon(Icons.Default.KeyboardArrowRight, null)
            }
        }
    }
    if (choosing)
        Sheet("Select a habit", { choosing = false }) {
            for (h in listOf<Habit?>(null) + history.habits) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            filter = h?.id
                            choosing = false
                        }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(h?.name ?: "All habits", Modifier.weight(1f))
                    if (selected == h) Icon(Icons.Default.Check, "Selected", tint = lilac)
                }
            }
        }
    if (usage && selected != null)
        Sheet("Usage history", { usage = false }) {
            Title(selected.name)
            Caption(
                if (entries.isEmpty()) "No completed check-ins in the last 30 days."
                else "Latest check-ins from the last 30 days"
            )
            entries
                .groupBy { it.day }
                .forEach { (date, items) ->
                    Detail(
                        date.label("EEE, MMM d"),
                        items.joinToString(" · ") { it.slot.ifBlank { "Any time" } },
                    )
                    HorizontalDivider()
                }
        }
    Heat(view)
    YearHistory(view, selected?.name ?: "All habits")
}
