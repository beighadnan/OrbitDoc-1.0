package com.example.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.CompressFormatOption
import com.example.data.ExtractedDoc
import com.example.data.PdfPageSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Zero-dependency native Android exporters for:
 *  - Multi-page Image PDF (android.graphics.pdf.PdfDocument)
 *  - Structured Document PDF (title + embedded scan + text + table)
 *  - Widescreen 16:9 Presentation PDF
 *  - Valid OOXML Word (.docx)
 *  - Valid OOXML Excel (.xlsx)
 *  - Valid OOXML PowerPoint (.pptx)
 */
object DocumentExporters {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun sanitizeFileName(name: String, fallback: String): String {
        val cleaned = name.trim().replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim('_', ' ')
        return (if (cleaned.isEmpty()) fallback else cleaned).take(64)
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String = "Share Export") {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun exportPagesToPdf(
        context: Context,
        pages: List<Bitmap>,
        title: String,
        pageSize: PdfPageSize = PdfPageSize.A4,
        landscape: Boolean = false
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Add at least one page to create a PDF." }
        val doc = PdfDocument()
        val pw = if (landscape) pageSize.heightPt else pageSize.widthPt
        val ph = if (landscape) pageSize.widthPt else pageSize.heightPt
        val margin = 28f

        try {
            pages.forEachIndexed { idx, bmp ->
                val pageInfo = PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val availW = pw - margin * 2
                val availH = ph - margin * 2
                val ratio = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                val drawW = bmp.width * ratio
                val drawH = bmp.height * ratio
                val left = (pw - drawW) / 2f
                val top = (ph - drawH) / 2f
                canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))

                doc.finishPage(page)
            }
            val file = File(exportsDir(context), "${sanitizeFileName(title, "orbitscan_doc")}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    suspend fun exportReportToPdf(
        context: Context,
        extracted: ExtractedDoc,
        scanImage: Bitmap?,
        title: String
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pw = 595
        val ph = 842
        val margin = 36f
        val contentW = (pw - margin * 2).toInt()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        var y = margin

        fun newPage() {
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = margin
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0E2837")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 11f
        }
        val headerBarPaint = Paint().apply { color = Color.parseColor("#14B896") }
        val cellBgPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
        val strokePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        try {
            // Teal top accent bar
            canvas.drawRect(margin, y, pw - margin, y + 4f, headerBarPaint)
            y += 16f
            y = drawWrappedText(canvas, extracted.title.ifBlank { title }, titlePaint, margin, y, contentW) + 12f

            if (scanImage != null) {
                val maxImgH = 240f
                val ratio = min(contentW / scanImage.width.toFloat(), maxImgH / scanImage.height.toFloat())
                val iw = scanImage.width * ratio
                val ih = scanImage.height * ratio
                val ix = margin + (contentW - iw) / 2f
                canvas.drawBitmap(scanImage, null, RectF(ix, y, ix + iw, y + ih), Paint(Paint.FILTER_BITMAP_FLAG))
                y += ih + 16f
            }

            extracted.paragraphs.forEach { para ->
                val h = measureWrappedHeight(para, bodyPaint, contentW)
                if (y + h > ph - margin) newPage()
                y = drawWrappedText(canvas, para, bodyPaint, margin, y, contentW) + 10f
            }

            if (extracted.tableRows.isNotEmpty()) {
                y += 8f
                val colCount = extracted.tableRows.maxOf { it.size }.coerceAtLeast(1)
                val colW = (pw - margin * 2) / colCount
                val rowH = 24f
                extracted.tableRows.forEachIndexed { rIdx, row ->
                    if (y + rowH > ph - margin) newPage()
                    val isHeader = rIdx == 0
                    val bg = if (isHeader) Paint().apply { color = Color.parseColor("#0E2837") } else if (rIdx % 2 == 0) cellBgPaint else null
                    if (bg != null) {
                        canvas.drawRect(margin, y, pw - margin, y + rowH, bg)
                    }
                    canvas.drawRect(margin, y, pw - margin, y + rowH, strokePaint)
                    val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (isHeader) Color.WHITE else Color.parseColor("#1E293B")
                        textSize = 9.5f
                        typeface = if (isHeader) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    }
                    for (c in 0 until colCount) {
                        val txt = row.getOrNull(c).orEmpty().take(28)
                        canvas.drawText(txt, margin + c * colW + 6f, y + 15.5f, cellPaint)
                    }
                    y += rowH
                }
            }

            doc.finishPage(page)
            val file = File(exportsDir(context), "${sanitizeFileName(title, "orbitscan_report")}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    suspend fun exportSlidesToPdf(
        context: Context,
        extracted: ExtractedDoc,
        coverImage: Bitmap?,
        title: String
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pw = 720
        val ph = 405 // 16:9 widescreen
        val tealPaint = Paint().apply { color = Color.parseColor("#14B896") }
        val navyPaint = Paint().apply { color = Color.parseColor("#0E2837") }

        try {
            // Cover slide
            val coverPage = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, 1).create())
            val cc = coverPage.canvas
            cc.drawRect(0f, 0f, pw.toFloat(), ph.toFloat(), navyPaint)
            cc.drawRect(0f, 0f, pw.toFloat(), 8f, tealPaint)

            val coverTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawWrappedText(cc, extracted.title.ifBlank { title }, coverTitlePaint, 40f, 44f, if (coverImage != null) 340 else 640)

            if (coverImage != null) {
                val maxW = 280f
                val maxH = 300f
                val r = min(maxW / coverImage.width.toFloat(), maxH / coverImage.height.toFloat())
                val dw = coverImage.width * r
                val dh = coverImage.height * r
                val left = pw - 40f - dw
                val top = (ph - dh) / 2f
                cc.drawBitmap(coverImage, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            doc.finishPage(coverPage)

            // Content slides
            val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0E2837")
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bulletPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 15f
            }

            extracted.slides.forEachIndexed { idx, slide ->
                val p = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, idx + 2).create())
                val c = p.canvas
                c.drawColor(Color.WHITE)
                c.drawRect(0f, 0f, 10f, ph.toFloat(), tealPaint)
                var sy = drawWrappedText(c, slide.heading, headingPaint, 44f, 40f, pw - 88) + 24f
                slide.bullets.forEach { b ->
                    sy = drawWrappedText(c, "•  $b", bulletPaint, 52f, sy, pw - 104) + 14f
                }
                doc.finishPage(p)
            }

            val file = File(exportsDir(context), "${sanitizeFileName(title, "orbitscan_slides")}_slides.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    /**
     * Generates a valid Office Open XML Word document (.docx).
     */
    suspend fun exportToDocx(
        context: Context,
        extracted: ExtractedDoc,
        scanImage: Bitmap?,
        title: String
    ): File = withContext(Dispatchers.IO) {
        val file = File(exportsDir(context), "${sanitizeFileName(title, "orbitscan_doc")}.docx")
        val imgBytes = scanImage?.let { ImageEngine.encodeBitmap(it, 88, CompressFormatOption.JPEG) }
        val imgEmuW = if (scanImage != null) (min(520, scanImage.width) * 9525L) else 0L
        val imgEmuH = if (scanImage != null) (((min(520, scanImage.width).toFloat() / scanImage.width) * scanImage.height).roundToInt() * 9525L) else 0L

        val bodyXml = buildString {
            append(docxParagraph(extracted.title.ifBlank { title }, bold = true, sizeHalfPt = 36, color = "0E2837"))
            if (imgBytes != null) {
                append(
                    """
                    <w:p><w:r><w:drawing>
                      <wp:inline distT="0" distB="0" distL="0" distR="0">
                        <wp:extent cx="$imgEmuW" cy="$imgEmuH"/>
                        <wp:docPr id="1" name="Scan"/>
                        <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                          <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                            <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                              <pic:nvPicPr><pic:cNvPr id="0" name="image1.jpg"/><pic:cNvPicPr/></pic:nvPicPr>
                              <pic:blipFill>
                                <a:blip r:embed="rIdImg1"/>
                                <a:stretch><a:fillRect/></a:stretch>
                              </pic:blipFill>
                              <pic:spPr>
                                <a:xfrm><a:off x="0" y="0"/><a:ext cx="$imgEmuW" cy="$imgEmuH"/></a:xfrm>
                                <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                              </pic:spPr>
                            </pic:pic>
                          </a:graphicData>
                        </a:graphic>
                      </wp:inline>
                    </w:drawing></w:r></w:p>
                    """.trimIndent()
                )
            }
            extracted.paragraphs.forEach { p ->
                append(docxParagraph(p, bold = false, sizeHalfPt = 22, color = "1E293B"))
            }
            if (extracted.tableRows.isNotEmpty()) {
                append("<w:tbl><w:tblPr><w:tblW w:w=\"9000\" w:type=\"dxa\"/><w:tblBorders>")
                listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { edge ->
                    append("<w:$edge w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
                }
                append("</w:tblBorders></w:tblPr>")
                extracted.tableRows.forEachIndexed { rIdx, row ->
                    append("<w:tr>")
                    row.forEach { cell ->
                        append("<w:tc><w:p><w:r>")
                        if (rIdx == 0) append("<w:rPr><w:b/></w:rPr>")
                        append("<w:t xml:space=\"preserve\">${xmlEscape(cell)}</w:t></w:r></w:p></w:tc>")
                    }
                    append("</w:tr>")
                }
                append("</w:tbl>")
            }
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val docRels = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            if (imgBytes != null) {
                append("""<Relationship Id="rIdImg1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.jpg"/>""")
            }
            append("""</Relationships>""")
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
  xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">
  <w:body>$bodyXml<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr></w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zipText(zip, "[Content_Types].xml", contentTypes)
            zipText(zip, "_rels/.rels", rootRels)
            zipText(zip, "word/_rels/document.xml.rels", docRels)
            zipText(zip, "word/document.xml", documentXml)
            if (imgBytes != null) {
                zip.putNextEntry(ZipEntry("word/media/image1.jpg"))
                zip.write(imgBytes)
                zip.closeEntry()
            }
        }
        file
    }

    /**
     * Generates a valid Office Open XML Excel workbook (.xlsx) using inline strings.
     */
    suspend fun exportToXlsx(
        context: Context,
        extracted: ExtractedDoc,
        title: String
    ): File = withContext(Dispatchers.IO) {
        val file = File(exportsDir(context), "${sanitizeFileName(title, "orbitscan_sheet")}.xlsx")
        val rows = extracted.tableRows.ifEmpty {
            listOf(listOf("Content")) + extracted.paragraphs.map { listOf(it) }
        }

        val sheetRowsXml = buildString {
            rows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                append("<row r=\"$rowNum\">")
                row.forEachIndexed { cIdx, cell ->
                    val colRef = excelColumnName(cIdx) + rowNum
                    append("<c r=\"$colRef\" t=\"inlineStr\"><is><t>${xmlEscape(cell)}</t></is></c>")
                }
                append("</row>")
            }
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Extracted Data" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$sheetRowsXml</sheetData>
</worksheet>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zipText(zip, "[Content_Types].xml", contentTypes)
            zipText(zip, "_rels/.rels", rootRels)
            zipText(zip, "xl/_rels/workbook.xml.rels", workbookRels)
            zipText(zip, "xl/workbook.xml", workbookXml)
            zipText(zip, "xl/worksheets/sheet1.xml", sheetXml)
        }
        file
    }

    /**
     * Generates a valid Office Open XML 16:9 PowerPoint presentation (.pptx).
     */
    suspend fun exportToPptx(
        context: Context,
        extracted: ExtractedDoc,
        title: String
    ): File = withContext(Dispatchers.IO) {
        val file = File(exportsDir(context), "${sanitizeFileName(title, "orbitscan_deck")}.pptx")
        val allSlides = listOf(
            extracted.title.ifBlank { title } to extracted.paragraphs.take(2)
        ) + extracted.slides.map { it.heading to it.bullets }

        val contentTypes = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
            append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
            append("""<Default Extension="xml" ContentType="application/xml"/>""")
            append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
            append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
            append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
            append("""<Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
            allSlides.indices.forEach { i ->
                append("""<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
            }
            append("""</Types>""")
        }

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""

        val presRels = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            append("""<Relationship Id="rIdMaster" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
            append("""<Relationship Id="rIdTheme" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""")
            allSlides.indices.forEach { i ->
                append("""<Relationship Id="rIdS${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>""")
            }
            append("""</Relationships>""")
        }

