package com.genggamdana.ui.transactions

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.ui.dashboard.HomeWeight
import com.genggamdana.ui.dashboard.homeColors
import com.genggamdana.ui.dashboard.homeStyle
import java.time.ZonedDateTime

@Composable
internal fun IncomeDateTimeCard(time: ZonedDateTime, enabled: Boolean, onDateClick: () -> Unit, onTimeClick: () -> Unit) {
    val colors = homeColors()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border)) {
        Column {
            DateTimeRow(R.drawable.ic_form_calendar, "Tanggal", time.format(ledgerDate), enabled, onDateClick)
            HorizontalDivider(Modifier.padding(horizontal = 12.dp), thickness = 1.dp, color = colors.border)
            DateTimeRow(R.drawable.ic_form_clock, "Waktu", time.format(ledgerClock), enabled, onTimeClick)
        }
    }
}

@Composable
private fun DateTimeRow(@DrawableRes icon: Int, label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = homeColors()
    val alpha = if (enabled) 1f else .38f
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = colors.action.copy(alpha = alpha))
        Text(label, Modifier.weight(1f), style = homeStyle(13, 18), color = colors.secondary.copy(alpha = alpha))
        Text(value, Modifier.weight(2f), style = homeStyle(14, 20, HomeWeight.Medium),
            textAlign = TextAlign.End, color = colors.text.copy(alpha = alpha))
        Icon(painterResource(R.drawable.ic_ledger_chevron), contentDescription = null, Modifier.size(16.dp),
            tint = colors.secondary.copy(alpha = alpha))
    }
}
