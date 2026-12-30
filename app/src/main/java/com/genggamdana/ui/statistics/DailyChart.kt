package com.genggamdana.ui.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.components.financeColor
import java.math.BigInteger
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
internal fun DailyChart(report: CashFlowReport, month: YearMonth, recap: Boolean, admin: Boolean) {
    var mode by remember(month, recap) { mutableStateOf("expense") }
    var day by remember(month, mode, recap) { mutableIntStateOf(0) }
    val types = if (admin) listOf("income" to "Masuk", "expense" to "Keluar", "net" to "Bersih")
        else listOf("income" to "Pemasukan", "expense" to "Pengeluaran")
    val values = when (mode) {
        "income" -> report.dailyIncome
        "net" -> report.dailyIncome.zip(report.dailyExpense) { income, expense -> income - expense }
        else -> report.dailyExpense
    }
    val selected = day.coerceIn(0, values.lastIndex.coerceAtLeast(0))
    val color = financeColor(mode)
    val grid = MaterialTheme.colorScheme.outlineVariant
    DanaCard(Modifier.fillMaxWidth()) {
        Text(if (recap) "Pengeluaran harian" else if (mode == "net") "Arus kas bersih harian · bukan akumulasi" else "Tren harian", style = MaterialTheme.typography.titleMedium)
        if (!recap) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            types.forEach { (type, label) -> FilterChip(selected = mode == type, onClick = { mode = type }, label = { Text(label) }) }
        }
        if (values.isEmpty()) { Text("Belum ada hari pada periode ini."); return@DanaCard }
        val min = minOf(BigInteger.ZERO, values.min())
        val max = maxOf(BigInteger.ZERO, values.max())
        val range = (max - min).toDouble()
        Text(reportRupiah(max), style = MaterialTheme.typography.labelSmall)
        Canvas(Modifier.fillMaxWidth().height(132.dp).testTag(if (admin) "admin_line_chart" else "statistics_line_chart")
            .pointerInput(values.size) { detectTapGestures { pos ->
                day = ((pos.x / size.width.coerceAtLeast(1)) * values.lastIndex).roundToInt().coerceIn(0, values.lastIndex)
            } }) {
            fun point(i: Int, v: BigInteger) = Offset(
                if (values.size == 1) size.width / 2 else size.width * i / values.lastIndex,
                if (range == 0.0) size.height / 2 else (size.height * (max - v).toDouble() / range).toFloat())
            val zero = point(0, BigInteger.ZERO).y
            drawLine(grid, Offset(0f, zero), Offset(size.width, zero), strokeWidth = 1.dp.toPx())
            values.zipWithNext().forEachIndexed { i, (a, b) -> drawLine(color, point(i, a), point(i + 1, b), strokeWidth = 2.dp.toPx()) }
            drawCircle(color, 4.dp.toPx(), point(selected, values[selected]))
        }
        Text(reportRupiah(min), style = MaterialTheme.typography.labelSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1, (values.size + 1) / 2, values.size).distinct().forEach { Text("$it", style = MaterialTheme.typography.labelSmall) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { day = selected - 1 }, enabled = selected > 0) { Text("‹") }
            Text("Tanggal ${selected + 1} · ${reportRupiah(values[selected])}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { day = selected + 1 }, enabled = selected < values.lastIndex) { Text("›") }
        }
    }
}
