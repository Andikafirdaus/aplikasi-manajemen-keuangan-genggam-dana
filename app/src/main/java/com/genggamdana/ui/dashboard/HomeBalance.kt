package com.genggamdana.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.onboarding.BalanceTotals

@Composable
internal fun HomeBalance(totals: BalanceTotals, visible: Boolean, onVisibility: (Boolean) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = homeNavy, contentColor = Color.White) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Total saldo", Modifier.weight(1f), style = homeStyle(13, 18, HomeWeight.Medium))
                IconToggleButton(visible, onVisibility, Modifier.testTag("dashboard_visibility").semantics {
                    stateDescription = if (visible) "Nominal ditampilkan" else "Nominal disembunyikan"
                }) {
                    Icon(painterResource(R.drawable.ic_balance_visibility),
                        if (visible) "Sembunyikan semua nominal" else "Tampilkan semua nominal", Modifier.size(22.dp),
                        tint = Color.White.copy(alpha = if (visible) 1f else .65f))
                }
            }
            Text(homeAmount(totals.overall, visible), Modifier.testTag("dashboard_total"), style = homeStyle(28, 34, HomeWeight.Emphasis))
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = .15f))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BalancePart("Digital", totals.digital, visible, "dashboard_digital", Modifier.weight(1f))
                BalancePart("Cash", totals.cash, visible, "dashboard_cash", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BalancePart(label: String, amount: Long, visible: Boolean, tag: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = homeStyle(12, 16), color = Color.White.copy(alpha = .75f))
        Text(homeAmount(amount, visible), Modifier.testTag(tag), style = homeStyle(16, 22, HomeWeight.Emphasis))
    }
}

@Composable
internal fun HomeMonthlySummary(income: Long, expense: Long, visible: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MonthlyCard("Pemasukan", "income", income, visible, Modifier.weight(1f))
        MonthlyCard("Pengeluaran", "expense", expense, visible, Modifier.weight(1f))
    }
}

@Composable
private fun MonthlyCard(label: String, type: String, amount: Long, visible: Boolean, modifier: Modifier) {
    val colors = homeColors()
    HomeCard(modifier) {
        // If the nominal doesn't fit beside the icon, let it use the whole card width underneath.
        Layout(modifier = Modifier.padding(12.dp), content = {
            HomeCategoryIcon(type, size = 28.dp)
            Text(label, style = homeStyle(13, 18, HomeWeight.Medium))
            Text(homeAmount(amount, visible), style = homeStyle(18, 24, HomeWeight.Emphasis),
                color = if (type == "income") colors.income else colors.expense)
            Text("Bulan ini", style = homeStyle(11, 15), color = colors.secondary)
        }) { children, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val icon = children[0].measure(loose)
            val start = icon.width + 8.dp.roundToPx()
            val side = (constraints.maxWidth - start).coerceAtLeast(0)
            val stackAmount = children[2].maxIntrinsicWidth(constraints.maxHeight) > side
            val title = children[1].measure(loose.copy(maxWidth = side))
            val nominal = children[2].measure(loose.copy(maxWidth = if (stackAmount) constraints.maxWidth else side))
            val caption = children[3].measure(loose.copy(maxWidth = if (stackAmount) constraints.maxWidth else side))
            val gap = 4.dp.roundToPx()
            val header = maxOf(icon.height, title.height)
            val top = if (stackAmount) header else title.height
            val nominalX = if (stackAmount) 0 else start
            val bottom = top + gap + nominal.height + caption.height
            layout(constraints.maxWidth, maxOf(bottom, icon.height).coerceIn(constraints.minHeight, constraints.maxHeight)) {
                icon.placeRelative(0, 0)
                title.placeRelative(start, if (stackAmount) (header - title.height) / 2 else 0)
                nominal.placeRelative(nominalX, top + gap)
                caption.placeRelative(nominalX, top + gap + nominal.height)
            }
        }
    }
}
