package com.genggamdana.ui.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import com.genggamdana.ui.statistics.cashFlowReport
import com.genggamdana.ui.statistics.ReportContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.data.admin.AdminPartnerSnapshot
import com.genggamdana.data.admin.adminTrend
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.statistics.calculateMonthlyStatistics
import java.math.BigInteger
import java.text.NumberFormat
import java.time.YearMonth

@Composable
internal fun AdminStatistics(data: AdminPartnerSnapshot, month: YearMonth, select: (YearMonth) -> Unit, modifier: Modifier) {
    var recap by rememberSaveable(data.dashboard.uid) { mutableStateOf(false) }
    var additional by rememberSaveable(data.dashboard.uid) { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(recap) { recap = false }
    val tx = data.dashboard.transactions
    val stats = remember(tx, month) { calculateMonthlyStatistics(tx, month) }
    val report = remember(tx, month) { cashFlowReport(tx, month) }
    val previous = remember(tx, month) { cashFlowReport(tx, month.minusMonths(1)) }
    val trend = remember(tx, month) { tx.adminTrend(month) }
    val scheme = MaterialTheme.colorScheme
    LazyColumn(modifier, contentPadding = adminPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.genggamdana.ui.components.SectionHeader(if (recap) "Rekap pasangan" else "Statistik keuangan", if (recap) "Kembali" else "Rekap Bulanan") { recap = !recap } }
        item { AdminMonth(month, select) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ReportContent(report, previous, month, recap, admin = true, category = { adminCategory(data, "expense", it) })
            }
        }
        if (!recap) item { TextButton(onClick = { additional = !additional }) { Text(if (additional) "Ringkas grafik tambahan" else "Lihat grafik tambahan") } }
        if (additional && !recap) {
        item {
            DanaCard(Modifier.fillMaxWidth()) {
                Text("Pemasukan vs pengeluaran", style = MaterialTheme.typography.titleMedium)
                val peak = maxOf(stats.income, stats.expense, BigInteger.ONE).toDouble()
                Canvas(Modifier.fillMaxWidth().height(92.dp).testTag("admin_bar_chart")) {
                    val height = 16.dp.toPx()
                    listOf(stats.income to scheme.tertiary, stats.expense to scheme.error).forEachIndexed { index, (amount, color) ->
                        val offset = Offset(0f, (index * 38 + 16).dp.toPx())
                        val corner = CornerRadius(height / 2)
                        drawRoundRect(scheme.surfaceVariant, offset, Size(size.width, height), corner)
                        val width = (amount.toDouble() / peak).toFloat() * size.width
                        if (width > 0f) drawRoundRect(color, offset, Size(width, height), corner)
                    }
                }
                ChartLegend(scheme.tertiary, "Pemasukan", adminRupiah(stats.income))
                ChartLegend(scheme.error, "Pengeluaran", adminRupiah(stats.expense))
            }
        }
        item {
            DanaCard(Modifier.fillMaxWidth()) {
                Text("Tren arus kas bersih", style = MaterialTheme.typography.titleMedium)
                Text("Akumulasi harian • ${adminRupiah(stats.difference)}", style = MaterialTheme.typography.bodySmall)
                Canvas(Modifier.fillMaxWidth().height(120.dp).padding(vertical = 12.dp).testTag("admin_cumulative_chart")) {
                    val low = trend.min().toDouble()
                    val high = trend.max().toDouble()
                    fun y(value: Double): Float = if (high == low) size.height / 2 else ((high - value) / (high - low)).toFloat() * size.height
                    drawLine(scheme.outlineVariant, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1.dp.toPx())
                    val line = Path()
                    trend.forEachIndexed { index, value ->
                        val x = size.width * index / trend.lastIndex
                        if (index == 0) line.moveTo(x, y(value.toDouble())) else line.lineTo(x, y(value.toDouble()))
                    }
                    drawPath(line, scheme.primary, style = Stroke(2.5.dp.toPx()))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Awal bulan", style = MaterialTheme.typography.labelSmall)
                    Text("Hari ${month.lengthOfMonth()}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item { ExpenseDonut(data, stats.expensesByCategory, stats.expense) }
        }
    }
}



@Composable
private fun ExpenseDonut(data: AdminPartnerSnapshot, slices: List<com.genggamdana.ui.statistics.CategoryExpense>, total: BigInteger) {
    DanaCard(Modifier.fillMaxWidth()) {
        Text("Pengeluaran per kategori", style = MaterialTheme.typography.titleMedium)
        if (slices.isEmpty()) Text("Belum ada pengeluaran pada bulan ini.") else {
            val palette = listOf(MaterialTheme.colorScheme.error, Color(0xFF538BE9), Color(0xFF8E64CE), Color(0xFFE28A39), MaterialTheme.colorScheme.tertiary, Color(0xFF238EAA))
            val totalDouble = total.toDouble()
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(124.dp).padding(10.dp).testTag("admin_donut_chart")) {
                    var start = -90f
                    slices.forEachIndexed { index, slice ->
                        val sweep = (360 * slice.amount.toDouble() / totalDouble).toFloat()
                        drawArc(palette[index % palette.size], start, sweep, false, style = Stroke(16.dp.toPx()))
                        start += sweep
                    }
                }
            }
            val percent = NumberFormat.getPercentInstance(adminLocale).apply { maximumFractionDigits = 1 }
            slices.forEachIndexed { index, slice ->
                val share = percent.format(slice.amount.toDouble() / totalDouble)
                ChartLegend(palette[index % palette.size], adminCategory(data, "expense", slice.categoryId), "$share · ${adminRupiah(slice.amount)}")
            }
        }
    }
}

@Composable
private fun ChartLegend(color: Color, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(color, CircleShape))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.labelMedium)
    }
}
