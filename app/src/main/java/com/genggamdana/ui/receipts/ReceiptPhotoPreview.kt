package com.genggamdana.ui.receipts

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp

/** Uses the existing in-memory bitmap; Fit preserves the entire photo and its aspect ratio. */
@Composable
internal fun ReceiptPhotoPreview(bitmap: Bitmap, height: Dp) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(bitmap = image, contentDescription = "Pratinjau foto struk yang diproses",
        contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(height))
}
