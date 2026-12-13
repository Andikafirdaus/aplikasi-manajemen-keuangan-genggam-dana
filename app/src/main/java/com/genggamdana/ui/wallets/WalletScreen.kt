package com.genggamdana.ui.wallets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.genggamdana.data.onboarding.*
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.onboarding.OpeningBalanceField
import com.genggamdana.ui.theme.DanaSpacing

@Composable
fun WalletScreen(state: WalletUiState, dashboard: DashboardUiState, vm: WalletViewModel?,
    onBack: () -> Unit, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val snapshot = dashboard.snapshot
    val wallets = snapshot?.wallets.orEmpty()
    val enabled = vm != null && !state.busy && state.pending == null && !dashboard.refreshing
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Text("Kelola Sumber Dana", style = MaterialTheme.typography.headlineMedium)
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
                available.forEach { provider ->
                    Row {
                        RadioButton(state.providerId == provider.id, onClick = { vm?.change(providerId = provider.id) }, enabled = enabled)
                        Text(provider.name, Modifier.padding(top = DanaSpacing.Medium))
                    }
                }
                if (wallets.any { !it.active }) Text("Provider yang diarsipkan sudah dimiliki. Gunakan Aktifkan kembali pada daftar Arsip di bawah.")
                OpeningBalanceField(WalletProvider("opening_balance", "Saldo awal", WalletType.Cash), state.balance, enabled) { _, value -> vm?.change(balance = value) }
                Text("Saldo awal menambah Total Saldo tanpa membuat transaksi pemasukan.")
                Button(onClick = { vm?.save(snapshot) }, enabled = enabled && state.providerId.isNotEmpty()) { Text("Simpan") }
                TextButton(onClick = { vm?.cancel() }, enabled = enabled) { Text("Batal") }
            }
            else -> Button(onClick = { vm?.open() }, enabled = enabled && snapshot != null) { Text("Tambah sumber dana") }
        }
        listOf(true, false).forEach { active ->
            Text(if (active) "Aktif" else "Arsip", style = MaterialTheme.typography.titleLarge)
            val items = wallets.filter { it.active == active }
            if (items.isEmpty()) Text(if (active) "Belum ada sumber dana aktif." else "Tidak ada sumber dana arsip.")
            items.forEach { wallet ->
                DanaCard(Modifier.fillMaxWidth()) {
                    Text(WalletCatalog.providers.single { it.id == wallet.providerId }.name, style = MaterialTheme.typography.titleMedium)
                    Text(when (wallet.type) { WalletType.Bank -> "Bank"; WalletType.Ewallet -> "E-wallet"; WalletType.Cash -> "Uang tunai" })
                    Text(rupiah(requireNotNull(snapshot).walletBalance(wallet.providerId)), style = MaterialTheme.typography.titleLarge)
                    Text(if (wallet.active) "Aktif" else "Arsip")
                    if (wallet.type == WalletType.Cash) Text("Cash selalu aktif")
                    else TextButton(onClick = {
                        if (wallet.active) vm?.archive(wallet) else vm?.reactivate(wallet, snapshot)
                    }, enabled = enabled) { Text(if (wallet.active) "Arsipkan" else "Aktifkan kembali") }
                }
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
