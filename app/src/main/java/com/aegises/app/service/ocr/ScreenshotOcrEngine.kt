package com.aegises.app.service.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device ML Kit OCR running both Latin and Devanagari recognizers so English, Hindi,
 * and Hinglish screenshots are accurately extracted locally without uploading images.
 */
class ScreenshotOcrEngine(private val context: Context) {

    data class OcrResult(
        val combinedText: String,
        val hasDevanagari: Boolean,
        val lineCount: Int,
    )

    suspend fun extractText(imageUri: Uri): OcrResult {
        val image = InputImage.fromFilePath(context, imageUri)
        val latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val devaRecognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

        try {
            val latinText = processImage(latinRecognizer, image)
            val devaText = runCatching { processImage(devaRecognizer, image) }.getOrDefault("")

            val devaHasHindi = devaText.count { it in '\u0900'..'\u097F' } >= 3
            val combined = when {
                devaHasHindi && latinText.isBlank() -> devaText
                devaHasHindi -> mergeLines(devaText, latinText)
                else -> latinText.ifBlank { devaText }
            }.trim()

            return OcrResult(
                combinedText = combined,
                hasDevanagari = devaHasHindi,
                lineCount = if (combined.isBlank()) 0 else combined.lines().size,
            )
        } finally {
            latinRecognizer.close()
            devaRecognizer.close()
        }
    }

    private fun mergeLines(primary: String, secondary: String): String {
        val out = LinkedHashSet<String>()
        primary.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { out += it }
        secondary.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            // Add Latin-only lines (like URLs or TRAI sender IDs) that Devanagari recognizer may miss
            val alreadyCovered = out.any { existing ->
                existing.equals(line, ignoreCase = true) ||
                    (line.length >= 6 && existing.contains(line, ignoreCase = true))
            }
            if (!alreadyCovered) {
                out += line
            }
        }
        return out.joinToString("\n")
    }

    private suspend fun processImage(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage,
    ): String = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.text.orEmpty())
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }
}
