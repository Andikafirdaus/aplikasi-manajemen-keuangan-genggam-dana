package com.genggamdana

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.genggamdana.data.admin.*
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.theme.GenggamDanaTheme
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletType
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Rule
import org.junit.Test

class AdminModeTest {
    @get:Rule val rule = createComposeRule()
    @Test fun adminTabsShareOneSubscriptionAndExitRestoresPersonalMode() {
        val subscriptions = AtomicInteger()
        val cancellations = AtomicInteger()
        val repository = AdminPartnerRepository {
            flow {
                subscriptions.incrementAndGet()
                try {
                    emit(AdminPartnerState.Ready(AdminPartnerSnapshot(
                        DashboardSnapshot("partner", "Pasangan", listOf(InitialWallet("cash", WalletType.Cash, 12345))), emptyMap())))
                    awaitCancellation()
                } finally { cancellations.incrementAndGet() }
            }
        }
        rule.setContent {
            GenggamDanaTheme {
                GenggamDanaApp(isAuthenticated = true, role = AccountRole.Admin, adminPartnerRepository = repository)
            }
        }
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("admin_mode_button").performScrollTo().performClick()
        rule.onNodeWithText("Mode Admin").assertIsDisplayed()
        rule.waitUntil(5_000) { subscriptions.get() == 1 }
        rule.onNodeWithTag("admin_balance_total").assertTextEquals("Rp 12.345")
        rule.onNodeWithTag("admin_nav_Transactions").performClick().assertIsSelected()
        rule.onNodeWithText("Riwayat transaksi").assertIsDisplayed()
        rule.onNodeWithTag("admin_previous_month").performClick()
        rule.onNodeWithTag("admin_nav_Statistics").performClick().assertIsSelected()
        rule.onNodeWithTag("admin_bar_chart").assertIsDisplayed()
        rule.onNodeWithTag("admin_nav_Home").performClick()
        rule.onNodeWithTag("admin_balance_total").assertTextEquals("Rp 12.345")
        org.junit.Assert.assertEquals(1, subscriptions.get())
        rule.onNodeWithTag("admin_exit_button").assertTextEquals("Keluar").performClick()
        rule.waitUntil(5_000) { cancellations.get() == 1 }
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
