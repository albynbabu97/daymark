package dev.daymark

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun Streaks(history: History, counters: List<Counter>, dao: Store) {
    var editing by remember { mutableStateOf<Counter?>(null) }
    val scope = rememberCoroutineScope()
    Button({ editing = Counter(name = "", since = history.today) }) { Text("Start manual streak") }
    counters.forEach { c ->
        val days = history.today - c.since
        Panel(orange, Modifier.fillMaxWidth()) {
            Caption("MANUAL   /   Since ${c.since.date()}")
            Title(c.name)
            Text("$days days   ·   Best ${maxOf(days,c.best)}")
            TextButton({ editing = c }) { Text("Manage") }
        }
    }
    editing?.let { c ->
        var name by remember { mutableStateOf(c.name) }
        var since by remember { mutableStateOf(c.since.date().toString()) }
        var confirm by remember { mutableStateOf("") }
        Sheet("Manual streak", { editing = null }) {
            Field("Name", name) { name = it }
            DateControl("Since", since, Modifier.fillMaxWidth()) { since = it }
            val date = runCatching { LocalDate.parse(since).toEpochDay() }.getOrNull()
            Button(
                {
                    scope.launch { dao.save(c.copy(name = name, since = date!!)) }
                    editing = null
                },
                enabled = name.isNotBlank() && date != null && date <= history.today,
            ) {
                Text("Save")
            }
            if (c in counters)
                listOf("Reset", "Delete").forEach { action ->
                    TextButton({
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
                            editing = null
                        }
                    }) {
                        Text(if (confirm == action) "Confirm $action" else action)
                    }
                }
        }
    }
    Title("Habit streaks")
    Caption("Complete every check-in on a scheduled day. Rest days keep your run intact.")
    history.habits
        .filter { !it.archived }
        .forEach { h ->
            val (current, best) = remember(history, h) { history.streak(h) }
            Panel(mint, Modifier.fillMaxWidth()) {
                Title(h.name)
                Text("$current days   ·   Best $best")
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
    Panel(mint, Modifier.fillMaxWidth()) {
        Caption("LAST $range DAYS", mint)
        Title("${tasks.percent()}% adherence")
        Text(
            "${tasks.count { it.state=="Done" }} done   /   ${tasks.size} scheduled   /   ${missed.size} missed"
        )
        tasks
            .groupBy { it.h }
            .forEach { (habit, group) ->
                Caption("${habit.name}   ·   ${group.percent()}%", mint)
                LinearProgressIndicator(progress = { group.percent() / 100f }, color = mint)
            }
    }
    Heat(history)
    Title("Missed check-ins")
    if (missed.isEmpty()) Caption("No misses in this period.")
    missed
        .asReversed()
        .groupBy { it.day }
        .forEach { (date, items) ->
            TextButton({ open(date) }) {
                Text(
                    date.label("MMM d") +
                        "   /   " +
                        items.joinToString { it.h.name + " " + it.slot }
                )
            }
        }
}
