package com.genggamdana.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.categories.CustomCategory
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.categories.CategoryUiState
import com.genggamdana.ui.categories.categoryName
import com.genggamdana.ui.components.*
import com.genggamdana.ui.dashboard.*
import java.time.format.DateTimeFormatter

internal val ledgerClock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm 'WIB'", homeLocale)
internal val ledgerDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", homeLocale)
internal fun ledgerWalletRoute(tx: ManualTransaction) = providerName(tx.walletId) +
    (tx.destinationWalletId?.let { " → ${providerName(it)}" } ?: "")
internal fun ledgerAmount(tx: ManualTransaction) = when (tx.type) { "income" -> "+"; "expense" -> "−"; else -> "" } + rupiah(tx.amount)

@Composable
internal fun ledgerTitle(tx: ManualTransaction, categories: List<CustomCategory>) =
    if (tx.type == "transfer") "Pindah Saldo" else categoryName(tx.type, tx.categoryId, categories)

@Composable
internal fun ledgerAccent(type: String) = homeColors().let {
    when (type) { "income" -> it.income; "expense" -> it.expense; else -> it.action }
}

@Composable
internal fun LedgerCategory(tx: ManualTransaction, size: Dp = 36.dp, corners: Dp = 10.dp, icon: Dp = 20.dp) {
    val palette = homeColors()
    val background = when (tx.type) {
        "income" -> palette.incomeBackground; "expense" -> palette.expenseBackground; else -> palette.transferBackground
    }
    Box(Modifier.size(size).background(background, RoundedCornerShape(corners)), contentAlignment = Alignment.Center) {
        CategoryVector(tx.type, tx.categoryId, ledgerAccent(tx.type), Modifier.size(icon))
    }
}

@Composable
internal fun TransactionHistory(state: DashboardUiState, listState: LazyListState, onRefresh: () -> Unit,
    onOpen: (String) -> Unit, modifier: Modifier = Modifier, categories: CategoryUiState) {
    val colors = homeColors()
    val groups = remember(state.snapshot) { state.snapshot?.transactions.orEmpty().sortedByDescending { it.instant }
        .groupBy { it.instant.atZone(TransactionMath.jakarta).toLocalDate() } }
    Column(modifier.fillMaxSize().background(colors.background)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.nav_transactions), Modifier.weight(1f).testTag("screen_title").semantics { heading() },
                style = homeStyle(20, 26, HomeWeight.Emphasis), color = colors.text)
            IconButton(onRefresh, enabled = !state.refreshing, modifier = Modifier.testTag("history_refresh")) {
                if (state.refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.action)
                else Icon(painterResource(R.drawable.ic_ledger_refresh), "Muat ulang transaksi", Modifier.size(22.dp), tint = colors.action)
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).testTag("personal_history"),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.refreshing && state.snapshot == null) item { FinanceSkeleton(SkeletonLayout.History) }
            if (state.error) item { DataNotice(stringResource(R.string.tx_read_error), error = true, retry = onRefresh) }
            if (!state.refreshing && !state.error && groups.isEmpty()) item { DataNotice(stringResource(R.string.tx_empty)) }
            // Each date is a grouped card; row actions never mutate from the list.
            groups.forEach { (day, transactions) ->
                item(key = "day_$day") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(day.format(ledgerDayFormat), Modifier.semantics { heading() }, style = homeStyle(13, 18, HomeWeight.Medium), color = colors.secondary)
                        HomeCard {
                            transactions.forEachIndexed { index, tx -> key(tx.transactionId) {
                                if (index > 0) HomeDivider()
                                HistoryRow(tx, ledgerTitle(tx, categories.items)) { onOpen(tx.transactionId) }
                            } }
                        }
                    }
                }
            }
            if (categories.error != null) item { DataNotice(stringResource(R.string.categories_load_error), error = true) }
        }
    }
}

@Composable
private fun HistoryRow(tx: ManualTransaction, title: String, onClick: () -> Unit) {
    val colors = homeColors()
    val clock = tx.instant.atZone(TransactionMath.jakarta).format(ledgerClock)
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button,
        onClickLabel = "Buka detail transaksi", onClick = onClick).testTag("history_tx_${tx.transactionId}")
        .padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
        val stacked = compactHomeLayout(maxWidth + 24.dp)
        val amountWidth = maxWidth * .44f
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LedgerCategory(tx)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = homeStyle(14, 20, HomeWeight.Medium), color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${ledgerWalletRoute(tx)} · $clock", style = homeStyle(12, 16), color = colors.secondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (stacked) Text(ledgerAmount(tx), Modifier.align(Alignment.End), style = homeStyle(15, 20, HomeWeight.Medium),
                    color = ledgerAccent(tx.type), textAlign = TextAlign.End)
            }
            if (!stacked) Text(ledgerAmount(tx), Modifier.padding(start = 6.dp).widthIn(max = amountWidth),
                style = homeStyle(15, 20, HomeWeight.Medium), color = ledgerAccent(tx.type), textAlign = TextAlign.End)
            Spacer(Modifier.width(6.dp))
            Icon(painterResource(R.drawable.ic_ledger_chevron), null, Modifier.size(16.dp), tint = colors.secondary)
        }
    }
}
