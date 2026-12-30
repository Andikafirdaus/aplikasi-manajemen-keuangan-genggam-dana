package com.genggamdana.reminders

import com.genggamdana.data.dashboard.DashboardRepository
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletType
import com.genggamdana.data.reminders.MonthlyRecapReminder
import com.genggamdana.data.transactions.*
import com.genggamdana.ui.statistics.*
import com.genggamdana.ui.transactions.TransactionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class Release130LogicTest {
    private val snapshot = DashboardSnapshot("account", "Test", listOf(InitialWallet("cash", WalletType.Cash, 1000),
        InitialWallet("bca", WalletType.Bank, 100, active = false)))

    @Test fun draftIsScopedAndRetryReusesIdAfterRecreation() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val store = object : TransactionDraftStore {
                val entries = mutableMapOf<Pair<String, String>, TransactionDraft>()
                override fun read(uid: String, type: String) = entries[uid to type]
                override fun write(uid: String, type: String, draft: TransactionDraft?) {
                    if (draft == null) entries.remove(uid to type) else entries[uid to type] = draft
                }
            }
            val repo = object : DashboardRepository {
                val attempted = mutableListOf<ManualTransaction>()
                override fun observe(uid: String) = flowOf(snapshot)
                override suspend fun refresh(uid: String) = Unit
                override suspend fun save(item: ManualTransaction) {
                    attempted += item
                    if (attempted.size == 1) error("No acknowledgement")
                }
            }
            val first = TransactionViewModel("account", repo, store)
            first.start("income")
            first.edit(wallet = "cash", amount = "500", time = Instant.parse("2025-03-01T05:30:00Z"), note = "OCR applied")
            assertTrue(repo.attempted.isEmpty())
            assertEquals(1100L, snapshot.totals.overall)
            val other = TransactionViewModel("other", repo, store)
            other.start("income"); assertEquals("", other.state.value.amount)
            val recreated = TransactionViewModel("account", repo, store)
            recreated.start("expense"); assertEquals("", recreated.state.value.note)
            recreated.start("income"); assertEquals("OCR applied", recreated.state.value.note)
            recreated.save(snapshot); recreated.save(snapshot); advanceUntilIdle()
            assertEquals(1, repo.attempted.size)
            assertNotNull(store.read("account", "income"))
            val afterFailure = TransactionViewModel("account", repo, store)
            afterFailure.start("income"); afterFailure.save(snapshot); advanceUntilIdle()
            assertEquals(listOf(repo.attempted.first(), repo.attempted.first()), repo.attempted)
            assertNull(store.read("account", "income"))
        } finally { Dispatchers.resetMain() }
    }

    @Test fun receiptPreservesSelectedTimeAndRestoredManualDate() {
        val store = object : TransactionDraftStore {
            private var expense: TransactionDraft? = null
            override fun read(uid: String, type: String) = expense
            override fun write(uid: String, type: String, draft: TransactionDraft?) { expense = draft }
        }
        val repo = object : DashboardRepository {
            override fun observe(uid: String) = flowOf(snapshot)
            override suspend fun refresh(uid: String) = Unit
            override suspend fun save(item: ManualTransaction) = Unit
        }
        val vm = TransactionViewModel("account", repo, store)
        vm.start("expense")
        vm.selectTime(LocalTime.of(0, 23))
        vm.applyReceipt(100, LocalDate.of(2026, 12, 25), "Nota")
        assertEquals(Instant.parse("2026-12-24T17:23:00Z"), vm.state.value.time)
        vm.selectDate(LocalDate.of(2026, 12, 30))

        val restored = TransactionViewModel("account", repo, store)
        restored.start("expense")
        assertTrue(restored.state.value.draftSaved)
        assertEquals(Instant.parse("2026-12-29T17:23:00Z"), restored.state.value.time)
        restored.applyReceipt(200, LocalDate.of(2026, 1, 1), "Nota baru")
        assertEquals(Instant.parse("2026-12-29T17:23:00Z"), restored.state.value.time)
        assertEquals("200", restored.state.value.amount)
        assertEquals("Nota baru", restored.state.value.note)
    }

    @Test fun reportUsesWibCutoffAndKeepsTransferOutOfCashFlow() {
        fun tx(id: String, type: String, amount: Long, date: String, category: String = "food", wallet: String = "cash", target: String? = null) =
            ManualTransaction("account", id, type, wallet, amount, category, Instant.parse(date).epochSecond, destinationWalletId = target)
        val rows = listOf(tx("prev", "expense", 40, "2025-02-28T16:59:59Z"),
            tx("income", "income", 500, "2025-02-28T17:00:00Z", "salary"),
            tx("expense", "expense", 150, "2025-03-01T17:00:00Z"),
            tx("other", "expense", 50, "2025-03-02T01:00:00Z", "transport"),
            tx("transfer", "transfer", 250, "2025-03-02T02:00:00Z", "", target = "bca"),
            tx("future", "expense", 999, "2025-03-03T00:00:00Z"),
            tx("next", "expense", 222, "2025-03-31T17:00:00Z"))
        val report = cashFlowReport(rows, YearMonth.of(2025, 3), Instant.parse("2025-03-02T09:00:00Z"))
        assertEquals(4, report.count)
        assertEquals(listOf(500L, 0L), report.dailyIncome.map { it.toLong() })
        assertEquals(listOf(0L, 200L), report.dailyExpense.map { it.toLong() })
        assertEquals(300L, report.net.toLong()); assertEquals(100L, report.average.toLong())
        assertEquals(2, report.highestDay); assertEquals("food", report.categories.first().id)
        assertEquals(0.75, share(report.expense, report.categories.first().total).toDouble(), 0.0)
        assertNull(monthChange(java.math.BigInteger.ZERO, report.expense))
        assertEquals(4.0, monthChange(40.toBigInteger(), report.expense)!!.toDouble(), 0.0)
        val running = snapshot.copy(transactions = rows.take(5))
        assertEquals(350L, running.walletBalance("bca"))
        assertEquals(1360L, running.totals.overall)
    }

    @Test fun recapOnlyDueForPreviousMonthOnFirstDayWib() {
        val due = Instant.parse("2025-04-01T02:00:00Z")
        assertNull(MonthlyRecapReminder.monthDue(due.minusSeconds(1), null))
        assertEquals(YearMonth.of(2025, 3), MonthlyRecapReminder.monthDue(due, null))
        assertNull(MonthlyRecapReminder.monthDue(due.plusSeconds(3600), "2025-03"))
        assertNull(MonthlyRecapReminder.monthDue(due.plusSeconds(86400), null))
    }
}
