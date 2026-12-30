package com.genggamdana

import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.navigation.MainDestination
import com.genggamdana.ui.theme.GenggamDanaTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class NavigationFoundationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        composeRule.setContent {
            context = LocalContext.current
            // The authenticated shell is rendered directly here; the login
            // gate that guards it is covered by the login screen tests.
            GenggamDanaTheme {
                GenggamDanaApp(isAuthenticated = true)
            }
        }
    }

    @Test
    fun selectingTabsUpdatesSelectionAndScreenTitle() {
        composeRule.onNodeWithTag("nav_Home").assertIsSelected()

        MainDestination.entries.forEach { destination ->
            composeRule.onNodeWithTag("nav_" + destination.name)
                .performClick()
                .assertIsSelected()
            if (destination == MainDestination.Home) {
                composeRule.onNodeWithTag("dashboard_name").assertTextEquals("Halo!")
                return@forEach
            }
            composeRule.onNodeWithTag("screen_title")
                .assertTextEquals(context.getString(destination.labelRes))
        }
    }
}
