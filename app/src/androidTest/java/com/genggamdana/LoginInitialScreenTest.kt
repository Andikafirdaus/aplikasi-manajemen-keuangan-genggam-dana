package com.genggamdana

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test

class LoginInitialScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appStartsOnLoginWithoutNavigationBar() {
        composeRule.onNodeWithTag("login_title").assertIsDisplayed()
        composeRule.onNodeWithTag("login_google_button").assertIsDisplayed()
        // assertDoesNotExist() is a member of SemanticsNodeInteraction, so it
        // needs no separate extension import.
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
    }
}
