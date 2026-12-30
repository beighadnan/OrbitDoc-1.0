package com.example.data

import android.graphics.Bitmap

/**
 * Contract for on-device or cloud OCR, table extraction, and slide deck generation.
 */
interface AiExtractionRepository {
    val isLiveAiEnabled: Boolean
    val statusNotice: String
    suspend fun extractDocument(bitmap: Bitmap, hintTitle: String): ExtractedDoc
}
