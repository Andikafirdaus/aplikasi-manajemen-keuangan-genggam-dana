package com.genggamdana.data.wallets

import com.genggamdana.data.onboarding.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FirestoreWallets(private val firestore: FirebaseFirestore, private val auth: FirebaseAuth) {
    suspend fun save(uid: String, original: InitialWallet?, desired: InitialWallet) {
        require(uid.isNotBlank())
        require(WalletCatalog.providers.any { it.id == desired.providerId && it.type == desired.type && it.type != WalletType.Cash })
        require(desired.openingBalance >= 0)
        if (original == null) require(desired.active)
        else require(desired == original.copy(active = desired.active))
        check(auth.currentUser?.uid == uid)
        val profile = firestore.collection("users").document(uid)
        val reference = profile.collection("wallets").document(desired.providerId)
        firestore.runTransaction { transaction ->
            check(auth.currentUser?.uid == uid)
            val existing = transaction.get(reference)
            val user = transaction.get(profile)
            check(user.getBoolean("onboardingCompleted") == true)
            if (existing.exists()) {
                val current = InitialWallet(requireNotNull(existing.getString("providerId")),
                    WalletType.entries.single { it.value == existing.getString("type") },
                    requireNotNull(existing.getLong("openingBalance")), requireNotNull(existing.getBoolean("active")))
                requireNotNull(existing.getTimestamp("createdAt"))
                if (original == null) {
                    check(current == desired) { "Provider sudah dimiliki. Muat ulang dan gunakan Aktifkan kembali bila diarsipkan." }
                } else {
                    check(current == original || current == desired) { "Status dompet berubah. Muat ulang sebelum mencoba lagi." }
                    if (current != desired) transaction.update(reference, "active", desired.active)
                }
            } else {
                check(original == null) { "Dompet tidak ditemukan." }
                transaction.set(reference, mapOf("providerId" to desired.providerId, "type" to desired.type.value,
                    "openingBalance" to desired.openingBalance, "active" to true, "createdAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
    }
}
