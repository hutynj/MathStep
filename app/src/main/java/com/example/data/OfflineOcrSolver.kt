package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * On-device ML Kit Text Recognition helper tuned for handwritten and printed
 * mathematical expressions (contrast preprocessing + math symbol normalization).
 */
class OfflineOcrSolver(private val appContext: Context) {

    suspend fun extractMathExpression(imageUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        var bitmap: Bitmap? = null
        var enhanced: Bitmap? = null
        try {
            bitmap = decodeAndScaleBitmap(imageUri)
            enhanced = enhanceBitmapForHandwriting(bitmap)
            val primary = recognizeFromBitmap(enhanced, 0)
            val primaryText = primary.getOrNull().orEmpty()
            if (primaryText.isNotBlank()) {
                return@withContext Result.success(primaryText)
            }
            // Fallback on original un-enhanced bitmap in case color contrast helps
            recognizeFromBitmap(bitmap, 0)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            enhanced?.takeIf { !it.isRecycled }?.recycle()
            bitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    suspend fun recognizeFromBitmap(bitmap: Bitmap, rotationDegrees: Int = 0): Result<String> =
        withContext(Dispatchers.IO) {
            var oriented: Bitmap? = null
            try {
                oriented = rotateIfNeeded(bitmap, rotationDegrees)
                val image = InputImage.fromBitmap(oriented, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val rawText = try {
                    suspendCancellableCoroutine { cont ->
                        recognizer.process(image)
                            .addOnSuccessListener { visionText ->
                                if (cont.isActive) cont.resume(Result.success(visionText.text))
                            }
                            .addOnFailureListener { err ->
                                if (cont.isActive) cont.resume(Result.failure(err))
                            }
                    }
                } finally {
                    recognizer.close()
                }
                rawText.map { text -> normalizeOcrMathText(text) }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (oriented !== bitmap && oriented != null && !oriented.isRecycled) {
                    oriented.recycle()
                }
            }
        }

    private fun rotateIfNeeded(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Boosts contrast and converts notebook/whiteboard ink into crisp grayscale so ML Kit
     * recognizes handwritten digits, variables, equals signs, and exponents accurately.
     */
    private fun enhanceBitmapForHandwriting(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val contrast = 1.45f
        val brightness = -35f
        val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        grayMatrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(grayMatrix)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun readExifOrientation(uri: Uri): Int {
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }

    private fun decodeAndScaleBitmap(uri: Uri): Bitmap {
        val maxDim = 1600
        val exifOrientation = readExifOrientation(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        var sampleSize = 1
        val rawMax = max(bounds.outWidth, bounds.outHeight)
        if (rawMax > maxDim) {
            while (rawMax / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalArgumentException("No se pudo abrir la imagen seleccionada.")

        val oriented = applyExifOrientation(raw, exifOrientation)
        val largest = max(oriented.width, oriented.height)
        if (largest <= maxDim) return oriented

        val scale = maxDim.toFloat() / largest.toFloat()
        val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
        val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
        if (scaled !== oriented) oriented.recycle()
        return scaled
    }

    companion object {
        private val OCR_LIST_PREFIX_REGEX = Regex("""^(?:\d{1,2}|[a-dA-D])\s*[).:]\s+(?=[a-zA-Z0-9(√-])""")
        private val OCR_SQRT_CALL_REGEX = Regex("""\bsqrt\s*\(""", RegexOption.IGNORE_CASE)
        private val OCR_CBRT_CALL_REGEX = Regex("""\bcbrt\s*\(""", RegexOption.IGNORE_CASE)
        private val OCR_PI_WORD_REGEX = Regex("""\bpi\b""", RegexOption.IGNORE_CASE)
        private val OCR_SQRT_ARG_REGEX = Regex("""√\s*([a-zA-Z0-9_.]+)(?!\s*\()""")
        private val OCR_SPACED_MULT_X_REGEX = Regex("""(\d|\))\s+[xX]\s+(\d|\()""")
        private val OCR_O_BETWEEN_DIGITS_REGEX = Regex("""(?<=\d)[oO](?=\d)""")
        private val OCR_MULTI_WS_REGEX = Regex("""\s+""")

        fun normalizeOcrMathText(raw: String): String {
            if (raw.isBlank()) return ""

            val lines = ArrayList<String>()
            val eqLines = ArrayList<String>(3)
            for (rawLine in raw.lineSequence()) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) continue
                val normalized = trimmed
                    // Strip leading exercise numbering like "1) ", "a. ", "Ej 1:"
                    .replace(OCR_LIST_PREFIX_REGEX, "")
                    .replace("–", "-")
                    .replace("—", "-")
                    .replace("·", "×")
                    .replace("•", "×")
                    .replace("*", "×")
                    .replace("<=", "≤")
                    .replace(">=", "≥")
                    .replace("!=", "≠")
                    .replace(OCR_SQRT_CALL_REGEX, "√(")
                    .replace(OCR_CBRT_CALL_REGEX, "∛(")
                    .replace(OCR_PI_WORD_REGEX, "π")
                    .replace(OCR_SQRT_ARG_REGEX, "√($1)")
                    // Handwritten multiplication 'X' or spaced 'x' between numbers: "5 X 4" -> "5 × 4"
                    .replace(OCR_SPACED_MULT_X_REGEX, "$1 × $2")
                    // Common handwritten OCR confusion: uppercase O between digits
                    .replace(OCR_O_BETWEEN_DIGITS_REGEX, "0")
                    .replace(OCR_MULTI_WS_REGEX, " ")
                    .trim()
                if (normalized.isNotEmpty()) {
                    lines.add(normalized)
                    if (normalized.contains('=') && eqLines.size < 3) {
                        eqLines.add(normalized)
                    }
                }
            }

            if (lines.isEmpty()) return ""
            return if (eqLines.size >= 2) {
                eqLines.joinToString("; ")
            } else {
                lines.joinToString(" ").trim()
            }
        }
    }
}
