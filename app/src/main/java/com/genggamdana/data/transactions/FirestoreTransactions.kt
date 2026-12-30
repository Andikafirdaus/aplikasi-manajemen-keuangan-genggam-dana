package com.genggamdana.data.transactions

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class TransactionConflict : IllegalStateException()

fun DocumentSnapshot.toManualTransaction(uid: String): ManualTransaction {
    val time = requireNotNull(getTimestamp("occurredAt"))
    requireNotNull(getTimestamp("createdAt"))
    return ManualTransaction(uid, id, requireNotNull(getString("type")), requireNotNull(getString("walletId")),
        requireNotNull(get("amount") as? Long), if (getString("type") == "transfer") "" else requireNotNull(getString("categoryId")),
        time.seconds, time.nanoseconds, requireNotNull(getString("note")), getString("destinationWalletId")).also { it.validate() }
}

class FirestoreTransactions(private val firestore: FirebaseFirestore, private val auth: FirebaseAuth) {
    suspend fun mutate(original: ManualTransaction, replacement: ManualTransaction?) {
        original.validate()
        replacement?.let {
            it.validate()
            require(it.ownerUid == original.ownerUid && it.transactionId == original.transactionId && it.type == original.type)
        }
        check(auth.currentUser?.uid == original.ownerUid)
        val profile = firestore.collection("users").document(original.ownerUid)
        val reference = profile.collection("transactions").document(original.transactionId)
        firestore.runTransaction { transaction ->
            check(auth.currentUser?.uid == original.ownerUid)
            val existing = transaction.get(reference)
            val wallet = replacement?.let { transaction.get(profile.collection("wallets").document(it.walletId)) }
            val transferDestination = replacement?.destinationWalletId?.let {
                transaction.get(profile.collection("wallets").document(it))
            }
            val category = replacement?.takeIf { it.categoryId.startsWith("custom_") }?.let {
                transaction.get(profile.collection("categories").document(it.categoryId))
            }
            if (replacement != null && category != null) {
                check(category.exists() && category.getString("type") == replacement.type)
                check(category.getBoolean("archived") == false || replacement.categoryId == original.categoryId)
            }
            if (!existing.exists()) {
                if (replacement != null) throw TransactionConflict()
            } else {
                val current = existing.toManualTransaction(original.ownerUid)
                when {
                    replacement != null && current == replacement -> Unit
                    current != original -> throw TransactionConflict()
                    replacement == null -> {
                        transaction.missingTelegramReceipt(profile, reference.id)?.let { transaction.createTelegramReceipt(it) }
                        transaction.delete(reference)
                    }
                    else -> {
                        val destination = requireNotNull(wallet)
                        check(destination.exists() && (destination.getBoolean("active") == true || replacement.walletId == original.walletId) && destination.getString("providerId") == replacement.walletId)
                        if (replacement.type == "transfer") {
                            val target = requireNotNull(transferDestination)
                            check(target.exists() && target.getString("providerId") == replacement.destinationWalletId &&
                                (target.getBoolean("active") == true || replacement.destinationWalletId == original.destinationWalletId))
                        }
                        // Update mutable fields only; type and createdAt are never rewritten.
                        val fields = mutableMapOf<String, Any>(
                            "walletId" to replacement.walletId, "amount" to replacement.amount,
                            "occurredAt" to Timestamp(replacement.occurredAtSeconds, replacement.occurredAtNanos),
                            "note" to replacement.note)
                        if (replacement.type == "transfer") fields["destinationWalletId"] = requireNotNull(replacement.destinationWalletId)
                        else fields["categoryId"] = replacement.categoryId
                        transaction.update(reference, fields)
                    }
                }
            }
            Unit
        }.await()
    }

    suspend fun save(item: ManualTransaction) {
        item.validate()
        check(auth.currentUser?.uid == item.ownerUid)
        val profile = firestore.collection("users").document(item.ownerUid)
        val reference = profile.collection("transactions").document(item.transactionId)
        val walletReference = profile.collection("wallets").document(item.walletId)
        firestore.runTransaction { transaction ->
            check(auth.currentUser?.uid == item.ownerUid)
            val existing = transaction.get(reference)
            val wallet = transaction.get(walletReference)
            val transferDestination = item.destinationWalletId?.let { transaction.get(profile.collection("wallets").document(it)) }
            val category = if (item.categoryId.startsWith("custom_")) transaction.get(profile.collection("categories").document(item.categoryId)) else null
            if (existing.exists()) {
                if (existing.toManualTransaction(item.ownerUid) != item) throw TransactionConflict()
            } else {
                if (category != null) check(category.exists() && category.getString("type") == item.type && category.getBoolean("archived") == false)
                check(wallet.exists() && wallet.getBoolean("active") == true && wallet.getString("providerId") == item.walletId)
                if (item.type == "transfer") {
                    val target = requireNotNull(transferDestination)
                    check(target.exists() && target.getBoolean("active") == true && target.getString("providerId") == item.destinationWalletId)
                }
                val fields = mutableMapOf<String, Any>(
                    "type" to item.type, "walletId" to item.walletId, "amount" to item.amount,
                    "occurredAt" to Timestamp(item.occurredAtSeconds, item.occurredAtNanos),
                    "note" to item.note, "createdAt" to FieldValue.serverTimestamp())
                if (item.type == "transfer") fields["destinationWalletId"] = requireNotNull(item.destinationWalletId)
                else fields["categoryId"] = item.categoryId
                transaction.set(reference, fields)
            }
            Unit
        }.await()
    }
}
