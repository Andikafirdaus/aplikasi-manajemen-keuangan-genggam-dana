package com.genggamdana.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.genggamdana.data.auth.AuthError
import com.genggamdana.data.auth.AuthFailure
import com.genggamdana.data.auth.AuthRepository
import com.genggamdana.data.auth.AuthorizedSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object CheckingSession : AuthUiState
    data class SignedOut(val error: AuthError? = null) : AuthUiState
    data object SigningIn : AuthUiState
    data class Authorized(val session: AuthorizedSession) : AuthUiState
    data object SigningOut : AuthUiState
}

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    private val mutableState = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSession)
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val session = repository.restoreSession()
                mutableState.value = session?.let { AuthUiState.Authorized(it) } ?: AuthUiState.SignedOut()
            } catch (failure: Exception) {
                publishFailure(failure)
            }
        }
    }

    /** The request runs once per accepted click; no token or Activity is stored in state. */
    fun signIn(requestIdToken: suspend () -> String) {
        if (mutableState.value !is AuthUiState.SignedOut) return
        mutableState.value = AuthUiState.SigningIn
        viewModelScope.launch {
            try {
                mutableState.value = AuthUiState.Authorized(repository.signIn(requestIdToken()))
            } catch (failure: Exception) {
                publishFailure(failure)
            }
        }
    }

    fun signOut() {
        if (mutableState.value !is AuthUiState.Authorized) return
        // Remove the session from UI immediately, including during provider cleanup.
        mutableState.value = AuthUiState.SigningOut
        viewModelScope.launch {
            try {
                repository.signOut()
                mutableState.value = AuthUiState.SignedOut()
            } catch (failure: Exception) {
                publishFailure(failure, AuthError.SignOutFailed)
            }
        }
    }

    private fun publishFailure(failure: Exception, fallback: AuthError = AuthError.SignInFailed) {
        if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
        val error = when (failure) {
            is AuthFailure -> failure.error
            is TimeoutCancellationException -> AuthError.Network
            else -> fallback
        }
        mutableState.value = AuthUiState.SignedOut(error)
    }

    class Factory(private val repository: AuthRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(AuthViewModel::class.java))
            @Suppress("UNCHECKED_CAST")
            return AuthViewModel(repository) as T
        }
    }
}
