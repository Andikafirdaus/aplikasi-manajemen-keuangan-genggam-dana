package com.genggamdana

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.data.auth.AuthError
import com.genggamdana.data.auth.AuthFailure
import com.genggamdana.data.auth.AuthRepository
import com.genggamdana.data.auth.AuthorizedSession
import com.genggamdana.ui.auth.AuthRoot
import com.genggamdana.ui.auth.AuthViewModel
import com.genggamdana.ui.theme.GenggamDanaTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AuthFlowTest {
    @get:Rule val composeRule = createComposeRule()

    private class FakeRepository : AuthRepository {
        var restored: AuthorizedSession? = null
        var role = AccountRole.User
        var failure: AuthError? = null
        var gate: CompletableDeferred<Unit>? = null
        var signIns = 0
        var signOuts = 0
        override suspend fun restoreSession() = restored
        override suspend fun signIn(idToken: String): AuthorizedSession {
            signIns++
            gate?.await()
            failure?.let { throw AuthFailure(it) }
            return AuthorizedSession("fake-uid", role)
        }
        override suspend fun signOut() { signOuts++ }
    }

    private fun show(repository: FakeRepository, cancel: Boolean = false) {
        composeRule.setContent {
            val vm: AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = AuthViewModel.Factory(repository)
            )
            val state by vm.state.collectAsState()
            GenggamDanaTheme {
                AuthRoot(
                    state,
                    onGoogleSignIn = {
                        vm.signIn {
                            if (cancel) throw AuthFailure(AuthError.Cancelled)
                            "fake-test-token"
                        }
                    },
                    onSignOut = vm::signOut,
                    onboardingRepository = androidx.compose.runtime.remember { FakeOnboardingRepository() }
                )
            }
        }
    }

    @Test fun allowedUserCanOpenProfileAndLogout() {
        val repo = FakeRepository()
        show(repo)
        composeRule.onNodeWithTag("login_google_button").performClick()
        composeRule.onNodeWithTag("nav_Profile").performClick()
        composeRule.onNodeWithTag("logout_button").performClick()
        composeRule.onNodeWithTag("login_title").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, repo.signOuts) }
    }

    @Test fun restoredAuthorizedAdminOpensShell() {
        show(FakeRepository().apply { restored = AuthorizedSession("fake-admin", AccountRole.Admin) })
        composeRule.onNodeWithTag("nav_Home").assertIsDisplayed()
        composeRule.onNodeWithTag("login_title").assertDoesNotExist()
    }

    @Test fun rejectedAccountNeverOpensShell() {
        show(FakeRepository().apply { failure = AuthError.AccessDenied })
        composeRule.onNodeWithTag("login_google_button").performClick()
        composeRule.onNodeWithTag("auth_message").assertTextEquals("Akun ini tidak memiliki akses.")
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
    }

    @Test fun cancelledProviderRequestNeverCallsRepository() {
        val repo = FakeRepository()
        show(repo, cancel = true)
        composeRule.onNodeWithTag("login_google_button").performClick()
        composeRule.onNodeWithTag("auth_message").assertTextEquals("Login dibatalkan.")
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, repo.signIns) }
    }

    @Test fun loadingDisablesLoginAndNetworkFailureKeepsShellClosed() {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeRepository().apply { this.gate = gate; failure = AuthError.Network }
        show(repo)
        composeRule.onNodeWithTag("login_google_button").performClick()
        composeRule.onNodeWithTag("login_google_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
        composeRule.runOnIdle { gate.complete(Unit) }
        composeRule.onNodeWithTag("auth_message").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_Home").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, repo.signIns) }
    }
}
