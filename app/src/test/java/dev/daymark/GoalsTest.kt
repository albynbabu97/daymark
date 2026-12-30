package dev.daymark

import org.junit.*
import org.junit.Assert.*

class GoalsTest {
    val mon = java.time.LocalDate.parse("2026-01-05").toEpochDay()
    val h = Habit(name = "Walk", start = mon)

    fun done(i: Int) = Mark(h.id, mon + i, "", "Done")

    @Test
    fun holidaySkipsAllSlotsAndSchedulesNextDay() {
        val daily = h.copy(times = "08:00,20:00")
        val holiday = daily.skipDay(mon)
        val data = History(listOf(holiday), emptyList(), mon)
        assertTrue(data.tasks(mon).isEmpty())
        val now = mon.date().atStartOfDay(java.time.ZoneOffset.UTC)
        assertEquals(listOf(mon + 1, mon + 1), data.upcoming(now).map { it.first.day }.toList())
        assertEquals(daily, holiday.undoSkip(mon))
        val resumed = h.skipDay(mon + 1).skipDay(mon + 6).togglePause(mon + 3).togglePause(mon + 4)
        assertFalse(resumed.due(mon + 6))
        assertTrue(resumed.due(mon + 4))
        val record = History(listOf(resumed), listOf(done(0), done(2)), mon + 2)
        assertEquals(2, record.streak(resumed).first)
        assertEquals(100, (mon..mon + 2).flatMap { record.tasks(it) }.percent())
    }

    @Test
    fun anyThreeDays() {
        val goal = h.copy(weekly = 3)
        val data = History(listOf(goal), listOf(done(1), done(3), done(5)), mon + 7)
        assertEquals(3, data.streak(goal).first)
        assertTrue(data.tasks(mon + 6).isEmpty())
        assertEquals("Open", data.tasks(mon + 7).single().state)
        val short = History(listOf(goal), listOf(done(1)), mon + 7)
        assertEquals(2, (mon..mon + 6).flatMap { short.tasks(it) }.count { it.state == "Missed" })
    }

    @Test
    fun freezesDoNotAwardDays() {
        val data =
            History(listOf(h), listOf(done(0), done(1).copy(status = "Frozen"), done(2)), mon + 2)
        assertEquals(2, data.streak(h).first)
        assertEquals(0, data.tasks(mon + 1).percent())
    }

    @Test
    fun pauseKeepsHistory() {
        val paused = h.togglePause(mon + 1).togglePause(mon + 4)
        assertTrue(paused.due(mon))
        assertFalse(paused.due(mon + 2))
        assertTrue(paused.due(mon + 4))
        assertEquals(
            2,
            History(listOf(paused), listOf(done(0), done(4)), mon + 4).streak(paused).first,
        )
    }

    @Test
    fun countsAndRefills() {
        val water = h.copy(target = 8, stock = 4, kind = "Supplement")
        val data =
            History(
                listOf(water),
                listOf(done(0), done(1).copy(status = "Partial", amount = 3)),
                mon + 1,
            )
        val t = data.tasks(mon + 1).single()
        assertEquals("Open", t.state)
        assertEquals(3, t.amount)
        assertEquals(8, t.mark("Done").amount)
        assertEquals(3, data.remaining(water))
        assertNotNull(data.warning(water))
    }

    @Test
    fun stableUpdatesOnly() {
        assertTrue(newer("v2.10.0", "2.9.9"))
        assertFalse(newer("v2.2.0", "2.2.0"))
        assertFalse(newer("v2.1.0", "2.2.0"))
        assertFalse(newer("v3.0.0-debug", "2.2.0"))
        assertFalse(newer("v2/evil", "2.2.0"))
    }

    @Test
    fun yearCountsExcludeSkippedAndFutureDays() {
        val first = java.time.LocalDate.of(2024, 1, 1).toEpochDay()
        val habit = h.copy(start = first, times = "08:00,18:00").skipDay(first + 1)
        val marks =
            listOf(
                Mark(h.id, first, "08:00", "Done"),
                Mark(h.id, first, "18:00", "Done"),
                Mark(h.id, first + 2, "08:00", "Frozen"),
            )
        val year = History(listOf(habit), marks, first + 365)
        assertEquals(YearTotals(2, 730, 725, 1, 2, 1, 365), year.totals(first, first + 500))
        assertEquals(YearTotals(0, 0, 0, 0, 0, 0, 0), year.totals(first - 365, first - 1))
    }
}
