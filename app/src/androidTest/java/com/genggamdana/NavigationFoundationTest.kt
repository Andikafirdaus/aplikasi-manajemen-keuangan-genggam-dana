package com.genggamdana

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.genggamdana.ui.navigation.MainDestination
import org.junit.Rule
import org.junit.Test

class NavigationFoundationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun selectingTabsUpdatesSelectionAndScreenTitle() {
        composeRule.onNodeWithTag("nav_Home").assertIsSelected()

        MainDestination.entries.forEach { destination ->
            composeRule.onNodeWithTag("nav_" + destination.name)
                .performClick()
                .assertIsSelected()
            composeRule.onNodeWithTag("screen_title")
                .assertTextEquals(composeRule.activity.getString(destination.labelRes))
        }
    }
}
