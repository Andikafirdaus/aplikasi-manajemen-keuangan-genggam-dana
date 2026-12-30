package com.genggamdana.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.genggamdana.data.categories.CustomCategory
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.categories.categoryName
import com.genggamdana.ui.components.WalletLogo
import com.genggamdana.ui.components.providerName
import com.genggamdana.ui.components.walletTypeLabel
import java.math.BigInteger
import java.time.format.DateTimeFormatter

private val dayFormat = DateTimeFormatter.ofPattern("d MMM", homeLocale)
private val dateTimeFormat = DateTimeFormatter.ofPattern("d MMM, HH.mm", homeLocale)

@Composable
internal fun HomeWallets(snapshot: DashboardSnapshot, visible: Boolean) {
    val colors = homeColors()
    val balances = remember(snapshot) { snapshot.wallets.associateWith { snapshot.walletBalance(it.providerId) } }
    val archive = balances.filterKeys { !it.active }.values
    HomeSection("Sumber dana") {
        HomeCard {
            Column {
                val active = balances.filterKeys { it.active }.entries.toList()
                if (active.isEmpty()) Text("Belum ada sumber dana aktif.", Modifier.padding(14.dp),
                    style = homeStyle(12, 16), color = colors.secondary)
                active.forEachIndexed { index, (wallet, balance) ->
                    if (index > 0) HomeDivider()
                    HomeLedgerRow(providerName(wallet.providerId), walletTypeLabel(wallet.type), homeAmount(balance, visible),
                        if (balance < 0 && visible) colors.expense else colors.text, 56.dp,
                        Modifier.testTag("dashboard_wallet_${wallet.providerId}")) {
                        WalletLogo(wallet.providerId)
                    }
                }
            }
        }
        if (archive.any { it != 0L }) {
            val total = archive.fold(BigInteger.ZERO) { sum, value -> sum + BigInteger.valueOf(value) }
            Text("Saldo arsip · ${homeAmount(total, visible)}", Modifier.padding(horizontal = 2.dp),
                style = homeStyle(12, 16), color = colors.secondary)
        }
    }
}

@Composable
internal fun HomeTransaction(item: ManualTransaction, categories: List<CustomCategory>, visible: Boolean) {
    val colors = homeColors()
    val transfer = item.type == "transfer"
    val route = providerName(item.walletId) + (item.destinationWalletId?.let { " → ${providerName(it)}" } ?: "")
    val date = item.instant.atZone(TransactionMath.jakarta).format(if (transfer) dayFormat else dateTimeFormat)
    val label = if (transfer) "Pindah Saldo" else categoryName(item.type, item.categoryId, categories)
    val sign = if (!visible) "" else when (item.type) { "income" -> "+"; "expense" -> "−"; else -> "" }
    val color = if (!visible) colors.text else when (item.type) { "income" -> colors.income; "expense" -> colors.expense; else -> colors.text }
    HomeLedgerRow(label, "$route · $date", sign + homeAmount(item.amount, visible), color, 60.dp,
        Modifier.testTag("dashboard_transaction_${item.transactionId}")) { HomeCategoryIcon(item.type, item.categoryId) }
}

@Composable
private fun HomeLedgerRow(title: String, detail: String, amount: String, tint: Color, height: Dp,
    modifier: Modifier, icon: @Composable () -> Unit) {
    val colors = homeColors()
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = height).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart) {
        val stacked = compactHomeLayout(maxWidth + 24.dp)
        val amountWidth = maxWidth * .46f
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            icon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = homeStyle(14, 20, HomeWeight.Medium), color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = homeStyle(12, 16), color = colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (stacked) Text(amount, Modifier.align(Alignment.End), style = homeStyle(15, 20, HomeWeight.Medium), color = tint, textAlign = TextAlign.End)
            }
            if (!stacked) Text(amount, Modifier.widthIn(max = amountWidth), style = homeStyle(15, 20, HomeWeight.Medium),
                color = tint, textAlign = TextAlign.End)
        }
    }
}
