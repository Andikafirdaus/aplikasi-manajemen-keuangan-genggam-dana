package com.genggamdana.ui.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.genggamdana.data.onboarding.OnboardingValidation
import com.genggamdana.data.onboarding.WalletProvider
import com.genggamdana.data.onboarding.WalletType
import com.genggamdana.ui.onboarding.OpeningBalanceField
import com.genggamdana.ui.theme.DanaSpacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Drafts stay local, including while the crop dialog temporarily covers this review. */
@Composable
internal fun ReceiptReviewDialog(suggestion: ReceiptSuggestion, visible: Boolean, enabled: Boolean,
    canCrop: Boolean, photo: android.graphics.Bitmap?, onCancel: () -> Unit, onCrop: () -> Unit,
    onApply: (Long?, LocalDate?, String?) -> Unit) {
    val formatter = remember { DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT) }
    var amount by remember(suggestion) { mutableStateOf(suggestion.amount?.toString().orEmpty()) }
    var date by remember(suggestion) { mutableStateOf(suggestion.date?.format(formatter).orEmpty()) }
    var note by remember(suggestion) { mutableStateOf(suggestion.store.orEmpty()) }
    var submitted by remember(suggestion) { mutableStateOf(false) }
    val parsedAmount = OnboardingValidation.parseBalance(amount)?.takeIf { it > 0 }
    val parsedDate = runCatching { LocalDate.parse(date, formatter) }.getOrNull()
        ?.takeIf { it.year in 1..9999 }
    val valid = (amount.isEmpty() || parsedAmount != null) && (date.isEmpty() || parsedDate != null) && note.length <= 250
    if (!visible) return
    AlertDialog(onDismissRequest = onCancel, title = { Text("Review hasil scan") }, text = {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            Text("Periksa dan koreksi hasil scan. Kolom kosong mempertahankan isian form sebelumnya.")
            photo?.let { ReceiptPhotoPreview(it, height = 160.dp) }
            OpeningBalanceField(WalletProvider("receipt_review", "Nominal", WalletType.Cash), amount,
                enabled, positiveOnly = true) { _, value -> amount = value }
            if (submitted && amount.isNotEmpty() && parsedAmount == null) Text("Nominal harus positif dalam batas Long.", color = MaterialTheme.colorScheme.error)
            suggestion.amountWarning?.let { Text(it) }
            OutlinedTextField(value = date, onValueChange = { date = it }, enabled = enabled,
                label = { Text("Tanggal") }, placeholder = { Text("dd/MM/yyyy") }, singleLine = true,
                isError = submitted && date.isNotEmpty() && parsedDate == null,
                supportingText = { Text("Format dd/MM/yyyy. Jam pada form tetap dipertahankan.") })
            suggestion.dateWarning?.let { Text(it) }
            OutlinedTextField(value = note, onValueChange = { note = it }, enabled = enabled,
                label = { Text("Catatan") }, isError = note.length > 250,
                supportingText = { Text("Maksimal 250 karakter") })
            if (submitted && !valid) Text("Periksa kolom yang diisi sebelum memakai hasil scan.", color = MaterialTheme.colorScheme.error)
            if (canCrop) OutlinedButton(onClick = onCrop, enabled = enabled) { Text("Potong foto & scan ulang") }
        }
    }, confirmButton = {
        TextButton(enabled = enabled, onClick = {
            submitted = true
            if (valid) onApply(parsedAmount, parsedDate, note.takeIf { it.isNotBlank() })
        }) { Text("Pakai hasil scan") }
    }, dismissButton = { TextButton(onClick = onCancel) { Text("Batal") } })
}
