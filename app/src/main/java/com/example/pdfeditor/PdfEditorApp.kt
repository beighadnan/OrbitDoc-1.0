package com.example.pdfeditor

import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.CreateSignatureLandscapeDialog
import com.example.ui.screens.SignaturePickerSheet
import com.example.ui.screens.SignatureRepository
import com.example.ui.screens.DraggableResizableImageOverlay
import com.example.ui.screens.findActivity
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfEditorApp(
    aiEndpoint: String = "https://your-backend.example.com/api/study-assistant",
    onExitApp: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiService = remember { StudyAssistantService(aiEndpoint) }
    var activeFile by remember { mutableStateOf<File?>(null) }
    var engine by remember { mutableStateOf<PdfEngine?>(null) }
    var recentFiles by remember { mutableStateOf(PdfFileManager.loadRecent(context)) }
    var openSignatureAfterLoad by remember { mutableStateOf(false) }

    val openPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        PdfFileManager.recordRecent(context, uri)
        recentFiles = PdfFileManager.loadRecent(context)
        scope.launch {
            val file = PdfFileManager.copyUriToWorkingFile(context, uri)
            engine?.close()
            activeFile = file
            engine = PdfEngine(file)
        }
    }

    if (activeFile == null || engine == null) {
        HomePickerScreen(
            recentFiles = recentFiles,
            onOpenPdfClick = { launchSig ->
                openSignatureAfterLoad = launchSig
                openPdfLauncher.launch(arrayOf("application/pdf"))
            },
            onOpenRecent = { recent ->
                openSignatureAfterLoad = false
                val uri = Uri.parse(recent.uriString)
                scope.launch {
                    val file = PdfFileManager.copyUriToWorkingFile(context, uri)
                    engine?.close()
                    activeFile = file
                    engine = PdfEngine(file)
                }
            },
            onBack = onExitApp
        )
    } else {
        PdfViewerEditorScreen(
            pdfFile = activeFile!!,
            engine = engine!!,
            aiService = aiService,
            autoOpenSignatureSheet = openSignatureAfterLoad,
            onExit = {
                engine?.close()
                engine = null
                activeFile = null
                openSignatureAfterLoad = false
            }
        )
    }
}

