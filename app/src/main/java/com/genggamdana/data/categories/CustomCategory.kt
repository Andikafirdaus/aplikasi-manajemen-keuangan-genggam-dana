package com.genggamdana.data.categories

import androidx.room.Entity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

@Entity(tableName = "cached_categories", primaryKeys = ["ownerUid", "categoryId"])
data class CustomCategory(val ownerUid: String, val categoryId: String, val name: String,
    val type: String, val archived: Boolean = false) {
    fun validate() {
        require(ownerUid.isNotBlank() && validId(categoryId))
        require(name == name.trim() && name.length in 1..40)
        require(type == "income" || type == "expense")
    }
    companion object {
        fun validId(id: String) = Regex("custom_[A-Za-z0-9_-]{1,100}").matches(id)
    }
}

class FirestoreCategories(private val firestore: FirebaseFirestore, private val auth: FirebaseAuth) {
    suspend fun load(uid: String): List<CustomCategory> {
        check(auth.currentUser?.uid == uid)
        return firestore.collection("users").document(uid).collection("categories").get(Source.SERVER).await().documents.map {
            requireNotNull(it.getTimestamp("createdAt"))
            CustomCategory(uid, it.id, requireNotNull(it.getString("name")), requireNotNull(it.getString("type")),
                requireNotNull(it.getBoolean("archived"))).also { category -> category.validate() }
        }
    }

    suspend fun save(original: CustomCategory?, desired: CustomCategory) {
        desired.validate()
        check(auth.currentUser?.uid == desired.ownerUid)
        original?.let { require(it.ownerUid == desired.ownerUid && it.categoryId == desired.categoryId && it.type == desired.type) }
        val reference = firestore.collection("users").document(desired.ownerUid).collection("categories").document(desired.categoryId)
        firestore.runTransaction { transaction ->
            check(auth.currentUser?.uid == desired.ownerUid)
            val document = transaction.get(reference)
            if (document.exists()) {
                val current = CustomCategory(desired.ownerUid, document.id, requireNotNull(document.getString("name")),
                    requireNotNull(document.getString("type")), requireNotNull(document.getBoolean("archived")))
                check(current == desired || current == original) { "Category conflict" }
                if (current != desired) transaction.update(reference, mapOf("name" to desired.name, "archived" to desired.archived))
            } else {
                check(original == null && !desired.archived)
                transaction.set(reference, mapOf("name" to desired.name, "type" to desired.type,
                    "archived" to false, "createdAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
    }
}
