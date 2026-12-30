package com.genggamdana.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.data.dashboard.FinancialResetJournal
import com.genggamdana.data.dashboard.FinancialResetPlan
import com.genggamdana.data.dashboard.FinancialResetReceipt
import com.genggamdana.data.dashboard.FinancialResetRepository
import com.genggamdana.data.dashboard.ResetBlocked
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal val LocalFinancialResetRepository = androidx.compose.runtime.compositionLocalOf<FinancialResetRepository?> { null }
internal val LocalFinancialResetViewModel = androidx.compose.runtime.compositionLocalOf<FinancialResetViewModel?> { null }

internal sealed interface FinancialResetState {
    data object Idle : FinancialResetState
    data object Restoring : FinancialResetState
    data object Preparing : FinancialResetState
    data class AwaitingConfirmation(val plan: FinancialResetPlan, val input: String = "") : FinancialResetState
    data object Resetting : FinancialResetState
    data object Verifying : FinancialResetState
    data class Success(val newData: Boolean) : FinancialResetState
    data class Failed(val message: String) : FinancialResetState
    data class Unknown(val message: String) : FinancialResetState

    val locked: Boolean get() = when (this) {
        Restoring, Preparing, Resetting, Verifying, is AwaitingConfirmation, is Unknown -> true
        else -> false
    }
}

internal class FinancialResetViewModel(
    private val sessionUid: String,
    private val repository: FinancialResetRepository,
    private val localWritePending: () -> Boolean,
    private val journal: FinancialResetJournal,
    private val finishLocally: suspend (String) -> Unit
) : ViewModel() {
    private val mutable = MutableStateFlow<FinancialResetState>(FinancialResetState.Restoring)
    val state = mutable.asStateFlow()
    private var submitted: FinancialResetReceipt? = null
    private var serverVerified: Boolean? = null

    init { restore() }

    private fun restore() {
        mutable.value = FinancialResetState.Restoring
        viewModelScope.launch {
            try {
                submitted = journal.read(sessionUid)
                val receipt = submitted
                if (receipt == null) mutable.value = FinancialResetState.Idle
                else verifyAndFinish(receipt)
            } catch (failure: Exception) {
                rethrowCancellation(failure)
                mutable.value = FinancialResetState.Unknown("Status reset lokal tidak dapat dibaca. Coba verifikasi lagi.")
            }
        }
    }

    private fun requireReady() {
        if (repository.currentUid() != sessionUid) throw ResetBlocked("Sesi akun berubah. Reset tidak dapat dilanjutkan.")
        if (localWritePending()) throw ResetBlocked("Masih ada penulisan lokal yang belum dikonfirmasi. Selesaikan terlebih dahulu.")
    }

    fun prepare() {
        if (state.value.locked || submitted != null) return
        mutable.value = FinancialResetState.Preparing
        viewModelScope.launch {
            try {
                requireReady()
                val plan = withTimeout(15_000) { repository.prepare() }
                requireReady()
                if (plan.uid != sessionUid) throw ResetBlocked("Sesi akun berubah. Reset tidak dapat dilanjutkan.")
                mutable.value = FinancialResetState.AwaitingConfirmation(plan)
            } catch (failure: Exception) { failBeforeCommit(failure) }
        }
    }

    fun input(value: String) {
        val current = state.value as? FinancialResetState.AwaitingConfirmation ?: return
        mutable.value = current.copy(input = value.take(32))
    }

    fun cancel() {
        if (state.value is FinancialResetState.AwaitingConfirmation) mutable.value = FinancialResetState.Idle
    }

    fun canConfirm(current: FinancialResetState.AwaitingConfirmation) = current.input == "RESET" &&
        current.plan.blocker == null && current.plan.uid == sessionUid && repository.currentUid() == sessionUid &&
        runCatching { !localWritePending() }.getOrDefault(false)

    fun confirm() {
        val current = state.value as? FinancialResetState.AwaitingConfirmation ?: return
        if (!canConfirm(current)) return
        mutable.value = FinancialResetState.Resetting
        viewModelScope.launch {
            val plan = current.plan
            try {
                requireReady()
                withTimeout(15_000) { repository.recheck(plan) }
                requireReady()
            } catch (failure: Exception) { failBeforeCommit(failure); return@launch }
            val receipt = try {
                plan.receipt().also { journal.write(it) }
            } catch (failure: Exception) {
                rethrowCancellation(failure)
                mutable.value = FinancialResetState.Unknown("Status reset tidak dapat disimpan. Tidak ada reset yang dikirim. Periksa status lokal sebelum mencoba kembali.")
                return@launch
            }
            submitted = receipt
            try {
                requireReady()
                withTimeout(30_000) { repository.commit(plan) }
            } catch (failure: Exception) {
                rethrowCancellation(failure)
                val rejection = generateSequence<Throwable>(failure) { it.cause }.firstNotNullOfOrNull(::rejectionMessage)
                if (rejection != null) {
                    try {
                        journal.clear(receipt.uid)
                        submitted = null
                        mutable.value = FinancialResetState.Failed(rejection)
                    } catch (cleanup: Exception) {
                        rethrowCancellation(cleanup)
                        mutable.value = FinancialResetState.Unknown("Reset ditolak, tetapi status lokal belum dapat dibersihkan.")
                    }
                    return@launch
                }
            }
            verifyAndFinish(receipt)
        }
    }

    private fun rejectionMessage(cause: Throwable): String? = when (cause) {
        is ResetBlocked -> cause.message
        is FirebaseFirestoreException -> when (cause.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Aturan server menolak reset. Tidak ada data yang dihapus."
            FirebaseFirestoreException.Code.ABORTED -> "Data berubah. Tinjau kembali ringkasan sebelum melakukan reset."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED, FirebaseFirestoreException.Code.INVALID_ARGUMENT,
            FirebaseFirestoreException.Code.FAILED_PRECONDITION, FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Server menolak reset atomik. Tidak ada data yang dihapus."
            else -> null
        }
        else -> null
    }

    fun retryVerification() {
        if (state.value !is FinancialResetState.Unknown) return
        val receipt = submitted ?: return restore()
        mutable.value = FinancialResetState.Verifying
        viewModelScope.launch { verifyAndFinish(receipt) }
    }

    private suspend fun verifyAndFinish(receipt: FinancialResetReceipt) {
        mutable.value = FinancialResetState.Verifying
        try {
            requireReady()
            check(receipt.uid == sessionUid)
            val newData = serverVerified ?: withTimeout(15_000) { repository.verify(receipt) }.also { serverVerified = it }
            withTimeout(30_000) { finishLocally(receipt.uid) }
            journal.clear(receipt.uid)
            submitted = null
            serverVerified = null
            mutable.value = FinancialResetState.Success(newData)
        } catch (failure: Exception) {
            rethrowCancellation(failure)
            mutable.value = FinancialResetState.Unknown(if (serverVerified == null)
                "Hasil reset di server belum dapat dipastikan. Verifikasi lagi tanpa mengirim ulang reset."
                else "Reset server terverifikasi, tetapi pembersihan atau sinkronisasi perangkat belum selesai.")
        }
    }

    private fun failBeforeCommit(failure: Exception) {
        rethrowCancellation(failure)
        mutable.value = FinancialResetState.Failed((failure as? ResetBlocked)?.message ?:
            "Data server tidak dapat diperiksa. Tidak ada data yang dihapus.")
    }

    private fun rethrowCancellation(failure: Exception) {
        if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
    }
}
