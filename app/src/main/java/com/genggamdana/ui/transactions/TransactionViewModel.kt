package com.genggamdana.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.R
import com.genggamdana.data.dashboard.DashboardRepository
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.OnboardingValidation
import com.genggamdana.data.transactions.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.util.UUID

data class TransactionFormState(
    val type: String? = null, val walletId: String = "", val amount: String = "",
    val categoryId: String = "", val time: Instant = Instant.now(), val note: String = "",
    val pending: ManualTransaction? = null, val busy: Boolean = false,
    val confirmed: Boolean = false, val refreshed: Boolean = false,
    val warning: Boolean = false, val error: Int? = null
)

class TransactionViewModel(private val uid: String, private val repository: DashboardRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(TransactionFormState())
    val state = mutableState.asStateFlow()

    fun start(type: String) {
        if (state.value.pending != null || state.value.busy) return
        mutableState.value = TransactionFormState(type = type, categoryId = TransactionCategories.forType(type).keys.first())
    }
    fun reset() { if (!state.value.busy) mutableState.value = TransactionFormState() }
    fun edit(wallet: String = state.value.walletId, amount: String = state.value.amount,
        category: String = state.value.categoryId, time: Instant = state.value.time, note: String = state.value.note) {
        if (state.value.pending != null || state.value.busy) return
        mutableState.value = state.value.copy(walletId = wallet, amount = amount, categoryId = category,
            time = time, note = note, error = null, warning = false)
    }
    fun dismissWarning() { mutableState.value = state.value.copy(warning = false) }

    fun save(snapshot: DashboardSnapshot?, confirmedExpense: Boolean = false) {
        val current = state.value
        if (current.busy || current.confirmed) return
        val item = current.pending ?: try {
            require(snapshot?.uid == uid)
            require(snapshot!!.wallets.any { it.providerId == current.walletId })
            val amount = requireNotNull(OnboardingValidation.parseBalance(current.amount))
            ManualTransaction(uid, UUID.randomUUID().toString(), requireNotNull(current.type), current.walletId,
                amount, current.categoryId, current.time.epochSecond, current.time.nano, current.note).also { it.validate() }
        } catch (_: Exception) {
            mutableState.value = current.copy(error = R.string.tx_invalid)
            return
        }
        if (current.pending == null && item.type == "expense" && !confirmedExpense) {
            val balance = try { snapshot!!.walletBalance(item.walletId) } catch (_: Exception) {
                mutableState.value = current.copy(error = R.string.tx_balance_error); return
            }
            if (item.amount > balance) { mutableState.value = current.copy(warning = true); return }
        }
        if (current.pending == null) {
            try {
                val currentSnapshot = requireNotNull(snapshot)
                currentSnapshot.copy(transactions = currentSnapshot.transactions + item).validate()
            }
            catch (_: Exception) { mutableState.value = current.copy(error = R.string.tx_balance_error, warning = false); return }
        }
        mutableState.value = current.copy(pending = item, busy = true, warning = false, error = null)
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.save(item) }
                mutableState.value = state.value.copy(confirmed = true)
            } catch (failure: Exception) {
                if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                val conflict = generateSequence<Throwable>(failure) { it.cause }.any { it is TransactionConflict }
                mutableState.value = state.value.copy(busy = false,
                    error = if (conflict) R.string.tx_conflict else R.string.tx_save_error)
                return@launch
            }
            refreshConfirmed()
        }
    }

    fun retryRefresh() {
        if (!state.value.confirmed || state.value.busy) return
        mutableState.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch { refreshConfirmed() }
    }
    private suspend fun refreshConfirmed() {
        try {
            withTimeout(30_000) { repository.refresh(uid) }
            mutableState.value = state.value.copy(busy = false, refreshed = true, error = null)
        } catch (failure: Exception) {
            if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
            mutableState.value = state.value.copy(busy = false, error = R.string.tx_saved_refresh_error)
        }
    }
}
