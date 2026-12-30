package com.genggamdana

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.genggamdana.data.budgets.MonthlyBudget
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.*
import com.genggamdana.data.transactions.*
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.budgets.BudgetUiState
import com.genggamdana.ui.components.FloatingPillNavigationBar
import com.genggamdana.ui.dashboard.*
import com.genggamdana.ui.navigation.MainDestination
import com.genggamdana.ui.theme.GenggamDanaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

class DashboardPolishTest {
    @get:Rule val rule = createComposeRule()
    private val uid = "dashboard-fixture"
    private val month = YearMonth.now(TransactionMath.jakarta)
    private val base = month.atDay(1).atTime(18, 30).atZone(TransactionMath.jakarta).toEpochSecond()
    private fun tx(id: String, type: String, amount: Long, category: String, offset: Long, wallet: String = "cash", target: String? = null) =
        ManualTransaction(uid, id, type, wallet, amount, category, base + offset, note = "Catatan fixture $id", destinationWalletId = target)
    private val snapshot = DashboardSnapshot(uid, "Rani", listOf(
        InitialWallet("bri", WalletType.Bank, 50000), InitialWallet("cash", WalletType.Cash, 300000),
        InitialWallet("dana", WalletType.Ewallet, 20000), InitialWallet("gopay", WalletType.Ewallet, 10000),
        InitialWallet("bca", WalletType.Bank, 5000, active = false)), listOf(
        tx("food2", "expense", 10000, "food", 1800), tx("food1", "expense", 10000, "food", 900),
        tx("move", "transfer", 20000, "", 600, "bri", "cash"), tx("bonus", "income", 15000, "bonus", 300),
        tx("older", "expense", 1000, "health", -120000)))
    private val state = DashboardUiState(uid, snapshot, synced = true)
    private val budget = BudgetUiState(items = listOf(MonthlyBudget(uid, month.toString(), 100000)), loading = false, loaded = true)

    @Test fun compactHomeKeepsActionsAndHidesFinancialDetails() {
        var refreshes = 0
        var budgets = 0
        var history = 0
        rule.setContent { GenggamDanaTheme(darkTheme = false) {
            Box(Modifier.widthIn(max = 360.dp)) {
                DashboardScreen(state, { refreshes++ }, budgets = budget, onBudget = { budgets++ }, onHistory = { history++ })
            }
        } }
        rule.onNodeWithTag("dashboard_name").assertTextEquals("Halo, Rani!")
        rule.onNodeWithTag("dashboard_refresh").performClick()
        rule.onNodeWithTag("dashboard_visibility").performClick()
        rule.onNodeWithTag("dashboard_total").assertTextEquals("••••••")
        rule.onNodeWithTag("dashboard_budget_progress").assertDoesNotExist()
        rule.onNodeWithText("Saldo arsip · ••••••").assertExists()
        rule.onNodeWithTag("dashboard_visibility").performClick()
        rule.onNodeWithTag("dashboard_budget_progress").assertExists()
        rule.onNodeWithTag("dashboard_budget_action").performScrollTo().performClick()
        rule.onNodeWithTag("dashboard_history").performScrollTo().performClick()
        rule.onNodeWithTag("dashboard_transaction_bonus").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("dashboard_transaction_older").assertDoesNotExist()
        rule.onAllNodesWithText("Catatan fixture", substring = true).assertCountEquals(0)
        rule.runOnIdle { assertEquals(listOf(1, 1, 1), listOf(refreshes, budgets, history)) }
    }

    @Test fun largeTextAndDarkThemeKeepContentOnRefresh() {
        rule.setContent { GenggamDanaTheme(darkTheme = true) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                Box(Modifier.widthIn(max = 360.dp)) { DashboardScreen(state.copy(refreshing = true), {}, budgets = budget) }
            }
        } }
        rule.onNodeWithTag("dashboard_loading").assertDoesNotExist()
        rule.onNodeWithTag("dashboard_total").assertIsDisplayed()
        rule.onNodeWithTag("dashboard_transaction_bonus").performScrollTo().assertIsDisplayed()
    }

    @Test fun historyUsesExistingNavigation() {
        rule.setContent { GenggamDanaTheme { GenggamDanaApp(isAuthenticated = true, uid = uid, dashboardState = state) } }
        rule.onNodeWithTag("dashboard_history").performScrollTo().performClick()
        rule.onNodeWithTag("nav_Transactions").assertIsSelected()
    }

    @Test fun captureDashboardFixtureWhenRequested() {
        if (InstrumentationRegistry.getArguments().getString("dashboardScreenshots") != "true") return
        rule.setContent { GenggamDanaTheme(darkTheme = false) {
            Scaffold(bottomBar = { FloatingPillNavigationBar(MainDestination.Home, {}, Modifier.navigationBarsPadding()) }) { padding ->
                DashboardScreen(state, {}, Modifier.padding(padding), budgets = budget)
            }
        } }
        rule.onNodeWithTag("dashboard_total").assertIsDisplayed()
        capture("top")
        rule.onNodeWithTag("dashboard_transaction_bonus").performScrollTo().assertIsDisplayed()
        capture("bottom")
    }

    private fun capture(part: String) {
        rule.waitForIdle()
        val fd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/genggam-beranda-$part.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }
}
