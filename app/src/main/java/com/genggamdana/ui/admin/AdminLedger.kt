package com.genggamdana.ui.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.admin.AdminPartnerSnapshot
import com.genggamdana.data.admin.adminHistory
import com.genggamdana.data.admin.adminDate
import com.genggamdana.data.onboarding.WalletCatalog
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionCategories
import com.genggamdana.ui.components.DanaCard
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val adminLocale: Locale = Locale.forLanguageTag("id-ID")
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", adminLocale)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", adminLocale)
internal val adminPadding = PaddingValues(16.dp)

@Composable
internal fun AdminMonth(month: YearMonth, select: (YearMonth) -> Unit) {
    DanaCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { select(month.minusMonths(1)) }, enabled = month > YearMonth.of(1, 1),
                modifier = Modifier.testTag("admin_previous_month").semantics { contentDescription = "Bulan sebelumnya" }) {
                Text("‹", style = MaterialTheme.typography.headlineMedium)
            }
            Text(month.format(monthFormat), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { select(month.plusMonths(1)) }, enabled = month < YearMonth.of(9999, 12),
                modifier = Modifier.testTag("admin_next_month").semantics { contentDescription = "Bulan berikutnya" }) {
                Text("›", style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

internal fun walletName(id: String) = WalletCatalog.providers.firstOrNull { it.id == id }?.name ?: id

@Composable
internal fun adminCategory(data: AdminPartnerSnapshot, type: String, id: String): String =
    if (type == "transfer") "Transfer" else TransactionCategories.forType(type)[id]?.let { stringResource(it) }
        ?: data.categoryNames[id] ?: stringResource(R.string.categories_unknown)

@Composable
internal fun AdminRow(icon: String, title: String, subtitle: String, amount: String, modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface, walletIcon: Boolean = false) {
    DanaCard(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    if (walletIcon) Icon(painterResource(R.drawable.ic_logo_wallet), null, Modifier.size(20.dp))
                    else Text(icon, color = color)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(amount, Modifier.widthIn(max = 148.dp), color = color, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun AdminTransaction(data: AdminPartnerSnapshot, tx: ManualTransaction) {
    val symbol = when (tx.categoryId) {
        "salary", "bonus" -> "↙"
        "gift" -> "🎁"
        "food" -> "🍴"
        "transport" -> "🚗"
        "shopping" -> "🛍"
        "bills" -> "▤"
        "health" -> "✚"
        else -> if (tx.type == "transfer") "⇄" else "●"
    }
    val color = when (tx.type) {
        "income" -> MaterialTheme.colorScheme.tertiary
        "expense" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val sign = when (tx.type) { "income" -> "+"; "expense" -> "−"; else -> "" }
    val route = walletName(tx.walletId) + (tx.destinationWalletId?.let { " → ${walletName(it)}" } ?: "")
    AdminRow(symbol, adminCategory(data, tx.type, tx.categoryId), route, sign + rupiah(tx.amount),
        Modifier.testTag("admin_transaction_row"), color)
}

@Composable
internal fun AdminHistory(data: AdminPartnerSnapshot, month: YearMonth, select: (YearMonth) -> Unit,
    type: String, setType: (String) -> Unit, wallet: String, setWallet: (String) -> Unit, modifier: Modifier) {
    val rows = remember(data, month, type, wallet) { data.dashboard.transactions.adminHistory(month, type, wallet).groupBy { it.adminDate } }
    LazyColumn(modifier, contentPadding = adminPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Riwayat transaksi", style = MaterialTheme.typography.titleLarge) }
        item { AdminMonth(month, select) }
        item { AdminFilter("Tipe transaksi", listOf("" to "Semua tipe", "income" to "Pemasukan", "expense" to "Pengeluaran", "transfer" to "Transfer"), type, setType) }
        item { AdminFilter("Sumber dana", listOf("" to "Semua sumber") + data.dashboard.wallets.map {
            it.providerId to (walletName(it.providerId) + if (it.active) "" else " (Arsip)")
        }, wallet, setWallet) }
        if (rows.isEmpty()) item { Text("Tidak ada transaksi untuk filter ini.") }
        rows.forEach { (day, transactions) ->
            item(key = "day_$day") { Text(day.format(dateFormat), style = MaterialTheme.typography.titleSmall) }
            items(transactions, key = { "tx_${it.transactionId}" }) { AdminTransaction(data, it) }
        }
    }
}

@Composable
private fun AdminFilter(label: String, options: List<Pair<String, String>>, selected: String, select: (String) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, name) -> FilterChip(selected == id, { select(id) }, { Text(name) }) }
        }
    }
}
