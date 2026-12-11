package com.genggamdana.data.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal class DefaultAuthRepository(
    private val backend: AuthBackend,
    private val credentialState: CredentialStateCleaner
) : AuthRepository {
    override suspend fun restoreSession(): AuthorizedSession? {
        if (!backend.hasCurrentUser()) return null
        return validated { backend.refreshCurrentUser() ?: throw AuthFailure(AuthError.SignInFailed) }
    }

    override suspend fun signIn(idToken: String): AuthorizedSession = validated {
        if (idToken.isBlank()) throw AuthFailure(AuthError.SignInFailed)
        backend.signIn(idToken)
    }

    private suspend fun validated(identityProvider: suspend () -> AuthIdentity): AuthorizedSession {
        try {
            return withTimeout(30_000) {
                val identity = identityProvider()
                val email = identity.email
                if (!identity.emailVerified || email.isNullOrBlank()) {
                    throw AuthFailure(AuthError.AccessDenied)
                }
                authorize(identity, backend.readAllowedAccountFromServer(email))
            }
        } catch (failure: Exception) {
            // Never leave a Firebase-only session authorized after a failed server check.
            withContext(NonCancellable) {
                try { signOut() } catch (_: Exception) { /* Access remains closed even if provider cleanup fails. */ }
            }
            if (failure is CancellationException) throw failure
            throw failure
        }
    }

    override suspend fun signOut() {
        // Local Firebase state is cleared before waiting for the credential provider.
        backend.signOut()
        try {
            withTimeout(10_000) { credentialState.clear() }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            throw AuthFailure(AuthError.SignOutFailed, failure)
        }
    }
}
