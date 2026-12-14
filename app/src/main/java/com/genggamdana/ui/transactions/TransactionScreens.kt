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
import androidx.compose.ui.res.stringResource
import com.genggamdana.R
import com.genggamdana.data.onboarding.*
import com.genggamdana.data.transactions.*
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.theme.DanaSpacing
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun walletRoute(item: ManualTransaction): String {
    fun name(id: String) = WalletCatalog.providers.firstOrNull { it.id == id }?.name ?: id
    return name(item.walletId) + (item.destinationWalletId?.let { " → " + name(it) } ?: "")
}

private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))

@Composable
fun TransactionEntry(state: TransactionFormState, dashboard: DashboardUiState, vm: TransactionViewModel?,
    onHistory: () -> Unit, modifier: Modifier = Modifier,
    categories: com.genggamdana.ui.categories.CategoryUiState = com.genggamdana.ui.categories.CategoryUiState(),
    onBack: () -> Unit) {
    val context = LocalContext.current
    val enabled = !state.busy && (state.pending == null || state.original != null)
    val time = state.time.atZone(TransactionMath.jakarta)
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Text(stringResource(if (state.original != null) R.string.tx_edit else R.string.tx_add), style = MaterialTheme.typography.headlineMedium)
        if (state.type == null) {
            Button(onClick = { vm?.start("income") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_income)) }
            Button(onClick = { vm?.start("expense") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_expense)) }
            Button(onClick = { vm?.start("transfer") }, modifier = Modifier.fillMaxWidth()) { Text("Transfer") }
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
                    onApply = { amount, date, note ->
                        vm?.edit(amount = amount?.toString() ?: state.amount,
                            time = date?.atTime(time.toLocalTime())?.atZone(TransactionMath.jakarta)?.toInstant() ?: state.time,
                            note = note ?: state.note)
                    })
            }
            Text(stringResource(R.string.tx_type), style = MaterialTheme.typography.labelLarge)
            Text(if (state.type == "transfer") "Transfer" else stringResource(if (state.type == "income") R.string.tx_income else R.string.tx_expense))
            Text(if (state.type == "transfer") "Dompet asal" else if (state.type == "expense") "Dompet aktif" else stringResource(R.string.tx_wallet),
                style = MaterialTheme.typography.titleMedium)
            val wallets = dashboard.snapshot?.wallets.orEmpty().filter { it.active || it.providerId == state.original?.walletId }
            if (wallets.isEmpty()) Text(stringResource(R.string.tx_no_wallet))
            val walletOptions = wallets.map { wallet ->
                wallet.providerId to (WalletCatalog.providers.single { it.id == wallet.providerId }.name + if (!wallet.active) " (Arsip)" else "")
            }
            FormDropdown(
                selectedLabel = walletOptions.firstOrNull { it.first == state.walletId }?.second ?: "Pilih dompet",
                options = walletOptions,
                enabled = enabled && walletOptions.isNotEmpty(),
                onSelect = { vm?.edit(wallet = it) }
            )
            if (state.type == "transfer") {
                Text("Dompet tujuan", style = MaterialTheme.typography.titleMedium)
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
                    onSelect = { vm?.edit(category = it) }
                )
            }
            Text(stringResource(R.string.tx_amount), style = MaterialTheme.typography.titleMedium)
            TransactionAmountField(state.amount, enabled) { vm?.edit(amount = it) }
            OutlinedButton(enabled = enabled, onClick = {
                DatePickerDialog(context, { _, year, month, day ->
                    vm?.edit(time = time.withDayOfMonth(1).withYear(year).withMonth(month + 1).withDayOfMonth(day).toInstant())
                }, time.year, time.monthValue - 1, time.dayOfMonth).show()
            }) { Text(stringResource(R.string.tx_date, time.toLocalDate().toString())) }
            OutlinedButton(enabled = enabled, onClick = {
                TimePickerDialog(context, { _, hour, minute -> vm?.edit(time = time.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant()) },
                    time.hour, time.minute, true).show()
            }) { Text(stringResource(R.string.tx_time, time.format(DateTimeFormatter.ofPattern("HH:mm")))) }
            OutlinedTextField(state.note, { vm?.edit(note = it) }, enabled = enabled,
                label = { Text(stringResource(R.string.tx_note)) }, isError = state.note.length > 250, modifier = Modifier.fillMaxWidth())
            state.error?.let {
                Text(if (state.type == "transfer" && it == R.string.tx_invalid)
                    "Pilih dua dompet berbeda yang tersedia, isi nominal positif dalam batas Long, dan catatan maksimal 250 karakter."
                    else stringResource(it), color = MaterialTheme.colorScheme.error)
            }
            if (state.busy) CircularProgressIndicator()
            Button(onClick = { vm?.save(dashboard.snapshot) }, enabled = !state.busy && vm != null,
                modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_save)) }
        }
    }
    if (state.warning) AlertDialog(onDismissRequest = onBack,
        title = { Text(if (state.type == "transfer") "Transfer melebihi saldo" else stringResource(R.string.tx_warning_title)) },
        text = { Text(if (state.type == "transfer") "Saldo dompet asal akan menjadi negatif. Tetap catat transfer ini?" else stringResource(R.string.tx_warning_message)) },
        confirmButton = { TextButton(onClick = { vm?.save(dashboard.snapshot, true) }) { Text(stringResource(R.string.tx_confirm)) } },
        dismissButton = { TextButton(onClick = { vm?.dismissWarning() }) { Text(stringResource(R.string.tx_cancel)) } })
}


