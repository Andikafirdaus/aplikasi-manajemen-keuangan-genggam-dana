package com.genggamdana.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.data.budgets.MonthlyBudget
import com.genggamdana.data.dashboard.DashboardRepository
import com.genggamdana.data.onboarding.OnboardingValidation
import com.genggamdana.data.transactions.TransactionMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.YearMonth

data class BudgetUiState(val items: List<MonthlyBudget> = emptyList(), val month: String = YearMonth.now(TransactionMath.jakarta).toString(),
    val loading: Boolean = true, val loaded: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val syncError: Boolean = false,
    val editing: Boolean = false, val input: String = "", val deleting: Boolean = false,
    val pending: Boolean = false, val pendingLimit: Long? = null, val confirmed: Boolean = false) {
    val locked: Boolean get() = busy || pending
}

class BudgetViewModel(private val uid: String, private val repository: DashboardRepository) : ViewModel() {
    private val mutable = MutableStateFlow(BudgetUiState(loading = false))
    val state = mutable.asStateFlow()
    init {
        viewModelScope.launch {
            try { repository.budgets(uid).collect { items -> mutable.update { it.copy(items = items) } } }
            catch (e: Exception) { cancellation(e); mutable.update { it.copy(error = "Cache anggaran gagal dibaca.") } }
        }
        refresh()
    }
    fun select(month: YearMonth) {
        if (!state.value.locked && month.year in 1..9999) mutable.update { it.copy(month = month.toString(), editing = false, deleting = false) }
    }
    fun open() {
        if (!state.value.locked) mutable.update { s -> s.copy(editing = true,
            input = s.items.singleOrNull { it.monthId == s.month }?.limitAmount?.toString().orEmpty(), error = null) }
    }
    fun input(value: String) { if (!state.value.locked) mutable.update { it.copy(input = value, error = null) } }
    fun askDelete() { if (!state.value.locked) mutable.update { it.copy(deleting = true) } }
    fun cancel() { if (!state.value.locked) mutable.update { it.copy(editing = false, deleting = false, error = null) } }
    fun save() {
        val s = state.value
        if (s.locked || s.loading) return
        val limit = OnboardingValidation.parseBalance(s.input)?.takeIf { it > 0 }
        if (limit == null) { mutable.update { it.copy(error = "Isi batas anggaran positif dalam batas Long.") }; return }
        write(limit)
    }
    fun delete() { if (!state.value.locked && !state.value.loading && state.value.deleting) write(null) }
    private fun write(limit: Long?) {
        val month = state.value.month
        mutable.update { it.copy(pending = true, pendingLimit = limit, busy = true, error = null) }
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.saveBudget(uid, month, limit) }
                mutable.update { it.copy(confirmed = true) }
            } catch (e: Exception) {
                cancellation(e)
                mutable.update { it.copy(busy = false, error = "Simpan belum terkonfirmasi. Coba ulang pengiriman yang sama atau muat ulang data server.") }
                return@launch
            }
            sync()
        }
    }
    fun retryWrite() {
        val s = state.value
        if (s.pending && !s.confirmed && !s.busy && !s.loading) write(s.pendingLimit)
    }
    fun refresh() {
        if (state.value.busy || state.value.loading) return
        mutable.update { it.copy(loading = true, error = null) }
        viewModelScope.launch { sync() }
    }
    private suspend fun sync() {
        try {
            withTimeout(30_000) { repository.refreshBudgets(uid) }
            mutable.update { it.copy(loading = false, loaded = true, busy = false, pending = false, confirmed = false,
                editing = false, deleting = false, error = null, syncError = false) }
        } catch (e: Exception) {
            cancellation(e)
            mutable.update { it.copy(loading = false, busy = false, syncError = true, error = if (it.confirmed)
                "Tersimpan di server, tetapi refresh anggaran gagal. Coba ulang refresh saja."
                else "Anggaran gagal dimuat. Menampilkan cache yang tersedia.") }
        }
    }
    private fun cancellation(e: Exception) { if (e is CancellationException && e !is TimeoutCancellationException) throw e }
}
