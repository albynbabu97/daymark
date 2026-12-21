package dev.daymark

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.*

@Composable
fun Choices(items: List<String>, value: String, set: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { FilterChip(value == it, { set(it) }, { Text(it) }) }
    }
}

@Composable
fun Field(label: String, value: String, set: (String) -> Unit) {
    OutlinedTextField(
        value,
        set,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
    )
}

@Composable
fun Sheet(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close) {
        Surface(shape = curve, color = coal) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Title(title)
                body()
                TextButton(close) { Text("Cancel") }
            }
        }
    }
}

@Composable
fun Editor(
    h: Habit,
    existing: Boolean,
    close: () -> Unit,
    save: (Habit) -> Unit,
    delete: () -> Unit,
) {
    var data by remember { mutableStateOf(h) }
    var start by remember { mutableStateOf(h.start.date().toString()) }
    var end by remember { mutableStateOf(h.end?.date()?.toString().orEmpty()) }
    var interval by remember { mutableStateOf(h.interval.toString()) }
    var confirm by remember { mutableStateOf(false) }
    Sheet(if (existing) "Edit habit" else "New habit", close) {
        Field("Name", data.name) { data = data.copy(name = it) }
        Choices(listOf("Habit", "Skincare", "Supplement"), data.kind) {
            data = data.copy(kind = it)
        }
        Field(
            when (data.kind) {
                "Supplement" -> "Dose & instructions"
                "Skincare" -> "Product & steps"
                else -> "Notes"
            },
            data.note,
        ) {
            data = data.copy(note = it)
        }
        Field("Start • YYYY-MM-DD", start) { start = it }
        Choices(listOf("Days", "Weeks", "Months", "Once"), data.rule) {
            data = data.copy(rule = it)
        }
        if (data.rule != "Once") {
            Field("Every N ${data.rule.lowercase()} (1–99)", interval) { interval = it }
            Field("End • optional YYYY-MM-DD", end) { end = it }
        }
        if (data.rule == "Weeks") {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEachIndexed { i, label ->
                    val key = (i + 1).toString()
                    val on = key in data.weekdays
                    FilterChip(
                        on,
                        {
                            data =
                                data.copy(
                                    weekdays =
                                        if (on) data.weekdays.replace(key, "")
                                        else data.weekdays + key
                                )
                        },
                        { Text(label) },
                    )
                }
            }
        }
        Field("Alerts • 08:00, 20:00", data.times) { data = data.copy(times = it) }
        Caption("Use 24-hour times. Leave blank for one untimed check-in.")
        val result =
            runCatching {
                    val from = LocalDate.parse(start).toEpochDay()
                    val until =
                        if (end.isBlank() || data.rule == "Once") null
                        else LocalDate.parse(end).toEpochDay()
                    val n = if (data.rule == "Once") 1 else interval.toInt()
                    require(
                        from <= LocalDate.of(9999, 12, 31).toEpochDay() &&
                            n in 1..99 &&
                            (until == null || until >= from) &&
                            from >= LocalDate.of(1900, 1, 1).toEpochDay()
                    )
                    require(data.rule != "Weeks" || data.weekdays.isNotEmpty())
                    val slots =
                        if (data.times.isBlank()) ""
                        else
                            data
                                .slots()
                                .map {
                                    val t = it.trim()
                                    require(t.length == 5)
                                    LocalTime.parse(t).toString()
                                }
                                .distinct()
                                .sorted()
                                .joinToString(",")
                    data.copy(
                        name = data.name.trim(),
                        start = from,
                        end = until,
                        interval = n,
                        times = slots,
                    )
                }
                .getOrNull()
        if (result == null)
            Caption("Check dates, repeat interval, weekdays and alert times.", orange)
        if (existing)
            Caption("Changing the schedule recalculates history. Only matching check-ins count.")
        Button({ result?.let(save) }, enabled = result != null && data.name.isNotBlank()) {
            Text("Save habit")
        }
        if (existing) {
            TextButton({
                save(h.copy(archived = !h.archived, stopped = LocalDate.now().toEpochDay()))
            }) {
                Text(if (h.archived) "Resume" else "Archive")
            }
            TextButton({ if (confirm) delete() else confirm = true }) {
                Text(
                    if (confirm) "Confirm permanent deletion" else "Delete habit & history",
                    color = orange,
                )
            }
        }
    }
}
