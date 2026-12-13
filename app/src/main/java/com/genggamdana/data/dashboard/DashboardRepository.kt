package com.genggamdana.data.dashboard

import com.genggamdana.data.onboarding.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

data class DashboardSnapshot(val uid: String, val displayName: String, val wallets: List<InitialWallet>,
    val transactions: List<com.genggamdana.data.transactions.ManualTransaction> = emptyList()) {
    fun walletBalance(id: String): Long = com.genggamdana.data.transactions.TransactionMath.balance(
        wallets.single { it.providerId == id }.openingBalance, id, transactions)
    val totals: BalanceTotals get() {
        val cash = wallets.filter { it.type == WalletType.Cash }.fold(java.math.BigInteger.ZERO) { sum, wallet ->
            sum + java.math.BigInteger.valueOf(walletBalance(wallet.providerId)) }
        val digital = wallets.filter { it.type != WalletType.Cash }.fold(java.math.BigInteger.ZERO) { sum, wallet ->
            sum + java.math.BigInteger.valueOf(walletBalance(wallet.providerId)) }
        return BalanceTotals(digital.longValueExact(), cash.longValueExact(), (digital + cash).longValueExact())
    }

    fun validate() {
        require(uid.isNotBlank())
        OnboardingValidation.validate(OnboardingSubmission(displayName, wallets))
        require(wallets.single { it.providerId == "cash" }.active)
        require(transactions.all { tx -> wallets.any { it.providerId == tx.walletId } &&
            (tx.destinationWalletId == null || wallets.any { it.providerId == tx.destinationWalletId }) })
        require(transactions.map { it.transactionId }.distinct().size == transactions.size)
        transactions.forEach { require(it.ownerUid == uid); it.validate() }
        totals
        com.genggamdana.data.transactions.TransactionMath.monthly(transactions, "income")
        com.genggamdana.data.transactions.TransactionMath.monthly(transactions, "expense")
    }
}

interface DashboardRepository {
    fun observe(uid: String): Flow<DashboardSnapshot?>
    suspend fun refresh(uid: String)
    suspend fun save(item: com.genggamdana.data.transactions.ManualTransaction) { error("Unavailable") }
    suspend fun mutate(original: com.genggamdana.data.transactions.ManualTransaction,
        replacement: com.genggamdana.data.transactions.ManualTransaction?) { error("Unavailable") }
    fun categories(uid: String): Flow<List<com.genggamdana.data.categories.CustomCategory>> = kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun refreshCategories(uid: String) {}
    suspend fun saveCategory(original: com.genggamdana.data.categories.CustomCategory?, desired: com.genggamdana.data.categories.CustomCategory) { error("Unavailable") }
    suspend fun saveWallet(uid: String, original: InitialWallet?, desired: InitialWallet) { error("Unavailable") }
    fun budgets(uid: String): Flow<List<com.genggamdana.data.budgets.MonthlyBudget>> = kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun refreshBudgets(uid: String) { error("Unavailable") }
    suspend fun saveBudget(uid: String, monthId: String, limit: Long?) { error("Unavailable") }
    fun beginSession(uid: String) {}
    fun endSession(uid: String) {}
}

fun interface DashboardRemoteSource {
    suspend fun load(uid: String): DashboardSnapshot
}

class CachedDashboardRepository(
    private val dao: DashboardDao,
    private val remote: DashboardRemoteSource,
    private val writer: (suspend (com.genggamdana.data.transactions.ManualTransaction) -> Unit)? = null,
    private val mutator: (suspend (com.genggamdana.data.transactions.ManualTransaction,
        com.genggamdana.data.transactions.ManualTransaction?) -> Unit)? = null,
    private val categorySource: com.genggamdana.data.categories.FirestoreCategories? = null,
    private val walletSource: com.genggamdana.data.wallets.FirestoreWallets? = null,
    private val budgetSource: com.genggamdana.data.budgets.FirestoreBudgets? = null
) : DashboardRepository {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val mutex = kotlinx.coroutines.sync.Mutex()
    @Volatile private var generation = 0L
    @Volatile private var activeUid: String? = null
    private var cleanup: kotlinx.coroutines.Job? = null

    override fun beginSession(uid: String) { generation++; activeUid = uid }
    override fun endSession(uid: String) {
        generation++
        activeUid = null
        cleanup = scope.launch {
            mutex.lock()
            try { dao.clear(uid) } finally { mutex.unlock() }
        }
    }

    override suspend fun save(item: com.genggamdana.data.transactions.ManualTransaction) {
        check(activeUid == item.ownerUid)
        item.validate()
        requireNotNull(writer).invoke(item)
    }
    override suspend fun mutate(original: com.genggamdana.data.transactions.ManualTransaction,
        replacement: com.genggamdana.data.transactions.ManualTransaction?) {
        check(activeUid == original.ownerUid)
        requireNotNull(mutator).invoke(original, replacement)
    }
    override suspend fun saveWallet(uid: String, original: InitialWallet?, desired: InitialWallet) {
        check(activeUid == uid)
        requireNotNull(walletSource).save(uid, original, desired)
    }
    override fun budgets(uid: String) = dao.observeBudgets(uid)
    override suspend fun saveBudget(uid: String, monthId: String, limit: Long?) {
        check(activeUid == uid)
        requireNotNull(budgetSource).save(uid, monthId, limit)
    }
    override suspend fun refreshBudgets(uid: String) {
        val token = generation
        cleanup?.join()
        check(activeUid == uid && token == generation)
        // Network work is independent of the dashboard mutex: a budget failure must not block balances.
        val items = requireNotNull(budgetSource).load(uid)
        mutex.lock()
        try {
            check(activeUid == uid && token == generation)
            dao.replaceBudgets(uid, items)
        } finally { mutex.unlock() }
    }
    override fun categories(uid: String) = dao.observeCategories(uid)
    override suspend fun saveCategory(original: com.genggamdana.data.categories.CustomCategory?, desired: com.genggamdana.data.categories.CustomCategory) {
        check(activeUid == desired.ownerUid)
        requireNotNull(categorySource).save(original, desired)
    }
    override suspend fun refreshCategories(uid: String) {
        val token = generation
        cleanup?.join()
        mutex.lock()
        try {
            check(activeUid == uid && token == generation)
            val items = requireNotNull(categorySource).load(uid)
            check(activeUid == uid && token == generation)
            dao.replaceCategories(uid, items)
        } finally { mutex.unlock() }
    }
    override fun observe(uid: String): Flow<DashboardSnapshot?> {
        require(uid.isNotBlank())
        return dao.observeSnapshot(uid)
    }

    override suspend fun refresh(uid: String) {
        require(uid.isNotBlank())
        val token = generation
        cleanup?.join()
        mutex.lock()
        try {
            check(token == generation) { "Session expired" }
            val snapshot = remote.load(uid)
            require(snapshot.uid == uid)
            snapshot.validate()
            check(token == generation) { "Session expired" }
            dao.replace(snapshot)
        } finally { mutex.unlock() }
    }
}
