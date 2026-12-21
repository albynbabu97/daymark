package dev.daymark

import android.view.WindowManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LockTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun secureOnLaunch() {
        val prefs = ui.activity.preferences
        try {
            prefs.edit().putBoolean("lock", true).commit()
            for (light in listOf(false, true)) {
                prefs.edit().putBoolean("light", light).commit()
                ui.activityRule.scenario.recreate()
                ui.onNodeWithText("Unlock Daymark").assertIsDisplayed().assertHasClickAction()
                ui.onNodeWithText("Unlock Daymark").performClick()
                ui.onNodeWithText("Unlock Daymark").assertIsDisplayed()
                ui.onNodeWithText("Consistency").assertDoesNotExist()
                ui.onNodeWithContentDescription("Add habit").assertDoesNotExist()
                Assert.assertTrue(
                    ui.activity.window.attributes.flags and
                        WindowManager.LayoutParams.FLAG_SECURE != 0
                )
            }
        } finally {
            prefs.edit().remove("lock").remove("light").commit()
        }
    }
}
