package com.genggamdana.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.data.admin.AdminPartnerSnapshot
import com.genggamdana.data.admin.adminHistory
import com.genggamdana.data.onboarding.WalletType
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.statistics.calculateMonthlyStatistics
import java.math.BigInteger
import java.text.NumberFormat
import java.time.YearMonth

internal fun adminRupiah(value: BigInteger): String = "Rp " + NumberFormat.getIntegerInstance(adminLocale).format(value)

@Composable
internal fun AdminDashboard(data: AdminPartnerSnapshot, month: YearMonth, select: (YearMonth) -> Unit, modifier: Modifier, onHistory: () -> Unit) {
    val snapshot = data.dashboard
    val totals = remember(snapshot) { snapshot.totals }
    val balances = remember(snapshot) { snapshot.wallets.associate { it.providerId to snapshot.walletBalance(it.providerId) } }
    val stats = remember(snapshot, month) { calculateMonthlyStatistics(snapshot.transactions, month) }
    val recent = remember(snapshot, month) { snapshot.transactions.adminHistory(month).take(3) }
    LazyColumn(modifier, contentPadding = adminPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Color(0xFF254161), contentColor = Color.White) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Total saldo pasangan", style = MaterialTheme.typography.labelLarge)
                    Text(rupiah(totals.overall), Modifier.testTag("admin_balance_total"), style = MaterialTheme.typography.headlineLarge)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.25f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Uang tunai", style = MaterialTheme.typography.labelMedium)
                            Text(rupiah(totals.cash), style = MaterialTheme.typography.titleMedium)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Saldo digital", style = MaterialTheme.typography.labelMedium)
                            Text(rupiah(totals.digital), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        item { Text("Sumber dana", style = MaterialTheme.typography.titleLarge) }
        items(snapshot.wallets.sortedWith(compareBy({ !it.active }, { it.type != WalletType.Cash }, { walletName(it.providerId) })), key = { it.providerId }) { wallet ->
            val type = when (wallet.type) { WalletType.Bank -> "Bank"; WalletType.Ewallet -> "E-wallet"; WalletType.Cash -> "Uang tunai" }
            AdminRow("", walletName(wallet.providerId), type + if (wallet.active) "" else " • Arsip",
                rupiah(balances.getValue(wallet.providerId)), walletIcon = true)
        }
        item { AdminMonth(month, select) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DanaCard(Modifier.weight(1f)) {
                    Text("Pemasukan", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelLarge)
                    Text(adminRupiah(stats.income), style = MaterialTheme.typography.titleMedium)
                }
                DanaCard(Modifier.weight(1f)) {
                    Text("Pengeluaran", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                    Text(adminRupiah(stats.expense), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item { Text("Transaksi terbaru", style = MaterialTheme.typography.titleLarge) }
        if (recent.isEmpty()) item { Text("Belum ada transaksi pada bulan ini.") }
        items(recent, key = { "recent_${it.transactionId}" }) { AdminTransaction(data, it) }
        item { OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("Lihat riwayat lengkap") } }
    }
}
