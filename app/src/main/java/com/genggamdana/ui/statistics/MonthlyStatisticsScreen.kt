package com.genggamdana.ui.statistics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.genggamdana.R
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.categories.CategoryUiState
import com.genggamdana.ui.categories.categoryName
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.theme.DanaSpacing
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val indonesian = Locale.forLanguageTag("id-ID")
private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", indonesian)
private fun statisticsRupiah(value: BigInteger): String = "Rp " + NumberFormat.getIntegerInstance(indonesian).format(value)

@Composable
fun MonthlyStatisticsScreen(state: DashboardUiState, categories: CategoryUiState,
    onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    var selectedMonth by rememberSaveable(state.uid) {
        mutableStateOf(YearMonth.now(TransactionMath.jakarta).toString())
    }
    val month = YearMonth.parse(selectedMonth)
    val snapshot = state.snapshot?.takeIf { it.uid == state.uid }
    val statistics = remember(snapshot?.transactions, month) {
        snapshot?.let { calculateMonthlyStatistics(it.transactions, month) }
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = DanaSpacing.ScreenHorizontal, vertical = DanaSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)) {
        Text(stringResource(R.string.statistics_title), style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag("screen_title"))
        Text(month.format(monthFormatter).replaceFirstChar { it.toString().uppercase(indonesian) },
            style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("statistics_month"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            OutlinedButton(onClick = { selectedMonth = month.minusMonths(1).toString() },
                enabled = month.year > 1 || month.monthValue > 1, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.statistics_previous))
            }
            OutlinedButton(onClick = { selectedMonth = month.plusMonths(1).toString() },
                enabled = month.year < 9999 || month.monthValue < 12, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.statistics_next))
            }
        }
        if (state.refreshing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.tx_loading))
        }
        if (state.error) Text(stringResource(R.string.tx_read_error), color = MaterialTheme.colorScheme.error)
        if (statistics != null) {
            StatisticsSummary(R.string.tx_month_income, statistics.income, "statistics_income")
            StatisticsSummary(R.string.tx_month_expense, statistics.expense, "statistics_expense")
            StatisticsSummary(R.string.statistics_difference, statistics.difference, "statistics_difference")
            Text(stringResource(R.string.statistics_categories), style = MaterialTheme.typography.titleLarge)
            if (categories.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (categories.error != null) Text(stringResource(R.string.categories_load_error), color = MaterialTheme.colorScheme.error)
            if (statistics.expensesByCategory.isEmpty()) DanaCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.statistics_empty))
            }
            statistics.expensesByCategory.forEach { expense ->
                val share = BigDecimal(expense.amount).divide(BigDecimal(statistics.expense), 8, RoundingMode.HALF_UP)
                    .toFloat().coerceIn(0f, 1f)
                DanaCard(Modifier.fillMaxWidth()) {
                    Text(categoryName("expense", expense.categoryId, categories.items), style = MaterialTheme.typography.titleMedium)
                    Text(statisticsRupiah(expense.amount), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(DanaSpacing.Small))
                    LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth())
                }
            }
        } else if (!state.refreshing && !state.error) {
            Text(stringResource(R.string.statistics_unavailable))
        }
        OutlinedButton(onClick = onRefresh, enabled = !state.refreshing && !categories.loading,
            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tx_refresh)) }
        Spacer(Modifier.height(DanaSpacing.Small))
    }
}

@Composable
private fun StatisticsSummary(label: Int, amount: BigInteger, tag: String) {
    DanaCard(Modifier.fillMaxWidth()) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        Text(statisticsRupiah(amount), style = MaterialTheme.typography.headlineMedium,
            color = if (amount.signum() < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(tag))
    }
}
