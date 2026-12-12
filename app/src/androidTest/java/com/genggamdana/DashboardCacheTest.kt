package com.genggamdana

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.genggamdana.data.dashboard.*
import com.genggamdana.data.onboarding.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DashboardCacheTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun snapshot(uid: String, cash: Long, digital: Long = 0) = DashboardSnapshot(uid, "Nama $uid",
        listOf(InitialWallet("cash", WalletType.Cash, cash), InitialWallet("bca", WalletType.Bank, digital)))

    @Test fun replacementIsScopedToUidAndFailedRefreshPreservesCache() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, DashboardDatabase::class.java).build()
        try {
            val dao = db.dashboardDao()
            dao.replace(snapshot("first", 12000, 345000))
            dao.replace(snapshot("second", 900))
            assertNull(dao.observeSnapshot("unknown").first())
            assertEquals(357000L, dao.observeSnapshot("first").first()!!.totals.overall)
            dao.replace(DashboardSnapshot("first", "Nama baru", listOf(InitialWallet("cash", WalletType.Cash, 0))))
            assertEquals(1, dao.observeSnapshot("first").first()!!.wallets.size)
            assertEquals(900L, dao.observeSnapshot("second").first()!!.totals.cash)
            val failing = CachedDashboardRepository(dao, DashboardRemoteSource { error("offline") })
            try { failing.refresh("second"); fail("Refresh should fail") } catch (_: IllegalStateException) { }
            assertEquals(900L, failing.observe("second").first()!!.totals.overall)
            val wrongUid = CachedDashboardRepository(dao, DashboardRemoteSource { snapshot("first", 999) })
            try { wrongUid.refresh("second"); fail("UID mismatch should fail") } catch (_: IllegalArgumentException) { }
            assertEquals(900L, dao.observeSnapshot("second").first()!!.totals.overall)
            val invalid = CachedDashboardRepository(dao, DashboardRemoteSource { snapshot("second", Long.MAX_VALUE, 1) })
            try { invalid.refresh("second"); fail("Overflow should fail") } catch (_: ArithmeticException) { }
            assertEquals(900L, dao.observeSnapshot("second").first()!!.totals.overall)
        } finally { db.close() }
    }

    @Test fun serverSnapshotPersistsAcrossDatabaseReopen() = runBlocking {
        val name = "dashboard-test-${System.nanoTime()}.db"
        var db = Room.databaseBuilder(context, DashboardDatabase::class.java, name).build()
        try {
            val expected = snapshot("first", 12000, 345000)
            CachedDashboardRepository(db.dashboardDao(), DashboardRemoteSource { expected }).refresh("first")
            db.close()
            db = Room.databaseBuilder(context, DashboardDatabase::class.java, name).build()
            assertEquals(expected.copy(wallets = expected.wallets.sortedBy { it.providerId }), db.dashboardDao().observeSnapshot("first").first())
            assertNull(db.dashboardDao().observeSnapshot("second").first())
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
