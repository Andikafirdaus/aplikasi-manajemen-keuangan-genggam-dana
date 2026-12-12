package com.genggamdana.data.dashboard

import com.genggamdana.data.onboarding.*
import kotlinx.coroutines.flow.Flow

data class DashboardSnapshot(val uid: String, val displayName: String, val wallets: List<InitialWallet>) {
    val totals: BalanceTotals get() = OnboardingValidation.totals(wallets)

    fun validate() {
        require(uid.isNotBlank())
        OnboardingValidation.validate(OnboardingSubmission(displayName, wallets))
    }
}

interface DashboardRepository {
    fun observe(uid: String): Flow<DashboardSnapshot?>
    suspend fun refresh(uid: String)
}

fun interface DashboardRemoteSource {
    suspend fun load(uid: String): DashboardSnapshot
}

class CachedDashboardRepository(
    private val dao: DashboardDao,
    private val remote: DashboardRemoteSource
) : DashboardRepository {
    override fun observe(uid: String): Flow<DashboardSnapshot?> {
        require(uid.isNotBlank())
        return dao.observeSnapshot(uid)
    }

    override suspend fun refresh(uid: String) {
        require(uid.isNotBlank())
        val snapshot = remote.load(uid)
        require(snapshot.uid == uid)
        snapshot.validate()
        dao.replace(snapshot)
    }
}
