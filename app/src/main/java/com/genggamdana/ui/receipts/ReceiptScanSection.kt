package com.genggamdana.ui.receipts

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.ui.components.DanaCard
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

private fun Context.receiptActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.receiptActivity()
    else -> null
}

@Composable
fun ReceiptScanSection(enabled: Boolean, onAmount: (Long) -> Unit, onDate: (LocalDate) -> Unit,
    onStore: (String) -> Unit) {
    val context = LocalContext.current
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var imageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var suggestion by remember { mutableStateOf<ReceiptSuggestion?>(null) }
    val busy = waiting || imageUri != null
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
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, Uri.parse(uri)) }
            val result = recognizer.process(image).await()
            suggestion = withContext(Dispatchers.Default) { ReceiptParser.parse(result.text) }
            message = "Periksa hasil scan. Tidak ada kolom yang diganti otomatis. Dompet dan kategori tetap Anda pilih sendiri."
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            message = "Foto tidak dapat dibaca atau scan gagal. Coba foto lebih jelas, atau lanjutkan manual."
        } finally {
            recognizer.close()
            clearCamera()
            imageUri = null
        }
    }
    DanaCard(Modifier.fillMaxWidth()) {
        Text("Scan Struk", style = MaterialTheme.typography.titleMedium)
        Text("Foto diproses di perangkat dan tidak diunggah. Hasil scan hanya saran sebelum Simpan.")
        Row(horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
            OutlinedButton(enabled = enabled && !busy, onClick = {
                suggestion = null; message = null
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
            OutlinedButton(enabled = enabled && !busy, onClick = {
                suggestion = null; message = null
                try {
                    waiting = true
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (_: Exception) {
                    waiting = false
                    message = "Galeri tidak dapat dibuka. Anda tetap bisa mengisi manual."
                }
            }) { Text("Pilih dari Galeri") }
        }
        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(if (waiting) "Menunggu foto…" else "Membaca struk di perangkat…") }
        message?.let { Text(it) }
        suggestion?.let { result ->
            Text("Review hasil scan", style = MaterialTheme.typography.titleMedium)
            result.amountWarning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            result.amount?.let { amount ->
                Text("Total: " + rupiah(amount))
                TextButton(onClick = { onAmount(amount) }, enabled = enabled && !busy) { Text("Pakai hasil scan untuk nominal") }
            }
            result.dateWarning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            result.date?.let { date ->
                Text("Tanggal: $date (periksa; jam tetap dari form)")
                TextButton(onClick = { onDate(date) }, enabled = enabled && !busy) { Text("Pakai hasil scan untuk tanggal") }
            }
            result.store?.let { store ->
                Text("Toko: $store")
                TextButton(onClick = { onStore(store) }, enabled = enabled && !busy) { Text("Pakai hasil scan untuk catatan") }
            }
            TextButton(onClick = { suggestion = null; message = null }, enabled = !busy) { Text("Tutup hasil scan") }
        }
    }
}
