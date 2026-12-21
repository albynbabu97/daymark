package dev.daymark

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    val start = LocalDate.parse("2024-01-31").toEpochDay()
    val h = Habit(name = "SPF", start = start)

    @Test
    fun leapMonth() {
        val monthly = h.copy(rule = "Months")
        assertTrue(monthly.due(start + 29))
        assertFalse(monthly.due(start + 30))
        assertTrue(monthly.due(start + 60))
    }

    @Test
    fun weekly() {
        val w = h.copy(rule = "Weeks", interval = 2, weekdays = "15")
        assertFalse(w.due(start - 2))
        assertTrue(w.due(start + 2))
        assertFalse(w.due(start + 5))
        assertTrue(w.due(start + 12))
    }

    @Test
    fun bounds() {
        val d = h.copy(interval = 3, end = start + 3)
        assertFalse(d.due(start + 1))
        assertTrue(d.due(start + 3))
        assertFalse(d.due(start + 6))
        assertFalse(h.copy(rule = "Once").due(start + 1))
    }

    @Test
    fun missedAndPending() {
        val routine = h.copy(times = "08:00,20:00")
        val marks = routine.slots().map { Mark(h.id, start, it, "Done") }
        val history = History(listOf(routine), marks, start + 1)
        assertEquals(1 to 1, history.streak(routine))
        val later = History(listOf(routine), marks, start + 2)
        assertEquals(0 to 1, later.streak(routine))
        assertEquals(2, later.tasks(start + 1).count { it.state == "Missed" })
        assertEquals(50, (later.tasks(start) + later.tasks(start + 1)).percent())
    }
}
