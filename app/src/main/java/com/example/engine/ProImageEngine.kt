package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import com.example.data.CompressFormatOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Exam, KYC, PAN, and Visa portal compliance presets with exact pixel size,
 * physical 300 DPI JFIF metadata, and strict KB ceiling.
 */
data class PortalPreset(
    val id: String,
    val label: String,
    val shortCode: String,
    val widthPx: Int,
    val heightPx: Int,
    val dpi: Int,
    val maxKb: Int,
    val isSignature: Boolean = false
)

val PORTAL_PRESETS = listOf(
    PortalPreset("ssc_photo", "SSC Exam Photo", "SSC", 413, 531, 300, 50),
    PortalPreset("ssc_sig", "SSC Signature", "SIG", 472, 236, 300, 20, isSignature = true),
    PortalPreset("upsc_photo", "UPSC Photo", "UPSC", 550, 550, 300, 300),
    PortalPreset("neet_photo", "NEET Passport", "NEET", 413, 531, 300, 200),
    PortalPreset("pan_photo", "PAN Card Photo", "PAN", 213, 213, 300, 30),
    PortalPreset("passport_in", "Indian Passport", "IN", 600, 600, 300, 300),
    PortalPreset("us_visa", "US Visa (2×2 in)", "US", 600, 600, 300, 240),
    PortalPreset("schengen", "Schengen Visa", "EU", 413, 531, 300, 200)
)

data class RedactionBox(
    val x: Float, // normalized 0..1
    val y: Float,
    val w: Float,
    val h: Float
)

data class PortalPresetResult(
    val bytes: ByteArray,
    val preview: Bitmap,
    val preset: PortalPreset,
    val quality: Int
)

data class SignatureResult(
    val bitmap: Bitmap,
    val bytes: ByteArray,
    val mimeType: String,
    val extension: String
)

object ProImageEngine {

    /**
     * Injects physical DPI (e.g., 300 DPI) into a JPEG's JFIF APP0 header.
     * Required by exam, passport, and PAN/KYC portals that validate DPI metadata.
     */
    fun injectJpegDpi(jpegBytes: ByteArray, dpi: Int = 300): ByteArray {
        if (jpegBytes.size < 20) return jpegBytes
        if (jpegBytes[0] != 0xFF.toByte() || jpegBytes[1] != 0xD8.toByte()) return jpegBytes

        val hi = ((dpi shr 8) and 0xFF).toByte()
        val lo = (dpi and 0xFF).toByte()

        // Existing JFIF APP0 segment immediately after SOI
        if (jpegBytes[2] == 0xFF.toByte() &&
            jpegBytes[3] == 0xE0.toByte() &&
            jpegBytes[6] == 0x4A.toByte() && // J
            jpegBytes[7] == 0x46.toByte() && // F
            jpegBytes[8] == 0x49.toByte() && // I
            jpegBytes[9] == 0x46.toByte()    // F
        ) {
            val out = jpegBytes.copyOf()
            out[13] = 0x01.toByte() // Dots per inch
            out[14] = hi
            out[15] = lo
            out[16] = hi
            out[17] = lo
            return out
        }

        // Insert a fresh 18-byte JFIF APP0 header segment
        val app0 = byteArrayOf(
            0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10,
            0x4A, 0x46, 0x49, 0x46, 0x00, // "JFIF\0"
            0x01, 0x01,                   // Version 1.1
            0x01,                         // Units: DPI
            hi, lo, hi, lo,               // X/Y density
            0x00, 0x00                    // No thumbnail
        )
        val out = ByteArray(jpegBytes.size + app0.size)
        out[0] = jpegBytes[0]
        out[1] = jpegBytes[1]
        System.arraycopy(app0, 0, out, 2, app0.size)
        System.arraycopy(jpegBytes, 2, out, 2 + app0.size, jpegBytes.size - 2)
        return out
    }

