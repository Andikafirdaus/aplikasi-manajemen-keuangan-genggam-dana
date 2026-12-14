package com.genggamdana.ui.receipts

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.components.DanaPrimaryButton
import com.genggamdana.ui.theme.DanaSpacing
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun Context.receiptActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.receiptActivity()
    else -> null
}

@Composable
fun ReceiptScanSection(enabled: Boolean, onApply: (Long?, LocalDate?, String?) -> Unit) {
    val context = LocalContext.current
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var imageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var suggestion by remember { mutableStateOf<ReceiptSuggestion?>(null) }
    var sourceBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var scanBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var processing by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf(false) }
    var scanFailed by remember { mutableStateOf(false) }
    var reviewOpen by remember { mutableStateOf(false) }
    val busy = waiting || imageUri != null || processing
    fun releasePhoto() { sourceBitmap = null; processedBitmap = null }
    fun cameraFile(): File? = cameraPath?.let { path ->
        val file = File(path)
        file.takeIf { it.parentFile?.canonicalPath == File(context.cacheDir, "receipt-camera").canonicalPath }
    }
    fun clearCamera() { cameraFile()?.delete(); cameraPath = null }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        waiting = false
        if (success) {
            try {
                val file = cameraFile()
                check(file != null && file.length() > 0)
                imageUri = FileProvider.getUriForFile(context, "${context.packageName}.receipt-files", file).toString()
            } catch (_: Exception) {
                clearCamera(); message = "Foto gagal dibaca. Anda tetap bisa mengisi manual."
            }
        } else { clearCamera(); message = "Pengambilan foto dibatalkan. Isian manual tetap tersimpan." }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        waiting = false
        if (uri != null) imageUri = uri.toString()
        else message = "Pemilihan gambar dibatalkan. Isian manual tetap tersimpan."
    }
    DisposableEffect(Unit) {
        onDispose {
            if (context.receiptActivity()?.isChangingConfigurations != true) cameraFile()?.delete()
        }
    }
    LaunchedEffect(imageUri) {
        val uri = imageUri ?: return@LaunchedEffect
        try {
            val bitmap = receiptBitmap(context, Uri.parse(uri))
            sourceBitmap = bitmap
            processedBitmap = bitmap
            scanBitmap = bitmap
            processing = true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            message = "Foto gagal dibuka. Pilih foto lain atau lanjutkan manual."
        } finally {
            clearCamera()
            imageUri = null
        }
    }
    LaunchedEffect(scanBitmap) {
        val bitmap = scanBitmap ?: return@LaunchedEffect
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            // Debug here before parsing: inspect result.textBlocks -> lines -> elements and boundingBox.
            // Do not log or persist OCR text; block order may differ from visual row order.
            suggestion = withContext(Dispatchers.Default) {
                fun box(rect: android.graphics.Rect?): ReceiptBox? = rect?.let {
                    ReceiptBox(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat())
                }
                val positionedLines = result.textBlocks.flatMap { block -> block.lines.map { line ->
                    ReceiptLine(line.text, box(line.boundingBox), line.elements.map { element ->
                        ReceiptElement(element.text, box(element.boundingBox))
                    })
                } }
                ReceiptParser.parse(result.text, positionedLines)
            }
            scanFailed = false
            reviewOpen = false
            message = "Periksa hasil scan. Tidak ada kolom yang diganti otomatis. Dompet dan kategori tetap Anda pilih sendiri."
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            scanFailed = true
            message = "Scan gagal. Potong area struk lalu scan ulang, atau lanjutkan manual."
        } finally {
            recognizer.close()
            processing = false
            scanBitmap = null
        }
    }
    DanaCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
            Text("Scan Struk", style = MaterialTheme.typography.titleLarge)
            Text("Foto diproses di perangkat.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = enabled && !busy, onClick = {
                    suggestion = null; releasePhoto(); message = null
                    try {
                        clearCamera()
                        val directory = File(context.cacheDir, "receipt-camera").apply { mkdirs() }
                        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
                        val file = File.createTempFile("receipt-", ".jpg", directory)
                        cameraPath = file.absolutePath
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.receipt-files", file)
                        waiting = true
                        camera.launch(uri)
                    } catch (_: Exception) {
                        waiting = false; clearCamera()
                        message = "Kamera tidak tersedia atau tidak dapat dibuka. Gunakan galeri atau isi manual."
                    }
                }) { Text("Ambil Foto") }
                OutlinedButton(modifier = Modifier.weight(1f), enabled = enabled && !busy, onClick = {
                    suggestion = null; releasePhoto(); message = null
                    try {
                        waiting = true
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } catch (_: Exception) {
                        waiting = false
                        message = "Galeri tidak dapat dibuka. Anda tetap bisa mengisi manual."
                    }
                }) { Text("Pilih dari Galeri") }
            }
            if (busy) {
                processedBitmap?.let { ReceiptPhotoPreview(it, height = 120.dp) }
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (waiting) "Menunggu foto…" else "Membaca struk di perangkat…")
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (sourceBitmap != null && !busy && (scanFailed || suggestion?.amount == null || suggestion?.date == null)) {
                OutlinedButton(onClick = { cropping = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text("Potong foto & scan ulang")
                }
            }
            if (sourceBitmap != null && suggestion == null && !busy) {
                TextButton(onClick = { releasePhoto(); message = null; clearCamera() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Tutup scan") }
            }
            if (!busy) suggestion?.let { result ->
                ReceiptSuggestionSummary(result, processedBitmap)
                DanaPrimaryButton(text = "Review hasil scan", onClick = { reviewOpen = true },
                    modifier = Modifier.fillMaxWidth(), enabled = enabled,
                    containerColor = com.genggamdana.ui.theme.Navy,
                    contentColor = androidx.compose.ui.graphics.Color.White)
                TextButton(onClick = { suggestion = null; releasePhoto(); message = null; clearCamera() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Tutup hasil scan") }
            }
        }
    }
    if (reviewOpen) suggestion?.let { result ->
        ReceiptReviewDialog(result, visible = !cropping && !busy, enabled = enabled,
            canCrop = sourceBitmap != null && (scanFailed || result.amount == null || result.date == null),
            photo = processedBitmap,
            onCancel = { reviewOpen = false }, onCrop = { cropping = true },
            onApply = { amount, date, note ->
                onApply(amount, date, note)
                reviewOpen = false
            })
    }
    if (cropping) sourceBitmap?.let { bitmap ->
        ReceiptCropDialog(bitmap, onCancel = { cropping = false }, onCrop = { cropped ->
            cropping = false
            processing = true
            processedBitmap = cropped
            scanBitmap = cropped
        })
    }
}
