package dev.daymark

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import java.time.*
import kotlinx.coroutines.launch

private fun Habit.spans() = paused.orEmpty().split(",").filter { it.isNotEmpty() }

private fun Habit.withSpans(values: List<String>) =
    copy(paused = values.joinToString(",").ifEmpty { null })

fun Habit.skipped(day: Long) = "$day:$day" in spans()

fun Habit.skipDay(day: Long) = if (due(day)) withSpans(spans() + "$day:$day") else this

fun Habit.undoSkip(day: Long) = withSpans(spans().filterNot { it == "$day:$day" })

fun Habit.togglePause(today: Long): Habit {
    if (!pausedOn(today)) return withSpans(spans() + "$today:")
    // Future holidays may appear after an open pause. Only close ranges covering today.
    return withSpans(
        spans().mapNotNull { span ->
            val start = span.substringBefore(":").toLong()
            val end = span.substringAfter(":").toLongOrNull() ?: Long.MAX_VALUE
            when {
                today !in start..end -> span
                start == today -> null
                else -> "$start:${today - 1}"
            }
        }
    )
}

@Composable
fun GoalEditor(h: Habit, history: History, change: (Habit) -> Unit) {
    var expanded by remember { mutableStateOf(h.goal > 1 || h.weekly != null) }
    OutlinedButton({ expanded = !expanded }) {
        Text(if (expanded) "Hide goal options" else "Goals, routine & icon")
    }
    if (expanded) {
        Caption("Target per check-in")
        NumberField("Target", h.target, 1, 1000000) { change(h.copy(target = it)) }
        Field("Unit · glasses, pages, minutes", h.unit.orEmpty()) { change(h.copy(unit = it)) }
        Caption("Flexible weekly goal · leave empty for fixed dates")
        NumberField("Days per week", h.weekly, 1, 7) {
            change(
                h.copy(
                    weekly = it,
                    rule = if (it != null) "Days" else h.rule,
                    interval = if (it != null) 1 else h.interval,
                )
            )
        }
        if (h.weekly != null)
            Caption(
                "Pick any days from Monday to Sunday. Use daily recurrence and at most one alert time."
            )
        Caption("Routine")
        Choices(listOf("Auto", "Morning", "Afternoon", "Evening", "Bedtime"), h.routine ?: "Auto") {
            change(h.copy(routine = it.takeUnless { it == "Auto" }))
        }
        Field("Custom emoji", h.symbolOverride.orEmpty()) {
            change(h.copy(symbolOverride = it.take(12)))
        }
    }
    if (h.kind != "Habit") {
        if (h.kind == "Supplement") {
            Caption("Meal timing")
            Choices(
                listOf("Any time", "Before food", "With food", "After food"),
                h.instructions ?: "Any time",
            ) {
                change(h.copy(instructions = it))
            }
        } else {
            Field("Routine steps · separate with commas", h.steps.orEmpty()) {
                change(h.copy(steps = it))
            }
        }
        Caption("Inventory · one use per completed check-in")
        val left = history.remaining(h)
        NumberField("Uses left", left, 0, 1000000) {
            change(h.copy(stock = it, baseline = history.consumed(h)))
        }
        if (left != null) NumberField("Refill at", h.low, 0, 1000000) { change(h.copy(low = it)) }
        DateControl(
            "Expiry",
            h.expiry?.date()?.toString().orEmpty(),
            Modifier.fillMaxWidth(),
            optional = true,
        ) {
            change(
                h.copy(
                    expiry = it.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it).toEpochDay() }
                )
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Repeat every 30 min until check-in or midnight", Modifier.weight(1f))
        Switch(h.persistent == true, { change(h.copy(persistent = it)) })
    }
    if (history.habits.any { it.id == h.id }) {
        OutlinedButton({ change(h.togglePause(history.today)) }) {
            Text(if (h.pausedOn(history.today)) "Resume today" else "Pause from today")
        }
        if (h.pausedOn(history.today))
            Caption("Paused · save to apply. Paused dates keep your streak.")
    }
}

@Composable
private fun NumberField(label: String, n: Int?, min: Int, max: Int, change: (Int?) -> Unit) {
    Field(label, n?.toString().orEmpty()) {
        if (it.isBlank()) change(null)
        else it.toIntOrNull()?.takeIf { value -> value in min..max }?.let(change)
    }
}

fun Task.group(): String =
    h.routine
        ?: when (slot.substringBefore(":").toIntOrNull()) {
            null -> "Any time"
            in 0..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Bedtime"
        }

fun Modifier.swipeCheck(t: Task, done: () -> Unit, snooze: () -> Unit) = composed {
    var drag by remember(t) { mutableFloatStateOf(0f) }
    val offset by
        animateFloatAsState(drag, if (drag == 0f) spring() else snap(), label = "Check-in swipe")
    val finish by rememberUpdatedState(done)
    val postpone by rememberUpdatedState(snooze)
    graphicsLayer { translationX = offset * .6f }
        .pointerInput(t) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragCancel = { drag = 0f },
                onDragEnd = {
                    if (drag > 86.dp.toPx()) finish()
                    if (drag < -86.dp.toPx()) postpone()
                    drag = 0f
                },
            ) { _, delta ->
                val max = 140.dp.toPx()
                drag = (drag + delta).coerceIn(-max, max)
            }
        }
}

