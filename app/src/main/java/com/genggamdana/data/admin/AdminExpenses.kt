package com.genggamdana.data.admin

import com.genggamdana.data.transactions.TransactionMath
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import java.util.Date
import java.util.UUID

data class AdminExpense(
    val date: LocalDate,
    val category: String,
    val amount: BigInteger,
    val type: String = "expense"
)
data class AdminSummary(val total: BigInteger, val items: List<AdminExpense>, val publishedAt: Date? = null) {
    val incomeTotal: BigInteger get() = items.filter { it.type == "income" }.fold(BigInteger.ZERO) { sum, row -> sum + row.amount }
    val expenseTotal: BigInteger get() = items.filter { it.type == "expense" }.fold(BigInteger.ZERO) { sum, row -> sum + row.amount }
}
class AdminLoadFailure(val code: String) : Exception(code)
fun interface AdminExpenseRepository { suspend fun load(month: YearMonth): AdminSummary }
interface AdminLiveExpenseRepository : AdminExpenseRepository {
    fun listen(month: YearMonth, onData: (AdminSummary) -> Unit, onError: (Throwable) -> Unit): () -> Unit
}

class FirebaseAdminExpenses(private val uid: String,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()) : AdminLiveExpenseRepository {
    private fun session() { check(auth.currentUser?.uid == uid) }
    private fun summary(owner: String, month: YearMonth) = db.collection("shared_expense_summaries").document("${owner}_$month")

    private suspend fun partnerUid(): String {
        session()
        val link = db.collection("admin_partner_links").document(uid).get(Source.SERVER).await()
        if (!link.exists()) throw AdminLoadFailure("PARTNER_NOT_LINKED")
        if (link.getBoolean("enabled") != true) throw AdminLoadFailure("PERMISSION_INACTIVE")
        return requireNotNull(link.getString("partnerUid"))
    }

    override fun listen(month: YearMonth, onData: (AdminSummary) -> Unit, onError: (Throwable) -> Unit): () -> Unit {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
        val registrations = mutableListOf<ListenerRegistration>()
        var current = emptyList<AdminExpense>()
        val stop = {
            registrations.forEach { it.remove() }
            registrations.clear()
            scope.cancel()
        }
        scope.launch {
            try {
                val partner = partnerUid()
                val categories = mutableMapOf<String, String>()
                val builtins = mapOf("salary" to "Gaji", "bonus" to "Bonus", "gift" to "Hadiah", "other_income" to "Pemasukan Lainnya",
                    "food" to "Makan", "transport" to "Transportasi", "shopping" to "Belanja", "bills" to "Tagihan",
                    "health" to "Kesehatan", "other_expense" to "Lainnya")
                categories.putAll(builtins)
                fun emit() {
                    val rows = current.map { it.copy(category = categories[it.category] ?: it.category) }
                    val total = rows.fold(BigInteger.ZERO) { sum, row -> sum + row.amount }
                    onData(AdminSummary(total, rows))
                }
                registrations += db.collection("users").document(partner).collection("categories")
                    .addSnapshotListener { snap, error ->
                        if (error != null) { onError(error); return@addSnapshotListener }
                        categories.putAll(snap?.documents.orEmpty().associate { it.id to (it.getString("name") ?: it.id) })
                        emit()
                    }
                val start = month.atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
                val end = month.plusMonths(1).atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
                registrations += db.collection("users").document(partner).collection("transactions")
                    .whereIn("type", listOf("income", "expense"))
                    .whereGreaterThanOrEqualTo("occurredAt", Timestamp(Date.from(start)))
                    .whereLessThan("occurredAt", Timestamp(Date.from(end)))
                    .addSnapshotListener { snap, error ->
                        if (error != null) { onData(AdminSummary(BigInteger.ZERO, emptyList())); onError(error); return@addSnapshotListener }
                        current = snap?.documents.orEmpty().map { doc ->
                            val occurred = requireNotNull(doc.getTimestamp("occurredAt"))
                            AdminExpense(occurred.toDate().toInstant().atZone(TransactionMath.jakarta).toLocalDate(),
                                requireNotNull(doc.getString("categoryId")), BigInteger.valueOf(requireNotNull(doc.getLong("amount"))),
                                requireNotNull(doc.getString("type")))
                        }.sortedByDescending { it.date }
                        emit()
                    }
            } catch (e: kotlinx.coroutines.CancellationException) { /* listener stopped */ }
            catch (e: Exception) { onData(AdminSummary(BigInteger.ZERO, emptyList())); onError(e) }
        }
        return stop
    }

