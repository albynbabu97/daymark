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
            onNodeWithContentDescription("Streaks").performClick()
            onNodeWithText("Morning walk").assertExists()
            onNodeWithContentDescription("Streaks").assertIsSelected()
            onNodeWithContentDescription("Share streak for Morning walk")
                .performScrollTo()
                .performClick()
            onNodeWithText("Share image").assertExists()
        }
    }
}
