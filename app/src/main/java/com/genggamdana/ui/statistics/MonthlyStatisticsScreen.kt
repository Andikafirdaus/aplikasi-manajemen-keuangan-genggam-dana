package com.genggamdana.ui.statistics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.budgets.BudgetUiState
import com.genggamdana.ui.categories.CategoryUiState
import com.genggamdana.ui.categories.categoryName
import com.genggamdana.ui.components.*
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.theme.DanaSpacing
import java.math.BigInteger
import java.text.NumberFormat
import java.time.YearMonth

internal fun reportRupiah(value: BigInteger) = "Rp " + NumberFormat.getIntegerInstance(financeLocale).format(value)

@Composable
fun MonthlyStatisticsScreen(state: DashboardUiState, categories: CategoryUiState,
    onRefresh: () -> Unit, modifier: Modifier = Modifier, budgets: BudgetUiState = BudgetUiState(),
    requestedMonth: YearMonth? = null, onConsumeRequest: () -> Unit = {}) {
    var selected by rememberSaveable(state.uid) { mutableStateOf(YearMonth.now(TransactionMath.jakarta).toString()) }
    var recap by rememberSaveable(state.uid) { mutableStateOf(false) }
    LaunchedEffect(requestedMonth) {
        if (requestedMonth != null) { selected = requestedMonth.toString(); recap = true; onConsumeRequest() }
    }
    BackHandler(recap) { recap = false }
    val month = YearMonth.parse(selected)
    val rows = state.snapshot?.transactions
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Text(if (recap) "Rekap Bulanan" else "Statistik", Modifier.testTag("screen_title"), style = MaterialTheme.typography.headlineMedium)
        MonthSelector(month, { selected = it.toString() })
        if (state.refreshing && rows == null) FinanceSkeleton(SkeletonLayout.Statistics)
        if (state.refreshing && rows != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.error) DataNotice(if (rows == null) "Statistik gagal dimuat." else "Menampilkan data tersimpan; sinkronisasi gagal.", true, onRefresh)
        if (rows != null) {
            SectionHeader(if (recap) "Ringkasan rekap" else "Ringkasan bulan", if (recap) "Kembali" else "Rekap Bulanan") { recap = !recap }
            val report = remember(rows, month) { cashFlowReport(rows, month) }
            val previous = remember(rows, month) { cashFlowReport(rows, month.minusMonths(1)) }
            ReportContent(report, previous, month, recap = recap,
                budget = budgets.items.firstOrNull { it.monthId == selected }?.limitAmount,
                comparisonLoading = state.refreshing,
                category = { id -> categoryName("expense", id, categories.items) })
        } else {
            if (!state.refreshing && !state.error) DataNotice("Data statistik belum tersedia.", retry = onRefresh)
            if (!recap) PersonalMonthlyComparison(report = null, previous = null, loading = state.refreshing)
        }
    }
}

@Composable
internal fun ReportContent(report: CashFlowReport, previous: CashFlowReport, month: YearMonth, recap: Boolean,
    admin: Boolean = false, budget: Long? = null, comparisonLoading: Boolean = false,
    category: @Composable (String) -> String) {
    DanaCard(Modifier.fillMaxWidth()) {
        Metric("Pemasukan", reportRupiah(report.income), "statistics_income", "income")
        Metric("Pengeluaran", reportRupiah(report.expense), "statistics_expense", "expense")
        Metric("Arus kas bersih", reportRupiah(report.net), "statistics_difference")
        Metric("Jumlah transaksi", report.count.toString())
        Metric("Rata-rata pengeluaran", reportRupiah(report.average))
    }
    DailyChart(report, month, recap, admin)
    val isPersonalStatistics = !admin && !recap
    if (!isPersonalStatistics || report.categories.isNotEmpty()) {
        SectionHeader(if (recap) "Kategori pengeluaran terbesar" else "Pengeluaran per kategori")
        if (report.categories.isEmpty()) DataNotice("Belum ada pengeluaran pada bulan ini.")
    }
    (if (recap) report.categories.take(3) else report.categories).forEach { group ->
        SpendRow(group, report.expense, category(group.id)) { CategoryIcon("expense", group.id) }
    }
    if (admin && !recap && report.wallets.isNotEmpty()) {
        SectionHeader("Pengeluaran per sumber dana")
        report.wallets.forEach { group -> SpendRow(group, report.expense, providerName(group.id)) { WalletLogo(group.id) } }
    }
    if (isPersonalStatistics) {
        Column(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)) {
            PersonalMonthlyInsight(report, month, category)
            PersonalMonthlyComparison(report, previous, comparisonLoading)
            budget?.let {
                val over = report.expense - BigInteger.valueOf(it)
                if (over.signum() > 0) DanaCard(Modifier.fillMaxWidth()) {
                    Text("Anggaran terlampaui ${reportRupiah(over)}", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        return
    }
    SectionHeader("Insight bulan ini")
    DanaCard(Modifier.fillMaxWidth()) {
        report.categories.firstOrNull()?.let { Text("Kategori terbesar: ${category(it.id)} · ${reportRupiah(it.total)}") }
        report.highestDay?.let { Text("Pengeluaran tertinggi: ${month.atDay(it).dayOfMonth} · ${reportRupiah(report.dailyExpense[it - 1])}") }
        Text("Dibandingkan bulan sebelumnya", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        Comparison("Pemasukan", previous.income, report.income)
        Comparison("Pengeluaran", previous.expense, report.expense)
        budget?.let {
            val over = report.expense - BigInteger.valueOf(it)
            if (over.signum() > 0) Text("Anggaran terlampaui ${reportRupiah(over)}", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun Metric(label: String, value: String, tag: String = label, type: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.testTag(tag), style = MaterialTheme.typography.labelLarge, color = financeColor(type))
    }
}

@Composable
private fun SpendRow(group: SpendGroup, total: BigInteger, label: String, icon: @Composable () -> Unit) {
    val fraction = share(total, group.total)
    DanaCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            icon()
            Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.titleSmall); Text("${group.count} transaksi", style = MaterialTheme.typography.bodySmall) }
            Text(reportRupiah(group.total) + " · " + percent(fraction), style = MaterialTheme.typography.labelMedium)
        }
        LinearProgressIndicator(progress = { fraction.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

private fun percent(value: java.math.BigDecimal) = NumberFormat.getPercentInstance(financeLocale).apply { maximumFractionDigits = 1 }.format(value)

@Composable
private fun Comparison(label: String, previous: BigInteger, current: BigInteger) {
    val change = monthChange(previous, current)
    Text("$label: ${reportRupiah(previous)} → ${reportRupiah(current)} · " +
        (change?.let { (if (it.signum() > 0) "+" else "") + percent(it) } ?: "tidak ada nominal pembanding"),
        style = MaterialTheme.typography.bodySmall)
}
