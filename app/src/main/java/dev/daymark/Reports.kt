package dev.daymark

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter

val milestones = listOf(7, 14, 30, 50, 100, 365)

@Composable
internal fun Cabinet(history: History, counters: List<Counter>, share: (Award) -> Unit) {
    val records =
        remember(history, counters) {
            history.habits.map { it.name to history.streak(it).second.toLong() } +
                counters.map { it.name to maxOf(it.best, history.today - it.since) }
        }
    val best = records.maxByOrNull { it.second }
    var expanded by remember { mutableStateOf(false) }
    Panel(lilac, Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("Achievement cabinet")
                Caption(
                    "${milestones.count{it<=(best?.second?:0)}} of 6 milestones · Best ${best?.second?:0} days"
                )
            }
            OutlinedButton({ expanded = !expanded }) { Text(if (expanded) "Close" else "Explore") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            milestones.forEach { goal ->
                val won = best != null && best.second >= goal
                Box(
                    Modifier.size(38.dp)
                        .background(if (won) lilac else muted.copy(alpha = .1f), CircleShape)
                        .clickable { expanded = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        goal.toString(),
                        color = if (won) MaterialTheme.colorScheme.onPrimary else muted,
                        fontSize = 13.sp,
                    )
                }
            }
        }
        AnimatedVisibility(expanded) {
            Column {
                Caption("Milestones are based on your best run. Tap an earned award to share.")
                records
                    .sortedByDescending { it.second }
                    .forEach { (name, days) ->
                        Text("$name · $days best")
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            milestones
                                .filter { it <= days }
                                .forEach { n ->
                                    OutlinedButton({ share(Award(name, n.toLong())) }) {
                                        Text("★ $n days")
                                    }
                                }
                        }
                    }
                val date = history.today.date()
                val monday = date.minusDays(date.dayOfWeek.value - 1L)
                val month = date.withDayOfMonth(1)
                for ((title, period) in
                    listOf(
                        "Perfect week" to (monday.minusWeeks(1) to monday),
                        "Perfect month" to (month.minusMonths(1) to month),
                    )) {
                    val tasks =
                        remember(history, period) {
                            (period.first.toEpochDay() until period.second.toEpochDay()).flatMap {
                                history.tasks(it)
                            }
                        }
                    Caption(
                        "$title · ${period.first.format(DateTimeFormatter.ofPattern("MMM d"))} · " +
                            if (tasks.percent() == 100) "★ Earned" else "${tasks.percent()}%"
                    )
                }
            }
        }
    }
    Caption(
        "Use Freeze streak on a missed day in Calendar to preserve your run without earning a day."
    )
}

@Composable
fun Trends(history: History) {
    var filter by remember { mutableStateOf<String?>(null) }
    val selected = history.habits.find { it.id == filter }
    val view =
        remember(history, selected) {
            if (selected == null) history
            else History(listOf(selected), history.marks, history.today)
        }
    val end = view.today
    val days = remember(view) { (end - 59..end).associateWith { view.tasks(it) } }
    fun period(n: Int, offset: Int = 0) =
        (end - offset - n + 1..end - offset).flatMap { days[it].orEmpty() }
    Panel(lilac, Modifier.fillMaxWidth()) {
        Title("Weekly report")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(selected == null, { filter = null }, { Text("All") })
            history.habits.forEach { h ->
                FilterChip(selected == h, { filter = h.id }, { Text(h.name) })
            }
        }
        val week = period(7)
        val prior = period(7, 7)
        Text("${week.count{it.state=="Done"}} of ${week.size} check-ins · ${week.percent()}%")
        Caption("Last 7 days compared with ${prior.percent()}% the week before")
        val month = period(30)
        Caption(
            "Last 30 days · ${month.percent()}%   /   Previous 30 · ${period(30,30).percent()}%"
        )
        val groups =
            month.groupBy { it.day.label("EEEE") }.entries.sortedByDescending { it.value.percent() }
        if (groups.isNotEmpty()) {
            Caption("Strongest · ${groups.first().key} ${groups.first().value.percent()}%")
            if (groups.size > 1)
                Caption("Lowest · ${groups.last().key} ${groups.last().value.percent()}%")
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
            ?.let { Caption("Most check-ins · %02d:00–%02d:59".format(it.key, it.key)) }
        if (selected != null) {
            val streak = view.streak(selected)
            Caption("Current ${streak.first} days · Best ${streak.second}")
            if (selected.kind != "Habit") {
                Title("Usage history")
                month
                    .filter { it.state == "Done" }
                    .takeLast(10)
                    .asReversed()
                    .forEach {
                        Caption(it.day.label("MMM d") + " · " + it.slot.ifBlank { "Any time" })
                    }
            }
        }
    }
    Heat(view)
}
