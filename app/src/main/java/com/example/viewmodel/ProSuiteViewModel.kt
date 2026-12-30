package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SAMPLE_DOC_RES
import com.example.engine.DocumentExporters
import com.example.engine.ImageEngine
import com.example.engine.LocalSecureVault
import com.example.engine.OfflineOcrEngine
import com.example.engine.PORTAL_PRESETS
import com.example.engine.PortalPreset
import com.example.engine.PortalPresetResult
import com.example.engine.ProImageEngine
import com.example.engine.ProPdfExporters
import com.example.engine.RedactionBox
import com.example.engine.SignatureResult
import com.example.engine.VaultEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class ProToolSection(val label: String) {
    PORTALS("Exam / KYC"),
    SIGNATURE("Signature"),
    SECURITY("Redact & ID"),
    RECIPES("Recipes"),
    OCR_CSV("OCR / CSV"),
    VAULT("PIN Vault")
}

data class ProSuiteUiState(
    val activeSection: ProToolSection = ProToolSection.PORTALS,
    val busyMessage: String? = null,
    val toastMessage: String? = null,
    val recipeProgress: Float = 0f,

    // 1. Portal & Compliance Presets
    val portalSource: Bitmap? = null,
    val selectedPortal: PortalPreset = PORTAL_PRESETS.first(),
    val stampName: String = "",
    val stampDate: String = "",
    val portalResult: PortalPresetResult? = null,

    // 2. Signature & Stamp Extractor
    val sigSource: Bitmap? = null,
    val sigTransparent: Boolean = true,
    val sigKeepInkColor: Boolean = true,
    val sigThreshold: Int = 185,
    val sigTargetKb: Int = 20,
    val sigResult: SignatureResult? = null,

    // 3. 1:1 ID Card A4 PDF + Watermark + Redaction
    val idFront: Bitmap? = null,
    val idBack: Bitmap? = null,
    val securitySource: Bitmap? = null,
    val securityPreview: Bitmap? = null,
    val watermarkText: String = "FOR KYC ONLY",
    val redactionBoxes: List<RedactionBox> = emptyList(),
    val lastGeneratedPdf: File? = null,

    // 4. Batch Action Recipes
    val recipePages: List<Bitmap> = emptyList(),
    val recipeShadow: Boolean = true,
    val recipeInkBoost: Boolean = true,
    val recipeWatermark: String = "",
    val recipeMaxMb: String = "1",

    // 5. Offline OCR Table-to-CSV & Searchable PDF
    val ocrSource: Bitmap? = null,
    val ocrCsvPreview: String = "",
    val ocrFullText: String = "",
    val ocrRowCount: Int = 0,

    // 6. Encrypted PIN Vault
    val vaultEntries: List<VaultEntry> = emptyList(),
    val unlockedTitle: String? = null,
    val unlockedBytes: ByteArray? = null,
    val unlockedMime: String? = null
)

class ProSuiteViewModel(application: Application) : AndroidViewModel(application) {
    private val ctx = application.applicationContext
    private val vault = LocalSecureVault(ctx)

    private val _state = MutableStateFlow(ProSuiteUiState())
    val state: StateFlow<ProSuiteUiState> = _state.asStateFlow()

    init {
        refreshVault()
    }

    fun selectSection(section: ProToolSection) {
        _state.update { it.copy(activeSection = section) }
        if (section == ProToolSection.VAULT) refreshVault()
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    private fun toast(msg: String) {
        _state.update { it.copy(toastMessage = msg) }
    }

    private fun refreshVault() {
        viewModelScope.launch {
            val list = vault.listDocuments()
            _state.update { it.copy(vaultEntries = list) }
        }
    }

    // ---------- 1. Portal Compliance Presets ----------
    fun pickPortalImage(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Loading photo...") }
            runCatching { ImageEngine.decodeUri(ctx, uri, 1800) }
                .onSuccess { bmp ->
                    _state.update { it.copy(portalSource = bmp, portalResult = null, busyMessage = null) }
                    applySelectedPortalPreset()
                }
                .onFailure {
                    _state.update { it.copy(busyMessage = null) }
                    toast("Failed to load image")
                }
        }
    }

