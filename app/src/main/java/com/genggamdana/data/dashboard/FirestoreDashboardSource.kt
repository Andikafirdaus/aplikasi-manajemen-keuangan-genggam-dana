package com.genggamdana.data.dashboard

import com.genggamdana.data.transactions.toManualTransaction
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletType
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

class FirestoreDashboardSource(private val firestore: FirebaseFirestore) : DashboardRemoteSource {
    override suspend fun load(uid: String): DashboardSnapshot {
        require(uid.isNotBlank())
        val reference = firestore.collection("users").document(uid)
        val profile = reference.get(Source.SERVER).await()
        check(profile.getBoolean("onboardingCompleted") == true)
        check(profile.getString("currency") == "IDR")
        val wallets = reference.collection("wallets").get(Source.SERVER).await().documents
            .map { it.toInitialWallet() }
        val transactions = reference.collection("transactions").get(Source.SERVER).await().documents
            .map { it.toManualTransaction(uid) }
        return DashboardSnapshot(uid, requireNotNull(profile.getString("displayName")), wallets, transactions)
            .also { it.validate() }
    }
}

internal fun DocumentSnapshot.toInitialWallet(): InitialWallet {
    val providerId = requireNotNull(getString("providerId"))
    require(providerId == id)
    return InitialWallet(providerId,
        WalletType.entries.single { it.value == getString("type") },
        requireNotNull(get("openingBalance") as? Long),
        requireNotNull(getBoolean("active")))
}
