package com.genggamdana.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.ui.dashboard.HomeWeight
import com.genggamdana.ui.dashboard.homeColors
import com.genggamdana.ui.dashboard.homeStyle
import com.genggamdana.ui.theme.DanaSpacing

@Composable
internal fun ManageDataMenu(onClick: () -> Unit) {
    TextButton(onClick, modifier = Modifier.fillMaxWidth().testTag("Kelola Data"),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
        val colors = homeColors()
        Icon(painterResource(R.drawable.ic_data_storage), null, Modifier.size(20.dp), tint = colors.text)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Kelola Data", style = homeStyle(14, 20, HomeWeight.Medium), color = colors.text)
            Text("Kelola dan reset data keuangan akun", style = homeStyle(12, 16), color = colors.secondary)
        }
        Icon(painterResource(R.drawable.ic_ledger_chevron), null, Modifier.size(16.dp), tint = colors.secondary)
    }
}

@Composable
internal fun ManageDataScreen(state: FinancialResetState, vm: FinancialResetViewModel?, modifier: Modifier = Modifier) {
    val colors = homeColors()
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)) {
        Surface(onClick = { vm?.prepare() }, enabled = vm != null && !state.locked && state !is FinancialResetState.Unknown,
            modifier = Modifier.fillMaxWidth().testTag("financial_reset_prepare"), shape = RoundedCornerShape(16.dp),
            color = colors.expenseBackground, contentColor = colors.text) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_data_trash), null, Modifier.size(24.dp), tint = colors.expense)
                Column(Modifier.weight(1f)) {
                    Text("Reset data keuangan", style = homeStyle(16, 22, HomeWeight.Emphasis))
                    Text("Hapus transaksi dan mulai kembali dari saldo Rp0.", style = homeStyle(12, 16))
                }
            }
        }
        when (state) {
            FinancialResetState.Restoring -> ResetProgress("Sedang memeriksa status reset sebelumnya…")
            FinancialResetState.Preparing -> ResetProgress("Sedang menyiapkan ringkasan dari server…")
            FinancialResetState.Resetting, FinancialResetState.Verifying -> ResetProgress("Sedang mereset data keuangan...")
            is FinancialResetState.Failed -> Text(state.message, color = colors.expense)
            is FinancialResetState.Unknown -> {
                Text(state.message, color = colors.expense)
                OutlinedButton(onClick = { vm?.retryVerification() }) { Text("Verifikasi lagi") }
            }
            is FinancialResetState.Success -> Text(if (state.newData)
                "Data keuangan berhasil direset. Data baru terdeteksi dan tetap tersedia." else "Data keuangan berhasil direset.")
            FinancialResetState.Idle -> if (vm == null) Text("Reset data tidak tersedia untuk sesi ini.")
            is FinancialResetState.AwaitingConfirmation -> Unit
        }
    }
    if (state is FinancialResetState.AwaitingConfirmation && vm != null) ResetConfirmation(state, vm)
}

@Composable
private fun ResetProgress(message: String) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(message)
}

@Composable
private fun ResetConfirmation(state: FinancialResetState.AwaitingConfirmation, vm: FinancialResetViewModel) {
    val colors = homeColors()
    AlertDialog(onDismissRequest = vm::cancel, title = { Text("Reset data keuangan?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Seluruh transaksi, saldo, anggaran, dan draf akun ini akan direset. Kategori dan sumber dana tetap tersedia.")
                Text("Tindakan ini tidak dapat dibatalkan.")
                val count = state.plan.transactions.size
                Text(if (count > com.genggamdana.data.dashboard.MAX_RESET_DOCUMENTS) "Lebih dari 100 transaksi ditemukan."
                    else "Transaksi yang tercatat di server: $count.")
                if (state.plan.blocker == null) {
                    Text("Anggaran yang akan dihapus: ${state.plan.budgets.size}. Saldo awal yang akan dinolkan: ${state.plan.walletUpdates.size}.")
                    if (state.plan.missingTelegramReceipts.isNotEmpty()) {
                        Text("Penanda Telegram yang akan dibuat: ${state.plan.missingTelegramReceipts.size}.")
                    }
                }
                Text("Hentikan sementara pencatatan transaksi melalui Telegram dan perangkat lain selama proses reset.")
                state.plan.blocker?.let { Text(it, color = colors.expense) }
                OutlinedTextField(state.input, vm::input, modifier = Modifier.fillMaxWidth().testTag("financial_reset_input"),
                    label = { Text("Ketik RESET untuk melanjutkan.") }, singleLine = true, enabled = state.plan.blocker == null)
            }
        }, dismissButton = { TextButton(onClick = vm::cancel) { Text("Batal") } },
        confirmButton = {
            TextButton(onClick = vm::confirm, enabled = vm.canConfirm(state), modifier = Modifier.testTag("financial_reset_confirm"),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.expense)) { Text("Reset data") }
        })
}