    /**
     * Binary-searches JPEG quality to fit strictly under maxKb while keeping sharp resolution
     * and stamping physical DPI into the JFIF header.
     */
    suspend fun compressExactWithDpi(
        bitmap: Bitmap,
        maxKb: Int,
        dpi: Int = 300,
        minQuality: Int = 12
    ): Pair<ByteArray, Int> = withContext(Dispatchers.Default) {
        val targetBytes = maxKb.coerceAtLeast(8) * 1024
        var low = minQuality
        var high = 98
        var bestBytes: ByteArray? = null
        var bestQ = minQuality

        for (i in 0 until 9) {
            val mid = (low + high) / 2
            val raw = ImageEngine.encodeBitmap(bitmap, mid, CompressFormatOption.JPEG)
            val withDpi = injectJpegDpi(raw, dpi)
            if (withDpi.size <= targetBytes) {
                bestBytes = withDpi
                bestQ = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val finalBytes = bestBytes ?: injectJpegDpi(
            ImageEngine.encodeBitmap(bitmap, minQuality, CompressFormatOption.JPEG),
            dpi
        )
        finalBytes to bestQ
    }

    /**
     * Applies a portal compliance preset: center-crops to exact ratio, resizes to exact
     * pixels, optionally stamps Name + Date strip at bottom, injects 300 DPI metadata,
     * and binary-searches quality strictly under maxKb.
     */
    suspend fun applyPortalPreset(
        source: Bitmap,
        preset: PortalPreset,
        nameText: String = "",
        dateText: String = "",
        backgroundColor: Int = Color.WHITE
    ): PortalPresetResult = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(preset.widthPx, preset.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(backgroundColor)

        val cleanName = nameText.trim()
        val cleanDate = dateText.trim()
        val lines = listOf(cleanName, cleanDate).filter { it.isNotEmpty() }
        val hasStamp = lines.isNotEmpty() && !preset.isSignature
        val stampH = if (hasStamp) (preset.heightPx * 0.14f).roundToInt() else 0
        val drawH = preset.heightPx - stampH

        // Center crop ("object-fit: cover")
        val targetRatio = preset.widthPx.toFloat() / drawH.coerceAtLeast(1)
        val srcRatio = source.width.toFloat() / source.height.coerceAtLeast(1)
        val sw: Int
        val sh: Int
        val sx: Int
        val sy: Int
        if (srcRatio > targetRatio) {
            sh = source.height
            sw = (source.height * targetRatio).roundToInt().coerceIn(1, source.width)
            sx = (source.width - sw) / 2
            sy = 0
        } else {
            sw = source.width
            sh = (source.width / targetRatio).roundToInt().coerceIn(1, source.height)
            sx = 0
            sy = (source.height - sh) / 2
        }

        val srcRect = Rect(sx, sy, sx + sw, sy + sh)
        val dstRect = Rect(0, 0, preset.widthPx, drawH)
        canvas.drawBitmap(source, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

        if (hasStamp) {
            canvas.drawRect(0f, drawH.toFloat(), preset.widthPx.toFloat(), preset.heightPx.toFloat(), Paint().apply {
                color = Color.WHITE
            })
            val textSize = ((stampH / lines.size.toFloat()) * 0.56f).coerceIn(11f, 32f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                this.textSize = textSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            lines.forEachIndexed { idx, line ->
                val y = drawH + (stampH.toFloat() / (lines.size + 1)) * (idx + 1) + textSize * 0.34f
                canvas.drawText(line.uppercase(), preset.widthPx / 2f, y, paint)
            }
        }

        val (bytes, quality) = compressExactWithDpi(out, preset.maxKb, preset.dpi)
        PortalPresetResult(bytes, out, preset, quality)
    }

    /**
     * Extracts wet-ink signature or stamp from paper: removes light background to
     * transparent PNG or pure white JPEG, boosts ink contrast, auto-trims margins,
     * and optionally compresses to an exact KB ceiling with 300 DPI metadata.
     */
    suspend fun extractSignatureOrStamp(
        source: Bitmap,
        transparent: Boolean = true,
        threshold: Int = 185,
        keepInkColor: Boolean = true,
        targetKb: Int? = null
    ): SignatureResult = withContext(Dispatchers.Default) {
        val working = limitDim(source, 1400)
        val w = working.width
        val h = working.height
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0
        val thr = threshold.coerceIn(80, 240)

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                val c = pixels[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                if (luma >= thr) {
                    pixels[idx] = if (transparent) Color.TRANSPARENT else Color.WHITE
                } else {
                    val factor = (luma / thr).coerceIn(0f, 1f)
                    val nr: Int
                    val ng: Int
                    val nb: Int
                    if (keepInkColor) {
                        nr = (r * factor * 0.85f).roundToInt().coerceIn(0, 255)
                        ng = (g * factor * 0.85f).roundToInt().coerceIn(0, 255)
                        nb = (b * factor * 0.85f).roundToInt().coerceIn(0, 255)
                    } else {
                        val dark = (factor * 42f).roundToInt().coerceIn(0, 255)
                        nr = dark; ng = dark; nb = dark
                    }
                    val alpha = if (transparent) ((1f - factor) * 320f).roundToInt().coerceIn(0, 255) else 255
                    pixels[idx] = (alpha shl 24) or (nr shl 16) or (ng shl 8) or nb
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }

        val cleaned = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        val pad = 16
        val cropLeft = if (maxX > minX) max(0, minX - pad) else 0
        val cropTop = if (maxY > minY) max(0, minY - pad) else 0
        val cropW = if (maxX > minX) min(w - cropLeft, (maxX - minX) + pad * 2) else w
        val cropH = if (maxY > minY) min(h - cropTop, (maxY - minY) + pad * 2) else h
        val trimmed = Bitmap.createBitmap(cleaned, cropLeft, cropTop, cropW, cropH)
        if (cleaned !== trimmed) cleaned.recycle()

        if (!transparent && targetKb != null) {
            val (bytes, _) = compressExactWithDpi(trimmed, targetKb, 300)
            SignatureResult(trimmed, bytes, "image/jpeg", "jpg")
        } else {
            val out = ByteArrayOutputStream()
            if (transparent) {
                trimmed.compress(Bitmap.CompressFormat.PNG, 100, out)
                SignatureResult(trimmed, out.toByteArray(), "image/png", "png")
            } else {
                val raw = ImageEngine.encodeBitmap(trimmed, 92, CompressFormatOption.JPEG)
                SignatureResult(trimmed, injectJpegDpi(raw, 300), "image/jpeg", "jpg")
            }
        }
    }

    /**
     * Book Mode: splits a two-page landscape spread into Left and Right sequential pages,
     * trimming optional spine gutter shadow.
     */
    suspend fun splitBookSpread(source: Bitmap, gutterTrimRatio: Float = 0.015f): Pair<Bitmap, Bitmap> =
        withContext(Dispatchers.Default) {
            val halfW = source.width / 2
            val trim = (source.width * gutterTrimRatio.coerceIn(0f, 0.08f)).roundToInt()
            val pageW = (halfW - trim).coerceAtLeast(32)
            val left = Bitmap.createBitmap(source, 0, 0, pageW, source.height)
            val rightStart = (halfW + trim).coerceAtMost(source.width - 32)
            val rightW = (source.width - rightStart).coerceAtMost(pageW)
            val right = Bitmap.createBitmap(source, rightStart, 0, rightW, source.height)
            left to right
        }

    /**
     * Shadow & Laminated Glare Normalization: divides uneven overhead shadows using a
     * low-frequency illumination map and softens blown-out glare highlights.
     */
    suspend fun removeShadowAndGlare(
        source: Bitmap,
        strength: Float = 0.85f,
        glareClip: Int = 248
    ): Bitmap = withContext(Dispatchers.Default) {
        val working = limitDim(source, 1600)
        val w = working.width
        val h = working.height
        val small = Bitmap.createScaledBitmap(working, max(16, w / 32), max(16, h / 32), true)
        val illumBmp = Bitmap.createScaledBitmap(small, w, h, true)
        if (small !== illumBmp) small.recycle()

        val src = IntArray(w * h)
        val bg = IntArray(w * h)
        working.getPixels(src, 0, w, 0, 0, w, h)
        illumBmp.getPixels(bg, 0, w, 0, 0, w, h)
        illumBmp.recycle()

        val invStrength = 1f - strength
        for (i in src.indices) {
            val c = src[i]
            val b = bg[i]
            val r = normalizeChannel((c shr 16) and 0xFF, (b shr 16) and 0xFF, strength, invStrength, glareClip)
            val g = normalizeChannel((c shr 8) and 0xFF, (b shr 8) and 0xFF, strength, invStrength, glareClip)
            val bl = normalizeChannel(c and 0xFF, b and 0xFF, strength, invStrength, glareClip)
            src[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        Bitmap.createBitmap(src, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun normalizeChannel(px: Int, bg: Int, strength: Float, invStrength: Float, glareClip: Int): Int {
        val illum = max(40, bg)
        var norm = (px.toFloat() / illum) * 245f
        if (px > glareClip && illum > 220) {
            norm = min(norm, 245f)
        }
        return (px * invStrength + norm * strength).roundToInt().coerceIn(0, 255)
    }

    /**
     * Color-Preserving Ink Boost (Handwriting & Whiteboard Mode): cleans gray/yellow paper
     * backgrounds to crisp white while preserving colored highlighters and red/blue inks.
     */
    suspend fun colorPreservingInkBoost(
        source: Bitmap,
        whitePoint: Int = 175,
        saturationFloor: Float = 0.18f,
        inkBoost: Float = 1.22f
    ): Bitmap = withContext(Dispatchers.Default) {
        val working = limitDim(source, 1600)
        val w = working.width
        val h = working.height
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = if (mx == 0) 0f else (mx - mn).toFloat() / mx
            val luma = 0.299f * r + 0.587f * g + 0.114f * b

            pixels[i] = when {
                sat < saturationFloor && luma > whitePoint -> Color.WHITE
                sat >= saturationFloor -> {
                    val nr = (128f + (r - 128f) * inkBoost).roundToInt().coerceIn(0, 255)
                    val ng = (128f + (g - 128f) * inkBoost).roundToInt().coerceIn(0, 255)
                    val nb = (128f + (b - 128f) * inkBoost).roundToInt().coerceIn(0, 255)
                    (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
                else -> {
                    val dark = ((luma / whitePoint) * 140f).roundToInt().coerceIn(0, 255)
                    (0xFF shl 24) or (dark shl 16) or (dark shl 8) or dark
                }
            }
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Burns a diagonal tiled purpose watermark (e.g. "FOR SIM KYC ONLY - DEC 2026")
     * permanently into the image pixels.
     */
    suspend fun applyPurposeWatermark(
        source: Bitmap,
        text: String,
        opacity: Float = 0.22f,
        colorInt: Int = Color.parseColor("#111827"),
        angleDeg: Float = -32f
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val cleanText = text.trim().ifEmpty { "CONFIDENTIAL COPY" }
        val canvas = Canvas(out)
        val fontSize = (min(out.width, out.height) * 0.042f).coerceIn(22f, 56f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            alpha = (opacity.coerceIn(0.08f, 0.7f) * 255).roundToInt()
            this.textSize = fontSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val diag = hypot(out.width.toDouble(), out.height.toDouble()).toFloat()
        val spacingY = fontSize * 5.2f
        val spacingX = max(fontSize * 9f, paint.measureText(cleanText) * 1.45f)

        canvas.save()
        canvas.translate(out.width / 2f, out.height / 2f)
        canvas.rotate(angleDeg)
        var y = -diag
        while (y < diag) {
            var x = -diag
            while (x < diag) {
                canvas.drawText(cleanText, x, y, paint)
                x += spacingX
            }
            y += spacingY
        }
        canvas.restore()
        out
    }

    /**
     * Permanently paints solid black redaction boxes over sensitive regions.
     */
    suspend fun applyRedactionBoxes(source: Bitmap, boxes: List<RedactionBox>): Bitmap =
        withContext(Dispatchers.Default) {
            val out = source.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(out)
            val paint = Paint().apply { color = Color.BLACK }
            boxes.forEach { b ->
                val l = (b.x * out.width).coerceIn(0f, out.width.toFloat())
                val t = (b.y * out.height).coerceIn(0f, out.height.toFloat())
                val r = ((b.x + b.w) * out.width).coerceIn(l, out.width.toFloat())
                val bt = ((b.y + b.h) * out.height).coerceIn(t, out.height.toFloat())
                canvas.drawRect(l, t, r, bt, paint)
            }
            out
        }

    private fun limitDim(source: Bitmap, maxDim: Int): Bitmap {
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
}
