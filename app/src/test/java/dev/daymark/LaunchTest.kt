package dev.daymark

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LaunchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun backReturnsHomeBeforeConfirmingExit() {
        with(compose) {
            val a = activity
            onNodeWithContentDescription("Settings").performClick()
            runOnIdle { a.onBackPressedDispatcher.onBackPressed() }
            onNodeWithContentDescription("Today").assertIsSelected()
            runOnIdle { a.onBackPressedDispatcher.onBackPressed() }
            Assert.assertFalse(a.isFinishing)
            runOnIdle { a.onBackPressedDispatcher.onBackPressed() }
            Assert.assertTrue(a.isFinishing)
        }
    }

    @Test
    fun keyboardLeavesNoExtraNavigationSpacer() {
        with(compose) {
            onNodeWithContentDescription("Settings").performClick()
            onNodeWithText("Greeting name").performScrollTo().performClick()
            val root = activity.window.decorView
            val keyboard = 800
            runOnIdle {
                val ime = android.view.WindowInsets.Type.ime()
                root.dispatchApplyWindowInsets(
                    android.view.WindowInsets.Builder()
                        .setInsets(ime, android.graphics.Insets.of(0, 0, 0, keyboard))
                        .setVisible(ime, true)
                        .build()
                )
            }
            waitForIdle()
            val tab = onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInWindow
            Assert.assertEquals((root.height - keyboard).toFloat(), tab.bottom, 2f)
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-mdpi")
    fun tabsStayCenteredWhileScrolling() {
        with(compose) {
            val tabs = listOf("Today", "Habits", "Streaks", "Calendar", "Insights", "Settings")
            fun bounds() =
                tabs.map { onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
            val before = bounds()
            val width = onRoot().fetchSemanticsNode().boundsInRoot.width
            for ((left, right) in before.zip(before.reversed())) {
                Assert.assertEquals(width, left.center.x + right.center.x, 1f)
                Assert.assertEquals(before.first().center.y, left.center.y, 1f)
            }
            onNodeWithText("Consistency").performScrollTo().assertIsDisplayed()
            Assert.assertEquals(before, bounds())
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-mdpi")
    fun allTabsKeepLabelsWhenSelected() {
        with(compose) {
            val tabs = listOf("Today", "Habits", "Streaks", "Calendar", "Insights", "Settings")
            for (active in listOf("Settings", "Streaks", "Today")) {
                onNodeWithContentDescription(active).performClick()
                waitForIdle()
                for (name in tabs) {
                    val tab = onNodeWithContentDescription(name).assertIsDisplayed()
                    tab.assert(hasText(name))
                    if (active == name) tab.assertIsSelected() else tab.assertIsNotSelected()
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-mdpi")
    fun smallScreenSheet() {
        with(compose) {
            onNodeWithContentDescription("Add habit").performClick()
            mainClock.advanceTimeBy(500)
            onNodeWithText("Start").performScrollTo().performClick()
            onNodeWithText("Apply").assertExists()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Save habit").assertIsDisplayed()
            onNodeWithContentDescription("Close").performClick()
            onNodeWithText("New habit").assertDoesNotExist()
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun weeklyEditorClearsStatusBarAndFitsAllWeekdays() {
        with(compose) {
            onNodeWithContentDescription("Add habit").performClick()
            mainClock.advanceTimeBy(500)
            runOnIdle {
                val bars = android.view.WindowInsets.Type.statusBars()
                val insets =
                    android.view.WindowInsets.Builder()
                        .setInsets(bars, android.graphics.Insets.of(0, 48, 0, 0))
                        .setVisible(bars, true)
                        .build()
                activity.window.decorView.dispatchApplyWindowInsets(insets)
            }
            waitForIdle()
            val close = onNodeWithContentDescription("Close").fetchSemanticsNode()
            Assert.assertTrue(close.boundsInRoot.top >= 48f)
            onNodeWithText("Weeks").performScrollTo().performClick()
            mainClock.advanceTimeBy(500)
            onNodeWithText("Mo").performScrollTo().assertIsDisplayed()
            onNodeWithText("Su").assertIsDisplayed().performClick().assertIsOff()
            onNodeWithText("Save habit").assertIsDisplayed()
        }
    }

    @Test
    fun selectStreakAndExploreRewards() {
        with(compose) {
            val today = java.time.LocalDate.now().toEpochDay()
            val dao = activity.database().store()
            val longest = Counter(name = "Practice", since = today - 23)
            val other = Counter(name = "Focus", since = today - 8)
            try {
                kotlinx.coroutines.runBlocking {
                    dao.save(longest)
                    dao.save(other)
                }
                onNodeWithContentDescription("Streaks").performClick()
                waitUntil(10000) {
                    onAllNodesWithText("23 / 30").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithContentDescription("Feature Focus").performScrollTo().performClick()
                onNodeWithText("8 / 14").assertIsDisplayed()
                onNodeWithContentDescription("Share streak for Focus").assertExists()
                onNodeWithText("21 days").performScrollTo().performClick()
                onNodeWithText("21-day milestone").assertExists()
                onNodeWithContentDescription("Share 21 days for Practice").assertExists()
                onNodeWithContentDescription("Close").performClick()
                onNodeWithContentDescription("Manage Focus").performScrollTo().performClick()
                onNodeWithText("Reset").assertExists()
                onNodeWithContentDescription("Close").performClick()
                onNodeWithText("New").performScrollTo().performClick()
                onNodeWithText("Manual streak").assertExists()
            } finally {
                kotlinx.coroutines.runBlocking {
                    dao.remove(longest)
                    dao.remove(other)
                }
            }
        }
    }

    @Test
    fun createAndComplete() {
        with(compose) {
            onNodeWithText("Consistency").assertExists()
            onNodeWithContentDescription("Add habit").performClick()
            onNodeWithText("Name").performTextInput("Morning walk")
            // Let the bottom sheet and keyboard settle before the physical tap.
            mainClock.advanceTimeBy(500)
            waitForIdle()
            onNodeWithText("Save habit").assertIsDisplayed().assertIsEnabled().performClick()
            waitForIdle()
            onNodeWithText("New habit").assertDoesNotExist()
            waitUntil(10000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
            onNode(isToggleable()).performScrollTo().performClick()
            waitUntil(10000) {
                onAllNodesWithText("100% complete").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Hide completed").performScrollTo().performClick()
            onNode(isToggleable()).assertDoesNotExist()
            onNodeWithText("Show completed").performClick()
            onNode(isToggleable()).assertIsOn()
            onNodeWithContentDescription("Streaks").performClick()
            onNodeWithContentDescription("Feature Morning walk").assertExists()
            onNodeWithContentDescription("Streaks").assertIsSelected()
            onNodeWithContentDescription("Share streak for Morning walk")
                .performScrollTo()
                .performClick()
            onNodeWithText("Share image").assertExists()
        }
    }
}
