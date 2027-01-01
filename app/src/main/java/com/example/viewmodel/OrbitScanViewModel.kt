package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiExtractionRepository
import com.example.data.AppPreferences
import com.example.data.BottomTab
import com.example.data.CameraMode
import com.example.data.CompressFormatOption
import com.example.data.ExtractedDoc
import com.example.data.PASSPORT_PRESETS
import com.example.data.PassportPreset
import com.example.data.PdfPageSize
import com.example.data.SAMPLE_DOC_RES
import com.example.data.SavedDocument
import com.example.data.ScanDatabase
import com.example.data.ScanFilterType
import com.example.data.ScanRepository
import com.example.data.SettingsStore
import com.example.data.SizeUnit
import com.example.engine.ChatMessage
import com.example.engine.ChatSender
import com.example.engine.CompressedResult
import com.example.engine.DocumentExporters
import com.example.engine.GeminiChatEngine
import com.example.engine.ImageEngine
import com.example.engine.OfflineOcrExtractionRepository
import com.example.engine.ProImageEngine
import com.example.engine.WorkerDeblurClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class ToolsSubTab(val label: String) {
    COMPRESSOR("MB ↔ KB"),
    PDF_MAKER("PDF Maker"),
    ID_PHOTO("ID Photo"),
    OFFICE("Office"),
    AI_ASSISTANT("Gemini AI"),
    MEDIA_COMPRESSOR("Media/PDF")
}

data class EditorSession(
    val originals: List<Bitmap>,
    val pages: List<Bitmap>,
    val activeFilters: List<ScanFilterType>,
    val activeIndex: Int = 0,
    val mode: CameraMode = CameraMode.DOCS,
    val sharpnessScore: Double? = null,
    val workerNote: String? = null
)

data class CompressorState(
    val sourceBitmap: Bitmap? = null,
    val sourceBytesEstimate: Long = 0L,
    val sourceLabel: String = "No image selected",
    val targetValue: Int = 50,
    val targetUnit: SizeUnit = SizeUnit.KB,
    val format: CompressFormatOption = CompressFormatOption.JPEG,
    val sharpenFirst: Boolean = false,
    val result: CompressedResult? = null,
    val resultPreview: Bitmap? = null,
    val sharpnessScore: Double? = null,
    val useSplitView: Boolean = true
)

data class PdfMakerPage(
    val id: String,
    val label: String,
    val bitmap: Bitmap
)

data class PdfMakerState(
    val pages: List<PdfMakerPage> = emptyList(),
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val landscape: Boolean = false
)

data class IdPhotoState(
    val sourceBitmap: Bitmap? = null,
    val selectedPreset: PassportPreset = PASSPORT_PRESETS.first(),
    val zoom: Float = 1.0f,
    val offsetY: Float = 0f,
    val bgColorInt: Int = android.graphics.Color.WHITE,
    val resultBitmap: Bitmap? = null,
    val printSheetBitmap: Bitmap? = null
)

data class OfficeStudioState(
    val sourceBitmap: Bitmap? = null,
    val sourceTitle: String = "Scanned Document",
    val extracted: ExtractedDoc? = null,
    val editableTitle: String = "",
    val editableBody: String = ""
)

data class AiAssistantState(
    val messages: List<ChatMessage> = listOf(
        ChatMessage(sender = ChatSender.GEMINI, text = "Hello! I am your Gemini AI Assistant. Enter your custom Gemini API key above to chat, ask questions about your documents, or analyze text.")
    ),
    val inputText: String = "",
    val isGenerating: Boolean = false
)

data class MainUiState(
    val activeTab: BottomTab = BottomTab.HOME,
    val activeToolsTab: ToolsSubTab = ToolsSubTab.COMPRESSOR,
    val searchQuery: String = "",
    val selectedDocIds: Set<Long> = emptySet(),
    val openDocId: Long? = null,
    val cameraOpen: Boolean = false,
    val cameraMode: CameraMode = CameraMode.DOCS,
    val editorSession: EditorSession? = null,
    val busyMessage: String? = null,
    val toastMessage: String? = null,
    val compressor: CompressorState = CompressorState(),
    val pdfMaker: PdfMakerState = PdfMakerState(),
    val idPhoto: IdPhotoState = IdPhotoState(),
    val office: OfficeStudioState = OfficeStudioState(),
    val aiAssistant: AiAssistantState = AiAssistantState(),
    val prefs: AppPreferences = AppPreferences()
)

class OrbitScanViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = ScanRepository(ScanDatabase.getInstance(appContext).scanDao())
    private val settingsStore = SettingsStore(appContext)
    val aiRepository: AiExtractionRepository = OfflineOcrExtractionRepository()

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    val documents: StateFlow<List<SavedDocument>> = repository.documents.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val filteredDocuments: StateFlow<List<SavedDocument>> =
        combine(documents, _ui) { docs, state ->
            val q = state.searchQuery.trim().lowercase()
            if (q.isEmpty()) docs else docs.filter {
                it.title.lowercase().contains(q) || it.mode.label.lowercase().contains(q)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            settingsStore.preferences.collect { prefs ->
                _ui.update { current ->
                    current.copy(
                        prefs = prefs,
                        compressor = if (current.compressor.sourceBitmap == null) {
                            current.compressor.copy(targetValue = prefs.defaultTargetKb)
                        } else current.compressor
                    )
                }
            }
        }
    }

    fun selectTab(tab: BottomTab) {
        _ui.update { it.copy(activeTab = tab, openDocId = null) }
    }

    fun selectToolsTab(sub: ToolsSubTab) {
        _ui.update { it.copy(activeTab = BottomTab.TOOLS, activeToolsTab = sub, openDocId = null) }
    }

    fun updateSearch(query: String) {
        _ui.update { it.copy(searchQuery = query) }
    }

    fun clearToast() {
        _ui.update { it.copy(toastMessage = null) }
    }

    private fun toast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
    }

    fun openCamera(mode: CameraMode = CameraMode.DOCS) {
        _ui.update { it.copy(cameraOpen = true, cameraMode = mode) }
    }

    fun closeCamera() {
        _ui.update { it.copy(cameraOpen = false) }
    }

    fun openDocument(id: Long) {
        _ui.update { it.copy(openDocId = id) }
    }

    fun closeDocument() {
        _ui.update { it.copy(openDocId = null) }
    }

    fun toggleSelectDoc(id: Long) {
        _ui.update { state ->
            val next = if (id in state.selectedDocIds) state.selectedDocIds - id else state.selectedDocIds + id
            state.copy(selectedDocIds = next)
        }
    }

    fun clearSelection() {
        _ui.update { it.copy(selectedDocIds = emptySet()) }
    }

    fun deleteSelectedDocuments() {
        viewModelScope.launch {
            val ids = _ui.value.selectedDocIds
            val toDelete = documents.value.filter { it.id in ids }
            repository.deleteDocuments(toDelete)
            _ui.update { it.copy(selectedDocIds = emptySet()) }
            toast("Deleted ${toDelete.size} document(s)")
        }
    }

    fun deleteDocument(doc: SavedDocument) {
        viewModelScope.launch {
            repository.deleteDocuments(listOf(doc))
            _ui.update { it.copy(openDocId = null) }
            toast("Deleted \"${doc.title}\"")
        }
    }

    fun deleteAllScans() {
        viewModelScope.launch {
            repository.deleteAllDocuments()
            runCatching {
                appContext.filesDir.listFiles()?.forEach { if (it.name.startsWith("scan_") || it.name.endsWith(".jpg") || it.name.endsWith(".png")) it.delete() }
                appContext.cacheDir.listFiles()?.forEach { if (it.name.startsWith("scan_") || it.name.startsWith("upload_") || it.name.endsWith(".jpg") || it.name.endsWith(".png")) it.delete() }
            }
            _ui.update { it.copy(selectedDocIds = emptySet(), openDocId = null) }
            toast("Deleted all clicked/scanned images and history")
        }
    }

    // ---- Preferences ----
    fun setAutoSharpen(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoSharpen(enabled) }
    }

    fun setDefaultTargetKb(kb: Int) {
        viewModelScope.launch {
            settingsStore.setDefaultTargetKb(kb)
            _ui.update { it.copy(compressor = it.compressor.copy(targetValue = kb, targetUnit = SizeUnit.KB)) }
            toast("Default target set to $kb KB")
        }
    }

    fun setWorkerUrl(url: String) {
        viewModelScope.launch {
            settingsStore.setWorkerUrl(url)
            toast(if (url.isBlank()) "Cleared custom Worker URL" else "Saved custom Worker URL")
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDarkTheme(enabled) }
    }

    // ---- Sample Scan ----
    fun loadSampleScanIntoEditor() {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Loading sample scan...") }
            runCatching {
                ImageEngine.decodeDrawable(appContext, SAMPLE_DOC_RES, 1800)
            }.onSuccess { bmp ->
                startEditorSession(listOf(bmp), CameraMode.DOCS)
            }.onFailure { err ->
                toast("Could not load sample: ${err.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    fun loadSampleIntoCompressor() {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Loading sample photo...") }
            runCatching {
                ImageEngine.decodeDrawable(appContext, SAMPLE_DOC_RES, 1800)
            }.onSuccess { bmp ->
                setCompressorSource(bmp, "Sample Invoice")
                selectToolsTab(ToolsSubTab.COMPRESSOR)
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    // ---- Import Uris ----
    fun importUrisToEditor(uris: List<Uri>, mode: CameraMode = CameraMode.DOCS) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Opening ${uris.size} photo(s)...") }
            runCatching {
                uris.map { ImageEngine.decodeUri(appContext, it, 1800) }
            }.onSuccess { bitmaps ->
                startEditorSession(bitmaps, mode)
            }.onFailure { err ->
                toast("Import failed: ${err.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    fun onCapturedBitmaps(bitmaps: List<Bitmap>, mode: CameraMode, preset: PassportPreset? = null) {
        if (bitmaps.isEmpty()) return
        viewModelScope.launch {
            _ui.update { it.copy(cameraOpen = false, busyMessage = "Preparing scan...") }
            val processed = if (mode == CameraMode.ID_PHOTO && preset != null) {
                bitmaps.map { ImageEngine.cropToPassportPreset(it, preset) }
            } else {
                bitmaps
            }
            if (mode == CameraMode.ID_PHOTO && preset != null) {
                _ui.update {
                    it.copy(
                        busyMessage = null,
                        activeTab = BottomTab.TOOLS,
                        activeToolsTab = ToolsSubTab.ID_PHOTO,
                        idPhoto = it.idPhoto.copy(
                            sourceBitmap = bitmaps.first(),
                            selectedPreset = preset,
                            resultBitmap = processed.first(),
                            printSheetBitmap = null
                        )
                    )
                }
                toast("Cropped to ${preset.label} (${preset.sizeLabel}) at 300 DPI")
            } else {
                startEditorSession(processed, mode)
                _ui.update { it.copy(busyMessage = null) }
            }
        }
    }

    private suspend fun startEditorSession(bitmaps: List<Bitmap>, mode: CameraMode) {
        val score = ImageEngine.measureSharpness(bitmaps.first())
        val autoSharpen = _ui.value.prefs.autoSharpenOnCapture && score < 120.0
        val processedPages = if (autoSharpen) {
            bitmaps.map { ImageEngine.applyUnsharpMask(it, 0.85f) }
        } else bitmaps
        val filters = List(bitmaps.size) {
            if (autoSharpen) ScanFilterType.SHARPEN else ScanFilterType.ORIGINAL
        }
        _ui.update {
            it.copy(
                editorSession = EditorSession(
                    originals = bitmaps,
                    pages = processedPages,
                    activeFilters = filters,
                    activeIndex = 0,
                    mode = mode,
                    sharpnessScore = score,
                    workerNote = if (autoSharpen) "Soft focus detected (${score.toInt()}) — auto-sharpened" else null
                )
            )
        }
    }

    // ---- Editor Actions ----
    fun closeEditor() {
        _ui.update { it.copy(editorSession = null) }
    }

    fun retakeFromEditor() {
        val mode = _ui.value.editorSession?.mode ?: CameraMode.DOCS
        _ui.update { it.copy(editorSession = null, cameraOpen = true, cameraMode = mode) }
    }

    fun setEditorActiveIndex(index: Int) {
        val session = _ui.value.editorSession ?: return
        if (index !in session.pages.indices) return
        viewModelScope.launch {
            val score = ImageEngine.measureSharpness(session.pages[index])
            _ui.update {
                it.copy(editorSession = session.copy(activeIndex = index, sharpnessScore = score))
            }
        }
    }

    fun rotateEditorPageLeft() {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Rotating...") }
            val idx = session.activeIndex
            val rotOrig = ImageEngine.rotateLeft(session.originals[idx])
            val rotPage = ImageEngine.rotateLeft(session.pages[idx])
            _ui.update {
                val cur = it.editorSession ?: return@update it
                it.copy(
                    busyMessage = null,
                    editorSession = cur.copy(
                        originals = cur.originals.toMutableList().also { l -> l[idx] = rotOrig },
                        pages = cur.pages.toMutableList().also { l -> l[idx] = rotPage }
                    )
                )
            }
        }
    }

    fun applyEditorFilter(filter: ScanFilterType) {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Applying ${filter.label}...") }
            val idx = session.activeIndex
            val filtered = ImageEngine.applyScanFilter(session.originals[idx], filter)
            val score = ImageEngine.measureSharpness(filtered)
            _ui.update {
                val cur = it.editorSession ?: return@update it
                it.copy(
                    busyMessage = null,
                    editorSession = cur.copy(
                        pages = cur.pages.toMutableList().also { l -> l[idx] = filtered },
                        activeFilters = cur.activeFilters.toMutableList().also { l -> l[idx] = filter },
                        sharpnessScore = score
                    )
                )
            }
        }
    }

    fun cropEditorPage(top: Float, bottom: Float, left: Float, right: Float) {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Trimming page...") }
            val idx = session.activeIndex
            val croppedOrig = ImageEngine.cropByInsets(session.originals[idx], top, bottom, left, right)
            val croppedPage = ImageEngine.applyScanFilter(croppedOrig, session.activeFilters[idx])
            _ui.update {
                val cur = it.editorSession ?: return@update it
                it.copy(
                    busyMessage = null,
                    editorSession = cur.copy(
                        originals = cur.originals.toMutableList().also { l -> l[idx] = croppedOrig },
                        pages = cur.pages.toMutableList().also { l -> l[idx] = croppedPage }
                    )
                )
            }
            toast("Trimmed page ${idx + 1}")
        }
    }

    fun runWorkerDeblurInEditor() {
        val session = _ui.value.editorSession ?: return
        val url = _ui.value.prefs.workerUrl
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Calling custom deblur Worker...") }
            val idx = session.activeIndex
            WorkerDeblurClient.deblurViaWorker(url, session.pages[idx])
                .onSuccess { enhanced ->
                    val score = ImageEngine.measureSharpness(enhanced)
                    _ui.update {
                        val cur = it.editorSession ?: return@update it
                        it.copy(
                            busyMessage = null,
                            editorSession = cur.copy(
                                originals = cur.originals.toMutableList().also { l -> l[idx] = enhanced },
                                pages = cur.pages.toMutableList().also { l -> l[idx] = enhanced },
                                activeFilters = cur.activeFilters.toMutableList().also { l -> l[idx] = ScanFilterType.ORIGINAL },
                                sharpnessScore = score,
                                workerNote = "Cloud Worker deblur applied"
                            )
                        )
                    }
                    toast("AI Worker enhanced page ${idx + 1}")
                }
                .onFailure { err ->
                    _ui.update { it.copy(busyMessage = null) }
                    toast(err.message ?: "Worker deblur failed")
                }
        }
    }

    fun applyShadowRemovalInEditor() {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Removing shadows & glare...") }
            val idx = session.activeIndex
            val clean = ProImageEngine.removeShadowAndGlare(session.pages[idx])
            val score = ImageEngine.measureSharpness(clean)
            _ui.update {
                val cur = it.editorSession ?: return@update it
                it.copy(
                    busyMessage = null,
                    editorSession = cur.copy(
                        originals = cur.originals.toMutableList().also { l -> l[idx] = clean },
                        pages = cur.pages.toMutableList().also { l -> l[idx] = clean },
                        sharpnessScore = score,
                        workerNote = "Shadow & glare normalized"
                    )
                )
            }
            toast("Shadow & glare removed")
        }
    }

    fun applyInkBoostInEditor() {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Boosting color ink...") }
            val idx = session.activeIndex
            val boosted = ProImageEngine.colorPreservingInkBoost(session.originals[idx])
            val score = ImageEngine.measureSharpness(boosted)
            _ui.update {
                val cur = it.editorSession ?: return@update it
                it.copy(
                    busyMessage = null,
                    editorSession = cur.copy(
                        pages = cur.pages.toMutableList().also { l -> l[idx] = boosted },
                        sharpnessScore = score,
                        workerNote = "Color-preserving ink boost applied"
                    )
                )
            }
            toast("Ink boost applied")
        }
    }

    fun splitBookSpreadInEditor() {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Splitting book spread...") }
            val idx = session.activeIndex
            val (left, right) = ProImageEngine.splitBookSpread(session.pages[idx])
            val newOriginals = session.originals.toMutableList().apply {
                removeAt(idx); add(idx, right); add(idx, left)
            }
            val newPages = session.pages.toMutableList().apply {
                removeAt(idx); add(idx, right); add(idx, left)
            }
            val newFilters = session.activeFilters.toMutableList().apply {
                removeAt(idx); add(idx, ScanFilterType.ORIGINAL); add(idx, ScanFilterType.ORIGINAL)
            }
            _ui.update {
                it.copy(
                    busyMessage = null,
                    editorSession = session.copy(
                        originals = newOriginals,
                        pages = newPages,
                        activeFilters = newFilters,
                        activeIndex = idx,
                        workerNote = "Split into 2 sequential pages"
                    )
                )
            }
            toast("Book spread split into Left & Right pages")
        }
    }

    fun deleteEditorPage() {
        val session = _ui.value.editorSession ?: return
        if (session.pages.size <= 1) {
            retakeFromEditor()
            return
        }
        val idx = session.activeIndex
        val nextOrig = session.originals.filterIndexed { i, _ -> i != idx }
        val nextPages = session.pages.filterIndexed { i, _ -> i != idx }
        val nextFilters = session.activeFilters.filterIndexed { i, _ -> i != idx }
        _ui.update {
            it.copy(
                editorSession = session.copy(
                    originals = nextOrig,
                    pages = nextPages,
                    activeFilters = nextFilters,
                    activeIndex = (idx - 1).coerceAtLeast(0)
                )
            )
        }
    }

    fun confirmEditorSession(title: String) {
        val session = _ui.value.editorSession ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Saving document...") }
            val (defaultTitle, displayDate) = ImageEngine.formatTimestamp()
            val finalTitle = title.trim().ifEmpty { defaultTitle }
            val savedPaths = session.pages.mapIndexed { idx, bmp ->
                ImageEngine.saveBitmapToPrivateStorage(appContext, bmp, "p${idx + 1}")
            }
            val newDoc = SavedDocument(
                title = finalTitle,
                createdAtLabel = displayDate,
                createdAtMillis = System.currentTimeMillis(),
                mode = session.mode,
                pagePaths = savedPaths,
                sharpnessScore = session.sharpnessScore
            )
            val id = repository.saveDocument(newDoc)
            _ui.update {
                it.copy(
                    busyMessage = null,
                    editorSession = null,
                    openDocId = id
                )
            }
            toast("Saved \"$finalTitle\"")

            // Route specialized camera modes automatically
            val firstBmp = session.pages.first()
            when (session.mode) {
                CameraMode.TO_TEXT, CameraMode.TO_WORD, CameraMode.TO_EXCEL, CameraMode.PPT -> {
                    extractForOffice(firstBmp, finalTitle, docId = id)
                }
                else -> Unit
            }
        }
    }

    // ---- Document Detail Export Actions ----
    fun exportDocToPdf(doc: SavedDocument) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Building ${doc.pagePaths.size}-page PDF...") }
            runCatching {
                val bitmaps = doc.pagePaths.map { ImageEngine.decodeFile(it, 1800) }
                val file = DocumentExporters.exportPagesToPdf(appContext, bitmaps, doc.title)
                DocumentExporters.shareFile(appContext, file, "application/pdf", "Share PDF")
                file
            }.onSuccess {
                toast("PDF ready: ${it.name}")
            }.onFailure { err ->
                Log.e("OrbitScan", "PDF export failed", err)
                toast("PDF error: ${err.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    fun saveDocPageToGallery(doc: SavedDocument, pageIndex: Int = 0) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Saving to gallery...") }
            runCatching {
                val path = doc.pagePaths.getOrNull(pageIndex) ?: error("Page not found")
                val bytes = File(path).readBytes()
                ImageEngine.saveBytesToGallery(appContext, bytes, "${doc.title}_p${pageIndex + 1}.jpg", "image/jpeg").getOrThrow()
            }.onSuccess {
                toast("Saved to Pictures/OrbitScan")
            }.onFailure { err ->
                toast("Save failed: ${err.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    fun sendDocToCompressor(doc: SavedDocument) {
        viewModelScope.launch {
            val path = doc.pagePaths.firstOrNull() ?: return@launch
            runCatching {
                val file = File(path)
                val bmp = ImageEngine.decodeFile(path, 1800)
                setCompressorSource(bmp, doc.title, file.length())
                selectToolsTab(ToolsSubTab.COMPRESSOR)
            }
        }
    }

    fun sendDocToPdfMaker(doc: SavedDocument) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Sending pages to PDF Maker...") }
            runCatching {
                val added = doc.pagePaths.mapIndexed { idx, p ->
                    PdfMakerPage(
                        id = "${System.currentTimeMillis()}_${idx}_${(100..999).random()}",
                        label = "${doc.title} P${idx + 1}",
                        bitmap = ImageEngine.decodeFile(p, 1600)
                    )
                }
                _ui.update {
                    it.copy(
                        busyMessage = null,
                        openDocId = null,
                        activeTab = BottomTab.TOOLS,
                        activeToolsTab = ToolsSubTab.PDF_MAKER,
                        pdfMaker = it.pdfMaker.copy(pages = it.pdfMaker.pages + added)
                    )
                }
                toast("Added ${added.size} page(s) to PDF Maker")
            }.onFailure {
                _ui.update { it.copy(busyMessage = null) }
                toast("Could not load pages")
            }
        }
    }

    fun sendDocToOfficeStudio(doc: SavedDocument) {
        viewModelScope.launch {
            val path = doc.pagePaths.firstOrNull() ?: return@launch
            runCatching {
                val bmp = ImageEngine.decodeFile(path, 1600)
                extractForOffice(bmp, doc.title, docId = doc.id)
                _ui.update {
                    it.copy(
                        openDocId = null,
                        activeTab = BottomTab.TOOLS,
                        activeToolsTab = ToolsSubTab.OFFICE
                    )
                }
            }
        }
    }

    fun sharpenDocumentPage(doc: SavedDocument) {
        viewModelScope.launch {
            val path = doc.pagePaths.firstOrNull() ?: return@launch
            _ui.update { it.copy(busyMessage = "Sharpening page 1...") }
            runCatching {
                val bmp = ImageEngine.decodeFile(path, 1600)
                val sharp = ImageEngine.applyUnsharpMask(bmp, 0.9f)
                val score = ImageEngine.measureSharpness(sharp)
                val newPath = ImageEngine.saveBitmapToPrivateStorage(appContext, sharp, "sharp")
                val updated = doc.copy(
                    pagePaths = listOf(newPath) + doc.pagePaths.drop(1),
                    sharpnessScore = score
                )
                repository.updateDocument(updated)
            }.onSuccess {
                toast("Optical sharpening applied")
            }.onFailure {
                toast("Sharpen failed: ${it.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    // ---- MB <-> KB Compressor ----
    fun pickImageForCompressor(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Loading image...") }
            runCatching {
                val bmp = ImageEngine.decodeUri(appContext, uri, 2048)
                val len = appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
                bmp to len
            }.onSuccess { (bmp, len) ->
                setCompressorSource(bmp, "Selected Image", if (len > 0) len else null)
            }.onFailure {
                toast("Could not load image: ${it.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    private fun setCompressorSource(bmp: Bitmap, label: String, knownSize: Long? = null) {
        viewModelScope.launch {
            val score = ImageEngine.measureSharpness(bmp)
            val est = knownSize ?: ImageEngine.encodeBitmap(bmp, 92, CompressFormatOption.JPEG).size.toLong()
            _ui.update {
                it.copy(
                    compressor = it.compressor.copy(
                        sourceBitmap = bmp,
                        sourceBytesEstimate = est,
                        sourceLabel = label,
                        sharpnessScore = score,
                        result = null,
                        resultPreview = null
                    )
                )
            }
        }
    }

    fun updateCompressorTarget(value: Int) {
        _ui.update { it.copy(compressor = it.compressor.copy(targetValue = value.coerceIn(1, 5000))) }
    }

    fun updateCompressorUnit(unit: SizeUnit) {
        _ui.update { it.copy(compressor = it.compressor.copy(targetUnit = unit)) }
    }

    fun updateCompressorFormat(format: CompressFormatOption) {
        _ui.update { it.copy(compressor = it.compressor.copy(format = format)) }
    }

    fun toggleCompressorSharpen(enabled: Boolean) {
        _ui.update { it.copy(compressor = it.compressor.copy(sharpenFirst = enabled)) }
    }

    fun toggleCompressorSplitView(split: Boolean) {
        _ui.update { it.copy(compressor = it.compressor.copy(useSplitView = split)) }
    }

    fun runCompression() {
        val state = _ui.value.compressor
        val src = state.sourceBitmap ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Compressing to ${state.targetValue} ${state.targetUnit.label}...") }
            runCatching {
                val working = if (state.sharpenFirst) ImageEngine.applyUnsharpMask(src, 0.85f) else src
                val targetBytes = when (state.targetUnit) {
                    SizeUnit.KB -> state.targetValue.toLong() * 1024L
                    SizeUnit.MB -> state.targetValue.toLong() * 1024L * 1024L
                }
                val rawResult = ImageEngine.compressToTargetBytes(working, targetBytes, state.format)
                val finalBytes = if (state.format == CompressFormatOption.JPEG && !rawResult.padded) {
                    ProImageEngine.injectJpegDpi(rawResult.bytes, 300)
                } else rawResult.bytes
                val result = rawResult.copy(bytes = finalBytes)
                val preview = ImageEngine.decodeBytes(result.bytes, 1400)
                result to preview
            }.onSuccess { (res, preview) ->
                _ui.update {
                    it.copy(
                        busyMessage = null,
                        compressor = it.compressor.copy(result = res, resultPreview = preview)
                    )
                }
                toast("Done! ${ImageEngine.formatBytes(res.bytes.size.toLong())} (${res.width}×${res.height}, Q${res.quality})")
            }.onFailure { err ->
                _ui.update { it.copy(busyMessage = null) }
                toast("Compression error: ${err.message}")
            }
        }
    }

    fun saveCompressedToGallery() {
        val state = _ui.value.compressor
        val res = state.result ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Saving compressed image...") }
            val name = "orbit_${state.targetValue}${state.targetUnit.label.lowercase()}_${System.currentTimeMillis()}.${res.format.extension}"
            ImageEngine.saveBytesToGallery(appContext, res.bytes, name, res.format.mimeType)
                .onSuccess { toast("Saved to Pictures/OrbitScan/$name") }
                .onFailure { toast("Save failed: ${it.message}") }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    fun shareCompressedImage() {
        val state = _ui.value.compressor
        val res = state.result ?: return
        viewModelScope.launch {
            val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "orbit_${state.targetValue}${state.targetUnit.label.lowercase()}.${res.format.extension}")
            file.writeBytes(res.bytes)
            DocumentExporters.shareFile(appContext, file, res.format.mimeType, "Share Compressed Image")
        }
    }

    // ---- PDF Maker ----
    fun addUrisToPdfMaker(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Adding ${uris.size} page(s)...") }
            runCatching {
                uris.mapIndexed { idx, uri ->
                    PdfMakerPage(
                        id = "${System.currentTimeMillis()}_${idx}_${(100..999).random()}",
                        label = "Page ${_ui.value.pdfMaker.pages.size + idx + 1}",
                        bitmap = ImageEngine.decodeUri(appContext, uri, 1600)
                    )
                }
            }.onSuccess { added ->
                _ui.update {
                    it.copy(
                        busyMessage = null,
                        pdfMaker = it.pdfMaker.copy(pages = it.pdfMaker.pages + added)
                    )
                }
                toast("Added ${added.size} page(s)")
            }.onFailure {
                _ui.update { it.copy(busyMessage = null) }
                toast("Could not add pages: ${it.message}")
            }
        }
    }

    fun movePdfPage(index: Int, delta: Int) {
        val pages = _ui.value.pdfMaker.pages
        val target = index + delta
        if (target !in pages.indices) return
        val mutable = pages.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        _ui.update { it.copy(pdfMaker = it.pdfMaker.copy(pages = mutable)) }
    }

    fun removePdfPage(id: String) {
        _ui.update {
            it.copy(pdfMaker = it.pdfMaker.copy(pages = it.pdfMaker.pages.filterNot { p -> p.id == id }))
        }
    }

    fun setPdfPageSize(size: PdfPageSize) {
        _ui.update { it.copy(pdfMaker = it.pdfMaker.copy(pageSize = size)) }
    }

    fun setPdfLandscape(landscape: Boolean) {
        _ui.update { it.copy(pdfMaker = it.pdfMaker.copy(landscape = landscape)) }
    }

    fun buildAndSharePdfMaker() {
        val state = _ui.value.pdfMaker
        if (state.pages.isEmpty()) return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Creating ${state.pages.size}-page PDF...") }
            runCatching {
                val (docTitle, _) = ImageEngine.formatTimestamp()
                val file = DocumentExporters.exportPagesToPdf(
                    context = appContext,
                    pages = state.pages.map { it.bitmap },
                    title = docTitle,
                    pageSize = state.pageSize,
                    landscape = state.landscape
                )
                DocumentExporters.shareFile(appContext, file, "application/pdf", "Share PDF")
                file
            }.onSuccess {
                toast("Created ${it.name}")
            }.onFailure {
                toast("PDF error: ${it.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    // ---- ID & Passport Photo Studio ----
    fun pickPhotoForId(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Loading portrait...") }
            runCatching {
                val bmp = ImageEngine.decodeUri(appContext, uri, 1800)
                val cropped = ImageEngine.cropToPassportPreset(
                    bmp,
                    _ui.value.idPhoto.selectedPreset,
                    _ui.value.idPhoto.zoom,
                    _ui.value.idPhoto.offsetY,
                    _ui.value.idPhoto.bgColorInt
                )
                bmp to cropped
            }.onSuccess { (src, crop) ->
                _ui.update {
                    it.copy(
                        busyMessage = null,
                        idPhoto = it.idPhoto.copy(sourceBitmap = src, resultBitmap = crop, printSheetBitmap = null)
                    )
                }
            }.onFailure {
                _ui.update { it.copy(busyMessage = null) }
                toast("Failed to load portrait")
            }
        }
    }

    fun updateIdPreset(preset: PassportPreset) {
        _ui.update { it.copy(idPhoto = it.idPhoto.copy(selectedPreset = preset, printSheetBitmap = null)) }
        recomputeIdPhoto()
    }

    fun updateIdFraming(zoom: Float, offsetY: Float, bgColorInt: Int = _ui.value.idPhoto.bgColorInt) {
        _ui.update {
            it.copy(idPhoto = it.idPhoto.copy(zoom = zoom, offsetY = offsetY, bgColorInt = bgColorInt, printSheetBitmap = null))
        }
        recomputeIdPhoto()
    }

    private fun recomputeIdPhoto() {
        val state = _ui.value.idPhoto
        val src = state.sourceBitmap ?: return
        viewModelScope.launch {
            val cropped = ImageEngine.cropToPassportPreset(src, state.selectedPreset, state.zoom, state.offsetY, state.bgColorInt)
            _ui.update { it.copy(idPhoto = it.idPhoto.copy(resultBitmap = cropped)) }
        }
    }

    fun generateIdPrintSheet() {
        val state = _ui.value.idPhoto
        val photo = state.resultBitmap ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Tiling 4×6 print sheet...") }
            val sheet = ImageEngine.buildPassportPrintSheet(photo, state.selectedPreset)
            _ui.update { it.copy(busyMessage = null, idPhoto = it.idPhoto.copy(printSheetBitmap = sheet)) }
            toast("Generated 300 DPI 4×6 print sheet")
        }
    }

    fun saveIdPhotoToGallery(sheet: Boolean) {
        val state = _ui.value.idPhoto
        val bmp = if (sheet) state.printSheetBitmap else state.resultBitmap
        if (bmp == null) return
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Saving photo...") }
            val bytes = ImageEngine.encodeBitmap(bmp, 96, CompressFormatOption.JPEG)
            val suffix = if (sheet) "4x6_sheet" else "300dpi"
            val name = "orbit_${state.selectedPreset.id}_${suffix}.jpg"
            ImageEngine.saveBytesToGallery(appContext, bytes, name, "image/jpeg")
                .onSuccess { toast("Saved $name to Pictures/OrbitScan") }
                .onFailure { toast("Save failed: ${it.message}") }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    // ---- Office & Extraction Studio ----
    fun pickImageForOffice(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Reading document image...") }
            runCatching {
                ImageEngine.decodeUri(appContext, uri, 1600)
            }.onSuccess { bmp ->
                extractForOffice(bmp, "Scanned Document")
            }.onFailure {
                _ui.update { it.copy(busyMessage = null) }
                toast("Could not load image")
            }
        }
    }

    fun extractSampleForOffice() {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Preparing sample preview...") }
            val bmp = ImageEngine.decodeDrawable(appContext, SAMPLE_DOC_RES, 1600)
            extractForOffice(bmp, "Invoice Summary")
        }
    }

    private fun extractForOffice(bmp: Bitmap, title: String, docId: Long? = null) {
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Extracting editable preview...") }
            runCatching {
                aiRepository.extractDocument(bmp, title)
            }.onSuccess { extracted ->
                val combined = extracted.paragraphs.joinToString("\n\n")
                _ui.update {
                    it.copy(
                        busyMessage = null,
                        office = OfficeStudioState(
                            sourceBitmap = bmp,
                            sourceTitle = title,
                            extracted = extracted,
                            editableTitle = extracted.title,
                            editableBody = combined
                        )
                    )
                }
                if (docId != null) {
                    documents.value.find { it.id == docId }?.let { d ->
                        repository.updateDocument(d.copy(extractedText = combined))
                    }
                }
                toast("Extracted sample preview (ready to edit & export)")
            }.onFailure {
                _ui.update { it.copy(busyMessage = null) }
                toast("Extraction error: ${it.message}")
            }
        }
    }

    fun updateOfficeEdits(title: String, body: String) {
        _ui.update {
            it.copy(office = it.office.copy(editableTitle = title, editableBody = body))
        }
    }

    private fun currentEditableExtracted(): ExtractedDoc? {
        val st = _ui.value.office
        val base = st.extracted ?: return null
        val paras = st.editableBody.split(Regex("\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        return base.copy(
            title = st.editableTitle.ifBlank { st.sourceTitle },
            paragraphs = paras.ifEmpty { base.paragraphs }
        )
    }

    fun exportOfficeFormat(format: String) {
        val st = _ui.value.office
        val extracted = currentEditableExtracted() ?: run {
            toast("Pick or scan a document image first")
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(busyMessage = "Generating ${format.uppercase()}...") }
            runCatching {
                val (file, mime) = when (format) {
                    "docx" -> DocumentExporters.exportToDocx(appContext, extracted, st.sourceBitmap, extracted.title) to
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    "xlsx" -> DocumentExporters.exportToXlsx(appContext, extracted, extracted.title) to
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    "pptx" -> DocumentExporters.exportToPptx(appContext, extracted, extracted.title) to
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                    "slide-pdf" -> DocumentExporters.exportSlidesToPdf(appContext, extracted, st.sourceBitmap, extracted.title) to
                        "application/pdf"
                    else -> DocumentExporters.exportReportToPdf(appContext, extracted, st.sourceBitmap, extracted.title) to
                        "application/pdf"
                }
                DocumentExporters.shareFile(appContext, file, mime, "Share ${format.uppercase()}")
                file
            }.onSuccess {
                toast("Exported ${it.name}")
            }.onFailure { err ->
                Log.e("OrbitScan", "Export $format failed", err)
                toast("Export failed: ${err.message}")
            }
            _ui.update { it.copy(busyMessage = null) }
        }
    }

    fun updateGeminiApiKey(key: String) {
        viewModelScope.launch {
            settingsStore.setGeminiApiKey(key)
            toast("Gemini API key saved")
        }
    }

    fun updateAiInput(text: String) {
        _ui.update { it.copy(aiAssistant = it.aiAssistant.copy(inputText = text)) }
    }

    fun sendAiMessage() {
        val prompt = _ui.value.aiAssistant.inputText.trim()
        if (prompt.isEmpty()) return
        val apiKey = _ui.value.prefs.geminiApiKey
        if (apiKey.isBlank()) {
            toast("Please enter and save your Gemini API key first.")
            return
        }

        val userMsg = ChatMessage(sender = ChatSender.USER, text = prompt)
        _ui.update {
            it.copy(
                aiAssistant = it.aiAssistant.copy(
                    messages = it.aiAssistant.messages + userMsg,
                    inputText = "",
                    isGenerating = true
                )
            )
        }

        viewModelScope.launch {
            runCatching {
                val history = _ui.value.aiAssistant.messages.dropLast(1)
                GeminiChatEngine.sendMessage(apiKey, history, prompt)
            }.onSuccess { reply ->
                val aiMsg = ChatMessage(sender = ChatSender.GEMINI, text = reply)
                _ui.update {
                    it.copy(
                        aiAssistant = it.aiAssistant.copy(
                            messages = it.aiAssistant.messages + aiMsg,
                            isGenerating = false
                        )
                    )
                }
            }.onFailure { err ->
                Log.e("OrbitScan", "Gemini chat error", err)
                val errMsg = ChatMessage(sender = ChatSender.SYSTEM, text = "Error: ${err.localizedMessage ?: err.toString()}")
                _ui.update {
                    it.copy(
                        aiAssistant = it.aiAssistant.copy(
                            messages = it.aiAssistant.messages + errMsg,
                            isGenerating = false
                        )
                    )
                }
                toast("AI Error: ${err.message}")
            }
        }
    }

    fun clearAiChat() {
        _ui.update {
            it.copy(
                aiAssistant = AiAssistantState(
                    messages = listOf(
                        ChatMessage(sender = ChatSender.GEMINI, text = "Chat cleared. Ask me anything!")
                    )
                )
            )
        }
    }
}
