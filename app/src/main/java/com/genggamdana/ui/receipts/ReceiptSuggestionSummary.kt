package com.genggamdana.ui.receipts

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.ui.theme.DanaSpacing
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ReceiptSuggestionSummary(result: ReceiptSuggestion, photo: Bitmap?) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
        .padding(DanaSpacing.Medium), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        Column(Modifier.weight(1f)) {
            Text("Nominal", style = MaterialTheme.typography.labelMedium)
            Text(result.amount?.let(::rupiah) ?: "Belum terbaca", style = MaterialTheme.typography.titleMedium)
        }
        VerticalDivider(Modifier.height(44.dp))
        Column(Modifier.weight(1f)) {
            Text("Tanggal", style = MaterialTheme.typography.labelMedium)
            Text(result.date?.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID")))
                ?: "Belum terbaca", style = MaterialTheme.typography.titleMedium)
        }
    }
    photo?.let { ReceiptPhotoPreview(it, height = 220.dp) }
}
