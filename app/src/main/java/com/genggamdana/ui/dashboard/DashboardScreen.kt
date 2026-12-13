package com.genggamdana.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.transactions.TransactionRows
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.genggamdana.R
import com.genggamdana.data.onboarding.WalletType
import com.genggamdana.ui.theme.Navy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.genggamdana.data.onboarding.WalletCatalog
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.theme.DanaSpacing

@Composable
fun DashboardScreen(state: DashboardUiState, onRefresh: () -> Unit, modifier: Modifier = Modifier,
    categories: com.genggamdana.ui.categories.CategoryUiState = com.genggamdana.ui.categories.CategoryUiState(),
    budgets: com.genggamdana.ui.budgets.BudgetUiState = com.genggamdana.ui.budgets.BudgetUiState(),
    onBudget: () -> Unit = {}) {
    var balancesVisible by rememberSaveable(state.uid) { mutableStateOf(true) }
    val amount: (Long) -> String = { if (balancesVisible) rupiah(it) else "••••••" }
    val snapshot = state.snapshot
    val nickname = snapshot?.displayName?.trim()?.substringBefore(' ').orEmpty()
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DanaSpacing.ScreenHorizontal, vertical = DanaSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
            Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center) {
                Text(nickname.firstOrNull()?.uppercase() ?: "GD", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text("Beranda", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("screen_title"))
                Text(if (nickname.isEmpty()) "Halo!" else "Halo, $nickname!",
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("dashboard_name"))
            }
        }
        if (state.refreshing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("dashboard_loading"))
        if (snapshot != null) {
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = Navy, contentColor = Color.White)) {
                Column(Modifier.padding(DanaSpacing.ExtraLarge), verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Total Saldo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconToggleButton(checked = balancesVisible, onCheckedChange = { balancesVisible = it },
                            modifier = Modifier.testTag("dashboard_visibility").semantics {
                                stateDescription = if (balancesVisible) "Nominal ditampilkan" else "Nominal disembunyikan"
                            }) {
                            Icon(painterResource(R.drawable.ic_balance_visibility),
                                contentDescription = if (balancesVisible) "Sembunyikan semua nominal" else "Tampilkan semua nominal",
                                tint = Color.White.copy(alpha = if (balancesVisible) 1f else 0.55f))
                        }
                    }
                    Text(amount(snapshot.totals.overall), style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.testTag("dashboard_total"))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Large)) {
                        Column(Modifier.weight(1f)) {
                            Text("Digital", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                            Text(amount(snapshot.totals.digital), style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.testTag("dashboard_digital"))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Cash", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                            Text(amount(snapshot.totals.cash), style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.testTag("dashboard_cash"))
                        }
                    }
                }
            }
            Text(if (state.synced) "Saldo tersinkron dari onboarding" else "Menampilkan cache perangkat",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("dashboard_source"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
                MonthlySummary(stringResource(R.string.tx_month_income), "↙", amount(TransactionMath.monthly(snapshot.transactions, "income")), true, Modifier.weight(1f))
                MonthlySummary(stringResource(R.string.tx_month_expense), "↗", amount(TransactionMath.monthly(snapshot.transactions, "expense")), false, Modifier.weight(1f))
            }
            Text("Sumber dana aktif", style = MaterialTheme.typography.titleLarge)
            snapshot.wallets.filter { !it.active && snapshot.walletBalance(it.providerId) != 0L }.takeIf { it.isNotEmpty() }?.let { archived ->
                DanaCard(Modifier.fillMaxWidth()) {
                    Text("Termasuk saldo sumber dana arsip", style = MaterialTheme.typography.titleMedium)
                    archived.forEach { wallet ->
                        Text(WalletCatalog.providers.single { it.id == wallet.providerId }.name + ": " + amount(snapshot.walletBalance(wallet.providerId)))
                    }
                }
            }
            snapshot.wallets.filter { it.active }.forEach { wallet ->
                DanaCard(Modifier.fillMaxWidth().testTag("dashboard_wallet_${wallet.providerId}")) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
                        Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small),
                            contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_logo_wallet), contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(24.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DanaSpacing.ExtraSmall)) {
                            Text(WalletCatalog.providers.single { it.id == wallet.providerId }.name,
                                style = MaterialTheme.typography.titleMedium)
                            Text(when (wallet.type) {
                                WalletType.Bank -> "Bank"
                                WalletType.Ewallet -> "E-wallet"
                                WalletType.Cash -> "Uang tunai"
                            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(amount(snapshot.walletBalance(wallet.providerId)), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Text(stringResource(R.string.tx_balance_note), style = MaterialTheme.typography.bodySmall)
        } else if (!state.refreshing && !state.error) {
            Text("Saldo belum tersedia.", modifier = Modifier.testTag("dashboard_empty"))
        }
        if (state.error) {
            Text(if (snapshot == null) "Saldo gagal dimuat. Silakan coba lagi."
                else "Pembaruan gagal. Saldo cache mungkin belum terbaru.",
                color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("dashboard_error"))
        }
        Text("Anggaran bulan berjalan", style = MaterialTheme.typography.titleLarge)
        val budgetMonth = java.time.YearMonth.now(TransactionMath.jakarta)
        com.genggamdana.ui.budgets.BudgetSummary(budgets, state, budgetMonth, balancesVisible)
        OutlinedButton(onClick = onBudget, modifier = Modifier.fillMaxWidth()) {
            Text(if (budgets.items.any { it.monthId == budgetMonth.toString() }) "Kelola anggaran"
                else if (budgets.loaded && !budgets.loading && !budgets.syncError && budgets.error == null) "Atur anggaran" else "Buka anggaran")
        }
        Text(stringResource(R.string.tx_recent), style = MaterialTheme.typography.titleLarge)
        if (snapshot != null) TransactionRows(snapshot.transactions.take(5), balancesVisible, categories = categories.items)
        if (categories.error != null) Text(stringResource(R.string.categories_load_error), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRefresh, enabled = !state.refreshing,
            modifier = Modifier.fillMaxWidth().testTag("dashboard_refresh")) { Text("Muat ulang saldo") }
        // Scaffold already reserves the full pill navbar height; add scroll breathing room.
        Spacer(Modifier.height(DanaSpacing.Small))
    }
}

@Composable
private fun MonthlySummary(title: String, symbol: String, amount: String, income: Boolean, modifier: Modifier) {
    DanaCard(modifier) {
        Box(Modifier.size(32.dp).background(
            if (income) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
            CircleShape), contentAlignment = Alignment.Center) {
            Text(symbol, style = MaterialTheme.typography.titleMedium,
                color = if (income) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer)
        }
        Spacer(Modifier.height(DanaSpacing.Small))
        Text(title, style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.tx_month), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(DanaSpacing.Small))
        Text(amount, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun EmptyDashboardSection(title: String, message: String) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    DanaCard(Modifier.fillMaxWidth()) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = DanaSpacing.Medium))
    }
}
