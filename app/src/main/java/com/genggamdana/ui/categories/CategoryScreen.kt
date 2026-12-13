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
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.theme.DanaSpacing

@Composable
fun categoryName(type: String, id: String, items: List<CustomCategory>): String =
    TransactionCategories.forType(type)[id]?.let { stringResource(it) }
        ?: items.firstOrNull { it.categoryId == id && it.type == type }?.name
        ?: stringResource(R.string.categories_unknown)

@Composable
fun CategoryScreen(state: CategoryUiState, vm: CategoryViewModel?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Text(stringResource(R.string.categories_manage), style = MaterialTheme.typography.headlineMedium)
        if (state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        OutlinedButton(onClick = { vm?.refresh() }, enabled = !state.busy && !state.loading) { Text(stringResource(R.string.tx_refresh)) }
        Button(onClick = { vm?.open() }, enabled = vm != null && !state.busy && !state.loading && state.pending == null) {
            Text(stringResource(R.string.categories_add))
        }
        listOf("income", "expense").forEach { type ->
            Text(stringResource(if (type == "income") R.string.tx_income else R.string.tx_expense), style = MaterialTheme.typography.titleLarge)
            TransactionCategories.forType(type).forEach { (_, label) ->
                DanaCard(Modifier.fillMaxWidth()) { Text(stringResource(label)); Text(stringResource(R.string.categories_builtin), style = MaterialTheme.typography.bodySmall) }
            }
            state.items.filter { it.type == type }.forEach { item ->
                DanaCard(Modifier.fillMaxWidth()) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(if (item.archived) R.string.categories_archived else R.string.categories_custom), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm?.open(item) }, enabled = !state.busy && !state.loading && state.pending == null) { Text(stringResource(R.string.categories_rename)) }
                    if (!item.archived) TextButton(onClick = { vm?.archive(item) }, enabled = !state.busy && !state.loading && state.pending == null) { Text(stringResource(R.string.categories_archive)) }
                }
            }
        }
    }
    if (state.editing || state.archiveTarget != null) AlertDialog(
        onDismissRequest = onBack,
        title = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                com.genggamdana.ui.components.DanaBackButton(onBack,
                    enabled = !state.busy && !state.loading && state.pending == null && !state.confirmed)
                Text(stringResource(if (state.archiveTarget != null) R.string.categories_archive else R.string.categories_manage))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                if (state.archiveTarget != null) Text(stringResource(R.string.categories_archive_message, state.archiveTarget.name))
                else {
                    if (state.original == null) listOf("income", "expense").forEach { type ->
                        Row {
                            RadioButton(state.type == type, onClick = { vm?.change(type = type) }, enabled = !state.busy && state.pending == null)
                            Text(stringResource(if (type == "income") R.string.tx_income else R.string.tx_expense))
                        }
                    }
                    OutlinedTextField(state.name, { vm?.change(name = it) }, label = { Text(stringResource(R.string.categories_name)) },
                        enabled = !state.busy && state.pending == null, singleLine = true)
                }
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
