package com.genggamdana.data.budgets

import androidx.room.Entity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.time.YearMonth

@Entity(tableName = "cached_budgets", primaryKeys = ["ownerUid", "monthId"])
data class MonthlyBudget(val ownerUid: String, val monthId: String, val limitAmount: Long) {
    fun validate() {
        require(ownerUid.isNotBlank() && validMonth(monthId) && limitAmount > 0)
    }
}

fun validMonth(id: String): Boolean = id.matches(Regex("[0-9]{4}-(0[1-9]|1[0-2])")) &&
    runCatching { YearMonth.parse(id).year in 1..9999 }.getOrDefault(false)

class FirestoreBudgets(private val firestore: FirebaseFirestore, private val auth: FirebaseAuth) {
    suspend fun load(uid: String): List<MonthlyBudget> {
        check(auth.currentUser?.uid == uid)
        return firestore.collection("users").document(uid).collection("budgets").get(Source.SERVER).await().documents.map {
            requireNotNull(it.getTimestamp("createdAt")); requireNotNull(it.getTimestamp("updatedAt"))
            MonthlyBudget(uid, it.id, requireNotNull(it.get("limitAmount") as? Long)).also { item -> item.validate() }
        }
    }
    suspend fun save(uid: String, monthId: String, limit: Long?) {
        require(validMonth(monthId)); require(limit == null || limit > 0)
        check(auth.currentUser?.uid == uid)
        val reference = firestore.collection("users").document(uid).collection("budgets").document(monthId)
        firestore.runTransaction { transaction ->
            check(auth.currentUser?.uid == uid)
            val existing = transaction.get(reference)
            if (limit == null) {
                if (existing.exists()) transaction.delete(reference)
            } else if (existing.exists()) {
                requireNotNull(existing.getTimestamp("createdAt"))
                if (existing.getLong("limitAmount") != limit) transaction.update(reference,
                    mapOf("limitAmount" to limit, "updatedAt" to FieldValue.serverTimestamp()))
            } else transaction.set(reference, mapOf("limitAmount" to limit,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
    }
}
