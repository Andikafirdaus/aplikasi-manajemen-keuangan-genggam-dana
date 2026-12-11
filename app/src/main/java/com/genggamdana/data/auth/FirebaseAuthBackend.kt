package com.genggamdana.data.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal class FirebaseAuthBackend(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : AuthBackend {
    override fun hasCurrentUser(): Boolean = auth.currentUser != null

    override suspend fun refreshCurrentUser(): AuthIdentity? = firebaseCall {
        val user = auth.currentUser ?: return@firebaseCall null
        user.reload().await()
        // Force token refresh as well as the authorization read on session restoration.
        user.getIdToken(true).await()
        auth.currentUser?.toIdentity()
    }

    override suspend fun signIn(idToken: String): AuthIdentity = firebaseCall {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val user = auth.signInWithCredential(credential).await().user
            ?: throw AuthFailure(AuthError.SignInFailed)
        user.toIdentity()
    }

    override suspend fun readAllowedAccountFromServer(email: String): AllowedAccount? = firebaseCall {
        val document = firestore.collection("allowed_accounts").document(email)
            .get(Source.SERVER).await()
        if (!document.exists()) null else AllowedAccount(document.get("enabled"), document.get("role"))
    }

    override fun signOut() = auth.signOut()

    private fun FirebaseUser.toIdentity() = AuthIdentity(uid, email, isEmailVerified)

    private suspend fun <T> firebaseCall(block: suspend () -> T): T {
        try {
            return block()
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: AuthFailure) {
            throw failure
        } catch (failure: FirebaseNetworkException) {
            throw AuthFailure(AuthError.Network, failure)
        } catch (failure: FirebaseFirestoreException) {
            val error = when (failure.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> AuthError.AccessDenied
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> AuthError.Network
                else -> AuthError.SignInFailed
            }
            throw AuthFailure(error, failure)
        } catch (failure: Exception) {
            throw AuthFailure(AuthError.SignInFailed, failure)
        }
    }
}
