package com.example.engine

import android.graphics.Bitmap
import android.graphics.Rect
import com.example.data.AiExtractionRepository
import com.example.data.ExtractedDoc
import com.example.data.SlideData
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

data class OcrWord(
    val text: String,
    val box: Rect
)

data class OcrTableResult(
    val rows: List<List<String>>,
    val csvText: String,
    val fullText: String
)

/**
 * 100% offline, zero-API-key Latin OCR engine backed by bundled ML Kit Text Recognition.
 * Provides word bounding boxes for both Table-to-CSV clustering and real document extraction.
 */
object OfflineOcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognize(bitmap: Bitmap): Text = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }
    }

    suspend fun extractWords(bitmap: Bitmap): Pair<List<OcrWord>, String> {
        val result = recognize(bitmap)
        val words = mutableListOf<OcrWord>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                for (element in line.elements) {
                    val box = element.boundingBox
                    val txt = element.text.trim()
                    if (box != null && txt.isNotEmpty()) {
                        words.add(OcrWord(txt, box))
                    }
                }
            }
        }
        return words to result.text
    }

    /**
     * Clusters OCR word coordinates into spreadsheet rows (by vertical midpoint proximity)
     * and columns (by horizontal gap threshold), returning Excel-ready CSV text.
     */
    suspend fun extractTableToCsv(
        bitmap: Bitmap,
        rowTolerancePx: Int = 18,
        colGapPx: Int = 34
    ): OcrTableResult = withContext(Dispatchers.Default) {
        val (rawWords, fullText) = extractWords(bitmap)
        if (rawWords.isEmpty()) {
            return@withContext OcrTableResult(emptyList(), "", fullText)
        }
        val sorted = rawWords.sortedWith(compareBy({ it.box.top }, { it.box.left }))

        data class RowBucket(val midY: Int, val items: MutableList<OcrWord>)
        val buckets = mutableListOf<RowBucket>()
        val scaleTol = (bitmap.height * 0.015f).toInt().coerceAtLeast(rowTolerancePx)
        val scaleGap = (bitmap.width * 0.032f).toInt().coerceAtLeast(colGapPx)

        for (w in sorted) {
            val midY = (w.box.top + w.box.bottom) / 2
            val match = buckets.find { abs(it.midY - midY) <= scaleTol }
            if (match != null) {
                match.items.add(w)
            } else {
                buckets.add(RowBucket(midY, mutableListOf(w)))
            }
        }

        val rows = buckets.sortedBy { it.midY }.map { bucket ->
            val items = bucket.items.sortedBy { it.box.left }
            val cells = mutableListOf<String>()
            val current = StringBuilder()
            var prevRight: Int? = null
            for (w in items) {
                if (prevRight != null && (w.box.left - prevRight) > scaleGap) {
                    cells.add(current.toString().trim())
                    current.clear()
                    current.append(w.text)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(w.text)
                }
                prevRight = w.box.right
            }
            if (current.isNotEmpty()) cells.add(current.toString().trim())
            cells
        }

        val csv = rows.joinToString("\r\n") { row ->
            row.joinToString(",") { cell -> "\"${cell.replace("\"", "\"\"")}\"" }
        }
        OcrTableResult(rows, csv, fullText)
    }
}

/**
 * On-device ML Kit implementation of [AiExtractionRepository].
 * Runs 100% locally with no API key, no cloud uploads, and no Firebase required.
 */
class OfflineOcrExtractionRepository : AiExtractionRepository {
    override val isLiveAiEnabled: Boolean = true
    override val statusNotice: String =
        "Running 100% offline on-device OCR (ML Kit Text Recognition) — no uploads, no API key required."

    override suspend fun extractDocument(bitmap: Bitmap, hintTitle: String): ExtractedDoc {
        val tableResult = OfflineOcrEngine.extractTableToCsv(bitmap)
        val rawText = tableResult.fullText.trim()
        val lines = rawText.split(Regex("\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val detectedTitle = lines.firstOrNull()?.take(60) ?: hintTitle.ifBlank { "Scanned Document" }
        val paragraphs = if (lines.isNotEmpty()) lines else listOf("No readable text detected in this image.")

        val rows = if (tableResult.rows.size >= 2) {
            tableResult.rows
        } else {
            listOf(listOf("Line", "Recognized Text")) +
                paragraphs.mapIndexed { idx, p -> listOf("${idx + 1}", p) }
        }

        val chunkedBullets = paragraphs.chunked(4).take(4)
        val slides = chunkedBullets.mapIndexed { idx, chunk ->
            SlideData(
                heading = if (idx == 0) "Key Highlights" else "Section ${idx + 1}",
                bullets = chunk.map { it.take(120) }
            )
        }.ifEmpty {
            listOf(SlideData("Summary", listOf("No text detected in scan.")))
        }

        return ExtractedDoc(
            title = detectedTitle,
            paragraphs = paragraphs,
            tableRows = rows,
            slides = slides,
            isSamplePreview = false
        )
    }
}
