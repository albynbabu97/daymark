package dev.daymark

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun Choices(items: List<String>, value: String, set: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach {
            FilterChip(
                value == it,
                { set(it) },
                { Text(it) },
                shape = CircleShape,
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = coal,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = lilac,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                border =
                    FilterChipDefaults.filterChipBorder(
                        true,
                        value == it,
                        borderColor = muted.copy(alpha = .7f),
                    ),
            )
        }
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
        shape = RoundedCornerShape(17.dp),
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = muted.copy(alpha = .28f),
                unfocusedContainerColor = coal.copy(alpha = .44f),
                focusedContainerColor = lilac.copy(alpha = .06f),
            ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    close: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Read the host window before the modal consumes its own insets.
    val topClearance = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 8.dp
    ModalBottomSheet(
        modifier = Modifier.padding(top = topClearance),
        onDismissRequest = close,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = coal,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Black.copy(alpha = .52f),
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(lilac.copy(alpha = .13f), Color.Transparent),
                        endY = 540f,
                    )
                )
                .padding(horizontal = 22.dp)
                .imePadding()
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(38.dp, 4.dp)
                    .background(muted.copy(alpha = .38f), CircleShape)
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Title(title) }
                IconButton(
                    {
                        scope.launch {
                            state.hide()
                            if (!state.isVisible) close()
                        }
                    },
                    Modifier.background(muted.copy(alpha = .1f), CircleShape),
                ) {
                    Icon(Icons.Default.Close, "Close", Modifier.size(20.dp))
                }
            }
            Column(
                Modifier.fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                body()
            }
            footer?.let { Box(Modifier.padding(top = 6.dp, bottom = 12.dp)) { it() } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateControl(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    set: (String) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    val date = value.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
    Row(
        modifier.glass(lilac, RoundedCornerShape(18.dp)).clickable { show = true }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.DateRange, null, Modifier.size(18.dp), tint = lilac)
        Column {
            Caption(label)
            Text(
                date?.format(DateTimeFormatter.ofPattern("d MMM yyyy")) ?: "No end",
                fontWeight = FontWeight.Medium,
            )
        }
    }
    if (show) {
        val picker =
            rememberDatePickerState(
                initialSelectedDateMillis = (date ?: LocalDate.now()).toEpochDay() * 86400000L,
                yearRange = 1900..maxOf(2100, date?.year ?: 0),
            )
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(
                    {
                        picker.selectedDateMillis?.let {
                            set(LocalDate.ofEpochDay(it / 86400000L).toString())
                        }
                        show = false
                    },
                    enabled = picker.selectedDateMillis != null,
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                Row {
                    if (optional)
                        TextButton({
                            set("")
                            show = false
                        }) {
                            Text("Clear")
                        }
                    TextButton({ show = false }) { Text("Cancel") }
                }
            },
        ) {
            DatePicker(picker, title = null)
        }
    }
}

@Composable
fun Editor(
    h: Habit,
    history: History,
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
                require(
                    data.weekly == null || (data.rule == "Days" && n == 1 && !slots.contains(","))
                )
                data.copy(
                    name = data.name.trim(),
                    start = from,
                    end = until,
                    interval = n,
                    times = slots,
                )
            }
            .getOrNull()
    Sheet(
        if (existing) "Edit habit" else "New habit",
        close,
        footer = {
            Button(
                { result?.let(save) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = result != null && data.name.isNotBlank(),
            ) {
                Text("Save habit")
            }
        },
    ) {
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
        HorizontalDivider(color = muted.copy(alpha = .16f))
        Caption("Schedule", lilac)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DateControl("Start", start, Modifier.weight(1f)) { start = it }
            if (data.rule != "Once")
                DateControl("End", end, Modifier.weight(1f), optional = true) { end = it }
        }
        Choices(listOf("Days", "Weeks", "Months", "Once"), data.rule) {
            data = data.copy(rule = it)
        }
        AnimatedVisibility(data.rule != "Once") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val n = interval.toIntOrNull() ?: 0
                OutlinedTextField(
                    interval,
                    { if (it.length <= 2 && it.all(Char::isDigit)) interval = it },
                    Modifier.weight(1f),
                    label = { Text("Every") },
                    singleLine = true,
                    suffix = {
                        Text(data.rule.lowercase().let { if (n == 1) it.dropLast(1) else it })
                    },
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                    shape = RoundedCornerShape(16.dp),
                )
                OutlinedButton(
                    { interval = (n - 1).toString() },
                    enabled = n > 1,
                    modifier = Modifier.size(48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("−")
                }
                OutlinedButton(
                    { interval = (n + 1).toString() },
                    enabled = n < 99,
                    modifier = Modifier.size(48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("+")
                }
            }
        }
        AnimatedVisibility(data.rule == "Weeks") {
            Row(Modifier.fillMaxWidth()) {
                listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEachIndexed { i, label ->
                    val key = (i + 1).toString()
                    val on = key in data.weekdays
                    Box(
                        Modifier.weight(1f)
                            .heightIn(min = 48.dp)
                            .toggleable(on) {
                                data =
                                    data.copy(
                                        weekdays =
                                            if (on) data.weekdays.replace(key, "")
                                            else data.weekdays + key
                                    )
                            }
                            .padding(horizontal = 2.dp, vertical = 5.dp)
                            .background(if (on) lilac else coal, CircleShape)
                            .border(1.dp, if (on) lilac else muted.copy(alpha = .7f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            fontSize = 13.sp,
                            maxLines = 1,
                            color =
                                if (on) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Field("Alerts • 08:00, 20:00", data.times) { data = data.copy(times = it) }
        Caption("Use 24-hour times. Leave blank for one untimed check-in.")
        GoalEditor(data, history) { data = it }
        if (result == null)
            Caption("Check dates, repeat interval, weekdays and alert times.", orange)
        if (existing)
            Caption("Changing the schedule recalculates history. Only matching check-ins count.")
        if (existing) {
            OutlinedButton({
                save(h.copy(archived = !h.archived, stopped = LocalDate.now().toEpochDay()))
            }) {
                Text(if (h.archived) "Resume" else "Archive")
            }
            OutlinedButton({ if (confirm) delete() else confirm = true }) {
                Text(
                    if (confirm) "Confirm permanent deletion" else "Delete habit & history",
                    color = orange,
                )
            }
        }
    }
}
