package com.mohar.app.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrScanResult(
    val parsedReceipt: ParsedReceipt,
    val thumbnailPath: String?
)

/**
 * 100% on-device Google ML Kit Text Recognition v2 bill & payment screenshot scanner.
 * Runs locally without network permissions and saves an optional compressed JPEG thumbnail.
 */
class MlKitReceiptScanner(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun scanUri(uri: Uri, saveThumbnail: Boolean = true): OcrScanResult = withContext(Dispatchers.IO) {
        val inputImage = InputImage.fromFilePath(context, uri)
        val rawText = recognizeText(inputImage)
        val parsed = NepalReceiptParser.parse(rawText)
        val thumbPath = if (saveThumbnail) saveCompressedThumbnail(uri) else null
        OcrScanResult(parsedReceipt = parsed, thumbnailPath = thumbPath)
    }

    suspend fun scanBitmap(bitmap: Bitmap, saveThumbnail: Boolean = true): OcrScanResult = withContext(Dispatchers.IO) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val rawText = recognizeText(inputImage)
        val parsed = NepalReceiptParser.parse(rawText)
        val thumbPath = if (saveThumbnail) saveBitmapThumbnail(bitmap) else null
        OcrScanResult(parsedReceipt = parsed, thumbnailPath = thumbPath)
    }

    private suspend fun recognizeText(image: InputImage): String = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) cont.resume(visionText.text)
            }
            .addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
    }

    private fun saveCompressedThumbnail(uri: Uri): String? {
        return runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null
            val path = saveBitmapThumbnail(bitmap)
            bitmap.recycle()
            path
        }.getOrNull()
    }

    private fun saveBitmapThumbnail(bitmap: Bitmap): String? {
        return runCatching {
            val dir = File(context.filesDir, "receipts").apply { mkdirs() }
            val maxDim = 960
            val scale = minOf(
                1f,
                maxDim.toFloat() / bitmap.width.coerceAtLeast(1),
                maxDim.toFloat() / bitmap.height.coerceAtLeast(1)
            )
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val outFile = File(dir, "rcpt_${UUID.randomUUID().toString().take(12)}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 72, fos)
            }
            if (scaled !== bitmap) scaled.recycle()
            outFile.absolutePath
        }.getOrNull()
    }
}
