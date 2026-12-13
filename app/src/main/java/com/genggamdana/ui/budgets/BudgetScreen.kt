package com.genggamdana.ui.budgets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.genggamdana.data.onboarding.WalletProvider
import com.genggamdana.data.onboarding.WalletType
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.onboarding.OpeningBalanceField
import com.genggamdana.ui.statistics.calculateMonthlyStatistics
import com.genggamdana.ui.theme.DanaSpacing
import java.math.BigInteger
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun BudgetSummary(state: BudgetUiState, dashboard: DashboardUiState, month: YearMonth, visible: Boolean = true) {
    val budget = state.items.singleOrNull { it.monthId == month.toString() }
    val format: (BigInteger) -> String = { if (visible) "Rp " + NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(it) else "••••••" }
    DanaCard(Modifier.fillMaxWidth()) {
        if (state.loading) Text("Memuat anggaran…")
        if (state.syncError) Text("Sinkronisasi anggaran gagal; cache mungkin belum terbaru.")
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (budget != null) {
            Text("Batas Anggaran: " + format(BigInteger.valueOf(budget.limitAmount)))
            val snapshot = dashboard.snapshot
            if (snapshot != null) {
                val used = calculateMonthlyStatistics(snapshot.transactions, month).expense
                val remaining = BigInteger.valueOf(budget.limitAmount) - used
                Text("Terpakai: " + format(used))
                Text("Sisa: " + format(remaining.max(BigInteger.ZERO)))
                if (remaining.signum() < 0) Text("Melebihi anggaran " + format(-remaining), color = MaterialTheme.colorScheme.error)
                if (dashboard.error) Text("Pengeluaran menggunakan cache; data mungkin belum terbaru.")
            } else Text(if (dashboard.refreshing) "Memuat pengeluaran…" else "Pengeluaran belum tersedia. Muat ulang saldo dan transaksi.")
        } else if (state.loaded && !state.loading && !state.syncError && state.error == null) Text("Belum ada anggaran untuk bulan ini.")
        else if (!state.loading) Text("Anggaran belum dapat dipastikan. Muat ulang data.")
    }
}

@Composable
fun BudgetScreen(state: BudgetUiState, dashboard: DashboardUiState, vm: BudgetViewModel?, onBack: () -> Unit,
    onRefreshTransactions: () -> Unit, modifier: Modifier = Modifier) {
    val month = YearMonth.parse(state.month)
    val budget = state.items.singleOrNull { it.monthId == state.month }
    val enabled = vm != null && !state.locked && !state.loading
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Text("Anggaran Bulanan", style = MaterialTheme.typography.headlineMedium)
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("id-ID"))), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            OutlinedButton(onClick = { vm?.select(month.minusMonths(1)) }, enabled = enabled && month > YearMonth.of(1, 1)) { Text("Bulan sebelumnya") }
            OutlinedButton(onClick = { vm?.select(month.plusMonths(1)) }, enabled = enabled && month < YearMonth.of(9999, 12)) { Text("Bulan berikutnya") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            TextButton(onClick = { vm?.select(month.minusYears(1)) }, enabled = enabled && month.year > 1) { Text("Tahun sebelumnya") }
            TextButton(onClick = { vm?.select(month.plusYears(1)) }, enabled = enabled && month.year < 9999) { Text("Tahun berikutnya") }
        }
        BudgetSummary(state, dashboard, month)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            state.pending -> {
                if (!state.confirmed) Button(onClick = { vm?.retryWrite() }, enabled = !state.busy && !state.loading) { Text("Coba simpan lagi") }
                OutlinedButton(onClick = { vm?.refresh() }, enabled = !state.busy && !state.loading) {
                    Text(if (state.confirmed) "Coba ulang refresh saja" else "Muat data server dan periksa status")
                }
            }
            state.editing -> {
                OpeningBalanceField(WalletProvider("budget_limit", "Batas Anggaran", WalletType.Cash), state.input, enabled, positiveOnly = true) { _, value -> vm?.input(value) }
                Button(onClick = { vm?.save() }, enabled = enabled) { Text("Simpan") }
                TextButton(onClick = { vm?.cancel() }, enabled = enabled) { Text("Batal") }
            }
            else -> {
                Button(onClick = { vm?.open() }, enabled = enabled) { Text(if (budget == null) "Atur anggaran" else "Ubah anggaran") }
                if (budget != null) TextButton(onClick = { vm?.askDelete() }, enabled = enabled) { Text("Hapus anggaran") }
            }
        }
        OutlinedButton(onClick = { vm?.refresh() }, enabled = !state.busy && !state.loading) { Text("Muat ulang anggaran") }
        OutlinedButton(onClick = onRefreshTransactions, enabled = !dashboard.refreshing) { Text("Muat ulang pengeluaran") }
    }
    if (state.deleting && !state.pending) AlertDialog(onDismissRequest = onBack,
        title = { Text("Hapus anggaran?") }, text = { Text("Anggaran ${state.month} akan dihapus. Transaksi dan saldo dompet tidak berubah.") },
        confirmButton = { TextButton(onClick = { vm?.delete() }, enabled = enabled) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = onBack, enabled = enabled) { Text("Batal") } })
}
