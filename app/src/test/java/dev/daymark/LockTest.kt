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
    fun biometricGateAllowsScreenshots() {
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
                        WindowManager.LayoutParams.FLAG_SECURE == 0
                )
            }
        } finally {
            prefs.edit().remove("lock").remove("light").commit()
        }
    }

    @Test
    fun timedLockCountsFromFirstDepartureEvenAcrossScreenOff() {
        val prefs = ui.activity.preferences
        val session = ui.activity.session
        try {
            ui.runOnIdle {
                prefs
                    .edit()
                    .putBoolean("lock", true)
                    .putString("autoLock", AutoLock.MINUTE.name)
                    .commit()
                session.authenticated.value = true
                session.leaving()
                org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofSeconds(30)
                )
                ui.activity.sendBroadcast(
                    android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF)
                )
            }
            ui.waitForIdle()
            ui.runOnIdle {
                Assert.assertTrue(session.authenticated.value)
                session.returning()
                Assert.assertTrue(session.authenticated.value)
                session.leaving()
                org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofSeconds(50)
                )
                session.leaving()
                org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofSeconds(10)
                )
                session.returning()
                Assert.assertFalse(session.authenticated.value)
            }
        } finally {
            prefs.edit().remove("lock").remove("autoLock").commit()
        }
    }

    @Test
    fun confirmedBackDoesNotShowTheGateDuringExit() {
        val a = ui.activity
        val prefs = a.preferences
        try {
            ui.runOnIdle {
                prefs
                    .edit()
                    .putBoolean("lock", true)
                    .putString("autoLock", AutoLock.FIVE.name)
                    .commit()
                a.session.authenticated.value = true
            }
            ui.onNodeWithText("Consistency").assertExists()
            ui.runOnIdle { a.onBackPressedDispatcher.onBackPressed() }
            Assert.assertFalse(a.isFinishing)
            ui.runOnIdle {
                a.onBackPressedDispatcher.onBackPressed()
                Assert.assertTrue(a.session.authenticated.value)
            }
            ui.onNodeWithText("Unlock Daymark").assertDoesNotExist()
        } finally {
            prefs.edit().remove("lock").remove("autoLock").commit()
        }
    }

    @Test
    fun backgroundReturnHonorsEachDelay() {
        val a = ui.activity
        val prefs = a.preferences
        val scenario = ui.activityRule.scenario
        fun away(seconds: Long) {
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(seconds)
            )
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        try {
            for ((mode, seconds) in
                listOf(
                    AutoLock.MINUTE to 60L,
                    AutoLock.FIVE to 300L,
                    AutoLock.FIFTEEN to 900L,
                    AutoLock.IMMEDIATE to 0L,
                )) {
                ui.runOnIdle {
                    prefs.edit().putBoolean("lock", true).putString("autoLock", mode.name).commit()
                    a.session.authenticated.value = true
                }
                if (seconds > 0) {
                    away(seconds - 10)
                    ui.onNodeWithText("Consistency").assertExists()
                    ui.onNodeWithText("Unlock Daymark").assertDoesNotExist()
                }
                away(seconds)
                Assert.assertFalse("Session still authenticated after $mode", a.session.authenticated.value)
                ui.waitUntil(5000) {
                    ui.onAllNodesWithText("Unlock Daymark").fetchSemanticsNodes().isNotEmpty()
                }
                ui.onNodeWithText("Unlock Daymark").assertExists()
                ui.onNodeWithText("Consistency").assertDoesNotExist()
            }
        } finally {
            prefs.edit().remove("lock").remove("autoLock").commit()
        }
    }

    @Test
    fun expiryBoundaries() {
        Assert.assertTrue(AutoLock.IMMEDIATE.expired(0))
        for ((mode, minutes) in
            listOf(AutoLock.MINUTE to 1, AutoLock.FIVE to 5, AutoLock.FIFTEEN to 15)) {
            Assert.assertFalse(mode.expired(minutes * 60000L - 1))
            Assert.assertTrue(mode.expired(minutes * 60000L))
        }
        Assert.assertFalse(AutoLock.DEVICE.expired(Long.MAX_VALUE))
    }

    @Test
    fun lockChoiceSurvivesNavigationAndScreenOff() {
        val prefs = ui.activity.preferences
        try {
            // Simulate enabling protection during an authenticated session.
            ui.runOnIdle { ui.activity.session.authenticated.value = true }
            prefs.edit().putBoolean("lock", true).commit()
            ui.onNodeWithContentDescription("Settings").performClick()
            ui.onNodeWithText("1 minute").performScrollTo().performClick()
            ui.waitForIdle()
            Assert.assertEquals(AutoLock.MINUTE, ui.activity.autoLock)
            ui.onNodeWithContentDescription("Today").performClick()
            ui.onNodeWithContentDescription("Settings").performClick()
            ui.onNodeWithText("1 minute").assertIsSelected()
            ui.onNodeWithText("When device locks").performScrollTo().performClick()
            ui.waitForIdle()
            Assert.assertEquals(AutoLock.DEVICE, ui.activity.autoLock)
            ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            ui.onNodeWithText("Privacy").assertExists()
            ui.activityRule.scenario.recreate()
            ui.onNodeWithText("Unlock Daymark").assertDoesNotExist()
            ui.onNodeWithText("Consistency").assertExists()
            ui.runOnIdle {
                ui.activity.sendBroadcast(
                    android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF)
                )
            }
            ui.onNodeWithText("Unlock Daymark").assertExists()
        } finally {
            prefs.edit().remove("lock").remove("autoLock").commit()
        }
    }
}
