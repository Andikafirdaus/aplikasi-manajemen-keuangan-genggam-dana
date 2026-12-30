package com.genggamdana.data.dashboard

import com.genggamdana.data.transactions.createTelegramReceipt
import com.genggamdana.data.transactions.missingTelegramReceipt
import com.genggamdana.data.transactions.telegramReceiptRef
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.TransactionOptions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

internal class ResetBlocked(message: String) : Exception(message)

internal data class FinancialResetPlan(
    val uid: String,
    val transactions: Map<String, Map<String, Any>>,
    val wallets: Map<String, Map<String, Any>>,
    val budgets: Map<String, Map<String, Any>>,
    val missingTelegramReceipts: Set<String> = emptySet()
) {
    val walletUpdates: Set<String> get() = wallets.filterValues { it["openingBalance"] != 0L }.keys
    val mutationCount: Int get() = transactions.size + budgets.size + walletUpdates.size + missingTelegramReceipts.size
    // Receipt creates additionally check exists() and existsAfter() on the original transaction.
    val ruleAccessEstimate: Int get() = mutationCount + 2 * missingTelegramReceipts.size

    fun receipt() = FinancialResetReceipt(uid, transactions.keys.toSet(), budgets.keys.toSet(), wallets.keys.toSet())

    val blocker: String? get() = when {
        wallets["cash"]?.get("active") != true -> "Sumber dana tunai aktif tidak dapat diverifikasi. Tidak ada data yang diubah."
        wallets.values.any { ((it["openingBalance"] as? Long) ?: -1L) < 0L } ->
            "Saldo awal sumber dana tidak valid. Tidak ada data yang diubah."
        transactions.size + wallets.size + budgets.size > MAX_RESET_DOCUMENTS -> VOLUME_BLOCKER
        mutationCount > MAX_RESET_WRITES ->
            "Reset dibatasi hingga $MAX_RESET_WRITES mutasi, termasuk penanda Telegram. Tidak ada data yang diubah."
        ruleAccessEstimate > MAX_RESET_RULE_ACCESSES ->
            "Reset melebihi batas akses aturan server, termasuk penanda Telegram. Tidak ada data yang diubah."
        listOf(transactions, wallets, budgets).any { collection ->
            collection.any { (id, fields) -> id.toByteArray(Charsets.UTF_8).size > 256 || !boundedDocument(fields) }
        } ->
            "Ada dokumen di luar batas ukuran reset atomik. Tidak ada data yang dihapus."
        else -> null
    }
}

internal const val MAX_RESET_DOCUMENTS = 100
// Conservative app limit: each mutation can evaluate an owns(uid) lookup. Firestore's
// rule-access budget is distinct from its write limit; do not assume lookup caching.
internal const val MAX_RESET_WRITES = 20
private const val MAX_RESET_RULE_ACCESSES = 20
// Current schemas use small scalar fields only. Refuse unexpected shapes/sizes rather than guessing
// the cost of deleting their index entries within Firestore's 10 MiB request limit.
private fun boundedDocument(fields: Map<String, Any>) = fields.size <= 8 && fields.all { (key, value) ->
    key.length <= 32 && when (value) {
        is String -> value.toByteArray(Charsets.UTF_8).size <= 2_048
        is Long, is Boolean, is com.google.firebase.Timestamp -> true
        else -> false
    }
}

private const val VOLUME_BLOCKER = "Data melebihi batas 100 dokumen untuk reset atomik. Tidak ada data yang dihapus."

internal interface FinancialResetRepository {
    fun currentUid(): String?
    suspend fun prepare(): FinancialResetPlan
    suspend fun recheck(plan: FinancialResetPlan)
    suspend fun commit(plan: FinancialResetPlan)
    /** True if new financial records were found after the verified reset. */
    suspend fun verify(receipt: FinancialResetReceipt): Boolean
}

internal class FirestoreFinancialResetRepository(private val firestore: FirebaseFirestore, private val auth: FirebaseAuth) : FinancialResetRepository {
    override fun currentUid() = auth.currentUser?.uid

    private fun requireSession(uid: String) {
        if (currentUid() != uid) throw ResetBlocked("Sesi akun berubah. Reset tidak dapat dilanjutkan.")
    }

    private fun user(uid: String) = firestore.collection("users").document(uid)

