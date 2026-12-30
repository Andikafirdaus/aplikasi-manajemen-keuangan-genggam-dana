package com.genggamdana.ui.wallets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.genggamdana.data.onboarding.*
import com.genggamdana.ui.components.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.onboarding.OpeningBalanceField
import com.genggamdana.ui.theme.DanaSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(state: WalletUiState, dashboard: DashboardUiState, vm: WalletViewModel?,
    onBack: () -> Unit, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val snapshot = dashboard.snapshot
    val wallets = snapshot?.wallets.orEmpty()
    val enabled = vm != null && !state.busy && state.pending == null && !dashboard.refreshing
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        SectionHeader("Sumber Dana", if (enabled && snapshot != null && !state.adding && state.archiveTarget == null) "Tambah" else null) { vm?.open() }
        if (snapshot != null) DanaCard(Modifier.fillMaxWidth()) { Text("Total saldo"); Text(rupiah(snapshot.totals.overall), style = MaterialTheme.typography.headlineSmall); if (wallets.any { !it.active }) Text("Total termasuk saldo sumber dana arsip.", style = MaterialTheme.typography.bodySmall) }
        if (dashboard.refreshing && snapshot == null) FinanceSkeleton(SkeletonLayout.History)
        if (dashboard.refreshing || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (dashboard.error) Text("Data sumber dana mungkin belum terbaru. Muat ulang sebelum mengubahnya.", color = MaterialTheme.colorScheme.error)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        when {
            state.confirmed -> {
                Text("Perubahan sudah tersimpan di server.")
                Button(onClick = { vm?.retryRefresh() }, enabled = !state.busy) { Text("Coba ulang refresh saja") }
            }
            state.pending != null -> {
                Text("Menunggu konfirmasi perubahan. Data dikunci agar percobaan ulang tidak membuat dompet ganda.")
                Button(onClick = { vm?.save(snapshot) }, enabled = !state.busy) { Text("Coba simpan lagi") }
                OutlinedButton(onClick = { vm?.reloadUnconfirmed() }, enabled = !state.busy) { Text("Muat data server dan periksa status") }
            }
            state.adding -> {
                Text("Pilih bank atau e-wallet yang belum dimiliki", style = MaterialTheme.typography.titleMedium)
                val available = WalletCatalog.providers.filter { provider -> provider.type != WalletType.Cash && wallets.none { it.providerId == provider.id } }
                if (available.isEmpty()) Text("Semua provider sudah dimiliki.")
                OutlinedButton(onClick = { query = ""; picking = true }, enabled = enabled && available.isNotEmpty()) {
                    Text(state.providerId.takeIf { it.isNotEmpty() }?.let(::providerName) ?: "Pilih bank atau e-wallet")
                }
                if (picking) ModalBottomSheet(onDismissRequest = { picking = false }) {
                    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.Large)) {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Cari provider") }, singleLine = true)
                        val matches = available.filter { it.name.contains(query.trim(), ignoreCase = true) }
                        if (matches.isEmpty()) DataNotice("Provider tidak ditemukan.")
                        matches.groupBy { it.type }.forEach { (type, providers) ->
                            Text(walletTypeLabel(type), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = DanaSpacing.Medium))
                            providers.forEach { provider ->
                                TextButton(onClick = { vm?.change(providerId = provider.id); picking = false }, modifier = Modifier.fillMaxWidth()) {
                                    WalletLogo(provider.id); Text(provider.name, Modifier.weight(1f).padding(start = DanaSpacing.Small))
                                }
                            }
                        }
                    }
                }
                if (wallets.any { !it.active }) Text("Provider yang diarsipkan sudah dimiliki. Gunakan Aktifkan kembali pada daftar Arsip di bawah.")
                OpeningBalanceField(WalletProvider("opening_balance", "Saldo awal", WalletType.Cash), state.balance, enabled) { _, value -> vm?.change(balance = value) }
                Text("Saldo awal menambah Total Saldo tanpa membuat transaksi pemasukan.")
                Button(onClick = { vm?.save(snapshot) }, enabled = enabled && state.providerId.isNotEmpty()) { Text("Simpan sumber dana") }
                TextButton(onClick = { vm?.cancel() }, enabled = enabled) { Text("Batal") }
            }
            else -> Unit
        }
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf("Aktif", "Arsip").forEachIndexed { index, label -> Tab(tab == index, { tab = index }, text = { Text(label) }) }
        }
        val shown = wallets.filter { it.active == (tab == 0) }
        if (snapshot != null && shown.isEmpty()) DataNotice(if (tab == 0) "Belum ada sumber dana aktif." else "Tidak ada sumber dana arsip.")
        if (snapshot != null && shown.isNotEmpty()) DanaCard(Modifier.fillMaxWidth()) {
            shown.forEachIndexed { index, wallet ->
                if (index > 0) HorizontalDivider()
                WalletRow(wallet.providerId, snapshot.walletBalance(wallet.providerId), archived = !wallet.active,
                    trailing = if (wallet.type == WalletType.Cash) null else {{
                        MoreActions(enabled, listOf((if (wallet.active) "Arsipkan" else "Aktifkan kembali") to {
                            if (wallet.active) vm?.archive(wallet) else vm?.reactivate(wallet, snapshot)
                        }))
                    }})
            }
        }
        OutlinedButton(onClick = onRefresh, enabled = !state.busy && state.pending == null && !dashboard.refreshing) { Text("Muat ulang sumber dana") }
    }
    state.archiveTarget?.takeIf { state.pending == null }?.let { wallet ->
        AlertDialog(onDismissRequest = onBack, title = { Text("Arsipkan sumber dana?") },
            text = { Text("${WalletCatalog.providers.single { it.id == wallet.providerId }.name} tidak akan tersedia untuk transaksi baru. Saldo dan riwayat tetap tersimpan serta dihitung dalam Total Saldo.") },
            confirmButton = { TextButton(onClick = { vm?.save(snapshot) }, enabled = enabled) { Text("Arsipkan") } },
            dismissButton = { TextButton(onClick = { vm?.cancel() }, enabled = enabled) { Text("Batal") } })
    }
}
