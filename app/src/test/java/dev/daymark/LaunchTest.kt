package dev.daymark

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LaunchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun createAndComplete() {
        with(compose) {
            onNodeWithText("Consistency").assertExists()
            onNodeWithContentDescription("Add habit").performClick()
            onNodeWithText("Name").performTextInput("Morning walk")
            onNodeWithText("Save habit").performScrollTo().performClick()
            waitUntil(10000) {
                onAllNodesWithText("Morning walk").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(isToggleable()).performScrollTo().performClick()
            waitUntil(10000) {
                onAllNodesWithText("100% complete").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithContentDescription("Streaks").performClick()
            onNodeWithText("Morning walk").assertExists()
        }
    }
}
