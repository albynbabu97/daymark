package dev.daymark

import android.content.Context
import androidx.room.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity
data class Habit(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: String = "Habit",
    val note: String = "",
    val start: Long = LocalDate.now().toEpochDay(),
    val end: Long? = null,
    val rule: String = "Days",
    val interval: Int = 1,
    val weekdays: String = "1234567",
    val times: String = "",
    val archived: Boolean = false,
    val stopped: Long? = null,
) {
    fun due(day: Long): Boolean {
        if ((archived && day >= (stopped ?: start)) || day < start || (end != null && day > end))
            return false
        val date = LocalDate.ofEpochDay(day)
        val anchor = LocalDate.ofEpochDay(start)
        return when (rule) {
            "Weeks" ->
                (day - start + anchor.dayOfWeek.value - 1) / 7 % interval == 0L &&
                    date.dayOfWeek.value.toString() in weekdays
            "Months" ->
                ChronoUnit.MONTHS.between(anchor.withDayOfMonth(1), date.withDayOfMonth(1)) %
                    interval == 0L &&
                    date.dayOfMonth == minOf(anchor.dayOfMonth, date.lengthOfMonth())
            "Once" -> day == start
            else -> (day - start) % interval == 0L
        }
    }

    fun slots() = times.split(",")
}

@Entity(primaryKeys = ["habit", "day", "slot"])
data class Mark(val habit: String, val day: Long, val slot: String, val status: String)

data class Task(val h: Habit, val day: Long, val slot: String, val state: String) {
    fun mark(status: String) = Mark(h.id, day, slot, status)
}

class History(val habits: List<Habit>, val marks: List<Mark>, val today: Long) {
    private val index = marks.associateBy { Triple(it.habit, it.day, it.slot) }

    fun tasks(day: Long, list: List<Habit> = habits) =
        list
            .filter { it.due(day) }
            .flatMap { h ->
                h.slots().map { slot ->
                    Task(
                        h,
                        day,
                        slot,
                        index[Triple(h.id, day, slot)]?.status
                            ?: if (day < today) "Missed" else "Open",
                    )
                }
            }
            .sortedBy { it.slot }

    fun streak(h: Habit): Pair<Int, Int> {
        var run = 0
        var best = 0
        for (day in h.start..minOf(today, h.end ?: today)) {
            val tasks = tasks(day, listOf(h))
            if (tasks.isEmpty()) continue
            if (tasks.all { it.state == "Done" }) run++
            else if (day < today || tasks.any { it.state == "Missed" }) run = 0
            best = maxOf(run, best)
        }
        return run to best
    }
}

fun List<Task>.percent() = 100 * count { it.state == "Done" } / size.coerceAtLeast(1)

@Entity
data class Counter(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val since: Long,
    val best: Long = 0,
)

@Dao
interface Store {
    @Query("SELECT * FROM Habit") fun habits(): Flow<List<Habit>>

    @Query("SELECT * FROM Mark") fun marks(): Flow<List<Mark>>

    @Query("SELECT * FROM Counter") fun counters(): Flow<List<Counter>>

    @Upsert suspend fun save(h: Habit)

    @Upsert suspend fun save(m: Mark)

    @Upsert suspend fun save(c: Counter)

    @Delete suspend fun remove(m: Mark)

    @Delete suspend fun remove(c: Counter)

    @Query("DELETE FROM Mark WHERE habit=:id") suspend fun clear(id: String)

    @Delete suspend fun remove(h: Habit)

    @Query("DELETE FROM Mark") suspend fun clearMarks()

    @Query("DELETE FROM Habit") suspend fun clearHabits()

    @Query("DELETE FROM Counter") suspend fun clearCounters()
}

@Database(entities = [Habit::class, Mark::class, Counter::class], version = 1, exportSchema = false)
abstract class DayDb : RoomDatabase() {
    abstract fun store(): Store
}

private var instance: DayDb? = null

@Synchronized
fun Context.database() =
    instance
        ?: Room.databaseBuilder(applicationContext, DayDb::class.java, "daymark.db").build().also {
            instance = it
        }
