package com.genggamdana.ui.statistics

import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import java.math.BigInteger
import java.time.YearMonth

/** Uses the same Room history as Beranda; opening balances are deliberately excluded. */
data class CategoryExpense(val categoryId: String, val amount: BigInteger)

data class MonthlyStatistics(
    val income: BigInteger,
    val expense: BigInteger,
    val expensesByCategory: List<CategoryExpense>
) {
    val difference: BigInteger get() = income - expense
}

fun calculateMonthlyStatistics(items: List<ManualTransaction>, month: YearMonth): MonthlyStatistics {
    val start = month.atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
    val end = month.plusMonths(1).atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
    var income = BigInteger.ZERO
    var expense = BigInteger.ZERO
    val grouped = mutableMapOf<String, BigInteger>()
    items.forEach { item ->
        if (item.instant >= start && item.instant < end) {
            val amount = BigInteger.valueOf(item.amount)
            if (item.type == "income") income += amount
            else if (item.type == "expense") {
                expense += amount
                grouped[item.categoryId] = (grouped[item.categoryId] ?: BigInteger.ZERO) + amount
            }
        }
    }
    return MonthlyStatistics(income, expense, grouped.map { CategoryExpense(it.key, it.value) }
        .sortedWith(compareByDescending<CategoryExpense> { it.amount }.thenBy { it.categoryId }))
}
