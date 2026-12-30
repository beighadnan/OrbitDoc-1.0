package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.CompressFormatOption
import com.example.data.PassportPreset
import com.example.data.ScanFilterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CompressedResult(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val quality: Int,
    val format: CompressFormatOption,
    val padded: Boolean = false
)

object ImageEngine {

    private const val MAX_DECODE_DIM = 2048

    fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        }
    }

    fun formatTimestamp(date: Date = Date()): Pair<String, String> {
        val docFmt = SimpleDateFormat("MM-dd-yyyy HH.mm", Locale.US)
        val displayFmt = SimpleDateFormat("dd/MM/yy HH:mm", Locale.US)
        return "OrbitScan ${docFmt.format(date)}" to displayFmt.format(date)
    }

    suspend fun decodeUri(context: Context, uri: Uri, maxDim: Int = MAX_DECODE_DIM): Bitmap =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val maxSide = max(info.size.width, info.size.height)
                    if (maxSide > maxDim) {
                        val scale = maxDim.toFloat() / maxSide
                        decoder.setTargetSize(
                            max(64, (info.size.width * scale).roundToInt()),
                            max(64, (info.size.height * scale).roundToInt())
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: error("Unable to read image")
                decoded.copy(Bitmap.Config.ARGB_8888, true)
            }
        }

    suspend fun decodeDrawable(context: Context, resId: Int, maxDim: Int = MAX_DECODE_DIM): Bitmap =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)
                ?: error("Unable to decode sample resource")
        }

    suspend fun decodeFile(path: String, maxDim: Int = MAX_DECODE_DIM): Bitmap =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(path, opts) ?: error("File not found: $path")
        }

    suspend fun decodeBytes(bytes: ByteArray, maxDim: Int = MAX_DECODE_DIM): Bitmap =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?: error("Invalid image bytes")
        }

    /**
     * Fast Laplacian variance blur detector.
     * Scores below ~120 typically indicate motion blur or soft focus.
     */
    suspend fun measureSharpness(bitmap: Bitmap): Double = withContext(Dispatchers.Default) {
        val scale = min(1f, 320f / max(bitmap.width, bitmap.height).coerceAtLeast(1))
        val w = max(32, (bitmap.width * scale).roundToInt())
        val h = max(32, (bitmap.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()

        val gray = FloatArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val lap = (gray[idx - w] + gray[idx + w] + gray[idx - 1] + gray[idx + 1] - 4f * gray[idx]).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return@withContext 0.0
        val mean = sum / count
        (sumSq / count) - (mean * mean)
    }

    /**
     * On-device optical sharpening using a 3x3 Laplacian unsharp-mask kernel.
     * amount in 0f..2f (0.85f gives crisp, artifact-free text & edges).
     */
    suspend fun applyUnsharpMask(source: Bitmap, amount: Float = 0.85f): Bitmap =
        withContext(Dispatchers.Default) {
            val working = limitSize(source, 1600)
            val w = working.width
            val h = working.height
            val src = IntArray(w * h)
            val dst = IntArray(w * h)
            working.getPixels(src, 0, w, 0, 0, w, h)
            System.arraycopy(src, 0, dst, 0, src.size)

            val center = 1f + 4f * amount
            val side = -amount

            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val c = src[idx]
                    val t = src[idx - w]
                    val b = src[idx + w]
                    val l = src[idx - 1]
                    val r = src[idx + 1]

                    val nr = (((c shr 16) and 0xFF) * center +
                        (((t shr 16) and 0xFF) + ((b shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) * side)
                        .roundToInt().coerceIn(0, 255)
                    val ng = (((c shr 8) and 0xFF) * center +
                        (((t shr 8) and 0xFF) + ((b shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) * side)
                        .roundToInt().coerceIn(0, 255)
                    val nb = ((c and 0xFF) * center +
                        ((t and 0xFF) + (b and 0xFF) + (l and 0xFF) + (r and 0xFF)) * side)
                        .roundToInt().coerceIn(0, 255)

                    dst[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
            Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
        }

    suspend fun applyScanFilter(source: Bitmap, filter: ScanFilterType): Bitmap =
        withContext(Dispatchers.Default) {
            when (filter) {
                ScanFilterType.ORIGINAL -> source.copy(Bitmap.Config.ARGB_8888, false)
                ScanFilterType.SHARPEN -> applyUnsharpMask(source, 0.9f)
                ScanFilterType.MAGIC -> {
                    val sharpened = applyUnsharpMask(source, 0.45f)
                    val contrast = 1.32f
                    val translate = (-0.5f * contrast + 0.5f) * 255f + 16f
                    val cm = ColorMatrix().apply {
                        setSaturation(1.22f)
                        postConcat(
                            ColorMatrix(
                                floatArrayOf(
                                    contrast, 0f, 0f, 0f, translate,
                                    0f, contrast, 0f, 0f, translate,
                                    0f, 0f, contrast, 0f, translate,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        )
                    }
                    renderWithColorMatrix(sharpened, cm)
                }
                ScanFilterType.GRAYSCALE -> {
                    val contrast = 1.24f
                    val translate = (-0.5f * contrast + 0.5f) * 255f + 12f
                    val cm = ColorMatrix().apply {
                        setSaturation(0f)
                        postConcat(
                            ColorMatrix(
                                floatArrayOf(
                                    contrast, 0f, 0f, 0f, translate,
                                    0f, contrast, 0f, 0f, translate,
                                    0f, 0f, contrast, 0f, translate,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        )
                    }
                    renderWithColorMatrix(source, cm)
                }
                ScanFilterType.BW -> {
                    val working = limitSize(source, 1600)
                    val w = working.width
                    val h = working.height
                    val pixels = IntArray(w * h)
                    working.getPixels(pixels, 0, w, 0, 0, w, h)
                    var lumSum = 0L
                    for (i in pixels.indices) {
                        val c = pixels[i]
                        lumSum += (0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)).toLong()
                    }
                    val avg = (lumSum / pixels.size.coerceAtLeast(1)).toInt()
                    val threshold = (avg * 0.88f).roundToInt().coerceIn(75, 195)
                    for (i in pixels.indices) {
                        val c = pixels[i]
                        val lum = (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF))
                        val v = if (lum > threshold) 255 else 24
                        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                    }
                    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
                }
            }
        }

    private fun renderWithColorMatrix(source: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    suspend fun rotateLeft(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val matrix = Matrix().apply { postRotate(-90f) }
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    suspend fun cropByInsets(
        source: Bitmap,
        topPct: Float,
        bottomPct: Float,
        leftPct: Float,
        rightPct: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        val sx = ((leftPct / 100f) * source.width).roundToInt().coerceIn(0, source.width - 40)
        val sy = ((topPct / 100f) * source.height).roundToInt().coerceIn(0, source.height - 40)
        val sw = (((100f - leftPct - rightPct) / 100f) * source.width).roundToInt()
            .coerceIn(40, source.width - sx)
        val sh = (((100f - topPct - bottomPct) / 100f) * source.height).roundToInt()
            .coerceIn(40, source.height - sy)
        Bitmap.createBitmap(source, sx, sy, sw, sh)
    }

    suspend fun cropToPassportPreset(
        source: Bitmap,
        preset: PassportPreset,
        zoom: Float = 1f,
        offsetYPercent: Float = 0f,
        backgroundColor: Int = Color.WHITE
    ): Bitmap = withContext(Dispatchers.Default) {
        val targetRatio = preset.widthMm.toFloat() / preset.heightMm.toFloat()
        val srcRatio = source.width.toFloat() / source.height.toFloat()
        val baseW: Float
        val baseH: Float
        if (srcRatio > targetRatio) {
            baseH = source.height.toFloat()
            baseW = baseH * targetRatio
        } else {
            baseW = source.width.toFloat()
            baseH = baseW / targetRatio
        }
        val cropW = (baseW / zoom.coerceIn(1f, 2.5f)).roundToInt().coerceIn(40, source.width)
        val cropH = (baseH / zoom.coerceIn(1f, 2.5f)).roundToInt().coerceIn(40, source.height)
        val sx = ((source.width - cropW) / 2).coerceIn(0, source.width - cropW)
        val maxShift = (source.height - cropH) / 2
        val sy = (((source.height - cropH) / 2) + (maxShift * (offsetYPercent / 100f)).roundToInt())
            .coerceIn(0, source.height - cropH)

        // Exact 300 DPI pixel output
        val outW = ((preset.widthMm / 25.4) * 300.0).roundToInt().coerceIn(300, 1400)
        val outH = ((preset.heightMm / 25.4) * 300.0).roundToInt().coerceIn(300, 1400)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(backgroundColor)
        val cropped = Bitmap.createBitmap(source, sx, sy, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, outW, outH, true)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (cropped !== source && cropped !== scaled) cropped.recycle()
        if (scaled !== cropped && scaled !== out) scaled.recycle()
        out
    }

    /**
     * Tiles the 300 DPI passport photo cleanly onto a 4x6 inch (1200 x 1800 px) print sheet.
     */
    suspend fun buildPassportPrintSheet(photo: Bitmap, preset: PassportPreset): Bitmap =
        withContext(Dispatchers.Default) {
            val sheetW = 1800 // 6 inches at 300 DPI
            val sheetH = 1200 // 4 inches at 300 DPI
            val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.WHITE)

            val gap = 36
            val margin = 48
            val cellW = photo.width.coerceAtMost((sheetW - margin * 2 - gap) / 2)
            val cellH = photo.height.coerceAtMost((sheetH - margin * 2 - gap) / 2)
            val aspect = photo.width.toFloat() / photo.height.toFloat()
            val drawW = min(cellW, (cellH * aspect).roundToInt())
            val drawH = min(cellH, (drawW / aspect).roundToInt())

            val cols = ((sheetW - margin * 2 + gap) / (drawW + gap)).coerceIn(1, 5)
            val rows = ((sheetH - margin * 2 + gap) / (drawH + gap)).coerceIn(1, 3)

            val totalW = cols * drawW + (cols - 1) * gap
            val totalH = rows * drawH + (rows - 1) * gap
            val startX = (sheetW - totalW) / 2
            val startY = (sheetH - totalH) / 2

            val scaled = Bitmap.createScaledBitmap(photo, drawW, drawH, true)
            val borderPaint = Paint().apply {
                color = Color.LTGRAY
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }

            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val x = startX + c * (drawW + gap)
                    val y = startY + r * (drawH + gap)
                    canvas.drawBitmap(scaled, x.toFloat(), y.toFloat(), null)
                    canvas.drawRect(
                        x.toFloat(),
                        y.toFloat(),
                        (x + drawW).toFloat(),
                        (y + drawH).toFloat(),
                        borderPaint
                    )
                }
            }
            if (scaled !== photo) scaled.recycle()

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 22f
            }
            canvas.drawText(
                "OrbitScan 4×6 Print Sheet · ${preset.label} (${preset.sizeLabel}) · 300 DPI",
                margin.toFloat(),
                (sheetH - 16).toFloat(),
                labelPaint
            )
            sheet
        }

    /**
     * Exact KB / MB compressor using binary search on encoder quality + gradual dimension downscaling.
     * When targetBytes exceeds the source size (KB -> MB), upscales gently then appends safe JPEG
     * trailing bytes after the EOI marker so decoders still display the image identically.
     */
    suspend fun compressToTargetBytes(
        source: Bitmap,
        targetBytes: Long,
        format: CompressFormatOption = CompressFormatOption.JPEG
    ): CompressedResult = withContext(Dispatchers.Default) {
        val safeTarget = targetBytes.coerceIn(8 * 1024L, 25L * 1024L * 1024L)
        val initial = encodeBitmap(source, 92, format)

        if (initial.size <= safeTarget) {
            if (safeTarget - initial.size < 4096L) {
                return@withContext CompressedResult(initial, source.width, source.height, 92, format)
            }
            // Expand mode (KB -> MB)
            var current = initial
            var currentW = source.width
            var currentH = source.height
            var scale = 1.35f
            while (current.size < safeTarget && scale <= 3.0f && max(source.width * scale, source.height * scale) <= 3200f) {
                val upW = (source.width * scale).roundToInt()
                val upH = (source.height * scale).roundToInt()
                val upscaled = Bitmap.createScaledBitmap(source, upW, upH, true)
                val encoded = encodeBitmap(upscaled, 100, format)
                if (upscaled !== source) upscaled.recycle()
                current = encoded
                currentW = upW
                currentH = upH
                if (current.size >= safeTarget) {
                    return@withContext CompressedResult(current, currentW, currentH, 100, format)
                }
                scale += 0.55f
            }
            // Safe trailing padding past EOF for exact MB target (JPEG/WebP viewers ignore trailing zeros)
            val padded = current.copyOf(safeTarget.toInt())
            return@withContext CompressedResult(padded, currentW, currentH, 100, format, padded = true)
        }

        // Shrink mode (MB -> KB) — Binary search quality at gradually decreasing scales
        var width = source.width.toFloat()
        var height = source.height.toFloat()
        var bestBytes = initial
        var bestW = source.width
        var bestH = source.height
        var bestQ = 92

        for (scaleStep in 0 until 9) {
            val targetW = max(120, width.roundToInt())
            val targetH = max(120, height.roundToInt())
            val working = if (targetW == source.width && targetH == source.height) {
                source
            } else {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            }

            val probeLow = encodeBitmap(working, 18, format)
            if (probeLow.size <= safeTarget) {
                var low = 18
                var high = 92
                var fitBytes = probeLow
                var fitQ = 18
                while (low <= high) {
                    val mid = (low + high) / 2
                    val candidate = encodeBitmap(working, mid, format)
                    if (candidate.size <= safeTarget) {
                        fitBytes = candidate
                        fitQ = mid
                        low = mid + 1
                    } else {
                        high = mid - 1
                    }
                }
                if (working !== source) working.recycle()
                return@withContext CompressedResult(fitBytes, targetW, targetH, fitQ, format)
            }

            if (probeLow.size < bestBytes.size) {
                bestBytes = probeLow
                bestW = targetW
                bestH = targetH
                bestQ = 18
            }
            if (working !== source) working.recycle()
            width *= 0.78f
            height *= 0.78f
        }

        CompressedResult(bestBytes, bestW, bestH, bestQ, format)
    }

    fun encodeBitmap(bitmap: Bitmap, quality: Int, format: CompressFormatOption = CompressFormatOption.JPEG): ByteArray {
        val stream = ByteArrayOutputStream()
        val compressFormat = when (format) {
            CompressFormatOption.JPEG -> Bitmap.CompressFormat.JPEG
            CompressFormatOption.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
        // Paint opaque white background if JPEG to avoid black alpha artifacts
        if (format == CompressFormatOption.JPEG && bitmap.hasAlpha()) {
            val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(flattened)
            c.drawColor(Color.WHITE)
            c.drawBitmap(bitmap, 0f, 0f, null)
            flattened.compress(compressFormat, quality.coerceIn(10, 100), stream)
            flattened.recycle()
        } else {
            bitmap.compress(compressFormat, quality.coerceIn(10, 100), stream)
        }
        return stream.toByteArray()
    }

    private fun limitSize(source: Bitmap, maxDim: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDim) return source
        val ratio = maxDim.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            max(64, (source.width * ratio).roundToInt()),
            max(64, (source.height * ratio).roundToInt()),
            true
        )
    }

    suspend fun saveBitmapToPrivateStorage(context: Context, bitmap: Bitmap, prefix: String = "scan"): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "scans").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")
            FileOutputStream(file).use { out ->
                out.write(encodeBitmap(bitmap, 92, CompressFormatOption.JPEG))
            }
            file.absolutePath
        }

    /**
     * Saves bytes to the public Pictures/OrbitScan folder via MediaStore (zero runtime permissions on Android 10+).
     */
    suspend fun saveBytesToGallery(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        mimeType: String = "image/jpeg"
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OrbitScan")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore entry")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            } ?: error("Could not open gallery stream")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }
    }
}