@Composable
private fun HomePickerScreen(
    recentFiles: List<RecentPdf>,
    onOpenPdfClick: (launchSignature: Boolean) -> Unit,
    onOpenRecent: (RecentPdf) -> Unit,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF7F8FA)).padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("PDF Editor & Sign Studio", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                modifier = Modifier.weight(1f).clickable { onOpenPdfClick(false) },
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFFE53935))
                    Spacer(Modifier.height(8.dp))
                    Text("Edit PDF", fontWeight = FontWeight.SemiBold)
                    Text("Open, annotate & export", fontSize = 12.sp, color = Color.Gray)
                }
            }
            Card(
                modifier = Modifier.weight(1f).clickable { onOpenPdfClick(true) },
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Icon(Icons.Default.Draw, contentDescription = null, tint = Color(0xFFE53935))
                    Spacer(Modifier.height(8.dp))
                    Text("PDF Signature", fontWeight = FontWeight.SemiBold)
                    Text("Draw, type or import", fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Recent", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(recentFiles) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenRecent(item) },
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFE53935))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.displayName, maxLines = 1, fontWeight = FontWeight.Medium)
                            Text("${(item.sizeBytes / 1024)} KB", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfViewerEditorScreen(
    pdfFile: File,
    engine: PdfEngine,
    aiService: StudyAssistantService,
    autoOpenSignatureSheet: Boolean,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val pageCount = engine.pageCount
    val currentPageIndex by remember { derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) } }

    var overlays by remember { mutableStateOf<List<PageOverlay>>(emptyList()) }
    val undoStack = remember { mutableStateListOf<List<PageOverlay>>() }
    var selectedOverlayId by remember { mutableStateOf<String?>(null) }
    fun mutateOverlays(transform: (List<PageOverlay>) -> List<PageOverlay>) {
        undoStack.add(overlays)
        overlays = transform(overlays)
    }

    var viewSettings by remember { mutableStateOf(ViewSettings()) }
    var activeBottomTab by remember { mutableStateOf(BottomTab.READ) }
    var annotateTool by remember { mutableStateOf(AnnotateTool.NONE) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var activeToolsTab by remember { mutableStateOf(ToolsSheetTab.TOOLS) }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showPageJumpDialog by remember { mutableStateOf(false) }
    var showThumbnailsSheet by remember { mutableStateOf(false) }
    var showOffersDialog by remember { mutableStateOf(false) }
    var showExtractPagesDialog by remember { mutableStateOf(false) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var showAddCommentAt by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    var resultModal by remember { mutableStateOf<Pair<String, String>?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var savedSignatures by remember { mutableStateOf(SignatureRepository.loadAll(context, SignatureKind.SIGNATURE)) }
    var savedInitials by remember { mutableStateOf(SignatureRepository.loadAll(context, SignatureKind.INITIALS)) }
    var showSignaturePicker by remember { mutableStateOf(autoOpenSignatureSheet) }
    var creatingSignatureKind by remember { mutableStateOf<SignatureKind?>(null) }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) instance?.language = Locale.getDefault()
        }
        instance
    }
    DisposableEffect(Unit) { onDispose { tts.stop(); tts.shutdown() } }

    LaunchedEffect(viewSettings.keepScreenOn) {
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        if (viewSettings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    val saveAsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val out = File(context.cacheDir, "exports/saved_${System.currentTimeMillis()}.pdf")
            engine.exportFlattenedPdf(out, overlays, viewSettings.pageRotationDegrees)
            context.contentResolver.openOutputStream(uri)?.use { dest -> out.inputStream().use { it.copyTo(dest) } }
            statusMessage = "Saved PDF successfully."
        }
    }
    val insertImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openInputStream(uri)?.use { s ->
            android.graphics.BitmapFactory.decodeStream(s)?.let { bmp ->
                mutateOverlays { it + PageOverlay.ImageOverlay(pageIndex = currentPageIndex, bitmap = bmp) }
            }
        }
    }

    val colorMatrixFilter = remember(viewSettings.nightMode, viewSettings.readingSepia) {
        when {
            viewSettings.nightMode -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            viewSettings.readingSepia -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.95f, 0f, 0f, 0f, 10f,
                        0f, 0.88f, 0f, 0f, 5f,
                        0f, 0f, 0.72f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            else -> null
        }
    }

    Scaffold(
        topBar = {
            if (activeBottomTab != BottomTab.READ || selectedOverlayId != null) {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    selectedOverlayId = null
                                    val saved = File(context.cacheDir, "exports/committed_${pdfFile.name}")
                                    engine.exportFlattenedPdf(saved, overlays, viewSettings.pageRotationDegrees)
                                    Toast.makeText(context, "Changes saved", Toast.LENGTH_SHORT).show()
                                    onExit()
                                }
                            }
                        ) {
                            Text("Done", color = Color(0xFF2563EB), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        }
                    },
                    actions = {
                        IconButton(
                            enabled = undoStack.isNotEmpty(),
                            onClick = {
                                val prev = undoStack.removeLastOrNull() ?: return@IconButton
                                overlays = prev
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(onClick = { showOffersDialog = true }) {
                            Icon(Icons.Outlined.LocalOffer, contentDescription = "Offers")
                        }
                        Box(
                            modifier = Modifier
                                .border(1.5.dp, Color.DarkGray, RoundedCornerShape(4.dp))
                                .clickable { showPageJumpDialog = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("${currentPageIndex + 1}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        IconButton(onClick = {
                            val currentRot = viewSettings.pageRotationDegrees[currentPageIndex] ?: 0
                            val updated = viewSettings.pageRotationDegrees + (currentPageIndex to (currentRot + 90) % 360)
                            viewSettings = viewSettings.copy(pageRotationDegrees = updated)
                        }) {
                            Icon(Icons.Outlined.CropFree, contentDescription = "Rotate page")
                        }
                        IconButton(onClick = { showThumbnailsSheet = true }) {
                            Icon(Icons.Outlined.ViewList, contentDescription = "Page thumbnails")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                val shareOut = File(context.cacheDir, "exports/shared_${pdfFile.name}")
                                engine.exportFlattenedPdf(shareOut, overlays, viewSettings.pageRotationDegrees)
                                PdfFileManager.sharePdf(context, shareOut)
                            }
                        }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share")
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(text = { Text("Save As PDF") }, onClick = {
                                    showMoreMenu = false; saveAsLauncher.launch("edited_${pdfFile.name}")
                                })
                                DropdownMenuItem(text = { Text("Print") }, onClick = {
                                    showMoreMenu = false
                                    scope.launch {
                                        val printOut = File(context.cacheDir, "exports/print_${pdfFile.name}")
                                        engine.exportFlattenedPdf(printOut, overlays, viewSettings.pageRotationDegrees)
                                        PdfFileManager.printPdf(context, printOut)
                                    }
                                })
                                DropdownMenuItem(text = { Text("Read Aloud (TTS)") }, onClick = {
                                    showMoreMenu = false
                                    scope.launch {
                                        val text = PdfBoxOperations.extractText(pdfFile, currentPageIndex + 1, currentPageIndex + 1)
                                        if (text.isNotBlank()) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pdf_tts")
                                    }
                                })
                                DropdownMenuItem(text = { Text("Document Info") }, onClick = {
                                    showMoreMenu = false
                                    resultModal = "Document Info" to "File: ${pdfFile.name}\nPages: $pageCount\nSize: ${pdfFile.length() / 1024} KB"
                                })
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            Column {
                if (activeBottomTab == BottomTab.EDIT) {
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFFF5F6F8)).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = { showSignaturePicker = true }) { Text("Sign") }
                        TextButton(onClick = { showAddTextDialog = true }) { Text("Add Text") }
                        TextButton(onClick = { insertImageLauncher.launch("image/*") }) { Text("Insert Image") }
                    }
                } else if (activeBottomTab == BottomTab.ANNOTATE) {
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFFF5F6F8)).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        FilterChip(selected = annotateTool == AnnotateTool.PEN, onClick = { annotateTool = AnnotateTool.PEN }, label = { Text("Pen") })
                        FilterChip(selected = annotateTool == AnnotateTool.HIGHLIGHT, onClick = { annotateTool = AnnotateTool.HIGHLIGHT }, label = { Text("Highlight") })
                        FilterChip(selected = annotateTool == AnnotateTool.NOTE, onClick = { annotateTool = AnnotateTool.NOTE }, label = { Text("Note") })
                        FilterChip(selected = annotateTool == AnnotateTool.NONE, onClick = { annotateTool = AnnotateTool.NONE }, label = { Text("Pan") })
                    }
                }
                NavigationBar(containerColor = Color.White) {
                    NavigationBarItem(
                        selected = activeBottomTab == BottomTab.EDIT,
                        onClick = { activeBottomTab = BottomTab.EDIT; annotateTool = AnnotateTool.NONE },
                        icon = { Icon(Icons.Outlined.Edit, null) },
                        label = { Text("Edit") }
                    )
                    NavigationBarItem(
                        selected = activeBottomTab == BottomTab.READ,
                        onClick = { activeBottomTab = BottomTab.READ; annotateTool = AnnotateTool.NONE; selectedOverlayId = null },
                        icon = { Icon(Icons.Outlined.MenuBook, null) },
                        label = { Text("Read") }
                    )
                    NavigationBarItem(
                        selected = activeBottomTab == BottomTab.ANNOTATE,
                        onClick = { activeBottomTab = BottomTab.ANNOTATE; annotateTool = AnnotateTool.PEN },
                        icon = { Icon(Icons.Outlined.BorderColor, null) },
                        label = { Text("Annotate") }
                    )
                    NavigationBarItem(
                        selected = activeBottomTab == BottomTab.CONVERT,
                        onClick = {
                            activeBottomTab = BottomTab.CONVERT
                            activeToolsTab = ToolsSheetTab.TOOLS
                            showToolsSheet = true
                        },
                        icon = { Icon(Icons.Outlined.Transform, null) },
                        label = { Text("Convert") }
                    )
                    NavigationBarItem(
                        selected = activeBottomTab == BottomTab.TOOLS,
                        onClick = {
                            activeBottomTab = BottomTab.TOOLS
                            activeToolsTab = ToolsSheetTab.TOOLS
                            showToolsSheet = true
                        },
                        icon = { Icon(Icons.Outlined.GridView, null) },
                        label = { Text("Tools") }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(if (viewSettings.nightMode) Color.Black else Color(0xFFE9ECEF))
                .pointerInput(Unit) { detectTapGestures { selectedOverlayId = null } }
        ) {
            if (viewSettings.horizontalPaging) {
                LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(pageCount) { pageIndex ->
                        PdfPageItem(
                            engine = engine,
                            pageIndex = pageIndex,
                            rotationDegrees = viewSettings.pageRotationDegrees[pageIndex] ?: 0,
                            colorFilter = colorMatrixFilter,
                            overlays = overlays.filter { it.pageIndex == pageIndex },
                            selectedOverlayId = selectedOverlayId,
                            annotateTool = annotateTool,
                            onSelectOverlay = { selectedOverlayId = it },
                            onClearSelection = { selectedOverlayId = null },
                            onMoveOverlay = { id, x, y ->
                                overlays = overlays.map { if (it is PageOverlay.ImageOverlay && it.id == id) it.copy(xFraction = x, yFraction = y) else it }
                            },
                            onResizeOverlay = { id, w ->
                                overlays = overlays.map { if (it is PageOverlay.ImageOverlay && it.id == id) it.copy(widthFraction = w) else it }
                            },
                            onDeleteOverlay = { id -> mutateOverlays { list -> list.filterNot { it.id == id } } },
                            onAddStroke = { stroke -> mutateOverlays { it + stroke } },
                            onTapToAddNote = { x, y -> showAddCommentAt = Triple(pageIndex, x, y) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(if (viewSettings.continuousScroll) 10.dp else 24.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(pageCount) { pageIndex ->
                        PdfPageItem(
                            engine = engine,
                            pageIndex = pageIndex,
                            rotationDegrees = viewSettings.pageRotationDegrees[pageIndex] ?: 0,
                            colorFilter = colorMatrixFilter,
                            overlays = overlays.filter { it.pageIndex == pageIndex },
                            selectedOverlayId = selectedOverlayId,
                            annotateTool = annotateTool,
                            onSelectOverlay = { selectedOverlayId = it },
                            onClearSelection = { selectedOverlayId = null },
                            onMoveOverlay = { id, x, y ->
                                overlays = overlays.map { if (it is PageOverlay.ImageOverlay && it.id == id) it.copy(xFraction = x, yFraction = y) else it }
                            },
                            onResizeOverlay = { id, w ->
                                overlays = overlays.map { if (it is PageOverlay.ImageOverlay && it.id == id) it.copy(widthFraction = w) else it }
                            },
                            onDeleteOverlay = { id -> mutateOverlays { list -> list.filterNot { it.id == id } } },
                            onAddStroke = { stroke -> mutateOverlays { it + stroke } },
                            onTapToAddNote = { x, y -> showAddCommentAt = Triple(pageIndex, x, y) }
                        )
                    }
                }
            }
            statusMessage?.let { msg ->
                Snackbar(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    action = { TextButton(onClick = { statusMessage = null }) { Text("OK") } }
                ) { Text(msg) }
            }
        }
    }

    if (showToolsSheet) {
        ModalBottomSheet(onDismissRequest = { showToolsSheet = false }, containerColor = Color.White, dragHandle = null) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabRow(selectedTabIndex = activeToolsTab.ordinal, modifier = Modifier.weight(1f), containerColor = Color.White) {
                        Tab(activeToolsTab == ToolsSheetTab.TOOLS, { activeToolsTab = ToolsSheetTab.TOOLS }, text = { Text("Tools") })
                        Tab(activeToolsTab == ToolsSheetTab.COMMENTS, { activeToolsTab = ToolsSheetTab.COMMENTS }, text = { Text("Comments") })
                        Tab(activeToolsTab == ToolsSheetTab.FILL_AND_SIGN, { activeToolsTab = ToolsSheetTab.FILL_AND_SIGN }, text = { Text("Fill & Sign") })
                        Tab(activeToolsTab == ToolsSheetTab.VIEW, { activeToolsTab = ToolsSheetTab.VIEW }, text = { Text("View") })
                    }
                    IconButton(onClick = { showToolsSheet = false }) { Icon(Icons.Default.Close, contentDescription = "Close") }
                }
                HorizontalDivider()
                when (activeToolsTab) {
                    ToolsSheetTab.TOOLS -> {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            ToolSection("Export PDF As") {
                                ToolActionTile(Icons.Outlined.PanoramaVertical, "Export as Long Image") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val uri = engine.exportAsLongImage(context, overlays, viewSettings.pageRotationDegrees, pdfFile.nameWithoutExtension)
                                        statusMessage = if (uri != null) "Saved long image to Gallery." else "Export failed."
                                    }
                                }
                                ToolActionTile(Icons.Outlined.Collections, "Images by Page") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val uris = engine.exportImagesByPage(context, overlays, viewSettings.pageRotationDegrees, pdfFile.nameWithoutExtension)
                                        statusMessage = "Exported ${uris.size} page images to Gallery."
                                    }
                                }
                                ToolActionTile(Icons.Outlined.DocumentScanner, "Scanned PDF") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val out = File(context.cacheDir, "exports/scanned_${pdfFile.name}")
                                        engine.exportAsScannedPdf(out, overlays, viewSettings.pageRotationDegrees)
                                        PdfFileManager.sharePdf(context, out)
                                    }
                                }
                            }
                            ToolSection("Extract PDF Content") {
                                ToolActionTile(Icons.Outlined.TextSnippet, "Extract Text") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val text = PdfBoxOperations.extractText(pdfFile)
                                        resultModal = "Extracted Text" to text.ifBlank { "No embedded text found (scanned PDF)." }
                                    }
                                }
                                ToolActionTile(Icons.Outlined.ImageSearch, "Extract Image") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val dir = File(context.cacheDir, "exports/images_${System.currentTimeMillis()}")
                                        val files = PdfBoxOperations.extractImages(pdfFile, dir)
                                        statusMessage = "Extracted ${files.size} embedded images."
                                    }
                                }
                                ToolActionTile(Icons.Outlined.ContentCopy, "Extract Pages") {
                                    showToolsSheet = false
                                    showExtractPagesDialog = true
                                }
                            }
                            ToolSection("Study Assistant") {
                                ToolActionTile(Icons.Outlined.AutoStories, "Study Assistant") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val text = PdfBoxOperations.extractText(pdfFile)
                                        resultModal = "Study Assistant" to aiService.askAboutPdf(text, "Summarize the main requirements and key takeaways.")
                                    }
                                }
                                ToolActionTile(Icons.Outlined.Style, "AI Flashcards") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val text = PdfBoxOperations.extractText(pdfFile)
                                        val cards = aiService.generateFlashcards(text)
                                        resultModal = "AI Flashcards" to cards.joinToString("\n\n") { "Q: ${it.question}\nA: ${it.answer}" }
                                    }
                                }
                                ToolActionTile(Icons.Outlined.Quiz, "AI Quiz") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val text = PdfBoxOperations.extractText(pdfFile)
                                        val quiz = aiService.generateQuiz(text)
                                        resultModal = "AI Quiz" to quiz.joinToString("\n\n") { q ->
                                            "${q.question}\n" + q.options.mapIndexed { idx, opt -> "${idx + 1}. $opt" }.joinToString("\n") +
                                                "\nAnswer: #${q.correctIndex + 1} (${q.explanation})"
                                        }
                                    }
                                }
                                ToolActionTile(Icons.Outlined.MenuBook, "AI Study Guide") {
                                    showToolsSheet = false
                                    scope.launch {
                                        val text = PdfBoxOperations.extractText(pdfFile)
                                        resultModal = "AI Study Guide" to aiService.generateStudyGuide(text)
                                    }
                                }
                            }
                        }
                    }
                    ToolsSheetTab.COMMENTS -> {
                        val comments = overlays.filterIsInstance<PageOverlay.CommentOverlay>()
                        if (comments.isEmpty()) {
                            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                                Text("No comments yet. Use Annotate → Note to add one.", color = Color.Gray)
                            }
                        } else {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                comments.forEach { c ->
                                    ListItem(
                                        headlineContent = { Text(c.noteText) },
                                        supportingContent = { Text("Page ${c.pageIndex + 1}") },
                                        trailingContent = {
                                            IconButton(onClick = { mutateOverlays { list -> list.filterNot { it.id == c.id } } }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete comment")
                                            }
                                        },
                                        modifier = Modifier.clickable {
                                            showToolsSheet = false
                                            scope.launch { listState.animateScrollToItem(c.pageIndex) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    ToolsSheetTab.FILL_AND_SIGN -> {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showToolsSheet = false; showSignaturePicker = true },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Add Signature / Initials") }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    showToolsSheet = false
                                    mutateOverlays { it + PageOverlay.TextOverlay(pageIndex = currentPageIndex, text = "✓") }
                                }) { Text("Checkmark ✓") }
                                OutlinedButton(onClick = {
                                    showToolsSheet = false
                                    mutateOverlays { it + PageOverlay.TextOverlay(pageIndex = currentPageIndex, text = "✗") }
                                }) { Text("Cross ✗") }
                                OutlinedButton(onClick = {
                                    showToolsSheet = false
                                    val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(java.util.Date())
                                    mutateOverlays { it + PageOverlay.TextOverlay(pageIndex = currentPageIndex, text = today) }
                                }) { Text("Date") }
                            }
                        }
                    }
                    ToolsSheetTab.VIEW -> {
                        Column(Modifier.padding(16.dp)) {
                            SwitchRow("Continuous Vertical Scroll", viewSettings.continuousScroll) {
                                viewSettings = viewSettings.copy(continuousScroll = it, horizontalPaging = if (it) false else viewSettings.horizontalPaging)
                            }
                            SwitchRow("Horizontal Page Swipe", viewSettings.horizontalPaging) {
                                viewSettings = viewSettings.copy(horizontalPaging = it, continuousScroll = if (it) false else viewSettings.continuousScroll)
                            }
                            SwitchRow("Night Mode (Invert Colors)", viewSettings.nightMode) {
                                viewSettings = viewSettings.copy(nightMode = it)
                            }
                            SwitchRow("Reading Sepia Tint", viewSettings.readingSepia) {
                                viewSettings = viewSettings.copy(readingSepia = it)
                            }
                            SwitchRow("Keep Screen On", viewSettings.keepScreenOn) {
                                viewSettings = viewSettings.copy(keepScreenOn = it)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignaturePicker) {
        SignaturePickerSheet(
            signatures = savedSignatures,
            initials = savedInitials,
            onDismiss = { showSignaturePicker = false },
            onPick = { saved ->
                showSignaturePicker = false
                val newOverlay = PageOverlay.ImageOverlay(pageIndex = currentPageIndex, bitmap = saved.bitmap)
                mutateOverlays { it + newOverlay }
                selectedOverlayId = newOverlay.id
            },
            onDelete = { item ->
                SignatureRepository.delete(item)
                savedSignatures = SignatureRepository.loadAll(context, SignatureKind.SIGNATURE)
                savedInitials = SignatureRepository.loadAll(context, SignatureKind.INITIALS)
            },
            onCreateNew = { kind ->
                showSignaturePicker = false
                creatingSignatureKind = kind
            }
        )
    }

    creatingSignatureKind?.let { kind ->
        CreateSignatureLandscapeDialog(
            kind = kind,
            onCancel = { creatingSignatureKind = null },
            onCreated = { bmp, cloudSync ->
                creatingSignatureKind = null
                val saved = SignatureRepository.save(context, kind, bmp, cloudSync)
                savedSignatures = SignatureRepository.loadAll(context, SignatureKind.SIGNATURE)
                savedInitials = SignatureRepository.loadAll(context, SignatureKind.INITIALS)
                val overlay = PageOverlay.ImageOverlay(pageIndex = currentPageIndex, bitmap = saved.bitmap)
                mutateOverlays { it + overlay }
                selectedOverlayId = overlay.id
            }
        )
    }

    if (showPageJumpDialog) {
        var input by remember { mutableStateOf("${currentPageIndex + 1}") }
        AlertDialog(
            onDismissRequest = { showPageJumpDialog = false },
            title = { Text("Go to Page (1–$pageCount)") },
            text = { OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val target = input.toIntOrNull()?.minus(1)?.coerceIn(0, pageCount - 1) ?: currentPageIndex
                    showPageJumpDialog = false
                    scope.launch { listState.animateScrollToItem(target) }
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { showPageJumpDialog = false }) { Text("Cancel") } }
        )
    }

    if (showThumbnailsSheet) {
        ModalBottomSheet(onDismissRequest = { showThumbnailsSheet = false }) {
            LazyRow(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(pageCount) { idx ->
                    var thumb by remember(idx) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(idx) { thumb = engine.renderPage(idx, 200, viewSettings.pageRotationDegrees[idx] ?: 0) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            showThumbnailsSheet = false
                            scope.launch { listState.animateScrollToItem(idx) }
                        }
                    ) {
                        Box(
                            Modifier.size(84.dp, 112.dp)
                                .border(if (idx == currentPageIndex) 2.dp else 1.dp, if (idx == currentPageIndex) Color(0xFF2563EB) else Color.LightGray)
                                .background(Color.White)
                        ) {
                            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        }
                        Text("${idx + 1}", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showExtractPagesDialog) {
        var rangeText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showExtractPagesDialog = false },
            title = { Text("Extract Pages (e.g. 1, 3-5)") },
            text = { OutlinedTextField(value = rangeText, onValueChange = { rangeText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val pages = PdfBoxOperations.parsePageSelection(rangeText, pageCount)
                    showExtractPagesDialog = false
                    if (pages.isNotEmpty()) {
                        scope.launch {
                            val out = File(context.cacheDir, "exports/extracted_${pdfFile.name}")
                            PdfBoxOperations.extractPages(pdfFile, pages, out)
                            PdfFileManager.sharePdf(context, out)
                        }
                    } else {
                        statusMessage = "Enter valid page numbers between 1 and $pageCount."
                    }
                }) { Text("Extract") }
            },
            dismissButton = { TextButton(onClick = { showExtractPagesDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddTextDialog) {
        var txt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text("Add Text") },
            text = { OutlinedTextField(value = txt, onValueChange = { txt = it }) },
            confirmButton = {
                TextButton(onClick = {
                    if (txt.isNotBlank()) mutateOverlays { it + PageOverlay.TextOverlay(pageIndex = currentPageIndex, text = txt) }
                    showAddTextDialog = false
                }) { Text("Insert") }
            },
            dismissButton = { TextButton(onClick = { showAddTextDialog = false }) { Text("Cancel") } }
        )
    }

    showAddCommentAt?.let { (pIdx, xFrac, yFrac) ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCommentAt = null },
            title = { Text("Add Comment") },
            text = { OutlinedTextField(value = note, onValueChange = { note = it }) },
            confirmButton = {
                TextButton(onClick = {
                    if (note.isNotBlank()) {
                        mutateOverlays { it + PageOverlay.CommentOverlay(pageIndex = pIdx, xFraction = xFrac, yFraction = yFrac, noteText = note) }
                    }
                    showAddCommentAt = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddCommentAt = null }) { Text("Cancel") } }
        )
    }

    if (showOffersDialog) {
        AlertDialog(
            onDismissRequest = { showOffersDialog = false },
            title = { Text("Upgrade / Offers") },
            text = { Text("Connect your Google Play Billing SKUs here for Pro conversion, OCR, and AI credits.") },
            confirmButton = { TextButton(onClick = { showOffersDialog = false }) { Text("Close") } }
        )
    }

    resultModal?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { resultModal = null },
            title = { Text(title) },
            text = { LazyColumn(Modifier.heightIn(max = 360.dp)) { item { Text(body, fontSize = 13.sp) } } },
            confirmButton = { TextButton(onClick = { resultModal = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun PdfPageItem(
    engine: PdfEngine,
    pageIndex: Int,
    rotationDegrees: Int,
    colorFilter: ColorFilter?,
    overlays: List<PageOverlay>,
    selectedOverlayId: String?,
    annotateTool: AnnotateTool,
    onSelectOverlay: (String) -> Unit,
    onClearSelection: () -> Unit,
    onMoveOverlay: (String, Float, Float) -> Unit,
    onResizeOverlay: (String, Float) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onAddStroke: (PageOverlay.StrokeOverlay) -> Unit,
    onTapToAddNote: (Float, Float) -> Unit
) {
    var pageBitmap by remember(pageIndex, rotationDegrees) { mutableStateOf<Bitmap?>(null) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var liveStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    LaunchedEffect(pageIndex, rotationDegrees) {
        pageBitmap = engine.renderPage(pageIndex, 1080, rotationDegrees)
    }

    val bmp = pageBitmap
    val aspect = if (bmp != null) bmp.width.toFloat() / bmp.height.coerceAtLeast(1) else 0.7f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(Color.White)
            .onSizeChanged { boxSize = it }
            .pointerInput(annotateTool, boxSize) {
                if (annotateTool == AnnotateTool.NOTE) {
                    detectTapGestures { offset ->
                        if (boxSize.width > 0 && boxSize.height > 0) {
                            onTapToAddNote(offset.x / boxSize.width, offset.y / boxSize.height)
                        }
                    }
                } else {
                    detectTapGestures { onClearSelection() }
                }
            }
            .pointerInput(annotateTool, boxSize) {
                if (annotateTool == AnnotateTool.PEN || annotateTool == AnnotateTool.HIGHLIGHT) {
                    detectDragGestures(
                        onDragStart = { start ->
                            if (boxSize.width > 0 && boxSize.height > 0) {
                                liveStroke = listOf(start.x / boxSize.width to start.y / boxSize.height)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            if (boxSize.width > 0 && boxSize.height > 0) {
                                liveStroke = liveStroke + (change.position.x / boxSize.width to change.position.y / boxSize.height)
                            }
                        },
                        onDragEnd = {
                            if (liveStroke.size >= 2) {
                                val isHighlight = annotateTool == AnnotateTool.HIGHLIGHT
                                onAddStroke(
                                    PageOverlay.StrokeOverlay(
                                        pageIndex = pageIndex,
                                        points = liveStroke,
                                        colorArgb = if (isHighlight) android.graphics.Color.YELLOW else android.graphics.Color.RED,
                                        widthFraction = if (isHighlight) 0.032f else 0.005f,
                                        isHighlight = isHighlight
                                    )
                                )
                            }
                            liveStroke = emptyList()
                        },
                        onDragCancel = { liveStroke = emptyList() }
                    )
                }
            }
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF page ${pageIndex + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val drawNormStroke = { pts: List<Pair<Float, Float>>, color: Color, widthFrac: Float, highlight: Boolean ->
                if (pts.size >= 2) {
                    val path = Path().apply {
                        moveTo(pts.first().first * size.width, pts.first().second * size.height)
                        pts.drop(1).forEach { (x, y) -> lineTo(x * size.width, y * size.height) }
                    }
                    drawPath(
                        path = path,
                        color = if (highlight) color.copy(alpha = 0.35f) else color,
                        style = Stroke(width = widthFrac * size.width, cap = if (highlight) StrokeCap.Square else StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            overlays.filterIsInstance<PageOverlay.StrokeOverlay>().forEach { s ->
                drawNormStroke(s.points, Color(s.colorArgb), s.widthFraction, s.isHighlight)
            }
            if (liveStroke.size >= 2) {
                val isHighlight = annotateTool == AnnotateTool.HIGHLIGHT
                drawNormStroke(
                    liveStroke,
                    if (isHighlight) Color.Yellow else Color.Red,
                    if (isHighlight) 0.032f else 0.005f,
                    isHighlight
                )
            }
            overlays.filterIsInstance<PageOverlay.CommentOverlay>().forEach { c ->
                drawCircle(Color(0xFFFFD600), radius = 10.dp.toPx(), center = Offset(c.xFraction * size.width, c.yFraction * size.height))
            }
        }

        overlays.filterIsInstance<PageOverlay.TextOverlay>().forEach { t ->
            Text(
                text = t.text,
                color = Color(t.colorArgb),
                fontSize = t.textSizeSp.sp,
                modifier = Modifier.offset(
                    x = (t.xFraction * boxSize.width / 2.75f).dp,
                    y = (t.yFraction * boxSize.height / 2.75f).dp
                )
            )
        }

        overlays.filterIsInstance<PageOverlay.ImageOverlay>().forEach { imgOverlay ->
            DraggableResizableImageOverlay(
                overlay = imgOverlay,
                pageWidthPx = boxSize.width.toFloat(),
                pageHeightPx = boxSize.height.toFloat(),
                isSelected = imgOverlay.id == selectedOverlayId,
                onSelect = { onSelectOverlay(imgOverlay.id) },
                onMove = { x, y -> onMoveOverlay(imgOverlay.id, x, y) },
                onResize = { w -> onResizeOverlay(imgOverlay.id, w) },
                onDelete = { onDeleteOverlay(imgOverlay.id) }
            )
        }
    }
}

@Composable
private fun ToolSection(title: String, content: @Composable RowScope.() -> Unit) {
    Column {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().background(Color(0xFFF5F6F8), RoundedCornerShape(12.dp)).padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            content = content
        )
    }
}

@Composable
private fun RowScope.ToolActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = Color(0xFF1F2937), modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
