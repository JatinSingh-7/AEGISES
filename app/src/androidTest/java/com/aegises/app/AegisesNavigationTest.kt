package com.aegises.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AegisesNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigationSwitchesBetweenAllFiveTabs() {
        composeRule.onNodeWithText("AEGISES").assertIsDisplayed()

        composeRule.onNodeWithText("Messages").performClick()
        composeRule.onNodeWithText("Manual scanners").assertIsDisplayed()

        composeRule.onNodeWithText("Apps").performClick()
        composeRule.onNodeWithText("Scan APK").assertIsDisplayed()

        composeRule.onNodeWithText("History").performClick()
        composeRule.onNodeWithText("Weekly report").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Appearance & language").assertIsDisplayed()

        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Check something now").assertIsDisplayed()
    }

    @Test
    fun debugSmsLabOpensFromSettingsAndRunsSimulatedSample() {
        if (!BuildConfig.DEBUG) return

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("SMS Lab (Debug simulator)").performClick()

        composeRule.onNodeWithText("SMS Lab").assertIsDisplayed()
        composeRule.onNodeWithText("Debug SMS Simulator").assertIsDisplayed()

        // Tap Send on the first visible sample and verify a Simulated result is saved
        composeRule.onAllNodesWithText("Send").onFirst().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("1 simulated saved").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("PASS").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Clear simulated data").performClick()
    }
}
