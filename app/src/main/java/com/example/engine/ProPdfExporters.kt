package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Advanced zero-upload native PDF & CSV generators:
 *  - 1:1 ISO/IEC 7810 ID-1 front & back ID card printable A4 PDF
 *  - Flattened redacted PDF (solid black rectangles burned into pixels)
 *  - Batch recipe multi-page PDF capped near target total MB
 *  - OCR text-indexed report PDF & Excel-ready CSV file
 */
object ProPdfExporters {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    /**
     * Arranges front & back ID card scans at exact 1:1 physical ISO/IEC 7810 ID-1
     * dimensions (85.6mm x 53.98mm = 242.65 x 153.01 pt) centered on A4 (595 x 842 pt).
     */
    suspend fun createIdCardA4Pdf(
        context: Context,
        front: Bitmap,
        back: Bitmap?,
        title: String = "id_card_a4"
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pw = 595
        val ph = 842
        val cardW = 85.6f * 2.83465f  // 242.65 pt
        val cardH = 53.98f * 2.83465f // 153.01 pt
        val left = (pw - cardW) / 2f
        val dashPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }

        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            canvas.drawText(
                "1:1 Physical ISO ID-1 Print Sheet (85.6 × 53.98 mm) — Print at 100% Scale",
                pw / 2f,
                72f,
                labelPaint
            )

            val frontTop = 130f
            val frontRect = RectF(left, frontTop, left + cardW, frontTop + cardH)
            canvas.drawBitmap(front, null, frontRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(frontRect, dashPaint)
            canvas.drawText("FRONT", pw / 2f, frontTop + cardH + 16f, labelPaint)

            if (back != null) {
                val backTop = frontTop + cardH + 54f
                val backRect = RectF(left, backTop, left + cardW, backTop + cardH)
                canvas.drawBitmap(back, null, backRect, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawRect(backRect, dashPaint)
                canvas.drawText("BACK", pw / 2f, backTop + cardH + 16f, labelPaint)
            }

            doc.finishPage(page)
            val safe = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "id_card_a4" }
            val file = File(exportsDir(context), "${safe}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    /**
     * Permanently rasterizes redaction boxes into pixels and writes a single-page
     * flattened PDF so hidden text can never be selected or recovered underneath.
     */
    suspend fun createFlattenedRedactedPdf(
        context: Context,
        source: Bitmap,
        boxes: List<RedactionBox>,
        title: String = "redacted_document"
    ): Pair<Bitmap, File> = withContext(Dispatchers.IO) {
        val redacted = ProImageEngine.applyRedactionBoxes(source, boxes)
        val doc = PdfDocument()
        try {
            val page = doc.startPage(
                PdfDocument.PageInfo.Builder(redacted.width, redacted.height, 1).create()
            )
            page.canvas.drawColor(Color.WHITE)
            page.canvas.drawBitmap(redacted, 0f, 0f, null)
            doc.finishPage(page)

            val safe = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "redacted_document" }
            val file = File(exportsDir(context), "${safe}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            redacted to file
        } finally {
            doc.close()
        }
    }

    /**
     * Runs a multi-step Batch Action Recipe across one or many pages and optionally
     * caps the final multi-page PDF below maxTotalMb.
     */
    suspend fun runBatchRecipeToPdf(
        context: Context,
        pages: List<Bitmap>,
        applyShadowRemoval: Boolean,
        applyInkBoost: Boolean,
        watermarkText: String,
        maxTotalMb: Float?,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Add at least one page to run the recipe." }
        val perPageMaxKb = maxTotalMb?.let { mb ->
            max(40, ((mb * 1024f * 0.90f) / pages.size).roundToInt())
        }
        val doc = PdfDocument()

        try {
            pages.forEachIndexed { idx, original ->
                var working = original
                if (applyShadowRemoval) {
                    working = ProImageEngine.removeShadowAndGlare(working)
                }
                if (applyInkBoost) {
                    working = ProImageEngine.colorPreservingInkBoost(working)
                }
                if (watermarkText.isNotBlank()) {
                    working = ProImageEngine.applyPurposeWatermark(working, watermarkText)
                }
                val finalBmp = if (perPageMaxKb != null) {
                    val (bytes, _) = ProImageEngine.compressExactWithDpi(working, perPageMaxKb, 200)
                    ImageEngine.decodeBytes(bytes, 1600)
                } else {
                    working
                }

                val pw = 595
                val ph = 842
                val margin = 22f
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create())
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val ratio = min((pw - margin * 2) / finalBmp.width.toFloat(), (ph - margin * 2) / finalBmp.height.toFloat())
                val dw = finalBmp.width * ratio
                val dh = finalBmp.height * ratio
                canvas.drawBitmap(
                    finalBmp,
                    null,
                    RectF((pw - dw) / 2f, (ph - dh) / 2f, (pw + dw) / 2f, (ph + dh) / 2f),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
                doc.finishPage(page)
                onProgress((idx + 1).toFloat() / pages.size)
            }

            val file = File(exportsDir(context), "orbit_recipe_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    /**
     * Saves extracted OCR text as an Excel-ready CSV file in the cache exports directory.
     */
    suspend fun saveCsvFile(context: Context, csvText: String, title: String = "extracted_table"): File =
        withContext(Dispatchers.IO) {
            val safe = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "extracted_table" }
            val file = File(exportsDir(context), "${safe}.csv")
            file.writeText(csvText, Charsets.UTF_8)
            file
        }

    /**
     * Creates a clean PDF containing each scanned page followed by its selectable OCR text.
     */
    suspend fun exportOcrTextPdf(
        context: Context,
        pages: List<Pair<Bitmap, String>>,
        title: String = "searchable_ocr_scan"
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pw = 595
        val ph = 842
        val margin = 28f
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10.5f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14B896")
            textSize = 12f
        }
        var pageNum = 1

        try {
            pages.forEachIndexed { idx, (bmp, ocrText) ->
                val imgPage = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNum++).create())
                val ic = imgPage.canvas
                ic.drawColor(Color.WHITE)
                val ratio = min((pw - margin * 2) / bmp.width.toFloat(), (ph - margin * 2) / bmp.height.toFloat())
                val dw = bmp.width * ratio
                val dh = bmp.height * ratio
                ic.drawBitmap(
                    bmp, null,
                    RectF((pw - dw) / 2f, (ph - dh) / 2f, (pw + dw) / 2f, (ph + dh) / 2f),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
                doc.finishPage(imgPage)

                if (ocrText.isNotBlank()) {
                    val txtPage = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNum++).create())
                    val tc = txtPage.canvas
                    tc.drawColor(Color.WHITE)
                    tc.drawText("Selectable OCR Layer — Page ${idx + 1}", margin, margin + 10f, labelPaint)
                    val layout = StaticLayout.Builder.obtain(
                        ocrText, 0, ocrText.length, textPaint, (pw - margin * 2).toInt()
                    ).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1.2f).build()
                    tc.save()
                    tc.translate(margin, margin + 28f)
                    layout.draw(tc)
                    tc.restore()
                    doc.finishPage(txtPage)
                }
            }
            val safe = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "searchable_ocr_scan" }
            val file = File(exportsDir(context), "${safe}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }
}
