package com.example.pdfeditor

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

class PdfEngine(pdfFile: File) : Closeable {
    private val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)
    private val mutex = Mutex()
    val pageCount: Int get() = renderer.pageCount

    suspend fun getPageSize(pageIndex: Int): Pair<Int, Int> = mutex.withLock {
        withContext(Dispatchers.IO) {
            renderer.openPage(pageIndex).use { page -> page.width to page.height }
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int = 1240,
        rotationDegrees: Int = 0
    ): Bitmap = mutex.withLock {
        withContext(Dispatchers.IO) {
            renderer.openPage(pageIndex).use { page ->
                val scale = targetWidthPx.toFloat() / page.width.coerceAtLeast(1)
                val heightPx = (page.height * scale).roundToInt().coerceAtLeast(1)
                val raw = Bitmap.createBitmap(targetWidthPx, heightPx, Bitmap.Config.ARGB_8888)
                raw.eraseColor(Color.WHITE)
                page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                if (rotationDegrees % 360 == 0) {
                    raw
                } else {
                    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                    raw.recycle()
                    rotated
                }
            }
        }
    }

    /** Flattens PDF pages + all user signatures/annotations into a new PDF file. */
    suspend fun exportFlattenedPdf(
        outputFile: File,
        overlays: List<PageOverlay>,
        rotations: Map<Int, Int>,
        dpiScale: Float = 2f
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            for (i in 0 until pageCount) {
                val (ptW, ptH) = getPageSize(i)
                val rot = rotations[i] ?: 0
                val isRotated = (rot % 180) != 0
                val outW = if (isRotated) ptH else ptW
                val outH = if (isRotated) ptW else ptH
                val bmp = renderPage(i, (ptW * dpiScale).roundToInt(), rot)
                val pageInfo = PdfDocument.PageInfo.Builder(outW, outH, i + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawBitmap(bmp, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
                drawOverlaysOnCanvas(canvas, outW.toFloat(), outH.toFloat(), overlays.filter { it.pageIndex == i })
                doc.finishPage(page)
            }
            FileOutputStream(outputFile).use { doc.writeTo(it) }
            outputFile
        } finally {
            doc.close()
        }
    }

    /** Tools -> Export PDF As -> Export as Long Image */
    suspend fun exportAsLongImage(
        context: Context,
        overlays: List<PageOverlay>,
        rotations: Map<Int, Int>,
        baseName: String,
        targetWidthPx: Int = 1080,
        maxTotalHeightPx: Int = 16_000
    ): Uri? = withContext(Dispatchers.IO) {
        val sizes = (0 until pageCount).map { i ->
            val (w, h) = getPageSize(i)
            val rot = rotations[i] ?: 0
            if (rot % 180 != 0) h to w else w to h
        }
        val rawHeights = sizes.map { (w, h) -> (targetWidthPx.toFloat() / w * h).roundToInt() }
        val dividerPx = 8
        val rawTotalHeight = rawHeights.sum() + dividerPx * (pageCount - 1).coerceAtLeast(0)
        val fitScale = min(1f, maxTotalHeightPx.toFloat() / rawTotalHeight.coerceAtLeast(1))
        val finalWidth = (targetWidthPx * fitScale).roundToInt().coerceAtLeast(1)
        val finalHeights = rawHeights.map { (it * fitScale).roundToInt().coerceAtLeast(1) }
        val finalDivider = (dividerPx * fitScale).roundToInt()
        val finalTotalHeight = finalHeights.sum() + finalDivider * (pageCount - 1).coerceAtLeast(0)
        val stitched = Bitmap.createBitmap(finalWidth, finalTotalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(stitched)
        canvas.drawColor(Color.LTGRAY)
        var currentY = 0f
        for (i in 0 until pageCount) {
            val pageBmp = renderPage(i, finalWidth, rotations[i] ?: 0)
            val h = finalHeights[i].toFloat()
            canvas.drawBitmap(pageBmp, null, RectF(0f, currentY, finalWidth.toFloat(), currentY + h), Paint(Paint.FILTER_BITMAP_FLAG))
            pageBmp.recycle()
            canvas.save()
            canvas.translate(0f, currentY)
            drawOverlaysOnCanvas(canvas, finalWidth.toFloat(), h, overlays.filter { it.pageIndex == i })
            canvas.restore()
            currentY += h + finalDivider
        }
        val uri = saveBitmapToGallery(context, stitched, "${baseName}_long.png", "image/png", Bitmap.CompressFormat.PNG)
        stitched.recycle()
        uri
    }

    /** Tools -> Export PDF As -> Images by Page */
    suspend fun exportImagesByPage(
        context: Context,
        overlays: List<PageOverlay>,
        rotations: Map<Int, Int>,
        baseName: String,
        targetWidthPx: Int = 1440
    ): List<Uri> = withContext(Dispatchers.IO) {
        val uris = mutableListOf<Uri>()
        for (i in 0 until pageCount) {
            val bmp = renderPage(i, targetWidthPx, rotations[i] ?: 0)
            val canvas = Canvas(bmp)
            drawOverlaysOnCanvas(canvas, bmp.width.toFloat(), bmp.height.toFloat(), overlays.filter { it.pageIndex == i })
            saveBitmapToGallery(
                context, bmp, "${baseName}_page_${i + 1}.jpg", "image/jpeg", Bitmap.CompressFormat.JPEG
            )?.let { uris.add(it) }
            bmp.recycle()
        }
        uris
    }

    /** Tools -> Export PDF As -> Scanned PDF (grayscale + crisp contrast filter) */
    suspend fun exportAsScannedPdf(
        outputFile: File,
        overlays: List<PageOverlay>,
        rotations: Map<Int, Int>,
        grayscale: Boolean = true,
        contrast: Float = 1.25f
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val scanMatrix = ColorMatrix().apply {
            if (grayscale) setSaturation(0f)
            val translate = (-0.5f * contrast + 0.5f) * 255f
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
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(scanMatrix)
        }
        try {
            for (i in 0 until pageCount) {
                val (ptW, ptH) = getPageSize(i)
                val rot = rotations[i] ?: 0
                val outW = if (rot % 180 != 0) ptH else ptW
                val outH = if (rot % 180 != 0) ptW else ptH
                val bmp = renderPage(i, (ptW * 2f).roundToInt(), rot)
                // Flatten overlays first so signatures also receive the scanned document look.
                val drawCanvas = Canvas(bmp)
                drawOverlaysOnCanvas(drawCanvas, bmp.width.toFloat(), bmp.height.toFloat(), overlays.filter { it.pageIndex == i })
                val page = doc.startPage(PdfDocument.PageInfo.Builder(outW, outH, i + 1).create())
                page.canvas.drawBitmap(bmp, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
                bmp.recycle()
                doc.finishPage(page)
            }
            FileOutputStream(outputFile).use { doc.writeTo(it) }
            outputFile
        } finally {
            doc.close()
        }
    }

    private fun drawOverlaysOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        pageOverlays: List<PageOverlay>
    ) {
        pageOverlays.forEach { overlay ->
            when (overlay) {
                is PageOverlay.ImageOverlay -> {
                    val left = overlay.xFraction * width
                    val top = overlay.yFraction * height
                    val w = overlay.widthFraction * width
                    val h = w / overlay.aspectRatio.coerceAtLeast(0.05f)
                    canvas.drawBitmap(overlay.bitmap, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                is PageOverlay.TextOverlay -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = overlay.colorArgb
                        textSize = (overlay.textSizeSp / 360f) * width
                    }
                    val startX = overlay.xFraction * width
                    var y = overlay.yFraction * height + paint.textSize
                    overlay.text.lines().forEach { line ->
                        canvas.drawText(line, startX, y, paint)
                        y += paint.fontSpacing
                    }
                }
                is PageOverlay.StrokeOverlay -> {
                    if (overlay.points.size < 2) return@forEach
                    val path = Path().apply {
                        moveTo(overlay.points.first().first * width, overlay.points.first().second * height)
                        overlay.points.drop(1).forEach { (px, py) -> lineTo(px * width, py * height) }
                    }
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = if (overlay.isHighlight) Paint.Cap.SQUARE else Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = overlay.widthFraction * width
                        color = overlay.colorArgb
                        if (overlay.isHighlight) alpha = 95
                    }
                    canvas.drawPath(path, paint)
                }
                is PageOverlay.CommentOverlay -> {
                    val cx = overlay.xFraction * width
                    val cy = overlay.yFraction * height
                    val r = width * 0.025f
                    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 214, 0) }
                    canvas.drawCircle(cx, cy, r, bg)
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        color = Color.rgb(160, 110, 0)
                        strokeWidth = r * 0.12f
                    }
                    canvas.drawCircle(cx, cy, r, border)
                }
            }
        }
    }

    private fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        mimeType: String,
        format: Bitmap.CompressFormat
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MyPdfApp")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val uri = context.contentResolver.insert(collection, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(format, 92, out)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        }
        return uri
    }

    override fun close() {
        renderer.close()
        pfd.close()
    }
}
