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
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class TransactionFormState(
    val type: String? = null, val walletId: String = "", val amount: String = "",
    val categoryId: String = "", val time: Instant = Instant.now(), val note: String = "",
    val pending: ManualTransaction? = null, val busy: Boolean = false,
    val confirmed: Boolean = false, val refreshed: Boolean = false,
    val warning: Boolean = false, val error: Int? = null,
    val original: ManualTransaction? = null, val deleting: Boolean = false,
    val destinationWalletId: String = "", val draftSaved: Boolean = false, val draftError: Boolean = false,
    val dateSelectedManually: Boolean = false
)

class TransactionViewModel internal constructor(private val uid: String, private val repository: DashboardRepository,
    private val drafts: TransactionDraftStore?) : ViewModel() {
    constructor(uid: String, repository: DashboardRepository) : this(uid, repository, null)
    private val mutableState = MutableStateFlow(TransactionFormState())
    val state = mutableState.asStateFlow()

    private fun draftType(state: TransactionFormState) = state.type?.takeIf {
        state.original == null && it in setOf("income", "expense")
    }

    fun start(type: String) {
        if (state.value.busy || (state.value.pending != null && !state.value.refreshed)) return
        val initial = TransactionFormState(type = type, categoryId = if (type == "transfer") "" else TransactionCategories.forType(type).keys.first())
        mutableState.value = try {
            val draft = draftType(initial)?.let { drafts?.read(uid, it) }
            if (draft == null) initial else initial.copy(amount = draft.amount, walletId = draft.wallet,
                categoryId = draft.category, time = draft.time, note = draft.note, draftSaved = true,
                dateSelectedManually = draft.dateSelectedManually,
                pending = draft.submissionId?.let { id -> ManualTransaction(uid, id, type, draft.wallet,
                    requireNotNull(OnboardingValidation.parseBalance(draft.amount)), draft.category,
                    draft.time.epochSecond, draft.time.nano, draft.note).also { it.validate() } })
        } catch (_: Exception) { initial.copy(draftError = true) }
    }

    private fun persist(current: TransactionFormState, submissionId: String? = null): TransactionFormState {
        val type = draftType(current) ?: return current
        val store = drafts ?: return current
        return try {
            store.write(uid, type, TransactionDraft(current.amount, current.walletId, current.categoryId, current.time, current.note,
                submissionId, current.dateSelectedManually))
            current.copy(draftSaved = true, draftError = false)
        } catch (_: Exception) { current.copy(draftError = true) }
    }

    fun discardDraft() {
        val current = state.value
        val type = draftType(current) ?: return
        if (current.busy || current.pending != null || current.confirmed) return
        try { drafts?.write(uid, type, null); start(type) }
        catch (_: Exception) { mutableState.value = current.copy(draftError = true) }
    }

    fun manage(item: ManualTransaction, deleting: Boolean = false): Boolean {
        if (state.value.busy || (state.value.pending != null && state.value.original == null && !state.value.confirmed) || item.ownerUid != uid || (state.value.confirmed && !state.value.refreshed)) return false
        mutableState.value = TransactionFormState(type = item.type, walletId = item.walletId,
            amount = item.amount.toString(), categoryId = item.categoryId, time = item.instant,
            note = item.note, original = item, deleting = deleting, destinationWalletId = item.destinationWalletId.orEmpty())
        return true
    }
    fun reset() { if (!state.value.busy) mutableState.value = TransactionFormState() }
    fun edit(wallet: String = state.value.walletId, amount: String = state.value.amount,
        category: String = state.value.categoryId, time: Instant = state.value.time, note: String = state.value.note,
        destination: String = state.value.destinationWalletId, dateSelectedManually: Boolean = state.value.dateSelectedManually) {
        if ((state.value.pending != null && state.value.original == null) || state.value.busy || state.value.confirmed) return
        mutableState.value = persist(state.value.copy(pending = null, walletId = wallet, amount = amount, categoryId = category,
            time = time, note = note, destinationWalletId = destination, error = null, warning = false,
            dateSelectedManually = dateSelectedManually))
    }

    internal fun selectDate(date: LocalDate) {
        val current = state.value
        val localTime = current.time.atZone(TransactionMath.jakarta).toLocalTime()
        edit(time = date.atTime(localTime).atZone(TransactionMath.jakarta).toInstant(),
            dateSelectedManually = current.type == "expense")
    }

    internal fun selectTime(time: LocalTime) {
        val date = state.value.time.atZone(TransactionMath.jakarta).toLocalDate()
        edit(time = date.atTime(time).atZone(TransactionMath.jakarta).toInstant())
    }

    internal fun applyReceipt(amount: Long?, date: LocalDate?, note: String?) {
        val current = state.value
        if (current.type != "expense") return
        val localTime = current.time.atZone(TransactionMath.jakarta).toLocalTime()
        val time = date?.takeUnless { current.dateSelectedManually }
            ?.atTime(localTime)?.atZone(TransactionMath.jakarta)?.toInstant() ?: current.time
        edit(amount = amount?.toString() ?: current.amount, time = time, note = note ?: current.note)
    }

    fun dismissWarning() { mutableState.value = state.value.copy(warning = false) }

    fun save(snapshot: DashboardSnapshot?, confirmedExpense: Boolean = false, categories: List<com.genggamdana.data.categories.CustomCategory> = emptyList()) {
        val current = state.value
        if (current.busy || current.confirmed) return
        val item = current.pending ?: try {
            require(snapshot?.uid == uid)
            require(snapshot!!.wallets.any { it.providerId == current.walletId &&
                (it.active || it.providerId == current.original?.walletId) })
            if (current.type == "transfer") require(snapshot.wallets.any { it.providerId == current.destinationWalletId &&
                (it.active || it.providerId == current.original?.destinationWalletId) })
            if (current.type != "transfer" && current.categoryId != current.original?.categoryId) {
                require(current.categoryId in TransactionCategories.forType(requireNotNull(current.type)) ||
                    categories.any { it.ownerUid == uid && it.categoryId == current.categoryId && it.type == current.type && !it.archived })
            }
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
        val durable = if (current.pending == null) persist(current, item.transactionId) else current
        if (durable.draftError && drafts != null && draftType(current) != null) {
            mutableState.value = durable.copy(warning = false)
            return
        }
        mutableState.value = durable.copy(pending = item, busy = true, warning = false, error = null)
        viewModelScope.launch {
            try {
                withTimeout(30_000) {
                    if (current.original == null) repository.save(item) else repository.mutate(current.original, item)
                }
                val type = draftType(current)
                val cleared = try { if (type != null) drafts?.write(uid, type, null); true } catch (_: Exception) { false }
                mutableState.value = state.value.copy(confirmed = true, draftSaved = !cleared, draftError = !cleared)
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
