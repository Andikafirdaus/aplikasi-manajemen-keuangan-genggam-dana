package com.genggamdana.ui.wallets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.data.dashboard.DashboardRepository
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class WalletUiState(val providerId: String = "", val balance: String = "0", val adding: Boolean = false,
    val original: InitialWallet? = null, val pending: InitialWallet? = null, val archiveTarget: InitialWallet? = null,
    val busy: Boolean = false, val confirmed: Boolean = false, val error: String? = null)

class WalletViewModel(private val uid: String, private val repository: DashboardRepository) : ViewModel() {
    private val mutable = MutableStateFlow(WalletUiState())
    val state = mutable.asStateFlow()
    fun open() { if (available()) mutable.value = WalletUiState(adding = true) }
    fun change(providerId: String = state.value.providerId, balance: String = state.value.balance) {
        if (available()) mutable.value = state.value.copy(providerId = providerId, balance = balance, error = null)
    }
    private fun available() = !state.value.busy && state.value.pending == null
    fun cancel() { if (available()) mutable.value = WalletUiState() }
    fun archive(wallet: InitialWallet) {
        if (available() && wallet.active && wallet.type != WalletType.Cash) mutable.value = WalletUiState(archiveTarget = wallet)
    }
    fun reactivate(wallet: InitialWallet, snapshot: DashboardSnapshot?) {
        if (!available() || wallet.active || wallet.type == WalletType.Cash) return
        submit(wallet, wallet.copy(active = true), snapshot)
    }
    fun save(snapshot: DashboardSnapshot?) {
        val current = state.value
        if (current.busy || current.confirmed) return
        current.pending?.let { submit(current.original, it, snapshot); return }
        val target = current.archiveTarget
        if (target != null) { submit(target, target.copy(active = false), snapshot); return }
        try {
            val provider = WalletCatalog.providers.single { it.id == current.providerId && it.type != WalletType.Cash }
            require(snapshot?.wallets?.none { it.providerId == provider.id } == true)
            val balance = requireNotNull(OnboardingValidation.parseBalance(current.balance))
            submit(null, InitialWallet(provider.id, provider.type, balance), snapshot)
        } catch (_: Exception) { mutable.value = current.copy(error = "Pilih provider yang belum dimiliki dan isi saldo awal Rp 0 atau lebih.") }
    }
    private fun submit(original: InitialWallet?, desired: InitialWallet, snapshot: DashboardSnapshot?) {
        if (state.value.busy || state.value.confirmed) return
        try {
            require(snapshot?.uid == uid)
            requireNotNull(snapshot).copy(wallets = snapshot.wallets.filterNot { it.providerId == desired.providerId } + desired).validate()
        } catch (_: Exception) {
            mutable.value = state.value.copy(error = "Saldo tidak valid atau data belum tersedia. Muat ulang sumber dana."); return
        }
        mutable.value = state.value.copy(original = original, pending = desired, busy = true, error = null)
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.saveWallet(uid, original, desired) }
                mutable.value = state.value.copy(confirmed = true)
            } catch (e: Exception) {
                cancellation(e)
                mutable.value = state.value.copy(busy = false, error = "Penyimpanan belum terkonfirmasi. Coba simpan lagi dengan data yang sama. Jika provider sudah dimiliki atau status berubah, muat ulang lalu periksa daftar dompet.")
                return@launch
            }
            refreshConfirmed()
        }
    }
    fun reloadUnconfirmed() {
        if (state.value.busy || state.value.confirmed || state.value.pending == null) return
        mutable.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.refresh(uid) }
                // Resolve uncertain/conflicting writes from server state before allowing another action.
                mutable.value = WalletUiState()
            } catch (e: Exception) {
                cancellation(e)
                mutable.value = state.value.copy(busy = false, error = "Data server gagal dimuat. Coba ulang muat data.")
            }
        }
    }
    fun retryRefresh() {
        if (state.value.busy || !state.value.confirmed) return
        mutable.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch { refreshConfirmed() }
    }
    private suspend fun refreshConfirmed() {
        try {
            withTimeout(30_000) { repository.refresh(uid) }
            mutable.value = WalletUiState()
        } catch (e: Exception) {
            cancellation(e)
            mutable.value = state.value.copy(busy = false, error = "Tersimpan di server, tetapi pembaruan data gagal. Coba ulang refresh saja.")
        }
    }
    private fun cancellation(e: Exception) {
        if (e is CancellationException && e !is TimeoutCancellationException) throw e
    }
}
