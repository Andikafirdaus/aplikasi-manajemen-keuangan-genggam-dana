package com.genggamdana.ui.auth

import com.genggamdana.data.auth.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private class FakeRepository : AuthRepository {
        var restored: AuthorizedSession? = null
        var failure: AuthError? = null
        var signIns = 0
        var signOuts = 0
        override suspend fun restoreSession() = restored
        override suspend fun signIn(idToken: String): AuthorizedSession {
            signIns++
            failure?.let { throw AuthFailure(it) }
            return AuthorizedSession("fake-uid", AccountRole.User)
        }
        override suspend fun signOut() { signOuts++ }
    }

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun startupChecksSessionBeforeShowingShell() = runTest(dispatcher) {
        val repo = FakeRepository().apply { restored = AuthorizedSession("uid", AccountRole.Admin) }
        val vm = AuthViewModel(repo)
        assertEquals(AuthUiState.CheckingSession, vm.state.value)
        advanceUntilIdle()
        assertEquals(AuthUiState.Authorized(repo.restored!!), vm.state.value)
    }

    @Test fun duplicateClicksAreIgnoredAndLogoutRemovesSessionImmediately() = runTest(dispatcher) {
        val repo = FakeRepository()
        val vm = AuthViewModel(repo)
        advanceUntilIdle()
        val token = CompletableDeferred<String>()
        var requests = 0
        vm.signIn { requests++; token.await() }
        vm.signIn { requests++; "unexpected" }
        assertEquals(AuthUiState.SigningIn, vm.state.value)
        runCurrent()
        assertEquals(1, requests)
        token.complete("fake-token")
        advanceUntilIdle()
        assertTrue(vm.state.value is AuthUiState.Authorized)
        assertEquals(1, repo.signIns)
        vm.signOut()
        assertEquals(AuthUiState.SigningOut, vm.state.value)
        advanceUntilIdle()
        assertEquals(AuthUiState.SignedOut(), vm.state.value)
        assertEquals(1, repo.signOuts)
    }

    @Test fun cancellationDoesNotCallFirebaseRepository() = runTest(dispatcher) {
        val repo = FakeRepository()
        val vm = AuthViewModel(repo)
        advanceUntilIdle()
        vm.signIn { throw AuthFailure(AuthError.Cancelled) }
        advanceUntilIdle()
        assertEquals(AuthUiState.SignedOut(AuthError.Cancelled), vm.state.value)
        assertEquals(0, repo.signIns)
    }

    @Test fun deniedNetworkAndLoginFailureKeepShellClosed() = runTest(dispatcher) {
        for (error in listOf(AuthError.Network, AuthError.AccessDenied, AuthError.SignInFailed)) {
            val repo = FakeRepository().apply { failure = error }
            val vm = AuthViewModel(repo)
            advanceUntilIdle()
            vm.signIn { "fake-token" }
            advanceUntilIdle()
            assertEquals(AuthUiState.SignedOut(error), vm.state.value)
        }
    }
}
