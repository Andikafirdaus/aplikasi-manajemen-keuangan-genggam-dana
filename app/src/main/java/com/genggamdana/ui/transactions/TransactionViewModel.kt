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
    val warning: Boolean = false, val error: Int? = null,
    val original: ManualTransaction? = null, val deleting: Boolean = false,
    val destinationWalletId: String = ""
)

class TransactionViewModel(private val uid: String, private val repository: DashboardRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(TransactionFormState())
    val state = mutableState.asStateFlow()

    fun start(type: String) {
        if (state.value.pending != null || state.value.busy) return
        mutableState.value = TransactionFormState(type = type, categoryId = if (type == "transfer") "" else TransactionCategories.forType(type).keys.first())
    }
    fun manage(item: ManualTransaction, deleting: Boolean = false): Boolean {
        if (state.value.busy || item.ownerUid != uid || (state.value.confirmed && !state.value.refreshed)) return false
        mutableState.value = TransactionFormState(type = item.type, walletId = item.walletId,
            amount = item.amount.toString(), categoryId = item.categoryId, time = item.instant,
            note = item.note, original = item, deleting = deleting, destinationWalletId = item.destinationWalletId.orEmpty())
        return true
    }
    fun reset() { if (!state.value.busy) mutableState.value = TransactionFormState() }
    fun edit(wallet: String = state.value.walletId, amount: String = state.value.amount,
        category: String = state.value.categoryId, time: Instant = state.value.time, note: String = state.value.note,
        destination: String = state.value.destinationWalletId) {
        if ((state.value.pending != null && state.value.original == null) || state.value.busy || state.value.confirmed) return
        mutableState.value = state.value.copy(pending = null, walletId = wallet, amount = amount, categoryId = category,
            time = time, note = note, destinationWalletId = destination, error = null, warning = false)
    }
    fun dismissWarning() { mutableState.value = state.value.copy(warning = false) }

    fun save(snapshot: DashboardSnapshot?, confirmedExpense: Boolean = false) {
        val current = state.value
        if (current.busy || current.confirmed) return
        val item = current.pending ?: try {
            require(snapshot?.uid == uid)
            require(snapshot!!.wallets.any { it.providerId == current.walletId &&
                (it.active || it.providerId == current.original?.walletId) })
            if (current.type == "transfer") require(snapshot.wallets.any { it.providerId == current.destinationWalletId &&
                (it.active || it.providerId == current.original?.destinationWalletId) })
            val amount = requireNotNull(OnboardingValidation.parseBalance(current.amount))
            ManualTransaction(uid, current.original?.transactionId ?: UUID.randomUUID().toString(), requireNotNull(current.type), current.walletId,
                amount, current.categoryId, current.time.epochSecond, current.time.nano, current.note,
                current.destinationWalletId.takeIf { current.type == "transfer" }).also { it.validate() }
        } catch (_: Exception) {
            mutableState.value = current.copy(error = R.string.tx_invalid)
            return
        }
        if (current.pending == null && item.type in listOf("expense", "transfer") && !confirmedExpense) {
            val balance = try {
                val base = requireNotNull(snapshot)
                base.copy(transactions = base.transactions.filterNot { it.transactionId == current.original?.transactionId })
                    .walletBalance(item.walletId)
            } catch (_: Exception) {
                mutableState.value = current.copy(error = R.string.tx_balance_error); return
            }
            if (item.amount > balance) { mutableState.value = current.copy(warning = true); return }
        }
        if (current.pending == null) {
            try {
                val currentSnapshot = requireNotNull(snapshot)
                currentSnapshot.copy(transactions = currentSnapshot.transactions.filterNot {
                    it.transactionId == current.original?.transactionId } + item).validate()
            }
            catch (_: Exception) { mutableState.value = current.copy(error = R.string.tx_balance_error, warning = false); return }
        }
        mutableState.value = current.copy(pending = item, busy = true, warning = false, error = null)
        viewModelScope.launch {
            try {
                withTimeout(30_000) {
                    if (current.original == null) repository.save(item) else repository.mutate(current.original, item)
                }
                mutableState.value = state.value.copy(confirmed = true)
            } catch (failure: Exception) {
                if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                val conflict = generateSequence<Throwable>(failure) { it.cause }.any { it is TransactionConflict }
                mutableState.value = state.value.copy(busy = false,
                    error = if (current.original != null) {
                        if (conflict) R.string.tx_management_conflict else R.string.tx_mutation_error
                    } else if (conflict) R.string.tx_conflict else R.string.tx_save_error)
                return@launch
            }
            refreshConfirmed()
        }
    }

    fun delete() {
        val current = state.value
        val original = current.original ?: return
        if (!current.deleting || current.busy || current.confirmed) return
        mutableState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.mutate(original, null) }
                mutableState.value = state.value.copy(confirmed = true)
            } catch (failure: Exception) {
                if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                val conflict = generateSequence<Throwable>(failure) { it.cause }.any { it is TransactionConflict }
                mutableState.value = state.value.copy(busy = false,
                    error = if (conflict) R.string.tx_management_conflict else R.string.tx_mutation_error)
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
            mutableState.value = state.value.copy(busy = false, error = if (state.value.original != null) R.string.tx_mutation_refresh_error else R.string.tx_saved_refresh_error)
        }
    }
}
