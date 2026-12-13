package com.genggamdana.data.dashboard

import com.genggamdana.data.transactions.toManualTransaction
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletType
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
            .map { document ->
                val providerId = requireNotNull(document.getString("providerId"))
                require(providerId == document.id)
                InitialWallet(providerId,
                    WalletType.entries.single { it.value == document.getString("type") },
                    requireNotNull(document.get("openingBalance") as? Long),
                    requireNotNull(document.getBoolean("active")))
            }
        val transactions = reference.collection("transactions").get(Source.SERVER).await().documents
            .map { it.toManualTransaction(uid) }
        return DashboardSnapshot(uid, requireNotNull(profile.getString("displayName")), wallets, transactions)
            .also { it.validate() }
    }
}
