package com.genggamdana.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.ui.components.CategoryVector
import com.genggamdana.ui.dashboard.HomeCard
import com.genggamdana.ui.dashboard.HomeDivider
import com.genggamdana.ui.dashboard.HomeSection
import com.genggamdana.ui.dashboard.HomeWeight
import com.genggamdana.ui.dashboard.homeColors
import com.genggamdana.ui.dashboard.homeLocale
import com.genggamdana.ui.dashboard.homeStyle
import java.math.BigInteger
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val insightDate = DateTimeFormatter.ofPattern("d MMMM", homeLocale)

@Composable
internal fun PersonalMonthlyInsight(report: CashFlowReport, month: YearMonth, category: @Composable (String) -> String) {
    HomeSection("Insight bulan ini") {
        val topCategory = report.categories.firstOrNull()
        val highestDay = report.highestDay
        if (topCategory == null || highestDay == null) {
            InsightNotice("Belum ada pengeluaran pada bulan ini.")
        } else {
            val colors = homeColors()
            val highestAmount = report.dailyExpense[highestDay - 1]
            val peakDays = report.dailyExpense.indices.filter { report.dailyExpense[it] == highestAmount }
            val peakDates = peakDays.mapIndexed { index, day ->
                val date = month.atDay(day + 1)
                if (index == peakDays.lastIndex) date.format(insightDate) else date.dayOfMonth.toString()
            }.joinToString(", ")
            HomeCard {
                InsightRow("Kategori terbesar", category(topCategory.id), topCategory.total, colors.expenseBackground) {
                    CategoryVector("expense", topCategory.id, colors.expense, Modifier.size(20.dp))
                }
                HomeDivider()
                InsightRow("Pengeluaran harian tertinggi", peakDates, highestAmount, colors.transferBackground) {
                    Icon(painterResource(R.drawable.ic_form_calendar), contentDescription = null,
                        modifier = Modifier.size(20.dp), tint = colors.text)
                }
            }
        }
    }
}

@Composable
private fun InsightRow(label: String, value: String, amount: BigInteger, iconBackground: Color,
    icon: @Composable () -> Unit) {
    val colors = homeColors()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val amountMaxWidth = maxWidth * 0.42f
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(iconBackground, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center) { icon() }
            Column(Modifier.weight(1f)) {
                Text(label, style = homeStyle(12, 16), color = colors.secondary)
                Text(value, style = homeStyle(14, 20, HomeWeight.Medium))
            }
            Text(reportRupiah(amount), Modifier.widthIn(max = amountMaxWidth),
                style = homeStyle(15, 20, HomeWeight.Medium), textAlign = TextAlign.End)
        }
    }
}

@Composable
internal fun PersonalMonthlyComparison(report: CashFlowReport?, previous: CashFlowReport?, loading: Boolean) {
    HomeSection("Dibandingkan bulan lalu") {
        // A recorded month can have a zero total for either transaction type.
        if (report != null && previous != null && previous.count > 0) {
            HomeCard {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ComparisonRow("Pemasukan", previous.income, report.income, income = true)
                    ComparisonRow("Pengeluaran", previous.expense, report.expense, income = false)
                }
            }
        } else {
            InsightNotice(if (loading) "Memuat data pembanding bulan lalu…"
                else "Belum tersedia data pembanding bulan lalu.")
        }
    }
}

@Composable
private fun InsightNotice(message: String) {
    HomeCard {
        Text(message, Modifier.padding(12.dp), style = homeStyle(12, 16), color = homeColors().secondary)
    }
}

@Composable
private fun ComparisonRow(label: String, previous: BigInteger, current: BigInteger, income: Boolean) {
    val colors = homeColors()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = homeStyle(14, 20, HomeWeight.Medium))
            monthChange(previous, current)?.let { change ->
                val direction = current.compareTo(previous)
                val tint = when {
                    direction == 0 -> colors.secondary
                    (direction > 0) == income -> colors.income
                    else -> colors.expense
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (direction != 0) {
                        val clockwise = (direction > 0) == (LocalLayoutDirection.current == LayoutDirection.Ltr)
                        Icon(painterResource(R.drawable.ic_arrow_back),
                            contentDescription = if (direction > 0) "Naik" else "Turun",
                            modifier = Modifier.size(14.dp).rotate(if (clockwise) 90f else -90f), tint = tint)
                    }
                    val percent = NumberFormat.getPercentInstance(homeLocale).apply { maximumFractionDigits = 1 }
                    Text(percent.format(change.abs()), style = homeStyle(13, 18, HomeWeight.Medium), color = tint)
                }
            }
        }
        Text("${reportRupiah(previous)} → ${reportRupiah(current)}", style = homeStyle(12, 16), color = colors.secondary)
    }
}
