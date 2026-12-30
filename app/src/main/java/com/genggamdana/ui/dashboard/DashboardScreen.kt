package com.genggamdana.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.budgets.BudgetUiState
import com.genggamdana.ui.categories.CategoryUiState
import com.genggamdana.ui.screens.AccountAvatar
import com.genggamdana.ui.screens.LocalAccountInfo
import java.time.YearMonth

@Composable
fun DashboardScreen(state: DashboardUiState, onRefresh: () -> Unit, modifier: Modifier = Modifier,
    categories: CategoryUiState = CategoryUiState(), budgets: BudgetUiState = BudgetUiState(),
    onBudget: () -> Unit = {}, onHistory: () -> Unit = {}) {
    var balancesVisible by rememberSaveable(state.uid) { mutableStateOf(true) }
    val snapshot = state.snapshot
    val nickname = (snapshot?.displayName ?: LocalAccountInfo.current?.name).orEmpty().trim().substringBefore(' ')
    val month = YearMonth.now(TransactionMath.jakarta)
    val colors = homeColors()
    Column(modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(nickname, Modifier.size(40.dp))
            Text(if (nickname.isEmpty()) "Halo!" else "Halo, $nickname!", Modifier.weight(1f)
                .testTag("dashboard_name").semantics { heading() }, style = homeStyle(20, 26, HomeWeight.Emphasis), color = colors.text)
            IconButton(onClick = onRefresh, enabled = !state.refreshing, modifier = Modifier.testTag("dashboard_refresh")) {
                if (state.refreshing) CircularProgressIndicator(Modifier.size(19.dp).testTag("dashboard_refreshing"), strokeWidth = 2.dp, color = colors.action)
                else HomeIcon("refresh", colors.action, "Muat ulang Beranda")
            }
        }
        if (state.refreshing && snapshot == null && !state.error) {
            HomeSkeleton(Modifier.testTag("dashboard_loading"))
        } else {
            if (snapshot != null) {
                if (!state.synced && !state.error) Text("Menampilkan data tersimpan", Modifier.testTag("dashboard_source"),
                    style = homeStyle(12, 16), color = colors.secondary)
                HomeBalance(snapshot.totals, balancesVisible) { balancesVisible = it }
                HomeMonthlySummary(
                    TransactionMath.monthly(snapshot.transactions, "income"),
                    TransactionMath.monthly(snapshot.transactions, "expense"), balancesVisible)
                HomeWallets(snapshot, balancesVisible)
            } else if (!state.error) Text("Saldo belum tersedia.", Modifier.testTag("dashboard_empty"), style = homeStyle(12, 16), color = colors.secondary)
            if (state.error) HomeCard(Modifier.testTag("dashboard_error")) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (snapshot == null) "Saldo gagal dimuat." else "Pembaruan gagal. Menampilkan data tersimpan.",
                        style = homeStyle(12, 16), color = colors.expense)
                    HomeAction("Coba lagi", onRefresh, enabled = !state.refreshing)
                }
            }
            HomeBudget(budgets, snapshot, month, balancesVisible, onBudget)
            HomeSection("Transaksi terbaru", action = { HomeAction("Lihat semua", onHistory, Modifier.testTag("dashboard_history")) }) {
                val rows = remember(snapshot) { snapshot?.transactions.orEmpty().sortedByDescending { it.instant }.take(4) }
                HomeCard {
                    if (rows.isEmpty()) Text(if (snapshot != null) stringResource(R.string.tx_empty) else "Transaksi belum tersedia.",
                        Modifier.padding(14.dp), style = homeStyle(12, 16), color = colors.secondary)
                    rows.forEachIndexed { index, item ->
                        if (index > 0) HomeDivider()
                        HomeTransaction(item, categories.items, balancesVisible)
                    }
                }
                if (categories.error != null) Text("Kategori belum berhasil diperbarui.", style = homeStyle(12, 16), color = colors.expense)
            }
        }
    }
}
