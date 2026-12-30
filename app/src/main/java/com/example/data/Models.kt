package com.example.data

import com.example.R

enum class BottomTab(val label: String) {
    HOME("Home"),
    DOCS("Docs"),
    TOOLS("Tools"),
    ME("Me")
}

enum class CameraMode(val label: String, val hint: String) {
    DOCS("Docs", "Align document inside frame"),
    ID_CARD("ID Card", "Align front / back of ID card"),
    ID_PHOTO("ID Photo", "Select passport or visa size"),
    TO_TEXT("To text", "Capture clear text for OCR preview"),
    TO_WORD("To Word", "Export captured page to .docx"),
    TO_EXCEL("To Excel", "Capture table to export as .xlsx"),
    PPT("PPT", "Capture slide notes for .pptx deck"),
    BOOK("Book", "Landscape mode gives sharper results"),
    QUESTION("Question", "Center question block for clean scan")
}

enum class ScanFilterType(val label: String) {
    ORIGINAL("Original"),
    SHARPEN("Sharpen"),
    MAGIC("Magic Color"),
    GRAYSCALE("Grayscale"),
    BW("B&W Scan")
}

enum class SizeUnit(val label: String) {
    KB("KB"),
    MB("MB")
}

enum class CompressFormatOption(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    WEBP("WebP", "webp", "image/webp")
}

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("US Letter", 612, 792)
}

enum class PassportTag(val label: String) {
    PASSPORT("PASSPORT"),
    VISA("VISA"),
    CUSTOM("CUSTOM")
}

data class PassportPreset(
    val id: String,
    val label: String,
    val sizeLabel: String,
    val widthMm: Int,
    val heightMm: Int,
    val code: String,
    val tag: PassportTag
)

val PASSPORT_PRESETS = listOf(
    PassportPreset("us", "U.S. Passport", "51×51 mm", 51, 51, "US", PassportTag.PASSPORT),
    PassportPreset("cn", "China Visa", "33×48 mm", 33, 48, "CN", PassportTag.VISA),
    PassportPreset("vn", "Vietnam Visa", "40×60 mm", 40, 60, "VN", PassportTag.VISA),
    PassportPreset("in", "India Visa", "50×50 mm", 50, 50, "IN", PassportTag.VISA),
    PassportPreset("th", "Thailand Visa", "35×45 mm", 35, 45, "TH", PassportTag.VISA),
    PassportPreset("sg", "Singapore Visa", "35×45 mm", 35, 45, "SG", PassportTag.VISA),
    PassportPreset("eu", "Schengen Visa", "35×45 mm", 35, 45, "EU", PassportTag.VISA),
    PassportPreset("uk", "UK Passport", "35×45 mm", 35, 45, "UK", PassportTag.PASSPORT),
    PassportPreset("custom", "Custom Size", "35×45 mm", 35, 45, "MM", PassportTag.CUSTOM)
)

data class SlideData(
    val heading: String,
    val bullets: List<String>
)

data class ExtractedDoc(
    val title: String,
    val paragraphs: List<String>,
    val tableRows: List<List<String>>,
    val slides: List<SlideData>,
    val isSamplePreview: Boolean = true
)

data class SavedDocument(
    val id: Long = 0,
    val title: String,
    val createdAtLabel: String,
    val createdAtMillis: Long,
    val mode: CameraMode,
    val pagePaths: List<String>,
    val extractedText: String? = null,
    val sharpnessScore: Double? = null
)

data class SizePreset(
    val label: String,
    val value: Int,
    val unit: SizeUnit
)

val QUICK_SIZE_PRESETS = listOf(
    SizePreset("20 KB", 20, SizeUnit.KB),
    SizePreset("50 KB", 50, SizeUnit.KB),
    SizePreset("100 KB", 100, SizeUnit.KB),
    SizePreset("250 KB", 250, SizeUnit.KB),
    SizePreset("1 MB", 1, SizeUnit.MB),
    SizePreset("2 MB", 2, SizeUnit.MB)
)

val SAMPLE_DOC_RES = R.drawable.img_sample_doc
val EMPTY_SCANS_RES = R.drawable.img_empty_scans
