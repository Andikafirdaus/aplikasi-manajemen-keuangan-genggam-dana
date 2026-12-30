package com.genggamdana.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.data.dashboard.DashboardRepository
import com.genggamdana.data.dashboard.DashboardSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class DashboardUiState(
    val uid: String? = null,
    val snapshot: DashboardSnapshot? = null,
    val refreshing: Boolean = false,
    val synced: Boolean = false,
    val error: Boolean = false,
    val accessDenied: Boolean = false
)

class DashboardViewModel(private val repository: DashboardRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(DashboardUiState())
    val state = mutableState.asStateFlow()
    private var observation: Job? = null
    private var refresh: Job? = null

    fun bind(uid: String) {
        if (state.value.uid == uid) return
        observation?.cancel()
        refresh?.cancel()
        mutableState.value = DashboardUiState(uid = uid)
        observation = viewModelScope.launch {
            try {
                repository.observe(uid).collect { snapshot ->
                    require(snapshot == null || snapshot.uid == uid)
                    if (state.value.uid == uid) mutableState.update { it.copy(snapshot = snapshot) }
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                if (state.value.uid == uid) mutableState.update { it.copy(snapshot = null, error = true) }
            }
        }
        retry()
    }

    fun retry() {
        val uid = state.value.uid ?: return
        if (state.value.refreshing) return
        mutableState.update { it.copy(refreshing = true, error = false) }
        refresh = viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.refresh(uid) }
                if (state.value.uid == uid) mutableState.update { it.copy(refreshing = false, synced = true, accessDenied = false) }
            } catch (failure: Exception) {
                if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                val denied = if (failure is com.google.firebase.firestore.FirebaseFirestoreException) {
                    failure.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        failure.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAUTHENTICATED
                } else false
                if (state.value.uid == uid) mutableState.update {
                    it.copy(refreshing = false, synced = false, error = true, accessDenied = it.accessDenied || denied)
                }
            }
        }
    }
}
