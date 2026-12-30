package com.genggamdana.data.transactions

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Transaction

private val telegramId = Regex("^tg_[1-9][0-9]{0,15}_[1-9][0-9]{0,15}$")

internal fun telegramReceiptRef(profile: DocumentReference, transactionId: String): DocumentReference? =
    if (telegramId.matches(transactionId)) profile.collection("telegramTransactionReceipts").document(transactionId) else null

/** Read before staging writes; a missing-document read protects against concurrent creation. */
internal fun Transaction.missingTelegramReceipt(profile: DocumentReference, transactionId: String): DocumentReference? =
    telegramReceiptRef(profile, transactionId)?.takeUnless { get(it).exists() }

internal fun Transaction.createTelegramReceipt(reference: DocumentReference) {
    set(reference, mapOf("createdAt" to FieldValue.serverTimestamp()))
}
