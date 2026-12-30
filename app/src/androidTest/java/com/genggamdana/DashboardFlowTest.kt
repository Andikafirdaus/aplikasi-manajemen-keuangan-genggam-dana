package com.genggamdana

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.data.auth.AuthorizedSession
import com.genggamdana.data.dashboard.*
import com.genggamdana.ui.auth.AuthRoot
import com.genggamdana.ui.auth.AuthUiState
import com.genggamdana.ui.theme.GenggamDanaTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

class DashboardFlowTest {
    @get:Rule val rule = createComposeRule()

    @Test fun onboardingBalancesReachDashboardAndAccountSwitchHidesPreviousUser() {
        val onboarding = FakeOnboardingRepository(false)
        val auth = mutableStateOf<AuthUiState>(AuthUiState.Authorized(AuthorizedSession("first", AccountRole.User)))
        val dashboard = object : DashboardRepository {
            val snapshots = mutableMapOf<String, MutableStateFlow<DashboardSnapshot?>>()
            override fun observe(uid: String) = snapshots.getOrPut(uid) { MutableStateFlow(null) }
            override suspend fun refresh(uid: String) {
                val saved = onboarding.saved[uid] ?: error("No server profile")
                observe(uid).value = DashboardSnapshot(uid, saved.displayName, saved.wallets)
            }
        }
        rule.setContent {
            GenggamDanaTheme { AuthRoot(auth.value, {}, { auth.value = AuthUiState.SignedOut() }, onboarding, dashboard) }
        }
        fun next() { rule.onNodeWithTag("onboarding_next").performScrollTo().performClick() }
        rule.onNodeWithTag("onboarding_name").performTextInput("Andika")
        next()
        rule.onNodeWithTag("provider_bca").performScrollTo().performClick()
        next()
        rule.onNodeWithTag("balance_bca").performScrollTo().performTextReplacement("345000")
        rule.onNodeWithTag("balance_cash").performScrollTo().performTextReplacement("12000")
        next(); next()
        rule.onNodeWithTag("dashboard_name").assertTextEquals("Halo, Andika!")
        rule.onNodeWithTag("dashboard_total").assertTextEquals("Rp 357.000")
        rule.onNodeWithTag("dashboard_digital").assertTextEquals("Rp 345.000")
        rule.onNodeWithTag("dashboard_cash").assertTextEquals("Rp 12.000")
        rule.onNodeWithTag("dashboard_wallet_cash").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { auth.value = AuthUiState.Authorized(AuthorizedSession("second", AccountRole.User)) }
        rule.onNodeWithTag("onboarding_name").assertIsDisplayed()
        rule.onNodeWithTag("dashboard_total").assertDoesNotExist()
        rule.runOnIdle { auth.value = AuthUiState.Authorized(AuthorizedSession("first", AccountRole.User)) }
        rule.onNodeWithTag("dashboard_total").assertTextEquals("Rp 357.000")
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("logout_button").performScrollTo().performClick()
        rule.onNodeWithTag("login_title").assertIsDisplayed()
        rule.onNodeWithTag("dashboard_total").assertDoesNotExist()
    }
}
