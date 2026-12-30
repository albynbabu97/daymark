package dev.daymark

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.*
import org.json.JSONArray

@Composable
internal fun ChangeLog(current: String) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton({ show = true }) { Text("Full changelog") }
    if (!show) return
    val context = LocalContext.current
    val releases = remember {
        context.assets.open("changelog.json").bufferedReader().use { JSONArray(it.readText()) }
    }
    Sheet("Full changelog", { show = false }) {
        for (i in 0 until releases.length()) {
            val entry = releases.getJSONObject(i)
            val version = entry.getString("version")
            Title(if (version == "v$current") "$version · Installed" else version)
            Caption(LocalDate.parse(entry.getString("date")).toEpochDay().label("MMM d, yyyy"))
            val changes = entry.getJSONArray("changes")
            for (j in 0 until changes.length()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", color = lilac)
                    Text(changes.getString(j))
                }
            }
            if (i + 1 < releases.length()) HorizontalDivider()
        }
    }
}

internal data class YearTotals(
    val completed: Int,
    val scheduled: Int,
    val missed: Int,
    val frozen: Int,
    val pending: Int,
    val perfect: Int,
    val days: Int,
)

internal fun History.totals(from: Long, to: Long): YearTotals {
    var completed = 0
    var scheduled = 0
    var missed = 0
    var frozen = 0
    var perfect = 0
    var days = 0
    for (day in from..minOf(to, today)) {
        val list = tasks(day)
        if (list.isEmpty()) continue
        days++
        if (list.all { it.state == "Done" }) perfect++
        scheduled += list.size
        for (t in list) when (t.state) {
            "Done" -> completed++
            "Missed" -> missed++
            "Frozen" -> frozen++
        }
    }
    return YearTotals(
        completed,
        scheduled,
        missed,
        frozen,
        scheduled - completed - missed - frozen,
        perfect,
        days,
    )
}

@Composable
internal fun YearHistory(history: History, filter: String) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton({ show = true }, Modifier.fillMaxWidth()) { Text("Yearly totals") }
    if (!show) return
    val year = history.today.date().year
    val earliest = history.habits.minOfOrNull { it.start }?.date()?.year ?: year
    var selected by remember(history.today, filter) { mutableStateOf<Int?>(null) }
    val start = selected?.let { LocalDate.of(it, 1, 1).toEpochDay() } ?: history.today - 364
    val end =
        minOf(
            history.today,
            selected?.let { LocalDate.of(it, 12, 31).toEpochDay() } ?: history.today,
        )
    Sheet("Yearly consistency", { show = false }) {
        Caption(filter)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(
                { selected = (selected?.minus(1) ?: year) },
                enabled = (selected ?: year + 1) > earliest,
            ) {
                Text("‹ Earlier")
            }
            OutlinedButton(
                { selected = selected?.plus(1)?.takeIf { it <= year } },
                enabled = selected != null,
            ) {
                Text("Later ›")
            }
        }
        Title(selected?.toString() ?: "Last 365 days")
        Caption(start.label("MMM d, yyyy") + " – " + end.label("MMM d, yyyy"))
        key(history, start, end) {
            val summary by
                produceState<YearTotals?>(null) {
                    value = withContext(Dispatchers.Default) { history.totals(start, end) }
                }
            val stats = summary
            if (stats == null) LinearProgressIndicator()
            else if (stats.scheduled == 0) Caption("No scheduled check-ins in this period.")
            else {
                Title("${stats.completed*100/stats.scheduled}% complete")
                HorizontalDivider()
                Detail("Completed", "${stats.completed} of ${stats.scheduled}")
                Detail("Missed", stats.missed.toString())
                Detail("Frozen", stats.frozen.toString())
                Detail("Pending", stats.pending.toString())
                Detail("Fully completed days", "${stats.perfect} of ${stats.days}")
            }
        }
    }
}
