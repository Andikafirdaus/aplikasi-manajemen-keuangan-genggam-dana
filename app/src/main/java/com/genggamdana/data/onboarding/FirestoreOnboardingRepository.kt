package com.genggamdana.data.onboarding

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

class FirestoreOnboardingRepository(private val firestore: FirebaseFirestore) : OnboardingRepository {
    override suspend fun isCompleted(uid: String): Boolean {
        require(uid.isNotBlank())
        val profile = firestore.collection("users").document(uid).get(Source.SERVER).await()
        return profile.get("onboardingCompleted") == true
    }

    override suspend fun complete(uid: String, submission: OnboardingSubmission) {
        require(uid.isNotBlank())
        OnboardingValidation.validate(submission)
        val profile = firestore.collection("users").document(uid)
        firestore.runTransaction { transaction ->
            // Transaction reads always use the server. All reads precede writes.
            val existing = transaction.get(profile)
            if (existing.get("onboardingCompleted") == true) return@runTransaction Unit
            check(!existing.exists()) { "Existing incomplete profile cannot be overwritten" }
            transaction.set(profile, mapOf(
                "displayName" to submission.displayName.trim(),
                "currency" to "IDR",
                "onboardingCompleted" to true,
                "createdAt" to FieldValue.serverTimestamp()
            ))
            submission.wallets.forEach { wallet ->
                transaction.set(profile.collection("wallets").document(wallet.providerId), mapOf(
                    "providerId" to wallet.providerId,
                    "type" to wallet.type.value,
                    "openingBalance" to wallet.openingBalance,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                ))
            }
            Unit
        }.await()
    }
}
