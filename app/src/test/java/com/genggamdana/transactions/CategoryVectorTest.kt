package com.genggamdana.transactions

import com.genggamdana.R
import com.genggamdana.data.transactions.TransactionCategories
import com.genggamdana.ui.components.categoryVectorResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CategoryVectorTest {
    @Test fun builtInAndTransferResolveToDistinctLocalVectors() {
        val expected = mapOf(
            "food" to R.drawable.ic_ledger_food,
            "transport" to R.drawable.ic_ledger_transport,
            "shopping" to R.drawable.ic_ledger_shopping,
            "bills" to R.drawable.ic_ledger_bills,
            "health" to R.drawable.ic_ledger_health,
            "salary" to R.drawable.ic_ledger_salary,
            "bonus" to R.drawable.ic_ledger_bonus,
            "gift" to R.drawable.ic_ledger_gift
        )
        TransactionCategories.income.keys.forEach { id ->
            val type = "income"
            assertEquals(expected[id] ?: R.drawable.ic_ledger_tag, categoryVectorResource(type, id))
        }
        TransactionCategories.expense.keys.forEach { id ->
            val type = "expense"
            assertEquals(expected[id] ?: R.drawable.ic_ledger_tag, categoryVectorResource(type, id))
        }
        assertEquals(R.drawable.ic_ledger_tag, categoryVectorResource("expense", "custom_123"))
        assertEquals(R.drawable.ic_ledger_transfer, categoryVectorResource("transfer", ""))
        assertNotEquals(R.drawable.ic_ledger_tag, R.drawable.ic_ledger_food)
    }
}
