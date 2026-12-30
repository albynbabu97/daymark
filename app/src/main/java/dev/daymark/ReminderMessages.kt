package dev.daymark

import android.content.Context

internal data class ReminderCopy(val title: String, val text: String)

internal fun reminderCopy(
    tasks: List<Task>,
    nickname: String,
    template: String,
    privateMode: Boolean,
    kind: String,
): ReminderCopy {
    if (privateMode) return ReminderCopy("Daymark", "A little check-in is waiting ✨")
    val first = tasks.first()
    val name = nickname.trim()
    val who = if (name.isEmpty()) "" else ", $name"
    val items =
        when (tasks.size) {
            1 -> first.h.name
            2 -> tasks.joinToString(" and ") { it.h.name }
            else ->
                tasks.dropLast(1).joinToString(", ") { it.h.name } + ", and " + tasks.last().h.name
        }
    val greeting =
        when {
            kind == "later" -> "Back as promised$who ⏰"
            kind == "repeat" -> "A gentle nudge$who 👋"
            tasks.size == 2 -> "Hey$who! A double act ✌️"
            tasks.size > 2 -> "Hey$who! ${tasks.size} little wins await ✨"
            else ->
                listOf("Hi$who! 👋", "Ready$who? 🌟", "Hey$who! Your moment ✨")[
                    Math.floorMod(first.day + first.slot.hashCode(), 3L).toInt()]
        }
    val line =
        if (template.isBlank()) "Time for $items!"
        else {
            val expanded =
                Regex("\\{(name|habits|time)\\}").replace(template) { match ->
                    when (match.groupValues[1]) {
                        "name" -> name.ifBlank { "there" }
                        "habits" -> items
                        else -> first.slot
                    }
                }
            if ("{habits}" in template) expanded else "$expanded · $items"
        }
    val details = if (tasks.size == 1) first.h.note.trim() else "Tap to check in separately."
    val title =
        if (template.isNotBlank() && kind == "ring") "Daymark · ${first.slot} ✨" else greeting
    return ReminderCopy(title, listOf(line, details).filter { it.isNotBlank() }.joinToString("  "))
}

internal val Context.hideReminderDetails
    get() = locked && !preferences.getBoolean("showReminderDetails", false)

internal fun Context.copyFor(tasks: List<Task>, kind: String) =
    reminderCopy(
        tasks,
        preferences.getString("nickname", "").orEmpty(),
        preferences.getString("reminderTemplate", "").orEmpty(),
        hideReminderDetails,
        kind,
    )
