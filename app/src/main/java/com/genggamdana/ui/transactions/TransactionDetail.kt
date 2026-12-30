package com.genggamdana.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.categories.CategoryUiState
import com.genggamdana.ui.components.*
import com.genggamdana.ui.dashboard.*
import com.genggamdana.ui.theme.DanaSpacing

@Composable
internal fun TransactionDetail(transactionId: String, dashboard: DashboardUiState, categories: CategoryUiState,
    form: TransactionFormState, vm: TransactionViewModel?, onBack: () -> Unit, onDeleted: () -> Unit,
    onEdit: (ManualTransaction) -> Unit, modifier: Modifier = Modifier) {
    val resolved = remember(dashboard.snapshot, transactionId) {
        dashboard.snapshot?.transactions?.firstOrNull { it.transactionId == transactionId }
    }
    val item = resolved.takeUnless { form.deleting && form.confirmed }
    LaunchedEffect(form.confirmed, form.deleting, form.refreshed, resolved) {
        if (form.confirmed && form.deleting && form.refreshed && resolved == null) {
            vm?.reset()
            onDeleted()
        }
    }
    val colors = homeColors()
    val locked = form.busy || (form.confirmed && form.deleting && !form.refreshed)
    val enabled = vm != null && item != null && !locked && !dashboard.accessDenied
    Column(modifier.fillMaxSize().background(colors.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            DanaBackButton(onBack, enabled = !locked)
            Text("Detail transaksi", Modifier.weight(1f).testTag("screen_title"), style = homeStyle(20, 26, HomeWeight.Emphasis), color = colors.text)
            MoreActions(enabled, if (item == null) emptyList() else listOf(
                stringResource(R.string.tx_edit) to { onEdit(item) },
                stringResource(R.string.tx_delete) to { vm?.manage(item, deleting = true); Unit }
            ))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (form.confirmed && !form.refreshed) {
                DataNotice(form.error?.let { stringResource(it) } ?: stringResource(R.string.tx_mutation_saved),
                    error = form.error != null, retry = { vm?.retryRefresh() })
            }
            if (item == null) {
                if (!form.confirmed) DataNotice(if (dashboard.accessDenied) "Akses transaksi tidak tersedia."
                    else if (dashboard.refreshing) "Memuat transaksi…" else "Transaksi tidak ditemukan atau sudah dihapus.")
                return@Column
            }
            val typeLabel = when (item.type) { "income" -> stringResource(R.string.tx_income); "expense" -> stringResource(R.string.tx_expense); else -> "Pindah Saldo" }
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerCategory(item, size = 56.dp, corners = 16.dp, icon = 28.dp)
                Text(typeLabel, style = homeStyle(13, 18, HomeWeight.Medium), color = colors.secondary)
                Text(ledgerAmount(item), Modifier.testTag("detail_amount"), style = homeStyle(28, 34, HomeWeight.Emphasis), color = ledgerAccent(item.type))
            }
            val zone = item.instant.atZone(TransactionMath.jakarta)
            val rows = buildList {
                if (item.type == "transfer") {
                    add("Dari sumber dana" to (item.walletId to providerName(item.walletId)))
                    item.destinationWalletId?.let { add("Ke sumber dana" to (it to providerName(it))) }
                } else {
                    add("Kategori" to (null to ledgerTitle(item, categories.items)))
                    add("Sumber dana" to (item.walletId to providerName(item.walletId)))
                }
                add("Tanggal" to (null to zone.format(ledgerDate)))
                add("Waktu" to (null to zone.format(ledgerClock)))
            }
            HomeCard {
                Column(Modifier.padding(14.dp)) {
                    rows.forEachIndexed { index, (label, target) ->
                        if (index > 0) HorizontalDivider(color = colors.border)
                        DetailRow(label, target.second, target.first)
                    }
                }
            }
            if (item.note.isNotBlank()) HomeCard(Modifier.testTag("detail_note_card")) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Catatan", style = homeStyle(14, 20, HomeWeight.Medium), color = colors.text)
                    Text(item.note, style = homeStyle(14, 21), color = colors.text)
                }
            }
        }
    }
    val target = form.original
    if (form.deleting && target != null && !form.confirmed && !dashboard.accessDenied && resolved != null) AlertDialog(
        onDismissRequest = { if (!form.busy) vm?.reset() },
        title = { Text(stringResource(R.string.tx_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                Text(stringResource(R.string.tx_delete_detail,
                    if (target.type == "transfer") "Pindah Saldo" else stringResource(if (target.type == "income") R.string.tx_income else R.string.tx_expense),
                    rupiah(target.amount), ledgerWalletRoute(target)))
                form.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (form.busy) CircularProgressIndicator()
            }
        },
        confirmButton = { TextButton(onClick = { vm?.delete() }, enabled = !form.busy) { Text(stringResource(R.string.tx_delete)) } },
        dismissButton = { TextButton(onClick = { vm?.reset() }, enabled = !form.busy) { Text(stringResource(R.string.tx_cancel)) } }
    )
}

@Composable
private fun DetailRow(label: String, value: String, walletId: String? = null) {
    val colors = homeColors()
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(.9f), style = homeStyle(13, 18), color = colors.secondary)
        Row(Modifier.weight(1.1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            walletId?.let { WalletLogo(it) }
            Text(value, style = homeStyle(14, 20, HomeWeight.Medium), color = colors.text, textAlign = TextAlign.End)
        }
    }
}