    fun loadSampleForPortal() {
        viewModelScope.launch {
            val bmp = ImageEngine.decodeDrawable(ctx, SAMPLE_DOC_RES, 1600)
            _state.update { it.copy(portalSource = bmp, portalResult = null) }
            applySelectedPortalPreset()
        }
    }

    fun selectPortalPreset(preset: PortalPreset) {
        _state.update { it.copy(selectedPortal = preset, portalResult = null) }
        if (_state.value.portalSource != null) applySelectedPortalPreset()
    }

    fun updateStamp(name: String, date: String) {
        _state.update { it.copy(stampName = name, stampDate = date) }
    }

    fun applySelectedPortalPreset() {
        val st = _state.value
        val src = st.portalSource ?: return
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Formatting ${st.selectedPortal.label} @ ${st.selectedPortal.dpi} DPI...") }
            runCatching {
                ProImageEngine.applyPortalPreset(
                    source = src,
                    preset = st.selectedPortal,
                    nameText = st.stampName,
                    dateText = st.stampDate,
                    backgroundColor = Color.WHITE
                )
            }.onSuccess { res ->
                _state.update { it.copy(busyMessage = null, portalResult = res) }
                toast("Ready: ${ImageEngine.formatBytes(res.bytes.size.toLong())} · ${res.preset.widthPx}×${res.preset.heightPx} · ${res.preset.dpi} DPI")
            }.onFailure { err ->
                _state.update { it.copy(busyMessage = null) }
                toast("Preset error: ${err.message}")
            }
        }
    }

    fun savePortalResult(share: Boolean) {
        val res = _state.value.portalResult ?: return
        viewModelScope.launch {
            val name = "orbit_${res.preset.id}_${res.preset.dpi}dpi.jpg"
            if (share) {
                val file = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, name)
                file.writeBytes(res.bytes)
                DocumentExporters.shareFile(ctx, file, "image/jpeg", "Share Portal Photo")
            } else {
                ImageEngine.saveBytesToGallery(ctx, res.bytes, name, "image/jpeg")
                    .onSuccess { toast("Saved $name to Pictures/OrbitScan") }
                    .onFailure { toast("Save failed: ${it.message}") }
            }
        }
    }

    // ---------- 2. Signature & Stamp Extractor ----------
    fun pickSignatureImage(uri: Uri) {
        viewModelScope.launch {
            runCatching { ImageEngine.decodeUri(ctx, uri, 1600) }
                .onSuccess { bmp ->
                    _state.update { it.copy(sigSource = bmp, sigResult = null) }
                    extractSignature()
                }
                .onFailure { toast("Failed to load signature photo") }
        }
    }

    fun updateSigOptions(transparent: Boolean, keepInkColor: Boolean, threshold: Int, targetKb: Int) {
        _state.update {
            it.copy(
                sigTransparent = transparent,
                sigKeepInkColor = keepInkColor,
                sigThreshold = threshold,
                sigTargetKb = targetKb.coerceIn(8, 500)
            )
        }
    }

    fun extractSignature() {
        val st = _state.value
        val src = st.sigSource ?: return
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Extracting ink & trimming margins...") }
            runCatching {
                ProImageEngine.extractSignatureOrStamp(
                    source = src,
                    transparent = st.sigTransparent,
                    threshold = st.sigThreshold,
                    keepInkColor = st.sigKeepInkColor,
                    targetKb = if (st.sigTransparent) null else st.sigTargetKb
                )
            }.onSuccess { res ->
                _state.update { it.copy(busyMessage = null, sigResult = res) }
                toast("Signature ready: ${ImageEngine.formatBytes(res.bytes.size.toLong())} (${res.extension.uppercase()})")
            }.onFailure { err ->
                _state.update { it.copy(busyMessage = null) }
                toast("Signature error: ${err.message}")
            }
        }
    }

    fun saveSignature(share: Boolean) {
        val res = _state.value.sigResult ?: return
        viewModelScope.launch {
            val name = "orbit_signature_${System.currentTimeMillis()}.${res.extension}"
            if (share) {
                val file = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, name)
                file.writeBytes(res.bytes)
                DocumentExporters.shareFile(ctx, file, res.mimeType, "Share Signature")
            } else {
                ImageEngine.saveBytesToGallery(ctx, res.bytes, name, res.mimeType)
                    .onSuccess { toast("Saved $name to Pictures/OrbitScan") }
                    .onFailure { toast("Save failed: ${it.message}") }
            }
        }
    }

    // ---------- 3. ID Card 1:1 A4 PDF + Watermark + Redaction ----------
    fun pickIdFront(uri: Uri) {
        viewModelScope.launch {
            runCatching { ImageEngine.decodeUri(ctx, uri, 1600) }
                .onSuccess { bmp -> _state.update { it.copy(idFront = bmp) } }
                .onFailure { toast("Failed to load front ID") }
        }
    }

    fun pickIdBack(uri: Uri) {
        viewModelScope.launch {
            runCatching { ImageEngine.decodeUri(ctx, uri, 1600) }
                .onSuccess { bmp -> _state.update { it.copy(idBack = bmp) } }
                .onFailure { toast("Failed to load back ID") }
        }
    }

    fun buildIdCardA4Pdf() {
        val front = _state.value.idFront ?: run {
            toast("Pick the front side of the ID card first")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Creating 1:1 ISO ID-1 A4 PDF...") }
            runCatching {
                val pdf = ProPdfExporters.createIdCardA4Pdf(ctx, front, _state.value.idBack)
                DocumentExporters.shareFile(ctx, pdf, "application/pdf", "Share 1:1 ID Card A4 PDF")
                pdf
            }.onSuccess { pdf ->
                _state.update { it.copy(busyMessage = null, lastGeneratedPdf = pdf) }
                toast("Created ${pdf.name} (85.6 × 53.98 mm)")
            }.onFailure {
                _state.update { it.copy(busyMessage = null) }
                toast("ID PDF error: ${it.message}")
            }
        }
    }

    fun pickSecurityImage(uri: Uri) {
        viewModelScope.launch {
            runCatching { ImageEngine.decodeUri(ctx, uri, 1600) }
                .onSuccess { bmp ->
                    _state.update {
                        it.copy(securitySource = bmp, securityPreview = bmp, redactionBoxes = emptyList())
                    }
                }
                .onFailure { toast("Failed to load document") }
        }
    }

    fun updateWatermarkText(text: String) {
        _state.update { it.copy(watermarkText = text) }
    }

    fun addRedactionBox(box: RedactionBox) {
        _state.update { it.copy(redactionBoxes = it.redactionBoxes + box) }
    }

    fun clearRedactionBoxes() {
        _state.update { it.copy(redactionBoxes = emptyList(), securityPreview = it.securitySource) }
    }

    fun previewPurposeWatermark() {
        val src = _state.value.securitySource ?: return
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Applying diagonal watermark...") }
            val marked = ProImageEngine.applyPurposeWatermark(src, _state.value.watermarkText)
            _state.update { it.copy(busyMessage = null, securityPreview = marked) }
            toast("Watermark burned into pixels (EXIF/GPS stripped)")
        }
    }

    fun exportFlattenedRedactedPdf() {
        val st = _state.value
        val base = st.securityPreview ?: st.securitySource ?: return
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Flattening redacted PDF...") }
            runCatching {
                val (flatBmp, pdf) = ProPdfExporters.createFlattenedRedactedPdf(ctx, base, st.redactionBoxes)
                DocumentExporters.shareFile(ctx, pdf, "application/pdf", "Share Redacted PDF")
                flatBmp to pdf
            }.onSuccess { (bmp, pdf) ->
                _state.update {
                    it.copy(busyMessage = null, securityPreview = bmp, lastGeneratedPdf = pdf)
                }
                toast("Flattened safe PDF ready (${ImageEngine.formatBytes(pdf.length())})")
            }.onFailure {
                _state.update { it.copy(busyMessage = null) }
                toast("Redaction error: ${it.message}")
            }
        }
    }

    // ---------- 4. Batch Action Recipes ----------
    fun addRecipePages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Loading ${uris.size} page(s)...") }
            runCatching { uris.map { ImageEngine.decodeUri(ctx, it, 1600) } }
                .onSuccess { added ->
                    _state.update { it.copy(busyMessage = null, recipePages = it.recipePages + added) }
                    toast("Queued ${added.size} page(s)")
                }
                .onFailure {
                    _state.update { it.copy(busyMessage = null) }
                    toast("Could not load pages")
                }
        }
    }

    fun clearRecipePages() {
        _state.update { it.copy(recipePages = emptyList(), recipeProgress = 0f) }
    }

    fun updateRecipeOptions(shadow: Boolean, inkBoost: Boolean, watermark: String, maxMb: String) {
        _state.update {
            it.copy(
                recipeShadow = shadow,
                recipeInkBoost = inkBoost,
                recipeWatermark = watermark,
                recipeMaxMb = maxMb
            )
        }
    }

    fun executeBatchRecipe() {
        val st = _state.value
        if (st.recipePages.isEmpty()) {
            toast("Add at least one page to run the recipe")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Running batch recipe...", recipeProgress = 0f) }
            runCatching {
                val maxMb = st.recipeMaxMb.toFloatOrNull()?.takeIf { it > 0f }
                val pdf = ProPdfExporters.runBatchRecipeToPdf(
                    context = ctx,
                    pages = st.recipePages,
                    applyShadowRemoval = st.recipeShadow,
                    applyInkBoost = st.recipeInkBoost,
                    watermarkText = st.recipeWatermark,
                    maxTotalMb = maxMb,
                    onProgress = { p -> _state.update { it.copy(recipeProgress = p) } }
                )
                DocumentExporters.shareFile(ctx, pdf, "application/pdf", "Share Recipe PDF")
                pdf
            }.onSuccess { pdf ->
                _state.update { it.copy(busyMessage = null, recipeProgress = 1f, lastGeneratedPdf = pdf) }
                toast("Recipe complete: ${ImageEngine.formatBytes(pdf.length())}")
            }.onFailure { err ->
                Log.e("OrbitScanPro", "Recipe failed", err)
                _state.update { it.copy(busyMessage = null) }
                toast("Recipe error: ${err.message}")
            }
        }
    }

    // ---------- 5. Offline OCR Table-to-CSV & Searchable PDF ----------
    fun pickOcrImage(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Running offline ML Kit OCR...") }
            runCatching {
                val bmp = ImageEngine.decodeUri(ctx, uri, 1800)
                val res = OfflineOcrEngine.extractTableToCsv(bmp)
                bmp to res
            }.onSuccess { (bmp, res) ->
                _state.update {
                    it.copy(
                        busyMessage = null,
                        ocrSource = bmp,
                        ocrCsvPreview = res.csvText,
                        ocrFullText = res.fullText,
                        ocrRowCount = res.rows.size
                    )
                }
                toast("Extracted ${res.rows.size} row(s) offline")
            }.onFailure { err ->
                _state.update { it.copy(busyMessage = null) }
                toast("OCR failed: ${err.message}")
            }
        }
    }

    fun runSampleOcr() {
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Scanning sample invoice offline...") }
            runCatching {
                val bmp = ImageEngine.decodeDrawable(ctx, SAMPLE_DOC_RES, 1800)
                val res = OfflineOcrEngine.extractTableToCsv(bmp)
                bmp to res
            }.onSuccess { (bmp, res) ->
                _state.update {
                    it.copy(
                        busyMessage = null,
                        ocrSource = bmp,
                        ocrCsvPreview = res.csvText,
                        ocrFullText = res.fullText,
                        ocrRowCount = res.rows.size
                    )
                }
                toast("Detected ${res.rows.size} row(s) offline")
            }.onFailure { err ->
                _state.update { it.copy(busyMessage = null) }
                toast("OCR failed: ${err.message}")
            }
        }
    }

    fun shareOcrCsv() {
        val csv = _state.value.ocrCsvPreview
        if (csv.isBlank()) return
        viewModelScope.launch {
            val file = ProPdfExporters.saveCsvFile(ctx, csv, "orbitscan_table_${System.currentTimeMillis()}")
            DocumentExporters.shareFile(ctx, file, "text/csv", "Share Excel-Ready CSV")
        }
    }

    fun shareSearchableOcrPdf() {
        val st = _state.value
        val src = st.ocrSource ?: return
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Building OCR PDF...") }
            val pdf = ProPdfExporters.exportOcrTextPdf(ctx, listOf(src to st.ocrFullText))
            DocumentExporters.shareFile(ctx, pdf, "application/pdf", "Share Searchable OCR PDF")
            _state.update { it.copy(busyMessage = null, lastGeneratedPdf = pdf) }
        }
    }

    // ---------- 6. AES-256-GCM Local PIN Vault ----------
    fun lockLastPdfInVault(title: String, pin: String) {
        val file = _state.value.lastGeneratedPdf ?: run {
            toast("Generate a PDF (ID Card, Redacted, Recipe, or OCR) or pick a file below")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Encrypting with AES-256-GCM...") }
            runCatching {
                vault.saveDocument(title.ifBlank { file.nameWithoutExtension }, file.readBytes(), "application/pdf", pin)
            }.onSuccess {
                refreshVault()
                _state.update { it.copy(busyMessage = null) }
                toast("Encrypted & locked in PIN Vault")
            }.onFailure { err ->
                _state.update { it.copy(busyMessage = null) }
                toast(err.message ?: "Vault save failed")
            }
        }
    }

    fun lockUriInVault(uri: Uri, title: String, pin: String) {
        if (pin.length < 4) {
            toast("Enter at least a 4-digit PIN first")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Encrypting file with AES-256-GCM...") }
            runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Cannot read file")
                val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                vault.saveDocument(title.ifBlank { "Protected Document" }, bytes, mime, pin)
            }.onSuccess {
                refreshVault()
                _state.update { it.copy(busyMessage = null) }
                toast("Encrypted & locked in PIN Vault")
            }.onFailure { err ->
                _state.update { it.copy(busyMessage = null) }
                toast(err.message ?: "Vault save failed")
            }
        }
    }

    fun unlockVaultEntry(entry: VaultEntry, pin: String) {
        viewModelScope.launch {
            _state.update { it.copy(busyMessage = "Decrypting...") }
            vault.unlockDocument(entry, pin)
                .onSuccess { unlocked ->
                    val ext = if (entry.mimeType.contains("pdf")) "pdf" else "jpg"
                    val temp = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "unlocked_${entry.id.take(8)}.$ext")
                    temp.writeBytes(unlocked.bytes)
                    _state.update {
                        it.copy(
                            busyMessage = null,
                            unlockedTitle = entry.title,
                            unlockedBytes = unlocked.bytes,
                            unlockedMime = entry.mimeType
                        )
                    }
                    DocumentExporters.shareFile(ctx, temp, entry.mimeType, "Open Unlocked Document")
                }
                .onFailure { err ->
                    _state.update { it.copy(busyMessage = null) }
                    toast(err.message ?: "Incorrect PIN")
                }
        }
    }

    fun deleteVaultEntry(entry: VaultEntry) {
        viewModelScope.launch {
            vault.deleteDocument(entry.id)
            refreshVault()
            toast("Deleted \"${entry.title}\" from Vault")
        }
    }
}
