package com.genggamdana.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.ui.budgets.BudgetUiState
import com.genggamdana.ui.statistics.calculateMonthlyStatistics
import java.math.BigInteger
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeBudget(state: BudgetUiState, snapshot: DashboardSnapshot?, month: YearMonth, visible: Boolean, onBudget: () -> Unit) {
    val colors = homeColors()
    val limit = state.items.singleOrNull { it.monthId == month.toString() }?.limitAmount?.takeIf { it > 0 }
    val used = remember(snapshot, month, limit) { if (limit != null) snapshot?.let { calculateMonthlyStatistics(it.transactions, month).expense } else null }
    val remaining = if (limit != null && used != null) BigInteger.valueOf(limit) - used else null
    val exceeded = remaining != null && remaining.signum() < 0
    HomeSection("Anggaran bulan ini") {
        HomeCard {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 14.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (limit != null && used != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(homeAmount(used, visible), Modifier.align(Alignment.CenterVertically), style = homeStyle(20, 26, HomeWeight.Emphasis),
                            color = if (exceeded && visible) colors.expense else colors.text)
                        Text("/ ${homeAmount(limit, visible)}", Modifier.align(Alignment.CenterVertically), style = homeStyle(14, 20), color = colors.secondary)
                    }
                    val progress = (used.toDouble() / limit).toFloat().coerceIn(0f, 1f)
                    // Do not expose the spending ratio visually or to accessibility while hiding amounts.
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(colors.track)
                        .then(if (visible) Modifier.testTag("dashboard_budget_progress").semantics {
                            progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                        } else Modifier)) {
                        if (visible && progress > 0f) Box(Modifier.fillMaxWidth(progress).fillMaxHeight()
                            .clip(RoundedCornerShape(50)).background(if (exceeded) colors.expense else colors.action))
                    }
                } else if (limit != null) Text("Batas ${homeAmount(limit, visible)}", style = homeStyle(14, 20), color = colors.secondary)

                val warning = when {
                    state.syncError -> "Anggaran gagal disinkronkan."
                    state.error != null -> state.error
                    state.loading && limit == null -> "Memuat anggaran…"
                    else -> null
                }
                if (warning != null) Text(warning, style = homeStyle(12, 16), color = if (state.loading && !state.syncError) colors.secondary else colors.expense)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val message = when {
                        remaining != null && exceeded && visible -> "Terlampaui ${homeAmount(-remaining, true)}"
                        remaining != null && visible -> "Sisa ${homeAmount(remaining, true)}"
                        remaining != null -> "Nominal disembunyikan"
                        limit != null -> "Pengeluaran belum tersedia."
                        state.loaded && warning == null -> "Belum ada anggaran."
                        warning != null -> ""
                        else -> "Anggaran belum tersedia."
                    }
                    Text(message, Modifier.weight(1f), style = homeStyle(13, 18, HomeWeight.Medium),
                        color = if (exceeded && visible) colors.expense else colors.secondary)
                    HomeAction(if (limit == null && state.loaded && warning == null) "Atur anggaran" else "Kelola",
                        onBudget, Modifier.testTag("dashboard_budget_action"))
                }
            }
        }
    }
}
