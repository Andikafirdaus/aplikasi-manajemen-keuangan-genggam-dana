package com.genggamdana.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.data.onboarding.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

enum class OnboardingPhase { Checking, CheckError, Editing, Complete }
enum class OnboardingError { CheckFailed, SaveFailed, InvalidName, InvalidBalance }

data class OnboardingUiState(
    val uid: String? = null,
    val phase: OnboardingPhase = OnboardingPhase.Checking,
    val step: Int = 1,
    val draft: OnboardingDraft = OnboardingDraft(),
    val saving: Boolean = false,
    val error: OnboardingError? = null
)

class OnboardingViewModel(private val repository: OnboardingRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(OnboardingUiState())
    val state = mutableState.asStateFlow()
    private var operation: Job? = null

    fun bind(uid: String?, initialName: String = "") {
        if (uid == mutableState.value.uid) return
        operation?.cancel()
        mutableState.value = OnboardingUiState(uid = uid, draft = OnboardingDraft(displayName = initialName.take(60)))
        if (uid != null) checkProfile()
    }

    fun retry() {
        if (mutableState.value.phase == OnboardingPhase.CheckError) checkProfile()
    }

    private fun checkProfile() {
        val uid = mutableState.value.uid ?: return
        mutableState.value = mutableState.value.copy(phase = OnboardingPhase.Checking, error = null)
        operation = viewModelScope.launch {
            try {
                val completed = withTimeout(30_000) { repository.isCompleted(uid) }
                if (mutableState.value.uid == uid) mutableState.value = mutableState.value.copy(
                    phase = if (completed) OnboardingPhase.Complete else OnboardingPhase.Editing
                )
            } catch (failure: Exception) {
                rethrowCancellation(failure)
                if (mutableState.value.uid == uid) mutableState.value = mutableState.value.copy(
                    phase = OnboardingPhase.CheckError, error = OnboardingError.CheckFailed
                )
            }
        }
    }

    fun name(value: String) = edit { it.copy(displayName = value) }
    fun balance(id: String, value: String) = edit {
        if (id in it.selected) it.copy(balances = it.balances + (id to value)) else it
    }
    fun toggle(id: String) = edit { draft ->
        if (id == "cash" || WalletCatalog.providers.none { it.id == id }) draft
        else if (id in draft.selected) draft.copy(selected = draft.selected - id)
        else draft.copy(selected = draft.selected + id, balances = draft.balances + (id to (draft.balances[id] ?: "0")))
    }

    private fun edit(change: (OnboardingDraft) -> OnboardingDraft) {
        val current = mutableState.value
        if (current.phase == OnboardingPhase.Editing && !current.saving) {
            mutableState.value = current.copy(draft = change(current.draft), error = null)
        }
    }

    fun back() {
        val current = mutableState.value
        if (current.phase == OnboardingPhase.Editing && !current.saving && current.step > 1) {
            mutableState.value = current.copy(step = current.step - 1, error = null)
        }
    }

    fun next() {
        val current = mutableState.value
        if (current.phase != OnboardingPhase.Editing || current.saving || current.step == 4) return
        val error = when {
            current.step == 1 && !OnboardingValidation.validName(current.draft.displayName) -> OnboardingError.InvalidName
            current.step == 3 && submissionOrNull(current.draft) == null -> OnboardingError.InvalidBalance
            else -> null
        }
        mutableState.value = current.copy(step = if (error == null) current.step + 1 else current.step, error = error)
    }

    fun save() {
        val current = mutableState.value
        val uid = current.uid ?: return
        if (current.phase != OnboardingPhase.Editing || current.step != 4 || current.saving) return
        val submission = submissionOrNull(current.draft)
        if (submission == null) {
            mutableState.value = current.copy(error = OnboardingError.InvalidBalance)
            return
        }
        mutableState.value = current.copy(saving = true, error = null)
        operation = viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.complete(uid, submission) }
                if (mutableState.value.uid == uid) mutableState.value = mutableState.value.copy(
                    phase = OnboardingPhase.Complete, saving = false
                )
            } catch (failure: Exception) {
                rethrowCancellation(failure)
                if (mutableState.value.uid == uid) mutableState.value = mutableState.value.copy(
                    saving = false, error = OnboardingError.SaveFailed
                )
            }
        }
    }

    private fun submissionOrNull(draft: OnboardingDraft): OnboardingSubmission? = try {
        OnboardingValidation.submission(draft)
    } catch (_: IllegalArgumentException) { null } catch (_: ArithmeticException) { null }

    private fun rethrowCancellation(failure: Exception) {
        if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
    }
}
