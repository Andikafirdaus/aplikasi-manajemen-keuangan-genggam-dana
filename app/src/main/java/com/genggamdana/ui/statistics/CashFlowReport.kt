package com.genggamdana.ui.statistics

import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth

internal data class SpendGroup(val id: String, val count: Int, val total: BigInteger)
internal data class CashFlowReport(val count: Int, val dailyIncome: List<BigInteger>, val dailyExpense: List<BigInteger>,
    val categories: List<SpendGroup>, val wallets: List<SpendGroup>) {
    val income = dailyIncome.fold(BigInteger.ZERO, BigInteger::add)
    val expense = dailyExpense.fold(BigInteger.ZERO, BigInteger::add)
    val net = income - expense
    val average = categories.sumOf { it.count }.let { count ->
        if (count == 0) BigInteger.ZERO else expense / BigInteger.valueOf(count.toLong())
    }
    val highestDay = dailyExpense.indices.maxByOrNull { dailyExpense[it] }?.takeIf { dailyExpense[it].signum() > 0 }?.plus(1)
}

internal fun cashFlowReport(rows: List<ManualTransaction>, month: YearMonth, now: Instant = Instant.now()): CashFlowReport {
    val zone = TransactionMath.jakarta
    val today = now.atZone(zone).toLocalDate()
    val days = when {
        month == YearMonth.from(today) -> today.dayOfMonth
        month > YearMonth.from(today) -> 0
        else -> month.lengthOfMonth()
    }
    val income = MutableList(days) { BigInteger.ZERO }
    val expense = MutableList(days) { BigInteger.ZERO }
    val categories = mutableMapOf<String, SpendGroup>()
    val wallets = mutableMapOf<String, SpendGroup>()
    fun MutableMap<String, SpendGroup>.add(id: String, amount: BigInteger) {
        val group = get(id) ?: SpendGroup(id, 0, BigInteger.ZERO)
        put(id, group.copy(count = group.count + 1, total = group.total + amount))
    }
    var count = 0
    for (tx in rows) {
        if (tx.instant > now) continue
        val date = tx.instant.atZone(zone)
        if (YearMonth.from(date) != month) continue
        count++
        val day = date.dayOfMonth - 1
        val amount = BigInteger.valueOf(tx.amount)
        when (tx.type) {
            "income" -> income[day] += amount
            "expense" -> {
                expense[day] += amount
                categories.add(tx.categoryId, amount)
                wallets.add(tx.walletId, amount)
            }
        }
    }
    val order = compareByDescending<SpendGroup> { it.total }.thenBy { it.id }
    return CashFlowReport(count, income, expense, categories.values.sortedWith(order), wallets.values.sortedWith(order))
}

internal fun share(total: BigInteger, part: BigInteger): BigDecimal = if (total.signum() == 0) BigDecimal.ZERO
    else part.toBigDecimal().divide(total.toBigDecimal(), 6, RoundingMode.HALF_UP)

internal fun monthChange(previous: BigInteger, current: BigInteger): BigDecimal? =
    if (previous.signum() == 0) null else share(previous, current - previous)
