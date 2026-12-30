package com.genggamdana.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val financeLocale: Locale = Locale.forLanguageTag("id-ID")
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", financeLocale)
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm 'WIB'", financeLocale)
private val timestampFormat = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'WIB'", financeLocale)
internal val ledgerDayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", financeLocale)

@Composable
internal fun MonthSelector(month: YearMonth, onSelect: (YearMonth) -> Unit, tag: String = "statistics",
    latest: YearMonth = YearMonth.now(TransactionMath.jakarta)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        IconButton(onClick = { onSelect(month.minusMonths(1)) }, enabled = month > YearMonth.of(1, 1),
            modifier = Modifier.testTag("${tag}_previous_month").semantics { contentDescription = "Bulan sebelumnya" }) {
            Text("‹", style = MaterialTheme.typography.headlineMedium)
        }
        Text(month.format(monthFormat), Modifier.testTag("${tag}_month"), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onSelect(month.plusMonths(1)) }, enabled = month < latest,
            modifier = Modifier.testTag("${tag}_next_month").semantics { contentDescription = "Bulan berikutnya" }) {
            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
internal fun TransactionRow(item: ManualTransaction, category: String, modifier: Modifier = Modifier,
    visible: Boolean = true, showDate: Boolean = false, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        CategoryIcon(item.type, item.categoryId)
        Column(Modifier.weight(1f)) {
            Text(category, style = MaterialTheme.typography.titleSmall)
            Text(providerName(item.walletId) + (item.destinationWalletId?.let { " → " + providerName(it) } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.instant.atZone(TransactionMath.jakarta).format(if (showDate) timestampFormat else clockFormat),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AmountDisplay(item.amount, Modifier.widthIn(max = 115.dp), type = item.type, visible = visible)
        action?.invoke()
    }
}
