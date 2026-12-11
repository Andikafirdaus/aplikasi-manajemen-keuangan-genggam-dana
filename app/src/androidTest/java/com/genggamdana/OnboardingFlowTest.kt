package com.genggamdana

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.data.auth.AuthorizedSession
import com.genggamdana.ui.auth.AuthRoot
import com.genggamdana.ui.auth.AuthUiState
import com.genggamdana.ui.theme.GenggamDanaTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class OnboardingFlowTest {
    @get:Rule val rule = createComposeRule()
    private val auth = mutableStateOf<AuthUiState>(AuthUiState.Authorized(AuthorizedSession("first", AccountRole.User)))

    private fun show(repo: FakeOnboardingRepository) {
        rule.setContent {
            GenggamDanaTheme {
                AuthRoot(auth.value, {}, { auth.value = AuthUiState.SignedOut() }, repo)
            }
        }
    }

    private fun next() { rule.onNodeWithTag("onboarding_next").performScrollTo().performClick() }
    private fun enterName() {
        rule.onNodeWithTag("onboarding_name").performTextInput("Nama")
        next()
    }

    @Test fun newUserCashOnlySavesOnceAndOpensHomeAfterServerConfirmation() {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeOnboardingRepository(false).apply { saveGate = gate }
        show(repo)
        rule.onNodeWithTag("onboarding_title").assertIsDisplayed()
        rule.onNodeWithTag("nav_Home").assertDoesNotExist()
        next()
        rule.onNodeWithTag("onboarding_error").assertIsDisplayed()
        enterName()
        rule.onNodeWithTag("provider_cash").performScrollTo().assertIsOn().assertIsNotEnabled()
        next()
        rule.onNodeWithTag("balance_cash").performTextReplacement("12000")
        next()
        rule.onNodeWithTag("onboarding_total").performScrollTo().assertTextEquals("Total keseluruhan: Rp 12.000")
        next()
        rule.onNodeWithTag("onboarding_next").assertIsNotEnabled()
        rule.onNodeWithTag("nav_Home").assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, repo.saves); gate.complete(Unit) }
        rule.onNodeWithTag("nav_Home").assertIsDisplayed()
        rule.runOnIdle { assertEquals(listOf("cash"), repo.saved["first"]!!.wallets.map { it.providerId }) }
    }

    @Test fun multipleBankAndEwalletSelectionsShowBalancesAndTotals() {
        val repo = FakeOnboardingRepository(false)
        show(repo)
        enterName()
        for (id in listOf("bri", "bca", "dana", "gopay")) {
            rule.onNodeWithTag("provider_$id").performScrollTo().performClick().assertIsOn()
        }
        next()
        for (id in listOf("bri", "bca", "dana", "gopay", "cash")) {
            rule.onNodeWithTag("balance_$id").performScrollTo().performTextReplacement("1000")
        }
        next()
        rule.onNodeWithTag("onboarding_total").performScrollTo().assertTextEquals("Total keseluruhan: Rp 5.000")
        next()
        rule.onNodeWithTag("nav_Home").assertIsDisplayed()
        rule.runOnIdle { assertEquals(5, repo.saved["first"]!!.wallets.size) }
    }

    @Test fun networkCheckFailureStaysClosedAndRetryUsesServerResult() {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeOnboardingRepository(true).apply { checkFailure = true; checkGate = gate }
        show(repo)
        rule.onNodeWithTag("onboarding_loading").assertIsDisplayed()
        rule.onNodeWithTag("nav_Home").assertDoesNotExist()
        rule.runOnIdle { gate.complete(Unit) }
        rule.onNodeWithTag("onboarding_error").assertIsDisplayed()
        rule.onNodeWithTag("onboarding_name").assertDoesNotExist()
        rule.runOnIdle { repo.checkFailure = false }
        rule.onNodeWithTag("onboarding_retry").performClick()
        rule.onNodeWithTag("nav_Home").assertIsDisplayed()
    }

    @Test fun logoutAndAccountSwitchDiscardDraftAndCheckNewUid() {
        val repo = FakeOnboardingRepository(false)
        show(repo)
        rule.onNodeWithTag("onboarding_name").performTextInput("Rahasia")
        rule.runOnIdle { auth.value = AuthUiState.Authorized(AuthorizedSession("second", AccountRole.User)) }
        rule.onNodeWithTag("onboarding_name").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        rule.runOnIdle { assertTrue("second" in repo.checkedUids) }
        rule.onNodeWithTag("onboarding_logout").performScrollTo().performClick()
        rule.onNodeWithTag("login_title").assertIsDisplayed()
        rule.onNodeWithTag("onboarding_title").assertDoesNotExist()
        rule.runOnIdle { auth.value = AuthUiState.Authorized(AuthorizedSession("first", AccountRole.User)) }
        rule.onNodeWithTag("onboarding_name").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
    }

    @Test fun saveErrorRemainsOnConfirmationAndAllowsRetry() {
        val repo = FakeOnboardingRepository(false).apply { saveFailure = true }
        show(repo)
        enterName(); next(); next(); next()
        rule.onNodeWithTag("onboarding_error").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("nav_Home").assertDoesNotExist()
        rule.runOnIdle { repo.saveFailure = false }
        next()
        rule.onNodeWithTag("nav_Home").assertIsDisplayed()
    }
}
