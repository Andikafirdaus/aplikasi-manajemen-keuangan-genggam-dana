package com.genggamdana.data.auth

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class DefaultAuthRepositoryTest {
    private class FakeBackend : AuthBackend {
        var identity = AuthIdentity("test-uid", "account@example.test", true)
        var account: AllowedAccount? = AllowedAccount(true, "user")
        var current = true
        var serverFailure: AuthFailure? = null
        var reads = 0
        var signedOut = false
        var requestedEmail: String? = null
        override fun hasCurrentUser() = current
        override suspend fun refreshCurrentUser() = identity
        override suspend fun signIn(idToken: String) = identity
        override suspend fun readAllowedAccountFromServer(email: String): AllowedAccount? {
            reads++
            requestedEmail = email
            serverFailure?.let { throw it }
            return account
        }
        override fun signOut() { signedOut = true; current = false }
    }

    @Test fun adminAndUserRequireServerAccount() = runTest {
        for ((raw, expected) in listOf("admin" to AccountRole.Admin, "user" to AccountRole.User)) {
            val backend = FakeBackend().apply { account = AllowedAccount(true, raw) }
            val repo = DefaultAuthRepository(backend) {}
            assertEquals(AuthorizedSession("test-uid", expected), repo.signIn("test-token"))
            assertEquals(1, backend.reads)
            assertEquals(backend.identity.email, backend.requestedEmail)
            assertFalse(backend.signedOut)
        }
    }

    @Test fun missingDisabledAndInvalidRoleAreDeniedAndCleaned() = runTest {
        for (account in listOf(null, AllowedAccount(false, "admin"), AllowedAccount(true, "owner"),
            AllowedAccount("true", "user"), AllowedAccount(true, null))) {
            val backend = FakeBackend().apply { this.account = account }
            var cleared = false
            val repo = DefaultAuthRepository(backend) { cleared = true }
            try {
                repo.signIn("test-token")
                fail("Unauthorized account must not receive a session")
            } catch (failure: AuthFailure) {
                assertEquals(AuthError.AccessDenied, failure.error)
            }
            assertTrue(backend.signedOut)
            assertTrue(cleared)
        }
    }

    @Test fun unverifiedOrMissingEmailIsDeniedBeforeDocumentRead() = runTest {
        for (identity in listOf(AuthIdentity("uid", "account@example.test", false), AuthIdentity("uid", null, true))) {
            val backend = FakeBackend().apply { this.identity = identity }
            var cleared = false
            try {
                DefaultAuthRepository(backend) { cleared = true }.signIn("test-token")
                fail("Unverified identity must be denied")
            } catch (failure: AuthFailure) { assertEquals(AuthError.AccessDenied, failure.error) }
            assertEquals(0, backend.reads)
            assertTrue(cleared)
            assertTrue(backend.signedOut)
        }
    }

    @Test fun restoredSessionIsReauthorizedAndNetworkNeverGrantsAccess() = runTest {
        val backend = FakeBackend()
        var clears = 0
        val repo = DefaultAuthRepository(backend) { clears++ }
        assertEquals(AccountRole.User, repo.restoreSession()?.role)
        assertEquals(1, backend.reads)
        backend.serverFailure = AuthFailure(AuthError.Network)
        try {
            repo.restoreSession()
            fail("Cached Firebase user must not bypass a server failure")
        } catch (failure: AuthFailure) { assertEquals(AuthError.Network, failure.error) }
        assertTrue(backend.signedOut)
        assertEquals(1, clears)
    }

    @Test fun noExistingSessionDoesNotReadServer() = runTest {
        val backend = FakeBackend().apply { current = false }
        assertNull(DefaultAuthRepository(backend) {}.restoreSession())
        assertEquals(0, backend.reads)
    }

    @Test fun logoutAttemptsDeviceCleanupBeforeClearingAuthEvenWhenCleanupFails() = runTest {
        val backend = FakeBackend()
        val events = mutableListOf<String>()
        val repo = DefaultAuthRepository(backend, beforeSignOut = {
            assertFalse(backend.signedOut)
            events += "device"
            error("Offline")
        }, onAuthorized = { events += "authorized" }) {
            assertTrue(backend.signedOut)
            events += "credential"
        }
        repo.restoreSession()
        repo.signOut()
        assertEquals(listOf("authorized", "device", "credential"), events)
    }

    @Test fun logoutClearsFirebaseBeforeCredentialProvider() = runTest {
        val backend = FakeBackend()
        var cleared = false
        DefaultAuthRepository(backend) {
            assertTrue(backend.signedOut)
            cleared = true
        }.signOut()
        assertTrue(cleared)
    }
}