        val sldIdLst = allSlides.indices.joinToString("") { i ->
            """<p:sldId id="${256 + i}" r:id="rIdS${i + 1}"/>"""
        }

        val presXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rIdMaster"/></p:sldMasterIdLst>
  <p:sldIdLst>$sldIdLst</p:sldIdLst>
  <p:sldSz cx="9144000" cy="5143500"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""

        val masterXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:bg><p:bgRef idx="1001"><a:schemeClr val="bg1"/></p:bgRef></p:bg><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rIdLayout1"/></p:sldLayoutIdLst>
</p:sldMaster>"""

        val masterRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdLayout1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rIdTheme1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>"""

        val layoutXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
  <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
</p:sldLayout>"""

        val layoutRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""

        val themeXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="OrbitScan">
  <a:themeElements>
    <a:clrScheme name="Orbit">
      <a:dk1><a:srgbClr val="0E2837"/></a:dk1><a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
      <a:dk2><a:srgbClr val="1E293B"/></a:dk2><a:lt2><a:srgbClr val="F1F5F9"/></a:lt2>
      <a:accent1><a:srgbClr val="14B896"/></a:accent1><a:accent2><a:srgbClr val="2563EB"/></a:accent2>
      <a:accent3><a:srgbClr val="E05A47"/></a:accent3><a:accent4><a:srgbClr val="16A34A"/></a:accent4>
      <a:accent5><a:srgbClr val="D49B2A"/></a:accent5><a:accent6><a:srgbClr val="64748B"/></a:accent6>
      <a:hlink><a:srgbClr val="14B896"/></a:hlink><a:folHlink><a:srgbClr val="0E8F75"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="Orbit"><a:majorFont><a:latin typeface="Calibri"/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/></a:minorFont></a:fontScheme>
    <a:fmtScheme name="Orbit"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="lt1"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>
  </a:themeElements>
</a:theme>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zipText(zip, "[Content_Types].xml", contentTypes)
            zipText(zip, "_rels/.rels", rootRels)
            zipText(zip, "ppt/_rels/presentation.xml.rels", presRels)
            zipText(zip, "ppt/presentation.xml", presXml)
            zipText(zip, "ppt/slideMasters/slideMaster1.xml", masterXml)
            zipText(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels", masterRels)
            zipText(zip, "ppt/slideLayouts/slideLayout1.xml", layoutXml)
            zipText(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", layoutRels)
            zipText(zip, "ppt/theme/theme1.xml", themeXml)

            allSlides.forEachIndexed { idx, (heading, bullets) ->
                val isCover = idx == 0
                val bulletXml = bullets.joinToString("") { b ->
                    """<a:p><a:r><a:rPr lang="en-US" sz="1800"><a:solidFill><a:srgbClr val="${if (isCover) "CBD5E1" else "334155"}"/></a:solidFill></a:rPr><a:t>• ${xmlEscape(b)}</a:t></a:r></a:p>"""
                }
                val bgColor = if (isCover) "0E2837" else "FFFFFF"
                val titleColor = if (isCover) "FFFFFF" else "0E2837"
                val slideXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="$bgColor"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="548640" y="457200"/><a:ext cx="8046720" cy="914400"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="2800" b="1"><a:solidFill><a:srgbClr val="$titleColor"/></a:solidFill></a:rPr><a:t>${xmlEscape(heading)}</a:t></a:r></a:p></p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="Body"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="548640" y="1554480"/><a:ext cx="8046720" cy="3000000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/>$bulletXml</p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
</p:sld>"""
                val slideRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""
                zipText(zip, "ppt/slides/slide${idx + 1}.xml", slideXml)
                zipText(zip, "ppt/slides/_rels/slide${idx + 1}.xml.rels", slideRels)
            }
        }
        file
    }

    private fun docxParagraph(text: String, bold: Boolean, sizeHalfPt: Int, color: String): String {
        val boldTag = if (bold) "<w:b/>" else ""
        return """<w:p><w:pPr><w:spacing w:after="160"/></w:pPr><w:r><w:rPr>$boldTag<w:color w:val="$color"/><w:sz w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${xmlEscape(text)}</w:t></w:r></w:p>"""
    }

    private fun excelColumnName(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.append(('A' + (i % 26)))
            i = i / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun xmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun zipText(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        width: Int
    ): Float {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(32))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }

    private fun measureWrappedHeight(text: String, paint: TextPaint, width: Int): Int {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(32))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .build().height
    }
}