@Composable
fun TransactionRows(items: List<ManualTransaction>, visible: Boolean = true,
    onEdit: ((ManualTransaction) -> Unit)? = null, onDelete: ((ManualTransaction) -> Unit)? = null,
    actionsEnabled: Boolean = true,
    categories: List<com.genggamdana.data.categories.CustomCategory> = emptyList()) {
    if (items.isEmpty()) DanaCard(Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_empty)) }
    items.forEach { item ->
        DanaCard(Modifier.fillMaxWidth()) {
            val transfer = item.type == "transfer"
            val type = if (transfer) "Transfer" else stringResource(if (item.type == "income") R.string.tx_income else R.string.tx_expense)
            val category = if (transfer) "" else com.genggamdana.ui.categories.categoryName(item.type, item.categoryId, categories)
            Text(if (transfer) type else stringResource(R.string.tx_history_detail, type, category), style = MaterialTheme.typography.titleMedium)
            Text(if (visible) (if (transfer) "" else if (item.type == "income") "+" else "−") + rupiah(item.amount) else "••••••",
                style = MaterialTheme.typography.titleLarge)
            Text(walletRoute(item))
            Text(item.instant.atZone(TransactionMath.jakarta).format(dateFormat), style = MaterialTheme.typography.bodySmall)
            if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodyMedium)
            if (onEdit != null && onDelete != null) {
                var expanded by remember(item.transactionId) { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { expanded = true }, enabled = actionsEnabled) { Text(stringResource(R.string.tx_actions)) }
                    DropdownMenu(expanded = expanded && actionsEnabled, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.tx_edit)) }, onClick = { expanded = false; onEdit(item) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.tx_delete)) }, onClick = { expanded = false; onDelete(item) })
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionHistory(state: DashboardUiState, onRefresh: () -> Unit, modifier: Modifier = Modifier,
    form: TransactionFormState = TransactionFormState(), vm: TransactionViewModel? = null,
    onEdit: (ManualTransaction) -> Unit = {},
    categories: com.genggamdana.ui.categories.CategoryUiState = com.genggamdana.ui.categories.CategoryUiState()) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)) {
        Text(stringResource(R.string.tx_history), style = MaterialTheme.typography.headlineMedium)
        if (state.refreshing) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(stringResource(R.string.tx_loading)) }
        if (state.error) Text(stringResource(R.string.tx_read_error), color = MaterialTheme.colorScheme.error)
        if (form.confirmed && form.original != null) {
            Text(stringResource(R.string.tx_mutation_saved))
            form.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (!form.refreshed) Button(onClick = { vm?.retryRefresh() }, enabled = !form.busy) { Text(stringResource(R.string.tx_refresh)) }
        }
        if (state.snapshot != null) TransactionRows(state.snapshot.transactions,
            onEdit = onEdit, onDelete = { vm?.manage(it, deleting = true) },
            actionsEnabled = vm != null && !form.busy && (!form.confirmed || form.refreshed), categories = categories.items)
        if (categories.error != null) Text(stringResource(R.string.categories_load_error), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRefresh, enabled = !state.refreshing && !form.busy) { Text(stringResource(R.string.tx_refresh)) }
    }
    val target = form.original
    if (form.deleting && target != null && !form.confirmed) AlertDialog(
        onDismissRequest = { if (!form.busy) vm?.reset() },
        title = { Text(stringResource(R.string.tx_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                Text(stringResource(R.string.tx_delete_detail,
                    if (target.type == "transfer") "Transfer" else stringResource(if (target.type == "income") R.string.tx_income else R.string.tx_expense),
                    rupiah(target.amount), walletRoute(target)))
                form.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (form.busy) CircularProgressIndicator()
            }
        },
        confirmButton = { TextButton(onClick = { vm?.delete() }, enabled = !form.busy) { Text(stringResource(R.string.tx_delete)) } },
        dismissButton = { TextButton(onClick = { vm?.reset() }, enabled = !form.busy) { Text(stringResource(R.string.tx_cancel)) } }
    )
}