fun History.warning(h: Habit): String? {
    val left = remaining(h)
    return when {
        h.expiry != null && h.expiry <= today -> "Expired · check product before use"
        h.expiry != null && h.expiry <= today + 7 -> "Expires " + h.expiry.label("MMM d")
        left != null && left <= (h.low ?: 3) -> "Refill soon · $left uses left"
        else -> null
    }
}

@Composable
fun TaskExtras(t: Task, history: History, dao: Store, haptics: Boolean) {
    val h = t.h
    val scope = rememberCoroutineScope()
    val feedback = LocalHapticFeedback.current
    if (h.weekly != null)
        Caption("${history.weekCount(h,t.day)} of ${h.weekly} days this week", lilac)
    if (h.kind != "Habit") {
        h.instructions?.let { Caption(it) }
        val last =
            history.marks
                .filter { it.habit == h.id && it.status == "Done" }
                .maxByOrNull { it.logged ?: 0 }
        if (
            h.kind == "Supplement" &&
                t.state == "Open" &&
                history.marks.any { it.habit == h.id && it.day == t.day && it.status == "Done" }
        ) {
            Caption("Already logged today. Check your schedule before taking another dose.", orange)
        }
        last?.logged?.let {
            Caption(
                "Last logged · " +
                    Instant.ofEpochMilli(it)
                        .atZone(ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, HH:mm"))
            )
        }
        history.remaining(h)?.let { Caption("$it uses left") }
        history.warning(h)?.let { Caption(it, orange) }
        if (h.kind == "Skincare")
            h.steps
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?.forEachIndexed { i, step -> Caption("${i+1}. ${step.trim()}") }
    }
    if (h.goal > 1) {
        LinearProgressIndicator(
            progress = { t.amount.toFloat() / h.goal },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            var adjust by remember(t.h.id, t.slot, t.day) { mutableStateOf(false) }
            Column(
                Modifier.weight(1f).clickable(enabled = t.day <= history.today) { adjust = true }
            ) {
                Caption("${t.amount} / ${h.goal} ${h.unit.orEmpty()}")
                if (t.day <= history.today) Caption("Set amount", lilac)
            }
            if (t.day <= history.today) {
                fun set(value: Int) {
                    if (haptics) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        when (value) {
                            0 -> dao.remove(t.mark(""))
                            h.goal -> dao.save(t.mark("Done"))
                            else -> dao.save(t.mark("Partial").copy(amount = value))
                        }
                    }
                }
                if (adjust) {
                    var n by remember { mutableStateOf(t.amount.toString()) }
                    AlertDialog(
                        onDismissRequest = { adjust = false },
                        title = { Text(h.name) },
                        text = { Field("Total · 0 to ${h.goal}", n) { n = it } },
                        confirmButton = {
                            Button(
                                {
                                    set(n.toInt())
                                    adjust = false
                                },
                                enabled = n.toIntOrNull()?.let { it in 0..h.goal } == true,
                            ) {
                                Text("Apply")
                            }
                        },
                        dismissButton = { TextButton({ adjust = false }) { Text("Cancel") } },
                    )
                }
                OutlinedButton({ set(t.amount - 1) }, enabled = t.amount > 0) { Text("−") }
                Button(
                    { set(minOf(t.amount + maxOf(1, h.goal / 100), h.goal)) },
                    enabled = t.amount < h.goal,
                ) {
                    Text("+${maxOf(1,h.goal/100)}")
                }
            }
        }
    }
    if (t.day < history.today && t.state in listOf("Missed", "Frozen")) {
        OutlinedButton({
            scope.launch {
                if (t.state == "Frozen") dao.remove(t.mark("")) else dao.save(t.mark("Frozen"))
            }
        }) {
            Text(if (t.state == "Frozen") "Undo freeze" else "Freeze streak")
        }
    }
}

fun greeting(hour: Int, name: String): String {
    val text =
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    return if (name.isBlank()) text else "$text, $name"
}

@Composable
fun SunriseStatus(history: History, tasks: List<Task>, now: LocalDateTime, day: Long) {
    if (day != history.today) return
    val next =
        tasks
            .filter {
                it.state == "Open" &&
                    it.slot.isNotBlank() &&
                    LocalTime.parse(it.slot) > now.toLocalTime()
            }
            .minByOrNull { it.slot }
    if (next != null) {
        val minutes =
            (Duration.between(now.toLocalTime(), LocalTime.parse(next.slot)).seconds + 59) / 60
        Caption("Up next · ${next.h.name} in ${minutes/60}h ${minutes%60}m", lilac)
    }
    val milestonesToday =
        remember(history, day) {
            tasks
                .map { it.h }
                .distinctBy { it.id }
                .filter { h -> tasks.filter { it.h == h }.all { it.state == "Done" } }
                .mapNotNull { h ->
                    val run = history.streak(h).first
                    if (run in milestones) Award(h.name, run.toLong()) else null
                }
        }
    var award by remember { mutableStateOf<Award?>(null) }
    award?.let { AwardSheet(it) { award = null } }
    for (item in milestonesToday) {
        FilledTonalButton({ award = item }, Modifier.fillMaxWidth()) {
            Text("★  ${item.name} · ${item.days} days · Share award")
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        tasks.isNotEmpty() && tasks.all { it.state == "Done" }
    ) {
        Panel(mint, Modifier.fillMaxWidth()) { Title("✦  All done for today") }
    }
}
