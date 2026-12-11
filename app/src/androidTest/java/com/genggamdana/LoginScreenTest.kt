package com.genggamdana

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.genggamdana.ui.screens.login.LoginScreen
import com.genggamdana.ui.theme.GenggamDanaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LoginScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var googleSignInClicks = 0

    @Test
    fun loginShowsTitleSubtitleAndGoogleButton() {
        composeRule.setContent {
            GenggamDanaTheme {
                LoginScreen(onGoogleSignIn = { googleSignInClicks++ })
            }
        }

        composeRule.onNodeWithTag("login_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("login_title")
            .assertIsDisplayed()
            .assertTextEquals("Genggam Dana")
        composeRule.onNodeWithText("Kelola keuanganmu dengan lebih mudah.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("login_google_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextEquals("Masuk dengan Google")
    }

    @Test
    fun googleButtonInvokesCallback() {
        composeRule.setContent {
            GenggamDanaTheme {
                LoginScreen(onGoogleSignIn = { googleSignInClicks++ })
            }
        }

        composeRule.onNodeWithTag("login_google_button").performClick()

        composeRule.runOnIdle {
            assertEquals(1, googleSignInClicks)
        }
    }

    @Test
    fun loginShowsLoadingStateWhenRequested() {
        composeRule.setContent {
            GenggamDanaTheme {
                LoginScreen(
                    onGoogleSignIn = { googleSignInClicks++ },
                    isLoading = true
                )
            }
        }

        composeRule.onNodeWithTag("login_google_button")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assertTextEquals("Masuk dengan Google")

        composeRule.runOnIdle {
            assertEquals(0, googleSignInClicks)
        }
    }
}
