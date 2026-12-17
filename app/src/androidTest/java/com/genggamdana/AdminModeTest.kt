package com.genggamdana

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.genggamdana.data.admin.*
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.theme.GenggamDanaTheme
import java.math.BigInteger
import org.junit.Rule
import org.junit.Test

class AdminModeTest {
    @get:Rule val rule = createComposeRule()
    @Test fun adminCanEnterAndReturnToPersonalMode() {
        rule.setContent {
            GenggamDanaTheme {
                GenggamDanaApp(isAuthenticated = true, role = AccountRole.Admin,
                    adminExpenseRepository = AdminExpenseRepository { AdminSummary(BigInteger.ZERO, emptyList()) })
            }
        }
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("admin_mode_button").performScrollTo().performClick()
        rule.onNodeWithText("Mode Admin").assertIsDisplayed()
        rule.onNodeWithText("Belum ada pengeluaran pada bulan ini.").assertExists()
        rule.onNodeWithTag("nav_Profile").assertDoesNotExist()
        rule.onNodeWithTag("admin_exit_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals("Kembali ke Mode Pribadi")
            .performClick()
        // Returning must restore Profile directly, without selecting its tab again.
        rule.onNodeWithTag("nav_Profile").assertIsSelected()
        rule.onNodeWithTag("screen_title").assertTextEquals("Profil")
        rule.onNodeWithText("Mode Pribadi").assertIsDisplayed()
        rule.onNodeWithTag("admin_mode_button").assertExists()
        rule.onNodeWithTag("admin_exit_button").assertDoesNotExist()
    }
    @Test fun regularUserHasNoAdminEntry() {
        rule.setContent { GenggamDanaTheme { GenggamDanaApp(isAuthenticated = true) } }
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("admin_mode_button").assertDoesNotExist()
    }
}
