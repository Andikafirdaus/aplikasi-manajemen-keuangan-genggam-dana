package com.genggamdana.notification

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun hasPartnerAccess(auth: FirebaseAuth, db: FirebaseFirestore, uid: String): Boolean = pushAttempt(5_000) {
    val user = checkNotNull(auth.currentUser)
    check(user.uid == uid && user.isEmailVerified)
    val account = db.collection("allowed_accounts").document(checkNotNull(user.email)).get(Source.SERVER).await()
    check(account.getBoolean("enabled") == true && account.getString("role") == "admin")
    val link = db.collection("admin_partner_links").document(uid).get(Source.SERVER).await()
    val partner = checkNotNull(link.getString("partnerUid"))
    check(link.getBoolean("enabled") == true && partner.isNotBlank() && partner != uid && '/' !in partner)
    val reverse = db.collection("partner_admin_links").document(partner).get(Source.SERVER).await()
    check(reverse.getBoolean("enabled") == true && reverse.getString("adminUid") == uid && auth.currentUser?.uid == uid)
}

internal suspend fun pushAttempt(timeout: Long, action: suspend () -> Unit): Boolean = try {
    withTimeoutOrNull(timeout) { action(); true } ?: false
} catch (failure: CancellationException) {
    throw failure
} catch (_: Exception) {
    false
}
