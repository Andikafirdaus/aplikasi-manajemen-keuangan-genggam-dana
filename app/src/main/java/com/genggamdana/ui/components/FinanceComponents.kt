package com.genggamdana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.onboarding.*

@Composable
internal fun financeColor(type: String): Color = when (type) {
    "income" -> MaterialTheme.colorScheme.tertiary
    "expense" -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.primary
}

@Composable
internal fun CategoryIcon(type: String, id: String = "") {
    val accent = financeColor(type)
    Box(Modifier.size(36.dp).background(accent.copy(alpha = .12f), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center) { CategoryVector(type, id, accent, Modifier.size(20.dp)) }
}

internal fun providerName(id: String) = WalletCatalog.providers.firstOrNull { it.id == id }?.name ?: id
internal fun walletTypeLabel(type: WalletType?) = when (type) {
    WalletType.Cash -> "Uang tunai"; WalletType.Bank -> "Bank"; WalletType.Ewallet -> "E-wallet"; null -> "Sumber dana"
}

@Composable
internal fun AmountDisplay(amount: Long, modifier: Modifier = Modifier, type: String = "", visible: Boolean = true) {
    val sign = when (type) { "income" -> "+"; "expense" -> "−"; else -> "" }
    Text(if (visible) sign + rupiah(amount) else "••••••", modifier,
        style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End,
        color = if (!visible) MaterialTheme.colorScheme.onSurface else if (amount < 0) MaterialTheme.colorScheme.error
            else if (type == "income" || type == "expense") financeColor(type) else MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun WalletRow(id: String, balance: Long, modifier: Modifier = Modifier, visible: Boolean = true,
    archived: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        WalletLogo(id)
        Column(Modifier.weight(1f)) {
            Text(providerName(id), style = MaterialTheme.typography.titleSmall)
            Text(walletTypeLabel(WalletCatalog.providers.firstOrNull { it.id == id }?.type) + if (archived) " · Arsip" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AmountDisplay(balance, Modifier.widthIn(max = 135.dp), visible = visible)
        trailing?.invoke()
    }
}

@Composable
internal fun SectionHeader(title: String, action: String? = null, titleModifier: Modifier = Modifier, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, titleModifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
internal fun MoreActions(enabled: Boolean, actions: List<Pair<String, () -> Unit>>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_finance_more), "Tindakan lainnya", Modifier.size(20.dp))
        }
        DropdownMenu(expanded && enabled, { expanded = false }) {
            actions.forEach { (label, action) -> DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; action() }) }
        }
    }
}

@Composable
internal fun DataNotice(message: String, error: Boolean = false, retry: (() -> Unit)? = null) {
    DanaCard(Modifier.fillMaxWidth()) {
        Text(message, style = MaterialTheme.typography.bodyMedium,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        retry?.let { TextButton(onClick = it) { Text("Coba lagi") } }
    }
}
