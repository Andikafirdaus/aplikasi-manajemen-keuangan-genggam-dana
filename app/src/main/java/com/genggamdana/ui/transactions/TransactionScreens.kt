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
import com.genggamdana.ui.onboarding.OpeningBalanceField
import com.genggamdana.ui.theme.DanaSpacing
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))

@Composable
fun TransactionEntry(state: TransactionFormState, dashboard: DashboardUiState, vm: TransactionViewModel?,
    onHistory: () -> Unit, modifier: Modifier = Modifier,
    categories: com.genggamdana.ui.categories.CategoryUiState = com.genggamdana.ui.categories.CategoryUiState()) {
    val context = LocalContext.current
    val enabled = !state.busy && (state.pending == null || state.original != null)
    val cancel = {
        if (!state.busy) {
            if (!state.confirmed || state.refreshed) vm?.reset()
            if (state.original != null) onHistory()
        }
    }
    androidx.activity.compose.BackHandler(enabled = state.original != null) { cancel() }
    val time = state.time.atZone(TransactionMath.jakarta)
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Text(stringResource(if (state.original != null) R.string.tx_edit else R.string.tx_add), style = MaterialTheme.typography.headlineMedium)
        if (state.type == null) {
            Button(onClick = { vm?.start("income") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_income)) }
            Button(onClick = { vm?.start("expense") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_expense)) }
        } else if (state.confirmed) {
            Text(stringResource(if (state.original != null) R.string.tx_mutation_saved else R.string.tx_saved))
            state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (state.busy) CircularProgressIndicator()
            if (!state.refreshed) Button(onClick = { vm?.retryRefresh() }, enabled = !state.busy) { Text(stringResource(R.string.tx_refresh)) }
            Button(onClick = { vm?.reset(); onHistory() }, enabled = !state.busy && state.refreshed) { Text(stringResource(R.string.tx_history)) }
        } else {
            Text(stringResource(R.string.tx_type), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(if (state.type == "income") R.string.tx_income else R.string.tx_expense))
            Text(stringResource(R.string.tx_wallet), style = MaterialTheme.typography.titleMedium)
            val wallets = dashboard.snapshot?.wallets.orEmpty()
            if (wallets.isEmpty()) Text(stringResource(R.string.tx_no_wallet))
            wallets.forEach { wallet ->
                Row {
                    RadioButton(selected = state.walletId == wallet.providerId, enabled = enabled,
                        onClick = { vm?.edit(wallet = wallet.providerId) })
                    Text(WalletCatalog.providers.single { it.id == wallet.providerId }.name, modifier = Modifier.padding(top = DanaSpacing.Medium))
                }
            }
            OpeningBalanceField(WalletProvider("transaction", stringResource(R.string.tx_amount), WalletType.Cash),
                state.amount, enabled, positiveOnly = true) { _, value -> vm?.edit(amount = value) }
            Text(stringResource(R.string.tx_category), style = MaterialTheme.typography.titleMedium)
            TransactionCategories.forType(state.type).forEach { (id, label) ->
                Row {
                    RadioButton(selected = state.categoryId == id, enabled = enabled, onClick = { vm?.edit(category = id) })
                    Text(stringResource(label), modifier = Modifier.padding(top = DanaSpacing.Medium))
                }
            }
            if (categories.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (categories.error != null) Text(stringResource(R.string.categories_load_error), color = MaterialTheme.colorScheme.error)
            val customOptions = categories.items.filter { it.type == state.type && (!it.archived || it.categoryId == state.original?.categoryId) }
            customOptions.forEach { item ->
                Row {
                    RadioButton(state.categoryId == item.categoryId, onClick = { vm?.edit(category = item.categoryId) }, enabled = enabled)
                    Text(item.name + if (item.archived) " (${stringResource(R.string.categories_archived)})" else "",
                        modifier = Modifier.padding(top = DanaSpacing.Medium))
                }
            }
            val originalCategory = state.original?.categoryId
            if (originalCategory != null && originalCategory !in TransactionCategories.forType(state.type) && customOptions.none { it.categoryId == originalCategory }) {
                Row {
                    RadioButton(state.categoryId == originalCategory, onClick = { vm?.edit(category = originalCategory) }, enabled = enabled)
                    Text(stringResource(R.string.categories_unknown))
                }
            }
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
            state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (state.busy) CircularProgressIndicator()
            Button(onClick = { vm?.save(dashboard.snapshot) }, enabled = !state.busy && vm != null,
                modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_save)) }
            if (state.pending == null || state.original != null) TextButton(onClick = cancel, enabled = !state.busy) {
                Text(stringResource(if (state.original != null) R.string.tx_cancel else R.string.tx_back))
            }
        }
    }
    if (state.warning) AlertDialog(onDismissRequest = { vm?.dismissWarning() },
        title = { Text(stringResource(R.string.tx_warning_title)) }, text = { Text(stringResource(R.string.tx_warning_message)) },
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
            val type = stringResource(if (item.type == "income") R.string.tx_income else R.string.tx_expense)
            val category = com.genggamdana.ui.categories.categoryName(item.type, item.categoryId, categories)
            Text(stringResource(R.string.tx_history_detail, type, category), style = MaterialTheme.typography.titleMedium)
            Text(if (visible) (if (item.type == "income") "+" else "−") + rupiah(item.amount) else "••••••",
                style = MaterialTheme.typography.titleLarge)
            Text(WalletCatalog.providers.firstOrNull { it.id == item.walletId }?.name ?: item.walletId)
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
                    stringResource(if (target.type == "income") R.string.tx_income else R.string.tx_expense),
                    rupiah(target.amount), WalletCatalog.providers.firstOrNull { it.id == target.walletId }?.name ?: target.walletId))
                form.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (form.busy) CircularProgressIndicator()
            }
        },
        confirmButton = { TextButton(onClick = { vm?.delete() }, enabled = !form.busy) { Text(stringResource(R.string.tx_delete)) } },
        dismissButton = { TextButton(onClick = { vm?.reset() }, enabled = !form.busy) { Text(stringResource(R.string.tx_cancel)) } }
    )
}
