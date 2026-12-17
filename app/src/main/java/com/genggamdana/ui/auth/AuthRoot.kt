package com.genggamdana.ui.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.genggamdana.data.onboarding.OnboardingRepository
import com.genggamdana.ui.onboarding.OnboardingGate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.genggamdana.R
import com.genggamdana.data.auth.AuthError
import com.genggamdana.ui.screens.login.LoginScreen
import com.genggamdana.ui.theme.DanaSpacing

@Composable
fun AuthRoot(state: AuthUiState, onGoogleSignIn: () -> Unit, onSignOut: () -> Unit,
    onboardingRepository: OnboardingRepository,
    dashboardRepository: com.genggamdana.data.dashboard.DashboardRepository? = null,
    openExpenseRequest: Boolean = false,
    onConsumeOpenExpense: () -> Unit = {},
    updateState: com.genggamdana.updates.UpdateUiState = com.genggamdana.updates.UpdateUiState(),
    onCheckUpdate: () -> Unit = {}) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (state) {
            is AuthUiState.Authorized -> key(state.session.uid) {
                androidx.compose.runtime.DisposableEffect(state.session.uid, dashboardRepository) {
                    val uid = state.session.uid
                    dashboardRepository?.beginSession(uid)
                    onDispose { dashboardRepository?.endSession(uid) }
                }
                OnboardingGate(state.session.uid, onboardingRepository, onSignOut, dashboardRepository,
                    openExpenseRequest = openExpenseRequest, onConsumeOpenExpense = onConsumeOpenExpense,
                    role = state.session.role,
                    updateState = updateState,
                    onCheckUpdate = onCheckUpdate)
            }
            AuthUiState.CheckingSession, AuthUiState.SigningOut -> Box(
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.testTag("auth_progress"))
            }
            else -> Box(modifier = Modifier.fillMaxSize()) {
                androidx.compose.runtime.LaunchedEffect(state, openExpenseRequest) {
                    if (openExpenseRequest && state is AuthUiState.SignedOut) onConsumeOpenExpense()
                }
                LoginScreen(
                    onGoogleSignIn = onGoogleSignIn,
                    isLoading = state == AuthUiState.SigningIn
                )
                val error = (state as? AuthUiState.SignedOut)?.error
                if (error != null) {
                    Text(
                        text = stringResource(error.messageRes()),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .safeDrawingPadding().padding(DanaSpacing.ExtraLarge)
                            .testTag("auth_message")
                    )
                }
            }
        }
    }
}

private fun AuthError.messageRes(): Int = when (this) {
    AuthError.AccessDenied -> R.string.auth_access_denied
    AuthError.Network -> R.string.auth_network_error
    AuthError.Cancelled -> R.string.auth_cancelled
    AuthError.SignInFailed -> R.string.auth_sign_in_failed
    AuthError.SignOutFailed -> R.string.auth_sign_out_failed
}
