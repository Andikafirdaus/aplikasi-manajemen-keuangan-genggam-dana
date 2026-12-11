package com.genggamdana.data.auth

/** Only server-validated sessions may be passed to the authenticated UI. */
data class AuthorizedSession(val uid: String, val role: AccountRole)

enum class AccountRole { Admin, User }

enum class AuthError { Cancelled, Network, AccessDenied, SignInFailed, SignOutFailed }

class AuthFailure(val error: AuthError, cause: Throwable? = null) : Exception(cause)

interface AuthRepository {
    suspend fun restoreSession(): AuthorizedSession?
    suspend fun signIn(idToken: String): AuthorizedSession
    suspend fun signOut()
}

internal data class AuthIdentity(val uid: String, val email: String?, val emailVerified: Boolean)
internal data class AllowedAccount(val enabled: Any?, val role: Any?)

/** No Firebase or Android types here, so the authorization boundary can be tested. */
internal interface AuthBackend {
    fun hasCurrentUser(): Boolean
    suspend fun refreshCurrentUser(): AuthIdentity?
    suspend fun signIn(idToken: String): AuthIdentity
    suspend fun readAllowedAccountFromServer(email: String): AllowedAccount?
    fun signOut()
}

internal fun interface CredentialStateCleaner {
    suspend fun clear()
}

internal fun authorize(identity: AuthIdentity, account: AllowedAccount?): AuthorizedSession {
    if (identity.uid.isBlank() || identity.email.isNullOrBlank() || !identity.emailVerified ||
        account?.enabled != true
    ) throw AuthFailure(AuthError.AccessDenied)
    val role = when (account.role) {
        "admin" -> AccountRole.Admin
        "user" -> AccountRole.User
        else -> throw AuthFailure(AuthError.AccessDenied)
    }
    return AuthorizedSession(identity.uid, role)
}
