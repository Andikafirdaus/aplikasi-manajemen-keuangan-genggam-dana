package com.genggamdana.ui.receipts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun receiptBitmap(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = (maxOf(info.size.width, info.size.height) / 2400f).coerceAtLeast(1f)
        decoder.setTargetSize((info.size.width / scale).toInt(), (info.size.height / scale).toInt())
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(requireNotNull(it), null, bounds) }
        val options = BitmapFactory.Options()
        while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 2400) options.inSampleSize *= 2
        val bitmap = context.contentResolver.openInputStream(uri).use {
            requireNotNull(BitmapFactory.decodeStream(requireNotNull(it), null, options))
        }
        val orientation = context.contentResolver.openInputStream(uri).use {
            ExifInterface(requireNotNull(it)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            }
        }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}

@Composable
internal fun ReceiptCropDialog(bitmap: Bitmap, onCancel: () -> Unit, onCrop: (Bitmap) -> Unit) {
    // Selection is normalized to the image, never to the letterboxed preview container.
    var selection by remember(bitmap) { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val scale = minOf(viewport.width.toFloat() / bitmap.width, viewport.height.toFloat() / bitmap.height)
    val displayedSize = IntSize((bitmap.width * scale).roundToInt(), (bitmap.height * scale).roundToInt())
    val origin = IntOffset((viewport.width - displayedSize.width) / 2, (viewport.height - displayedSize.height) / 2)
    val imageBounds = Rect(origin.x.toFloat(), origin.y.toFloat(),
        (origin.x + displayedSize.width).toFloat(), (origin.y + displayedSize.height).toFloat())
    val currentBounds by rememberUpdatedState(imageBounds)
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    AlertDialog(onDismissRequest = onCancel, title = { Text("Potong foto") }, text = {
        Column {
            Canvas(Modifier.fillMaxWidth().height(300.dp).onSizeChanged { viewport = it }
                .pointerInput(bitmap) {
                    var corner = -1
                    var moving = false
                    detectDragGestures(onDragStart = { point ->
                        val bounds = currentBounds
                        if (bounds.width > 0 && bounds.height > 0) {
                            val corners = listOf(selection.topLeft, selection.topRight, selection.bottomRight, selection.bottomLeft)
                            corner = corners.indices.minByOrNull { i ->
                                val p = Offset(bounds.left + corners[i].x * bounds.width, bounds.top + corners[i].y * bounds.height)
                                (point - p).getDistance()
                            } ?: -1
                            val p = corners.getOrNull(corner)?.let { Offset(bounds.left + it.x * bounds.width, bounds.top + it.y * bounds.height) }
                            if (p == null || (point - p).getDistance() > 28.dp.toPx()) corner = -1
                            val normalized = Offset((point.x - bounds.left) / bounds.width, (point.y - bounds.top) / bounds.height)
                            moving = corner == -1 && selection.contains(normalized)
                        }
                    }, onDragEnd = { moving = false; corner = -1 }, onDragCancel = { moving = false; corner = -1 }) { change, delta ->
                        val bounds = currentBounds
                        if (bounds.width > 0 && bounds.height > 0 && (moving || corner >= 0)) {
                            change.consume()
                            val dx = delta.x / bounds.width; val dy = delta.y / bounds.height
                            val s = selection
                            selection = if (moving) {
                                val x = dx.coerceIn(-s.left, 1f - s.right)
                                val y = dy.coerceIn(-s.top, 1f - s.bottom)
                                Rect(s.left + x, s.top + y, s.right + x, s.bottom + y)
                            } else {
                                val left = if (corner == 0 || corner == 3) (s.left + dx).coerceIn(0f, s.right - 0.05f) else s.left
                                val right = if (corner == 1 || corner == 2) (s.right + dx).coerceIn(s.left + 0.05f, 1f) else s.right
                                val top = if (corner == 0 || corner == 1) (s.top + dy).coerceIn(0f, s.bottom - 0.05f) else s.top
                                val bottom = if (corner == 2 || corner == 3) (s.bottom + dy).coerceIn(s.top + 0.05f, 1f) else s.bottom
                                Rect(left, top, right, bottom)
                            }
                        }
                    }
                }) {
                drawRect(Color.Black)
                if (displayedSize.width > 0 && displayedSize.height > 0) {
                    drawImage(image, dstOffset = origin, dstSize = displayedSize)
                    val r = Rect(imageBounds.left + selection.left * imageBounds.width,
                        imageBounds.top + selection.top * imageBounds.height,
                        imageBounds.left + selection.right * imageBounds.width,
                        imageBounds.top + selection.bottom * imageBounds.height)
                    val shade = Color.Black.copy(alpha = 0.6f)
                    drawRect(shade, Offset(imageBounds.left, imageBounds.top), Size(imageBounds.width, r.top - imageBounds.top))
                    drawRect(shade, Offset(imageBounds.left, r.bottom), Size(imageBounds.width, imageBounds.bottom - r.bottom))
                    drawRect(shade, Offset(imageBounds.left, r.top), Size(r.left - imageBounds.left, r.height))
                    drawRect(shade, Offset(r.right, r.top), Size(imageBounds.right - r.right, r.height))
                    drawRect(Color.White, r.topLeft, r.size, style = Stroke(2.dp.toPx()))
                    listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach { drawCircle(Color.White, 7.dp.toPx(), it) }
                }
            }
            Text("Geser kotak atau tarik sudutnya untuk memilih area struk.")
            Text("Sisakan total dan tanggal. Foto asli tidak diubah.")
        }
    }, confirmButton = { TextButton(onClick = {
        val left = (selection.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
        val top = (selection.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
        val right = (selection.right * bitmap.width).roundToInt().coerceIn(left + 1, bitmap.width)
        val bottom = (selection.bottom * bitmap.height).roundToInt().coerceIn(top + 1, bitmap.height)
        onCrop(Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top))
    }) { Text("Potong & scan ulang") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Batal") } })
}
