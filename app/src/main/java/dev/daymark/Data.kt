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
    val target: Int? = null,
    val unit: String? = null,
    val weekly: Int? = null,
    val paused: String? = null,
    val rank: Int? = null,
    val routine: String? = null,
    val symbolOverride: String? = null,
    val stock: Int? = null,
    val baseline: Int? = null,
    val low: Int? = null,
    val expiry: Long? = null,
    val instructions: String? = null,
    val steps: String? = null,
    val persistent: Boolean? = null,
) {
    fun pausedOn(day: Long) =
        paused != null &&
            paused.orEmpty().split(",").any { range ->
                val from = range.substringBefore(":").toLongOrNull()
                from != null &&
                    day >= from &&
                    day <= (range.substringAfter(":", "").toLongOrNull() ?: Long.MAX_VALUE)
            }

    val goal
        get() = target ?: 1

    fun due(day: Long): Boolean {
        if (pausedOn(day)) return false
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
data class Mark(
    val habit: String,
    val day: Long,
    val slot: String,
    val status: String,
    val amount: Int? = null,
    val logged: Long? = null,
)

data class Task(
    val h: Habit,
    val day: Long,
    val slot: String,
    val state: String,
    val amount: Int = 0,
) {
    fun mark(status: String) =
        Mark(
            h.id,
            day,
            slot,
            status,
            if (status == "Done") h.goal else null,
            if (status == "Done" && day == LocalDate.now().toEpochDay()) System.currentTimeMillis()
            else null,
        )
}

class History(val habits: List<Habit>, val marks: List<Mark>, val today: Long) {
    private val index = marks.associateBy { Triple(it.habit, it.day, it.slot) }

    fun weekCount(h: Habit, day: Long): Int {
        val start = day - day.date().dayOfWeek.value + 1
        return (start..start + 6).count { d ->
            h.due(d) && h.slots().all { index[Triple(h.id, d, it)]?.status == "Done" }
        }
    }

    fun remaining(h: Habit): Int? =
        h.stock?.let { (it + (h.baseline ?: 0) - consumed(h)).coerceAtLeast(0) }

    fun consumed(h: Habit) = marks.count { it.habit == h.id && it.status == "Done" }

    fun progress(h: Habit, day: Long, slot: String) = index[Triple(h.id, day, slot)]

    private fun flexState(h: Habit, day: Long): String? {
        val goal = h.weekly ?: return null
        val left = goal - weekCount(h, day)
        if (left <= 0) return "Rest"
        val end = day + 7 - day.date().dayOfWeek.value
        val later =
            (day + 1..end).count { d ->
                h.due(d) && progress(h, d, h.slots().first())?.status != "Done"
            }
        return if (day < today && left <= later) "Rest" else null
    }

    fun tasks(day: Long, list: List<Habit> = habits) =
        list
            .filter { it.due(day) }
            .flatMap { h ->
                h.slots().map { slot ->
                    val mark = progress(h, day, slot)
                    val status =
                        mark?.status?.takeUnless { it == "Partial" }
                            ?: flexState(h, day)
                            ?: if (day < today) "Missed" else "Open"
                    Task(h, day, slot, status, if (status == "Done") h.goal else mark?.amount ?: 0)
                }
            }
            .filter { it.state != "Rest" }
            .sortedWith(compareBy<Task> { it.h.rank ?: 0 }.thenBy { it.slot })

    fun streak(h: Habit): Pair<Int, Int> {
        var run = 0
        var best = 0
        for (day in h.start..minOf(today, h.end ?: today)) {
            val tasks = tasks(day, listOf(h))
            if (tasks.isEmpty()) continue
            if (tasks.all { it.state == "Done" }) run++
            else if (
                tasks.none { it.state == "Frozen" } &&
                    (day < today || tasks.any { it.state == "Missed" })
            )
                run = 0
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

@Database(entities = [Habit::class, Mark::class, Counter::class], version = 2, exportSchema = false)
abstract class DayDb : RoomDatabase() {
    abstract fun store(): Store
}

internal val upgrade =
    object : androidx.room.migration.Migration(1, 2) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE Habit ADD COLUMN `target` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `unit` TEXT")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `weekly` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `paused` TEXT")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `rank` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `routine` TEXT")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `symbolOverride` TEXT")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `stock` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `baseline` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `low` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `expiry` INTEGER")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `instructions` TEXT")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `steps` TEXT")
            db.execSQL("ALTER TABLE Habit ADD COLUMN `persistent` INTEGER")
            db.execSQL("ALTER TABLE Mark ADD COLUMN `amount` INTEGER")
            db.execSQL("ALTER TABLE Mark ADD COLUMN `logged` INTEGER")
        }
    }
private var instance: DayDb? = null

@Synchronized
fun Context.database() =
    instance
        ?: Room.databaseBuilder(applicationContext, DayDb::class.java, "daymark.db")
            .addMigrations(upgrade)
            .build()
            .also { instance = it }