    private suspend fun read(uid: String, includeTelegramReceipts: Boolean = false): FinancialResetPlan {
        suspend fun collection(name: String): Map<String, Map<String, Any>> {
            requireSession(uid)
            val result = user(uid).collection(name).limit(MAX_RESET_DOCUMENTS + 1L).get(Source.SERVER).await()
            if (result.metadata.isFromCache || result.metadata.hasPendingWrites()) {
                throw ResetBlocked("Data server belum siap atau masih ada penulisan lokal yang tertunda.")
            }
            return result.documents.associate { it.id to requireNotNull(it.data) }
        }
        val result = FinancialResetPlan(uid, collection("transactions"), collection("wallets"), collection("budgets"))
        val missing = mutableSetOf<String>()
        if (includeTelegramReceipts && result.blocker == null) {
            for (id in result.transactions.keys) {
                val reference = telegramReceiptRef(user(uid), id) ?: continue
                requireSession(uid)
                if (!receiptExistsOnServer(reference)) missing += id
            }
        }
        requireSession(uid)
        return result.copy(missingTelegramReceipts = missing)
    }

    private suspend fun requireNoPendingWrites() {
        // A queued write must not be allowed to appear in the confirmed plan later.
        try { withTimeout(2_000) { firestore.waitForPendingWrites().await() } }
        catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            throw ResetBlocked("Masih ada penulisan lokal yang tertunda atau server tidak dapat dihubungi.")
        }
    }

    override suspend fun prepare(): FinancialResetPlan {
        val uid = currentUid() ?: throw ResetBlocked("Masuk kembali sebelum menyiapkan reset.")
        requireNoPendingWrites()
        return read(uid, includeTelegramReceipts = true)
    }

    override suspend fun recheck(plan: FinancialResetPlan) {
        plan.blocker?.let { throw ResetBlocked(it) }
        requireSession(plan.uid)
        requireNoPendingWrites()
        if (read(plan.uid, includeTelegramReceipts = true) != plan) {
            throw ResetBlocked("Data berubah. Tinjau kembali ringkasan sebelum melakukan reset.")
        }
    }

    override suspend fun commit(plan: FinancialResetPlan) {
        plan.blocker?.let { throw ResetBlocked(it) }
        requireSession(plan.uid)
        if (plan.mutationCount == 0) return
        val root = user(plan.uid)
        val options = TransactionOptions.Builder().setMaxAttempts(1).build()
        firestore.runTransaction(options) { tx ->
            requireSession(plan.uid)
            fun matching(name: String, expected: Map<String, Map<String, Any>>): List<DocumentSnapshot> = expected.map { (id, fields) ->
                tx.get(root.collection(name).document(id)).also {
                    if (it.data != fields) throw ResetBlocked("Data berubah. Tinjau kembali ringkasan sebelum melakukan reset.")
                }
            }
            val transactions = matching("transactions", plan.transactions)
            val budgets = matching("budgets", plan.budgets)
            val wallets = matching("wallets", plan.wallets)
            val missing = transactions.mapNotNull { tx.missingTelegramReceipt(root, it.id) }
            if (missing.map { it.id }.toSet() != plan.missingTelegramReceipts) {
                throw ResetBlocked("Penanda Telegram berubah. Tinjau kembali ringkasan sebelum reset.")
            }
            requireSession(plan.uid)
            missing.forEach { tx.createTelegramReceipt(it) }
            (transactions + budgets).forEach { tx.delete(it.reference) }
            val walletUpdates = plan.walletUpdates
            wallets.filter { it.id in walletUpdates }.forEach { tx.update(it.reference, "openingBalance", 0L) }
            Unit
        }.await()
    }

    private suspend fun receiptExistsOnServer(reference: DocumentReference): Boolean {
        val snapshot = reference.get(Source.SERVER).await()
        if (snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites()) {
            throw ResetBlocked("Penanda Telegram belum dapat diverifikasi dari server.")
        }
        return snapshot.exists()
    }

    override suspend fun verify(receipt: FinancialResetReceipt): Boolean {
        val current = read(receipt.uid)
        if (current.transactions.size > MAX_RESET_DOCUMENTS || current.budgets.size > MAX_RESET_DOCUMENTS ||
            current.wallets.size > MAX_RESET_DOCUMENTS ||
            current.transactions.keys.any { it in receipt.transactionIds } ||
            current.budgets.keys.any { it in receipt.budgetIds } ||
            current.wallets["cash"]?.get("active") != true ||
            receipt.walletIds.any { current.wallets[it]?.get("openingBalance") != 0L }) {
            throw ResetBlocked("Hasil reset belum dapat dipastikan atau data berubah. Periksa kembali dari server.")
        }
        for (id in receipt.transactionIds) {
            val marker = telegramReceiptRef(user(receipt.uid), id) ?: continue
            requireSession(receipt.uid)
            if (!receiptExistsOnServer(marker)) throw ResetBlocked("Penanda Telegram belum ditemukan di server.")
        }
        requireSession(receipt.uid)
        return current.transactions.isNotEmpty() || current.budgets.isNotEmpty() || current.wallets.keys != receipt.walletIds
    }
}