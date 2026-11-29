package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun app_name_matches_proton() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("PROTON 2.0", context.getString(R.string.app_name))
    }

    @Test
    fun dashboard_and_assistant_cuj_works_end_to_end() {
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.onNodeWithTag("neural_core_sphere").assertIsDisplayed()

        // Tap Neural Core to navigate to Assistant screen
        composeRule.onNodeWithTag("neural_core_sphere").performClick()
        composeRule.mainClock.advanceTimeBy(500L)

        // Verify input & send Kannada/Uttara Kannada message
        composeRule.onNodeWithTag("chat_input_field").performTextInput("ಎಂಥಾ ಮಾರಾಯ್ರೆ")
        composeRule.onNodeWithTag("send_chat_button").performClick()

        // Wait for async Room DB insert + StateFlow recomposition
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("ಎಂಥಾ ಮಾರಾಯ್ರೆ")
            ).fetchSemanticsNodes().isNotEmpty()
        }

        // Verify user message is displayed and screen remains responsive
        composeRule.onNodeWithText("ಎಂಥಾ ಮಾರಾಯ್ರೆ").assertIsDisplayed()
    }
}
