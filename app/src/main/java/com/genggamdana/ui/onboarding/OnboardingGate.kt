package com.genggamdana.ui.onboarding

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genggamdana.data.onboarding.OnboardingRepository
import com.genggamdana.ui.GenggamDanaApp

/** A session-scoped store is disposed on logout or UID change, including its pending work. */
@Composable
fun OnboardingGate(uid: String, repository: OnboardingRepository, onLogout: () -> Unit) {
    val store = remember { ViewModelStore() }
    DisposableEffect(store) { onDispose { store.clear() } }
    val vm = remember(store, repository) {
        ViewModelProvider(store, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(OnboardingViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return OnboardingViewModel(repository) as T
            }
        })[OnboardingViewModel::class.java]
    }
    LaunchedEffect(uid) { vm.bind(uid) }
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.uid == uid && state.phase == OnboardingPhase.Complete) {
        GenggamDanaApp(isAuthenticated = true, onSignOut = onLogout)
    } else {
        OnboardingScreen(state, vm::name, vm::toggle, vm::balance, vm::next, vm::back,
            vm::save, vm::retry, onLogout)
    }
}
