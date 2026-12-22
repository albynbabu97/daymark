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
    fun selectedTabKeepsAccessibleNameWithoutVisibleLabel() {
        with(compose) {
            val tabs = listOf("Today", "Habits", "Streaks", "Calendar", "Insights", "Settings")
            for (active in listOf("Settings", "Streaks", "Today")) {
                onNodeWithContentDescription(active).performClick()
                waitForIdle()
                for (name in tabs) {
                    val tab = onNodeWithContentDescription(name).assertIsDisplayed()
                    if (active == name) tab.assertIsSelected().assert(hasText(name).not())
                    else tab.assertIsNotSelected().assert(hasText(name))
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
