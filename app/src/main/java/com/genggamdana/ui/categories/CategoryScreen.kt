package com.genggamdana.ui.categories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.genggamdana.R
import com.genggamdana.data.categories.CustomCategory
import com.genggamdana.data.transactions.TransactionCategories
import com.genggamdana.ui.components.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.genggamdana.ui.theme.DanaSpacing

@Composable
fun categoryName(type: String, id: String, items: List<CustomCategory>): String =
    TransactionCategories.forType(type)[id]?.let { stringResource(it) }
        ?: items.firstOrNull { it.categoryId == id && it.type == type }?.name
        ?: stringResource(R.string.categories_unknown)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(state: CategoryUiState, vm: CategoryViewModel?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val type = if (tab == 0) "income" else "expense"
    val enabled = vm != null && !state.busy && !state.loading && state.pending == null
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        SectionHeader(stringResource(R.string.categories_manage), if (enabled) "Tambah" else null) { vm?.open() }
        if (state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { DataNotice(stringResource(it), error = true, retry = { vm?.refresh() }) }
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf(R.string.tx_income, R.string.tx_expense).forEachIndexed { index, label ->
                Tab(tab == index, { tab = index }, text = { Text(stringResource(label)) })
            }
        }
        SectionHeader("Bawaan")
        DanaCard(Modifier.fillMaxWidth()) {
            TransactionCategories.forType(type).forEach { (id, label) ->
                ListItem(headlineContent = { Text(stringResource(label)) }, leadingContent = { CategoryIcon(type, id) })
            }
        }
        SectionHeader("Kustom", if (enabled) "Muat ulang" else null) { vm?.refresh() }
        val custom = state.items.filter { it.type == type }
        if (custom.isEmpty() && !state.loading) DataNotice("Belum ada kategori kustom.")
        custom.forEach { item ->
            ListItem(headlineContent = { Text(item.name) }, leadingContent = { CategoryIcon(type, item.categoryId) },
                supportingContent = if (item.archived) {{ Text(stringResource(R.string.categories_archived)) }} else null,
                trailingContent = { MoreActions(enabled, buildList {
                    add(stringResource(R.string.categories_rename) to { vm?.open(item); Unit })
                    if (!item.archived) add(stringResource(R.string.categories_archive) to { vm?.archive(item); Unit })
                }) })
        }
    }
    if (state.editing && state.archiveTarget == null) ModalBottomSheet(onDismissRequest = onBack) {
        Column(Modifier.fillMaxWidth().imePadding().padding(DanaSpacing.Large), verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            SectionHeader(if (state.original == null) "Tambah kategori" else "Ganti nama")
            if (state.original == null) Row(horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                listOf("income" to "Pemasukan", "expense" to "Pengeluaran").forEach { (id, name) ->
                    FilterChip(state.type == id, { vm?.change(type = id) }, { Text(name) }, enabled = state.pending == null && !state.busy)
                }
            }
            OutlinedTextField(state.name, { vm?.change(name = it) }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.categories_name)) }, singleLine = true, enabled = state.pending == null && !state.busy)
            state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            DanaPrimaryButton(if (state.confirmed) "Muat ulang" else "Simpan kategori", { if (state.confirmed) vm?.refresh() else vm?.save() },
                Modifier.fillMaxWidth(), enabled = !state.loading && !state.busy, loading = state.busy)
        }
    }
    if (state.archiveTarget != null) AlertDialog(
        onDismissRequest = onBack,
        title = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                com.genggamdana.ui.components.DanaBackButton(onBack,
                    enabled = !state.busy && !state.loading && state.pending == null && !state.confirmed)
                Text(stringResource(R.string.categories_archive))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                Text(stringResource(R.string.categories_archive_message, state.archiveTarget.name))
                state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (state.busy || state.loading) CircularProgressIndicator()
            }
        },
        confirmButton = {
            TextButton(onClick = { if (state.confirmed) vm?.refresh() else vm?.save() }, enabled = !state.busy && !state.loading) {
                Text(stringResource(if (state.confirmed) R.string.tx_refresh else R.string.onboarding_save))
            }
        },
        dismissButton = { TextButton(onClick = { vm?.cancel() }, enabled = !state.busy && !state.loading && !state.confirmed && state.pending == null) { Text(stringResource(R.string.tx_cancel)) } }
    )
}
