package com.genggamdana

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import com.genggamdana.ui.auth.AuthRoot
import com.genggamdana.ui.auth.AuthUiState
import com.genggamdana.ui.theme.GenggamDanaTheme
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test

class LoginInitialScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appStartsOnLoginWithoutNavigationBar() {
        // Deterministic signed-out state; never read a real Google/Firebase session in tests.
        composeRule.setContent {
            GenggamDanaTheme {
                AuthRoot(AuthUiState.SignedOut(), onGoogleSignIn = {}, onSignOut = {},
                    onboardingRepository = FakeOnboardingRepository())
            }
        }
        composeRule.onNodeWithTag("login_title").assertIsDisplayed()
        composeRule.onNodeWithTag("login_google_button").assertIsDisplayed()
        // assertDoesNotExist() is a member of SemanticsNodeInteraction, so it
        // needs no separate extension import.
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
    }
}
