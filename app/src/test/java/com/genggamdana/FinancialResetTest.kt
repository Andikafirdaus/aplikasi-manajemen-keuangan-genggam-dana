package com.genggamdana

import com.genggamdana.data.dashboard.*
import com.genggamdana.ui.screens.FinancialResetState
import com.genggamdana.ui.screens.FinancialResetViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FinancialResetTest {
    private val plan = FinancialResetPlan("owner",
        listOf("income", "expense", "transfer").associateWith { mapOf("type" to it) },
        mapOf("cash" to mapOf("active" to true, "openingBalance" to 250L),
            "bca" to mapOf("active" to false, "openingBalance" to 250L)),
        mapOf("2026-12" to mapOf("limitAmount" to 100L)))

    private class MemoryJournal : FinancialResetJournal {
        private val entries = mutableMapOf<String, FinancialResetReceipt>()
        override suspend fun read(uid: String) = entries[uid]
        var writeFailure = false
        override suspend fun write(receipt: FinancialResetReceipt) {
            if (writeFailure) throw java.io.IOException("Journal unavailable")
            entries[receipt.uid] = receipt
        }
        override suspend fun clear(uid: String) { entries.remove(uid) }
    }

    private class Fake(private val original: FinancialResetPlan) : FinancialResetRepository {
        var uid: String? = original.uid
        var records = original
        var offline = false
        var unknownCommit = false
        var offlineVerification = false
        var commits = 0
        val categories = listOf("custom_food")
        val otherAccount = original.copy(uid = "partner")
        val commitStarted = CompletableDeferred<Unit>()
        var pauseCommit: CompletableDeferred<Unit>? = null
        override fun currentUid() = uid
        override suspend fun prepare(): FinancialResetPlan {
            if (offline) error("offline")
            return records
        }
        override suspend fun recheck(plan: FinancialResetPlan) {
            if (plan != records || uid != plan.uid) throw ResetBlocked("Data berubah")
        }
        override suspend fun commit(plan: FinancialResetPlan) {
            commits++
            commitStarted.complete(Unit)
            pauseCommit?.await()
            records = records.copy(transactions = records.transactions - plan.transactions.keys,
                budgets = records.budgets - plan.budgets.keys,
                wallets = records.wallets.mapValues { (_, fields) -> fields + ("openingBalance" to 0L) })
            if (unknownCommit) error("acknowledgement lost")
        }
        override suspend fun verify(receipt: FinancialResetReceipt): Boolean {
            if (offlineVerification) error("offline")
            check(receipt.walletIds.all { records.wallets[it]?.get("openingBalance") == 0L } &&
                records.transactions.keys.none { it in receipt.transactionIds } &&
                records.budgets.keys.none { it in receipt.budgetIds })
            return records.transactions.isNotEmpty()
        }
    }

    @Test fun confirmationIsExactAndSuccessfulResetPreservesWalletsAndOtherAccount() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake(plan)
            val drafts = mutableSetOf("owner", "partner")
            val vm = FinancialResetViewModel("owner", fake, { false }, MemoryJournal()) { drafts.remove(it) }
            runCurrent()
            vm.prepare(); advanceUntilIdle()
            vm.input("reset"); vm.confirm(); advanceUntilIdle()
            assertEquals(0, fake.commits)
            vm.input("RESET"); vm.confirm(); vm.confirm(); advanceUntilIdle()
            assertEquals(1, fake.commits)
            assertEquals(FinancialResetState.Success(false), vm.state.value)
            assertTrue(fake.records.transactions.isEmpty())
            assertTrue(fake.records.budgets.isEmpty())
            assertEquals(plan.wallets.mapValues { (_, fields) -> fields + ("openingBalance" to 0L) }, fake.records.wallets)
            assertEquals(listOf("custom_food"), fake.categories)
            assertEquals(plan.transactions, fake.otherAccount.transactions)
            assertEquals(setOf("partner"), drafts)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun ambiguousCommitOnlyRetriesVerificationAndPreservesNewTransactions() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake(plan).apply {
                unknownCommit = true
                offlineVerification = true
                pauseCommit = CompletableDeferred()
            }
            val cleared = mutableListOf<String>()
            val vm = FinancialResetViewModel("owner", fake, { false }, MemoryJournal()) { cleared += it }
            runCurrent()
            vm.prepare(); advanceUntilIdle(); vm.input("RESET"); vm.confirm(); runCurrent()
            assertTrue(fake.commitStarted.isCompleted)
            fake.records = fake.records.copy(transactions = fake.records.transactions + ("new" to mapOf("type" to "expense")))
            fake.pauseCommit?.complete(Unit)
            advanceUntilIdle()
            assertTrue(vm.state.value is FinancialResetState.Unknown)
            assertTrue(cleared.isEmpty())
            vm.prepare(); vm.confirm(); advanceUntilIdle()
            assertEquals(1, fake.commits)
            fake.offlineVerification = false
            vm.retryVerification(); advanceUntilIdle()
            assertEquals(FinancialResetState.Success(true), vm.state.value)
            assertEquals(setOf("new"), fake.records.transactions.keys)
            assertEquals(listOf("owner"), cleared)
            assertEquals(1, fake.commits)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun reopeningRestoresOnlyOwnReceiptAndNeverSubmitsAgain() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val journal = MemoryJournal()
            val ownerReceipt = plan.receipt()
            val partnerReceipt = ownerReceipt.copy(uid = "partner")
            journal.write(ownerReceipt)
            journal.write(partnerReceipt)
            val fake = Fake(plan)
            val cleaned = mutableListOf<String>()
            val reopened = FinancialResetViewModel("owner", fake, { false }, journal) { cleaned += it }
            advanceUntilIdle()
            assertTrue(reopened.state.value is FinancialResetState.Unknown)
            assertEquals(ownerReceipt, journal.read("owner"))
            assertTrue(cleaned.isEmpty())
            assertEquals(0, fake.commits)

            fake.records = plan.copy(transactions = emptyMap(), budgets = emptyMap(),
                wallets = plan.wallets.mapValues { (_, fields) -> fields + ("openingBalance" to 0L) })
            val recovered = FinancialResetViewModel("owner", fake, { false }, journal) { cleaned += it }
            advanceUntilIdle()
            assertEquals(FinancialResetState.Success(false), recovered.state.value)
            assertEquals(0, fake.commits)
            assertEquals(listOf("owner"), cleaned)
            assertNull(journal.read("owner"))
            assertEquals(partnerReceipt, journal.read("partner"))
        } finally { Dispatchers.resetMain() }
    }

    @Test fun journalWriteFailurePreventsCommit() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake(plan)
            val journal = MemoryJournal().apply { writeFailure = true }
            val vm = FinancialResetViewModel("owner", fake, { false }, journal) { error("Must not run") }
            runCurrent()
            vm.prepare(); advanceUntilIdle()
            vm.input("RESET"); vm.confirm(); advanceUntilIdle()
            assertEquals(0, fake.commits)
            assertTrue(vm.state.value is FinancialResetState.Unknown)
            assertNull(journal.read("owner"))
        } finally { Dispatchers.resetMain() }
    }

    @Test fun legacyTelegramReceiptsCountAgainstWritesAndRuleAccesses() {
        val legacyIds = (1..5).map { "tg_101_$it" }.toSet()
        val mixed = plan.copy(transactions = legacyIds.associateWith { mapOf("type" to "income") },
            budgets = emptyMap(), wallets = plan.wallets.mapValues { (_, fields) -> fields + ("openingBalance" to 0L) },
            missingTelegramReceipts = legacyIds)
        assertEquals(10, mixed.mutationCount)
        assertEquals(20, mixed.ruleAccessEstimate)
        assertNull(mixed.blocker)
        val extra = mixed.copy(budgets = plan.budgets)
        assertEquals(11, extra.mutationCount)
        assertEquals(21, extra.ruleAccessEstimate)
        assertNotNull(extra.blocker)
        assertNull(extra.copy(missingTelegramReceipts = emptySet()).blocker)
    }

    @Test fun writeLimitIncludesWalletsThatNeedAnUpdate() {
        val atLimit = plan.copy(transactions = (1..17).associate { "tx$it" to mapOf("type" to "income") })
        assertEquals(20, atLimit.mutationCount)
        assertNull(atLimit.blocker)
        val overLimit = atLimit.copy(budgets = atLimit.budgets + ("2027-01" to mapOf("limitAmount" to 100L)))
        assertEquals(21, overLimit.mutationCount)
        assertNotNull(overLimit.blocker)
        assertEquals(0, plan.copy(transactions = emptyMap(), budgets = emptyMap(),
            wallets = plan.wallets.mapValues { (_, fields) -> fields + ("openingBalance" to 0L) }).mutationCount)
    }

    @Test fun preparationAndConfirmationRejectInvalidBalanceOfflineConflictPendingAndChangedAccount() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake(plan)
            var pending = false
            val vm = FinancialResetViewModel("owner", fake, { pending }, MemoryJournal()) { error("Must not clear drafts") }
            runCurrent()
            fake.offline = true
            vm.prepare(); advanceUntilIdle()
            assertTrue(vm.state.value is FinancialResetState.Failed)
            fake.offline = false
            pending = true
            vm.prepare(); advanceUntilIdle()
            assertTrue(vm.state.value is FinancialResetState.Failed)
            pending = false
            fake.records = plan.copy(wallets = plan.wallets + ("bca" to mapOf("active" to false, "openingBalance" to -5L)))
            vm.prepare(); advanceUntilIdle()
            assertNotNull((vm.state.value as FinancialResetState.AwaitingConfirmation).plan.blocker)
            vm.input("RESET"); vm.confirm(); advanceUntilIdle(); vm.cancel()
            fake.records = plan
            vm.prepare(); advanceUntilIdle(); vm.input("RESET")
            fake.uid = "partner"
            vm.confirm(); advanceUntilIdle()
            assertEquals(0, fake.commits)
            fake.uid = "owner"
            fake.records = plan.copy(budgets = emptyMap())
            vm.confirm(); advanceUntilIdle()
            assertTrue(vm.state.value is FinancialResetState.Failed)
            assertEquals(0, fake.commits)
        } finally { Dispatchers.resetMain() }
    }
}
