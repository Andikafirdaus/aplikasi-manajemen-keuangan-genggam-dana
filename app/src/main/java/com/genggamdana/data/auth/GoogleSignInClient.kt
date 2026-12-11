package com.genggamdana.data.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.genggamdana.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException

/** The Activity is supplied for the provider request only; it is not stored in session state. */
class GoogleSignInClient(context: Context) {
    private val credentialManager = CredentialManager.create(context.applicationContext)

    suspend fun getIdToken(activity: Activity): String {
        try {
            val option = GetSignInWithGoogleOption.Builder(
                activity.getString(R.string.default_web_client_id)
            ).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) throw AuthFailure(AuthError.SignInFailed)
            return GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (failure: GetCredentialCancellationException) {
            throw AuthFailure(AuthError.Cancelled, failure)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: AuthFailure) {
            throw failure
        } catch (failure: Exception) {
            throw AuthFailure(AuthError.SignInFailed, failure)
        }
    }

    suspend fun clearCredentialState() {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
    }
}
