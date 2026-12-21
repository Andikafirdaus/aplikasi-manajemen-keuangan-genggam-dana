package com.genggamdana.data.admin

import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

internal val ManualTransaction.adminDate: LocalDate
    get() = instant.atZone(TransactionMath.jakarta).toLocalDate()

internal fun List<ManualTransaction>.adminHistory(month: YearMonth, type: String = "", wallet: String = ""): List<ManualTransaction> {
    val start = month.atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
    val end = month.plusMonths(1).atDay(1).atStartOfDay(TransactionMath.jakarta).toInstant()
    return filter {
        it.instant >= start && it.instant < end && (type.isEmpty() || it.type == type) &&
            (wallet.isEmpty() || it.walletId == wallet || it.destinationWalletId == wallet)
    }.sortedByDescending { it.instant }
}

/** Daily cumulative net cash flow for the selected month, starting at zero. */
internal fun List<ManualTransaction>.adminTrend(month: YearMonth): List<BigInteger> {
    val daily = adminHistory(month).groupBy { it.adminDate.dayOfMonth }
    var cumulative = BigInteger.ZERO
    return listOf(cumulative) + (1..month.lengthOfMonth()).map { day ->
        daily[day].orEmpty().forEach {
            val amount = BigInteger.valueOf(it.amount)
            when (it.type) {
                "income" -> cumulative += amount
                "expense" -> cumulative -= amount
            }
        }
        cumulative
    }
}
