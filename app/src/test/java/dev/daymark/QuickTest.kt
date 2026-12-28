package dev.daymark

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.time.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class QuickTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val today = LocalDate.now().toEpochDay()
    private val walk = Habit(name = "Early walk", times = "00:00", start = today)
    private val book = Habit(name = "Read", start = today)

    @Test
    fun previewDoesNotChangeWhenTheReminderBecomesDue() {
        val later = walk.copy(times = "19:00")
        val data = History(listOf(later), emptyList(), today)
        Assert.assertTrue(data.checkInDeck(LocalTime.NOON, false).cards.isEmpty())
        val preview = data.checkInDeck(LocalTime.NOON, true)
        Assert.assertEquals(setOf(preview.cards.single().quickKey), preview.upcoming)
        val evening = data.checkInDeck(LocalTime.of(19, 0), true)
        Assert.assertTrue(evening.upcoming.isEmpty())
        Assert.assertEquals(preview.cards, evening.cards)
    }

    @Test
    fun oldReleaseDismissalDoesNotHideDueCards() {
        val a = ui.activity
        val prefs = a.preferences
        val dao = a.database().store()
        try {
            runBlocking { dao.save(walk) }
            prefs
                .edit()
                .putString("quickRelease", "previous")
                .putStringSet("quickShown", setOf("${walk.id}/$today/00:00"))
                .commit()
            ui.activityRule.scenario.recreate()
            ui.waitUntil(12000) {
                ui.onAllNodesWithText("Later").fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText("Later").performClick()
            ui.onNodeWithText("Check in").assertIsDisplayed()
            runBlocking { dao.remove(walk) }
            ui.onNodeWithText("Check in").performClick()
            ui.waitUntil(12000) {
                ui.onAllNodesWithText("No pending check-ins today")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
        } finally {
            runBlocking { dao.remove(walk) }
            prefs.edit().remove("quickRelease").remove("quickShown").commit()
        }
    }

    @Test
    fun filtersAndOrdersDueSlots() {
        val habit = walk.copy(times = "08:00,10:00,12:00")
        val data =
            History(listOf(book, habit), listOf(Mark(habit.id, today, "08:00", "Done")), today)
        Assert.assertEquals(listOf("10:00", ""), data.pending(LocalTime.of(10, 0)).map { it.slot })
        Assert.assertFalse(data.skippable(data.pending(LocalTime.NOON).first()))
        Assert.assertTrue(
            History(listOf(book.skipDay(today)), emptyList(), today)
                .pending(LocalTime.NOON)
                .isEmpty()
        )
    }

    @Test
    fun restorePartialAndRejectStaleChanges() {
        val a = ui.activity
        val dao = a.database().store()
        val water = book.copy(target = 8)
        val partial = Mark(water.id, today, "", "Partial", 3)
        runBlocking {
            try {
                dao.save(water)
                dao.save(partial)
                val task = a.deck().cards.first { it.h == water }
                Assert.assertNull(a.recordQuick(task, "Skip"))
                val edit = a.recordQuick(task, "Done")!!
                Assert.assertNull(a.recordQuick(task, "Missed"))
                Assert.assertTrue(a.undoQuick(edit))
                Assert.assertEquals(partial, a.history().progress(water, today, ""))
                val missed = a.recordQuick(task, "Missed")!!
                dao.save(task.mark("Done"))
                Assert.assertFalse(a.undoQuick(missed))
            } finally {
                dao.clear(water.id)
                dao.remove(water)
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun browseWithoutWritingThenActAndUndoOnMiddleCard() {
        val a = ui.activity
        val dao = a.database().store()
        val water = Habit(name = "Water", times = "00:00", rank = 1, start = today)
        val items = listOf(walk, water, book)
        fun expect(label: String) {
            ui.mainClock.advanceTimeBy(1000)
            ui.waitUntil(12000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            ui.waitForIdle()
        }
        try {
            runBlocking { items.forEach { dao.save(it) } }
            a.preferences.edit().remove("quickShown").commit()
            ui.activityRule.scenario.recreate()
            expect("1 of 3")
            val carousel = ui.onNodeWithTag("Check-in cards")
            carousel.performTouchInput { swipeLeft(startX = width * .8f, endX = width * .2f) }
            expect("2 of 3")
            carousel.performTouchInput { swipeRight(startX = width * .2f, endX = width * .8f) }
            expect("1 of 3")
            carousel.performTouchInput {
                click(androidx.compose.ui.geometry.Offset(width - 12f, centerY))
            }
            expect("2 of 3")
            ui.onNodeWithContentDescription("Next check-in").performClick()
            expect("3 of 3")
            ui.onNodeWithText("View all").performClick()
            expect("All check-ins")
            ui.onNodeWithText("Water")
                .assertHasClickAction()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.mainClock.advanceTimeBy(500)
            ui.onNodeWithText("All check-ins").assertDoesNotExist()
            ui.onNodeWithText("Water").assertIsDisplayed()
            expect("2 of 3")
            Assert.assertTrue(
                runBlocking { a.history().marks.none { m -> items.any { it.id == m.habit } } }
            )
            ui.onNodeWithText("Mark done").performClick()
            expect("Undo · Water")
            Assert.assertEquals(
                "Done",
                runBlocking { a.history().progress(water, today, "00:00")?.status },
            )
            ui.onNodeWithText("Undo · Water").performScrollTo().performClick()
            expect("2 of 3")
            ui.waitUntil(5000) { ui.onNodeWithText("Water").isDisplayed() }
            ui.onNodeWithText("Water").assertIsDisplayed()
            Assert.assertNull(runBlocking { a.history().progress(water, today, "00:00") })
        } finally {
            runBlocking {
                items.forEach {
                    dao.clear(it.id)
                    dao.remove(it)
                }
            }
        }
    }

    @Test
    fun unlockActUndoDismissAndDisable() {
        val a = ui.activity
        val prefs = a.preferences
        val dao = a.database().store()
        fun waitText(label: String) {
            ui.waitUntil(12000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            ui.mainClock.advanceTimeBy(550)
        }
        fun click(label: String) {
            ui.waitUntil(12000) {
                ui.onAllNodes(hasText(label) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText(label).performScrollTo().performClick()
        }
        try {
            runBlocking {
                dao.save(walk)
                dao.save(book)
            }
            prefs.edit().putBoolean("lock", true).remove("quickShown").commit()
            ui.activityRule.scenario.recreate()
            ui.onNodeWithText("Unlock Daymark").assertExists()
            ui.onNodeWithText("Mark done").assertDoesNotExist()
            ui.runOnIdle { ui.activity.session.authenticated.value = true }
            waitText("1 of 2")
            click("Mark done")
            waitText("Undo · Early walk")
            Assert.assertEquals(
                "Done",
                runBlocking { a.history().progress(walk, today, "00:00")?.status },
            )
            click("Undo · Early walk")
            waitText("1 of 2")
            click("Skip day")
            waitText("Undo · Early walk")
            Assert.assertTrue(
                runBlocking { a.history().habits.any { it.id == walk.id && it.skipped(today) } }
            )
            click("Mark missed")
            waitText("Check-ins saved")
            click("Undo · Read")
            waitText("1 of 1")
            click("Later")
            waitText("Check in")
            prefs.edit().remove("lock").commit()
            ui.activityRule.scenario.recreate()
            waitText("Check in")
            ui.onNodeWithText("Later").assertDoesNotExist()
            click("Check in")
            waitText("1 of 1")
            click("Mark done")
            waitText("Check-ins saved")
            ui.mainClock.advanceTimeBy(5000)
            ui.onNodeWithContentDescription("Today").assertIsSelected()
            runBlocking { dao.save(walk) }
            prefs.edit().putBoolean("quick", false).remove("quickShown").commit()
            ui.activityRule.scenario.recreate()
            waitText("Schedule")
            ui.onNodeWithText("Check in").assertDoesNotExist()
            ui.onNodeWithText("Later").assertDoesNotExist()
        } finally {
            prefs.edit().remove("lock").remove("quick").remove("quickShown").commit()
            runBlocking {
                for (h in listOf(walk, book)) {
                    dao.clear(h.id)
                    dao.remove(h)
                }
            }
        }
    }
}
