package com.example.pdfeditor

import android.graphics.Bitmap
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfBoxOperations {
    /** Tools -> Extract PDF Content -> Extract Text */
    suspend fun extractText(
        pdfFile: File,
        startPage1Based: Int? = null,
        endPage1Based: Int? = null
    ): String = withContext(Dispatchers.IO) {
        PDDocument.load(pdfFile).use { doc ->
            val stripper = PDFTextStripper().apply {
                if (startPage1Based != null) startPage = startPage1Based.coerceIn(1, doc.numberOfPages)
                if (endPage1Based != null) endPage = endPage1Based.coerceIn(1, doc.numberOfPages)
            }
            stripper.getText(doc).trim()
        }
    }

    /** Tools -> Extract PDF Content -> Extract Image */
    suspend fun extractImages(pdfFile: File, outputDir: File): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val saved = mutableListOf<File>()
        PDDocument.load(pdfFile).use { doc ->
            doc.pages.forEachIndexed { pageIndex, page ->
                val resources = page.resources ?: return@forEachIndexed
                var imgIndex = 1
                resources.xObjectNames.forEach { name: COSName ->
                    val xObj = resources.getXObject(name)
                    if (xObj is PDImageXObject) {
                        val outFile = File(outputDir, "page_${pageIndex + 1}_img_${imgIndex++}.png")
                        FileOutputStream(outFile).use { out ->
                            xObj.image.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        saved.add(outFile)
                    }
                }
            }
        }
        saved
    }

    /** Tools -> Extract PDF Content -> Extract Pages (lossless vector copy) */
    suspend fun extractPages(
        pdfFile: File,
        selected1BasedPages: List<Int>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(pdfFile).use { src ->
            PDDocument().use { dst ->
                selected1BasedPages
                    .distinct()
                    .filter { it in 1..src.numberOfPages }
                    .forEach { pageNum ->
                        dst.importPage(src.getPage(pageNum - 1))
                    }
                dst.save(outputFile)
            }
        }
        outputFile
    }

    /** Parses strings like "1, 3-5, 8" into sorted 1-based page numbers. */
    fun parsePageSelection(input: String, maxPages: Int): List<Int> {
        val result = sortedSetOf<Int>()
        input.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
            if (token.contains("-")) {
                val parts = token.split("-")
                val start = parts.getOrNull(0)?.trim()?.toIntOrNull()
                val end = parts.getOrNull(1)?.trim()?.toIntOrNull()
                if (start != null && end != null && start <= end) {
                    for (p in start..end) if (p in 1..maxPages) result.add(p)
                }
            } else {
                token.toIntOrNull()?.let { if (it in 1..maxPages) result.add(it) }
            }
        }
        return result.toList()
    }
}
