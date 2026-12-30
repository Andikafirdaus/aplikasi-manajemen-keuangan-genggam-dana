package com.genggamdana.ui.transactions

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.genggamdana.R
import com.genggamdana.data.onboarding.*
import com.genggamdana.data.transactions.*
import com.genggamdana.ui.components.*
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.theme.DanaSpacing
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TransactionEntry(state: TransactionFormState, dashboard: DashboardUiState, vm: TransactionViewModel?,
    onHistory: () -> Unit, modifier: Modifier = Modifier,
    categories: com.genggamdana.ui.categories.CategoryUiState = com.genggamdana.ui.categories.CategoryUiState(),
    onBack: () -> Unit) {
    val context = LocalContext.current
    val enabled = !state.busy && (state.pending == null || state.original != null)
    val time = state.time.atZone(TransactionMath.jakarta)
    var discard by remember(state.type, state.original) { mutableStateOf(false) }
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        val title = when (state.type) { "income" -> "Pemasukan"; "expense" -> "Pengeluaran"; "transfer" -> "Pindah Saldo"; else -> "Tambah" }
        Text(if (state.original != null) "Edit $title" else title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("screen_title"))
        if (state.type == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
                TransactionChoice("income", "Pemasukan", "Catat uang masuk", Modifier.weight(1f), vm)
                TransactionChoice("expense", "Pengeluaran", "Catat uang keluar", Modifier.weight(1f), vm)
            }
            TransactionChoice("transfer", "Pindah Saldo", "Pindahkan saldo antarsumber dana", Modifier.fillMaxWidth(), vm)
        } else if (state.confirmed) {
            Text(stringResource(if (state.original != null) R.string.tx_mutation_saved else R.string.tx_saved))
            state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (state.busy) CircularProgressIndicator()
            if (!state.refreshed) Button(onClick = { vm?.retryRefresh() }, enabled = !state.busy) { Text(stringResource(R.string.tx_refresh)) }
            Button(onClick = { vm?.reset(); onHistory() }, enabled = !state.busy && state.refreshed) { Text(stringResource(R.string.tx_history)) }
        } else {
            if (state.type == "expense") {
                com.genggamdana.ui.receipts.ReceiptScanSection(
                    enabled = enabled && state.pending == null && vm != null,
                    onApply = { amount, date, note -> vm?.applyReceipt(amount, date, note) })
            }
            if (state.draftError) Text("Draf lokal tidak dapat diperbarui. Periksa ruang penyimpanan.", color = MaterialTheme.colorScheme.error)
            if (state.draftSaved) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (state.pending == null) "Draf tersimpan otomatis" else "Pengiriman menunggu konfirmasi",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                if (enabled && state.pending == null) TextButton(onClick = { discard = true }) { Text("Buang draf") }
            }
            Text(stringResource(R.string.tx_amount), style = MaterialTheme.typography.labelLarge)
            TransactionAmountField(state.amount, enabled, financeColor(state.type.orEmpty())) { vm?.edit(amount = it) }
            if (state.type == "transfer") Text("Hanya mencatat perpindahan saldo, bukan mengirim uang lewat bank.", style = MaterialTheme.typography.bodySmall)
            DanaCard(Modifier.fillMaxWidth()) {
            Text(if (state.type == "transfer") "Dari sumber dana" else "Sumber dana", style = MaterialTheme.typography.labelLarge)
            val wallets = dashboard.snapshot?.wallets.orEmpty().filter { it.active || it.providerId == state.original?.walletId }
            if (wallets.isEmpty()) Text(stringResource(R.string.tx_no_wallet))
            val walletOptions = wallets.map { wallet ->
                wallet.providerId to (WalletCatalog.providers.single { it.id == wallet.providerId }.name + if (!wallet.active) " (Arsip)" else "")
            }
            FormDropdown(
                selectedLabel = walletOptions.firstOrNull { it.first == state.walletId }?.second ?: "Pilih dompet",
                options = walletOptions,
                enabled = enabled && walletOptions.isNotEmpty(),
                leading = { WalletLogo(it) }, selectedId = state.walletId,
                onSelect = { vm?.edit(wallet = it) }
            )
            if (state.type == "transfer") {
                Text("↓  Ke sumber dana", style = MaterialTheme.typography.labelLarge)
                val destinations = dashboard.snapshot?.wallets.orEmpty().filter {
                    it.providerId != state.walletId && (it.active || it.providerId == state.original?.destinationWalletId)
                }
                if (destinations.isEmpty()) Text("Tidak ada dompet tujuan yang tersedia.")
                val destinationOptions = destinations.map { wallet ->
                    wallet.providerId to (WalletCatalog.providers.single { it.id == wallet.providerId }.name + if (!wallet.active) " (Arsip)" else "")
                }
                FormDropdown(
                    selectedLabel = destinationOptions.firstOrNull { it.first == state.destinationWalletId }?.second ?: "Pilih dompet tujuan",
                    options = destinationOptions,
                    enabled = enabled && destinationOptions.isNotEmpty(),
                    leading = { WalletLogo(it) }, selectedId = state.destinationWalletId,
                    onSelect = { vm?.edit(destination = it) }
                )
            } else {
                Text(stringResource(R.string.tx_category), style = MaterialTheme.typography.titleMedium)
                if (categories.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (categories.error != null) Text(stringResource(R.string.categories_load_error), color = MaterialTheme.colorScheme.error)
                val customOptions = categories.items.filter { it.type == state.type && (!it.archived || it.categoryId == state.original?.categoryId) }
                val categoryOptions = buildList {
                    TransactionCategories.forType(state.type).forEach { (id, label) -> add(id to stringResource(label)) }
                    customOptions.forEach { item ->
                        add(item.categoryId to (item.name + if (item.archived) " (${stringResource(R.string.categories_archived)})" else ""))
                    }
                    val originalCategory = state.original?.categoryId
                    if (originalCategory != null && originalCategory !in TransactionCategories.forType(state.type) && customOptions.none { it.categoryId == originalCategory }) {
                        add(originalCategory to stringResource(R.string.categories_unknown))
                    }
                }
                FormDropdown(
                    selectedLabel = categoryOptions.firstOrNull { it.first == state.categoryId }?.second ?: "Pilih kategori",
                    options = categoryOptions,
                    enabled = enabled && categoryOptions.isNotEmpty(),
                    leading = { CategoryIcon(state.type, it) }, selectedId = state.categoryId,
                    onSelect = { vm?.edit(category = it) }
                )
            }
            }
            val pickDate: () -> Unit = {
                DatePickerDialog(context, { _, year, month, day ->
                    vm?.selectDate(LocalDate.of(year, month + 1, day))
                }, time.year, time.monthValue - 1, time.dayOfMonth).show()
            }
            val pickTime: () -> Unit = {
                TimePickerDialog(context, { _, hour, minute -> vm?.selectTime(LocalTime.of(hour, minute)) },
                    time.hour, time.minute, true).show()
            }
            IncomeDateTimeCard(time, enabled, pickDate, pickTime)
            OutlinedTextField(state.note, { vm?.edit(note = it) }, enabled = enabled,
                label = { Text(stringResource(R.string.tx_note)) }, isError = state.note.length > 250, modifier = Modifier.fillMaxWidth())
            state.error?.let {
                Text(if (state.type == "transfer" && it == R.string.tx_invalid)
                    "Pilih dua dompet berbeda yang tersedia, isi nominal positif dalam batas Long, dan catatan maksimal 250 karakter."
                    else stringResource(it), color = MaterialTheme.colorScheme.error)
            }
            if (state.busy) CircularProgressIndicator()
            Button(onClick = { vm?.save(dashboard.snapshot, categories = categories.items) }, enabled = !state.busy && vm != null,
                modifier = Modifier.fillMaxWidth()) { Text(if (state.pending == null) "Simpan ${title.lowercase()}" else "Coba simpan lagi") }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Buang draf?") },
        text = { Text("Isian lokal akan dihapus.") },
        confirmButton = { TextButton(onClick = { vm?.discardDraft(); discard = false }) { Text("Buang draf") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Batal") } })
    if (state.warning) AlertDialog(onDismissRequest = onBack,
        title = { Text(if (state.type == "transfer") "Pindah saldo melebihi saldo" else stringResource(R.string.tx_warning_title)) },
        text = { Text(if (state.type == "transfer") "Saldo dompet asal akan menjadi negatif. Tetap catat perpindahan ini?" else stringResource(R.string.tx_warning_message)) },
        confirmButton = { TextButton(onClick = { vm?.save(dashboard.snapshot, true, categories.items) }) { Text(stringResource(R.string.tx_confirm)) } },
        dismissButton = { TextButton(onClick = { vm?.dismissWarning() }) { Text(stringResource(R.string.tx_cancel)) } })
}


@Composable
private fun TransactionChoice(type: String, title: String, caption: String, modifier: Modifier, vm: TransactionViewModel?) {
    OutlinedCard(onClick = { vm?.start(type) }, modifier = modifier, enabled = vm != null,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(DanaSpacing.Large), verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            CategoryIcon(type)
            Text(title, color = financeColor(type), style = MaterialTheme.typography.titleMedium)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}