package com.genggamdana.reminders

import com.genggamdana.data.reminders.ExpenseReminderLogic
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZonedDateTime

class ExpenseReminderLogicTest {
    private fun tx(type: String, time: ZonedDateTime) = ManualTransaction(
        ownerUid = "u1", transactionId = "${type}_${time.toEpochSecond()}",
        type = type, walletId = "cash", amount = 10_000L,
        categoryId = if (type == "transfer") "" else "food",
        occurredAtSeconds = time.toEpochSecond(), occurredAtNanos = 0,
        destinationWalletId = if (type == "transfer") "bri" else null
    )

    @Test fun detectsExpenseRecordedTodayInJakartaZone() {
        val now = ZonedDateTime.of(2026, 12, 14, 20, 0, 0, 0, TransactionMath.jakarta)
        val todayExpense = tx("expense", now.withHour(8))
        val yesterdayExpense = tx("expense", now.minusDays(1).withHour(23))
        val todayIncome = tx("income", now.withHour(10))
        val todayTransfer = tx("transfer", now.withHour(12))

        assertTrue(ExpenseReminderLogic.hasExpenseToday(listOf(todayExpense), now.toInstant()))
        assertFalse(ExpenseReminderLogic.hasExpenseToday(listOf(yesterdayExpense, todayIncome, todayTransfer), now.toInstant()))
    }

    @Test fun nextDelayTargetsTodayWhenUpcomingAndTomorrowWhenPassed() {
        val now = ZonedDateTime.of(2026, 12, 14, 19, 30, 0, 0, TransactionMath.jakarta).toInstant()
        assertEquals(30 * 60 * 1000L, ExpenseReminderLogic.nextDelayMillis(20, 0, now))
        assertEquals((24 * 60 - 30) * 60 * 1000L, ExpenseReminderLogic.nextDelayMillis(19, 0, now))
        assertEquals(24 * 60 * 60 * 1000L, ExpenseReminderLogic.nextDelayMillis(19, 30, now))
    }
}
