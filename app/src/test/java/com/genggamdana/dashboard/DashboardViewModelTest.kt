package com.genggamdana.dashboard

import com.genggamdana.data.dashboard.*
import com.genggamdana.data.onboarding.*
import com.genggamdana.ui.dashboard.DashboardViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
    private class Fake : DashboardRepository {
        val cache = mutableMapOf<String, MutableStateFlow<DashboardSnapshot?>>()
        var failure = false
        var gate: CompletableDeferred<Unit>? = null
        var refreshes = 0
        override fun observe(uid: String) = cache.getOrPut(uid) { MutableStateFlow(null) }
        override suspend fun refresh(uid: String) {
            refreshes++
            gate?.await()
            check(!failure)
        }
    }

    @Test fun cacheSurvivesNetworkFailureRetryAndUidSwitchClearsOldBalance() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = Fake()
            repo.observe("first").value = DashboardSnapshot("first", "Nama", listOf(InitialWallet("cash", WalletType.Cash, 12000)))
            repo.failure = true
            val vm = DashboardViewModel(repo)
            vm.bind("first"); runCurrent()
            assertEquals(12000L, vm.state.value.snapshot!!.totals.cash)
            assertTrue(vm.state.value.error)
            repo.failure = false
            repo.gate = CompletableDeferred()
            vm.retry(); vm.retry(); runCurrent()
            assertEquals(2, repo.refreshes)
            vm.bind("second")
            assertNull(vm.state.value.snapshot)
            runCurrent()
            repo.gate!!.complete(Unit); runCurrent()
            assertEquals("second", vm.state.value.uid)
            assertNull(vm.state.value.snapshot)
            assertTrue(vm.state.value.synced)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun totalsUseExactLongArithmeticAndZeroIsValid() {
        val snapshot = DashboardSnapshot("uid", "Nama", listOf(
            InitialWallet("cash", WalletType.Cash, 0),
            InitialWallet("bca", WalletType.Bank, 1234567),
            InitialWallet("dana", WalletType.Ewallet, 89000)))
        snapshot.validate()
        assertEquals(BalanceTotals(1323567, 0, 1323567), snapshot.totals)
    }
}