    suspend fun recipient(): String {
        session()
        val link = db.collection("partner_admin_links").document(uid).get(Source.SERVER).await()
        if (!link.exists() || link.getBoolean("enabled") != true) throw AdminLoadFailure("PARTNER_NOT_LINKED")
        return requireNotNull(link.getString("adminEmail"))
    }

    suspend fun publish(month: YearMonth, confirmedRecipient: String) {
        session()
        check(recipient() == confirmedRecipient) { "Akun admin berubah. Konfirmasi kembali." }
        val link = db.collection("partner_admin_links").document(uid).get(Source.SERVER).await()
        check(link.getString("adminEmail") == confirmedRecipient && link.getBoolean("enabled") == true)
        val root = db.collection("users").document(uid)
        val start = month.atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
        val end = month.plusMonths(1).atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
        val docs = root.collection("transactions")
            .whereGreaterThanOrEqualTo("occurredAt", Timestamp(Date.from(start)))
            .whereLessThan("occurredAt", Timestamp(Date.from(end))).get(Source.SERVER).await()
        val names = root.collection("categories").get(Source.SERVER).await().documents.associate { it.id to it.getString("name") }
        val builtins = mapOf("food" to "Makan", "transport" to "Transportasi", "shopping" to "Belanja",
            "bills" to "Tagihan", "health" to "Kesehatan", "other_expense" to "Lainnya")
        val rows = docs.documents.filter { it.getString("type") == "expense" }.map {
            val date = requireNotNull(it.getTimestamp("occurredAt")).toDate().toInstant().atZone(TransactionMath.jakarta).toLocalDate()
            AdminExpense(date, builtins[it.getString("categoryId")] ?: names[it.getString("categoryId")] ?: "Kategori belum tersedia",
                BigInteger.valueOf(requireNotNull(it.getLong("amount"))))
        }.sortedByDescending { it.date }
        require(rows.size <= 450) { "Maksimal 450 pengeluaran per ringkasan. Tidak ada data yang dibagikan." }
        val total = rows.fold(BigInteger.ZERO) { sum, row -> sum + row.amount }.longValueExact()
        val version = UUID.randomUUID().toString()
        val ref = summary(uid, month)
        val batch = db.batch()
        batch.set(ref, mapOf("ownerUid" to uid, "adminUid" to requireNotNull(link.getString("adminUid")),
            "month" to month.toString(), "active" to true, "version" to version,
            "total" to total, "count" to rows.size, "publishedAt" to FieldValue.serverTimestamp()))
        rows.forEachIndexed { index, row ->
            batch.set(ref.collection("items").document(index.toString()), mapOf("version" to version,
                "date" to row.date.toString(), "category" to row.category, "amount" to row.amount.longValueExact()))
        }
        session()
        batch.commit().await()
    }

    suspend fun revoke(month: YearMonth) {
        session()
        summary(uid, month).update("active", false).await()
    }

    override suspend fun load(month: YearMonth): AdminSummary {
        session()
        val link = db.collection("admin_partner_links").document(uid).get(Source.SERVER).await()
        if (!link.exists()) throw AdminLoadFailure("PARTNER_NOT_LINKED")
        if (link.getBoolean("enabled") != true) throw AdminLoadFailure("PERMISSION_INACTIVE")
        val ref = summary(requireNotNull(link.getString("partnerUid")), month)
        val header = ref.get(Source.SERVER).await()
        if (!header.exists()) throw AdminLoadFailure("NOT_SHARED")
        val version = requireNotNull(header.getString("version"))
        val rows = ref.collection("items").whereEqualTo("version", version).get(Source.SERVER).await().documents.map {
            AdminExpense(LocalDate.parse(it.getString("date")), requireNotNull(it.getString("category")),
                BigInteger.valueOf(requireNotNull(it.getLong("amount"))))
        }.sortedByDescending { it.date }
        // Recheck after reading rows: no stale result if revoked or republished during the load.
        val latest = ref.get(Source.SERVER).await()
        check(latest.getString("version") == version && latest.getBoolean("active") == true)
        val total = BigInteger.valueOf(requireNotNull(header.getLong("total")))
        require(rows.size.toLong() == header.getLong("count") && rows.all { YearMonth.from(it.date) == month && it.amount.signum() > 0 })
        require(rows.fold(BigInteger.ZERO) { sum, row -> sum + row.amount } == total)
        session()
        return AdminSummary(total, rows, requireNotNull(header.getTimestamp("publishedAt")).toDate())
    }
}
