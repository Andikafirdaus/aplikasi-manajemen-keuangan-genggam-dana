package com.genggamdana.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.genggamdana.R
import com.genggamdana.data.transactions.TransactionCategories

@DrawableRes
internal fun categoryVectorResource(type: String, categoryId: String): Int {
    if (type == "transfer") return R.drawable.ic_ledger_transfer
    return when (TransactionCategories.forType(type)[categoryId]) {
        R.string.category_food -> R.drawable.ic_ledger_food
        R.string.category_transport -> R.drawable.ic_ledger_transport
        R.string.category_shopping -> R.drawable.ic_ledger_shopping
        R.string.category_bills -> R.drawable.ic_ledger_bills
        R.string.category_health -> R.drawable.ic_ledger_health
        R.string.category_salary -> R.drawable.ic_ledger_salary
        R.string.category_bonus -> R.drawable.ic_ledger_bonus
        R.string.category_gift -> R.drawable.ic_ledger_gift
        else -> R.drawable.ic_ledger_tag
    }
}

@Composable
internal fun CategoryVector(type: String, categoryId: String, tint: Color, modifier: Modifier = Modifier) {
    Icon(painterResource(categoryVectorResource(type, categoryId)), contentDescription = null, modifier = modifier, tint = tint)
}
