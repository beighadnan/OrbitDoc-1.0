package com.example.pdfeditor

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color
import java.util.UUID

enum class BottomTab { EDIT, READ, ANNOTATE, CONVERT, TOOLS }
enum class ToolsSheetTab { TOOLS, COMMENTS, FILL_AND_SIGN, VIEW }
enum class SignatureKind { SIGNATURE, INITIALS }
enum class CreateSigTab { DRAW, TYPE, IMAGE }
enum class AnnotateTool { NONE, PEN, HIGHLIGHT, NOTE }

data class RecentPdf(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastOpenedMillis: Long
)

data class SavedSignature(
    val id: String = UUID.randomUUID().toString(),
    val kind: SignatureKind,
    val filePath: String,
    val bitmap: Bitmap,
    val createdAt: Long = System.currentTimeMillis()
)

sealed class PageOverlay {
    abstract val id: String
    abstract val pageIndex: Int
    /** Image/signature/text placed in normalized page space (0f..1f). */
    data class ImageOverlay(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val bitmap: Bitmap,
        val xFraction: Float = 0.25f,
        val yFraction: Float = 0.40f,
        val widthFraction: Float = 0.40f,
        val aspectRatio: Float = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
    ) : PageOverlay()

    data class TextOverlay(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val text: String,
        val colorArgb: Int = android.graphics.Color.BLACK,
        val textSizeSp: Float = 14f,
        val xFraction: Float = 0.20f,
        val yFraction: Float = 0.20f,
        val widthFraction: Float = 0.45f
    ) : PageOverlay()

    /** Freehand pen or translucent highlight stroke. */
    data class StrokeOverlay(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val points: List<Pair<Float, Float>>, // normalized (x, y)
        val colorArgb: Int,
        val widthFraction: Float,
        val isHighlight: Boolean
    ) : PageOverlay()

    /** Sticky note shown in PDF and listed in Comments tab. */
    data class CommentOverlay(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val xFraction: Float,
        val yFraction: Float,
        val noteText: String,
        val createdAt: Long = System.currentTimeMillis()
    ) : PageOverlay()
}

data class ViewSettings(
    val continuousScroll: Boolean = true,
    val horizontalPaging: Boolean = false,
    val nightMode: Boolean = false,
    val readingSepia: Boolean = false,
    val keepScreenOn: Boolean = false,
    val pageRotationDegrees: Map<Int, Int> = emptyMap()
)

val SignaturePalette = listOf(
    Color(0xFF000000), // Black
    Color(0xFF1E3A8A), // Dark Navy
    Color(0xFF0F766E), // Teal
    Color(0xFF2563EB), // Bright Blue
    Color(0xFFDC2626)  // Red
)

val SignatureStrokeWidthsDp = listOf(2f, 4f, 7f) // Thin, Medium, Thick
