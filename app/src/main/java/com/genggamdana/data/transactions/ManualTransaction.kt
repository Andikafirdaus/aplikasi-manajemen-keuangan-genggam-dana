package com.genggamdana.data.transactions

import androidx.room.Entity
import com.genggamdana.R
import java.math.BigInteger
import java.time.Instant
import java.time.ZoneId

object TransactionCategories {
    val income = linkedMapOf("salary" to R.string.category_salary, "bonus" to R.string.category_bonus,
        "gift" to R.string.category_gift, "other_income" to R.string.category_other)
    val expense = linkedMapOf("food" to R.string.category_food, "transport" to R.string.category_transport,
        "shopping" to R.string.category_shopping, "bills" to R.string.category_bills,
        "health" to R.string.category_health, "other_expense" to R.string.category_other)
    fun forType(type: String) = if (type == "income") income else expense
}

@Entity(tableName = "cached_transactions", primaryKeys = ["ownerUid", "transactionId"])
data class ManualTransaction(
    val ownerUid: String,
    val transactionId: String,
    val type: String,
    val walletId: String,
    val amount: Long,
    val categoryId: String,
    val occurredAtSeconds: Long,
    val occurredAtNanos: Int = 0,
    val note: String = "",
    val destinationWalletId: String? = null
) {
    fun validate() {
        require(ownerUid.isNotBlank() && transactionId.isNotBlank())
        require(type in listOf("income", "expense", "transfer"))
        require(amount > 0 && walletId.isNotBlank() && '/' !in walletId)
        if (type == "transfer") {
            require(categoryId.isEmpty())
            require(!destinationWalletId.isNullOrBlank() && '/' !in destinationWalletId && destinationWalletId != walletId)
        } else {
            require(destinationWalletId == null)
            require(categoryId in TransactionCategories.forType(type) || com.genggamdana.data.categories.CustomCategory.validId(categoryId))
        }
        require(note.length <= 250)
        require(occurredAtNanos in 0..999999999)
        require(occurredAtSeconds in -62135596800L..253402300799L)
    }
    @get:androidx.room.Ignore
    val instant: Instant get() = Instant.ofEpochSecond(occurredAtSeconds, occurredAtNanos.toLong())
}

object TransactionMath {
    val jakarta: ZoneId = ZoneId.of("Asia/Jakarta")
    fun balance(opening: Long, walletId: String, transactions: List<ManualTransaction>): Long =
        transactions.fold(BigInteger.valueOf(opening)) { total, item ->
            val amount = BigInteger.valueOf(item.amount)
            when {
                item.walletId == walletId -> if (item.type == "income") total + amount else total - amount
                item.type == "transfer" && item.destinationWalletId == walletId -> total + amount
                else -> total
            }
        }.longValueExact()

    fun monthly(transactions: List<ManualTransaction>, type: String, now: Instant = Instant.now()): Long {
        val start = now.atZone(jakarta).withDayOfMonth(1).toLocalDate().atStartOfDay(jakarta)
        val end = start.plusMonths(1).toInstant()
        return transactions.filter { it.type == type && it.instant >= start.toInstant() && it.instant < end }
            .fold(BigInteger.ZERO) { sum, item -> sum + BigInteger.valueOf(item.amount) }.longValueExact()
    }
}
