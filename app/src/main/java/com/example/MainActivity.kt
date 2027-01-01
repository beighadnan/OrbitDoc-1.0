package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.BottomTab
import com.example.data.CameraMode
import com.example.ui.components.BusyOverlay
import com.example.ui.screens.BuyMeACoffeeAdDialog
import com.example.ui.screens.CameraScannerScreen
import com.example.ui.screens.DocsLibraryScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MeSettingsScreen
import com.example.ui.screens.ProSuiteScreen
import com.example.ui.screens.ScanEditorScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.OrbitScanTheme
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.OrbitScanViewModel
import com.example.viewmodel.ProSuiteViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OrbitScanRoot()
        }
    }
}

@Composable
private fun OrbitScanRoot(
    vm: OrbitScanViewModel = viewModel(),
    proVm: ProSuiteViewModel = viewModel()
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val proUi by proVm.state.collectAsStateWithLifecycle()
    val allDocs by vm.documents.collectAsStateWithLifecycle()
    val filteredDocs by vm.filteredDocuments.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var proSuiteOpen by remember { mutableStateOf(false) }
    var pdfEditorOpen by remember { mutableStateOf(false) }
    var showAd by remember { mutableStateOf(true) }

    val homeImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.importUrisToEditor(uris, CameraMode.DOCS)
        }
    }

    LaunchedEffect(ui.toastMessage) {
        val msg = ui.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearToast()
    }
    LaunchedEffect(proUi.toastMessage) {
        val msg = proUi.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        proVm.clearToast()
    }

    OrbitScanTheme(darkTheme = ui.prefs.useDarkTheme) {
        val openDoc = ui.openDocId?.let { id -> allDocs.find { it.id == id } }
        val hasFullscreenOverlay = ui.cameraOpen || ui.editorSession != null || proSuiteOpen || pdfEditorOpen

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    if (!hasFullscreenOverlay) {
                        SnackbarHost(snackbarHostState)
                    }
                },
                floatingActionButton = {
                    if (!ui.cameraOpen && ui.editorSession == null && openDoc == null && !proSuiteOpen) {
                        FloatingActionButton(
                            onClick = { vm.openCamera(CameraMode.DOCS) },
                            shape = CircleShape,
                            containerColor = TealPrimary,
                            contentColor = Color.White,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("fab_scan_document")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Scan Document",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!ui.cameraOpen && ui.editorSession == null && openDoc == null && !proSuiteOpen) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            BottomTab.entries.forEach { tab ->
                                val selected = ui.activeTab == tab
                                val icon = when (tab) {
                                    BottomTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                                    BottomTab.DOCS -> if (selected) Icons.Rounded.Description else Icons.Outlined.Description
                                    BottomTab.TOOLS -> if (selected) Icons.Rounded.GridView else Icons.Outlined.GridView
                                    BottomTab.ME -> if (selected) Icons.Rounded.Person else Icons.Outlined.PersonOutline
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { vm.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = TealPrimary,
                                        selectedTextColor = TealPrimary,
                                        indicatorColor = TealContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (ui.activeTab) {
                        BottomTab.HOME -> HomeScreen(
                            searchQuery = ui.searchQuery,
                            docs = filteredDocs,
                            selectedIds = ui.selectedDocIds,
                            onSearchChange = vm::updateSearch,
                            onOpenCamera = vm::openCamera,
                            onImportPhotos = {
                                homeImportLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenTools = vm::selectToolsTab,
                            onOpenProSuite = { proSuiteOpen = true },
                            onTrySample = vm::loadSampleScanIntoEditor,
                            onOpenDoc = vm::openDocument,
                            onToggleSelect = vm::toggleSelectDoc,
                            onDeleteSelected = vm::deleteSelectedDocuments,
                            onOpenPdfEditor = { pdfEditorOpen = true }
                        )
                        BottomTab.DOCS -> DocsLibraryScreen(
                            docs = filteredDocs,
                            selectedIds = ui.selectedDocIds,
                            onOpenDoc = vm::openDocument,
                            onToggleSelect = vm::toggleSelectDoc,
                            onDeleteSelected = vm::deleteSelectedDocuments,
                            onTrySample = vm::loadSampleScanIntoEditor,
                            onScanNow = { vm.openCamera(CameraMode.DOCS) }
                        )
                        BottomTab.TOOLS -> ToolsScreen(
                            activeSubTab = ui.activeToolsTab,
                            compressor = ui.compressor,
                            pdfMaker = ui.pdfMaker,
                            idPhoto = ui.idPhoto,
                            office = ui.office,
                            aiAssistant = ui.aiAssistant,
                            currentApiKey = ui.prefs.geminiApiKey,
                            aiNotice = vm.aiRepository.statusNotice,
                            onSelectSubTab = vm::selectToolsTab,
                            onPickCompressorUri = vm::pickImageForCompressor,
                            onLoadSampleCompressor = vm::loadSampleIntoCompressor,
                            onCompressorTargetChange = vm::updateCompressorTarget,
                            onCompressorUnitChange = vm::updateCompressorUnit,
                            onCompressorFormatChange = vm::updateCompressorFormat,
                            onToggleSharpenFirst = vm::toggleCompressorSharpen,
                            onToggleSplitView = vm::toggleCompressorSplitView,
                            onRunCompression = vm::runCompression,
                            onSaveCompressed = vm::saveCompressedToGallery,
                            onShareCompressed = vm::shareCompressedImage,
                            onAddPdfUris = vm::addUrisToPdfMaker,
                            onMovePdfPage = vm::movePdfPage,
                            onRemovePdfPage = vm::removePdfPage,
                            onPdfSizeChange = vm::setPdfPageSize,
                            onPdfLandscapeChange = vm::setPdfLandscape,
                            onBuildPdf = vm::buildAndSharePdfMaker,
                            onPickIdPhotoUri = vm::pickPhotoForId,
                            onSelectIdPreset = vm::updateIdPreset,
                            onUpdateIdFraming = vm::updateIdFraming,
                            onBuildIdSheet = vm::generateIdPrintSheet,
                            onSaveIdPhoto = vm::saveIdPhotoToGallery,
                            onPickOfficeUri = vm::pickImageForOffice,
                            onExtractSampleOffice = vm::extractSampleForOffice,
                            onUpdateOfficeEdits = vm::updateOfficeEdits,
                            onExportOffice = vm::exportOfficeFormat,
                            onSaveApiKey = vm::updateGeminiApiKey,
                            onAiInputChanged = vm::updateAiInput,
                            onSendAiMessage = vm::sendAiMessage,
                            onClearAiChat = vm::clearAiChat
                        )
                        BottomTab.ME -> MeSettingsScreen(
                            prefs = ui.prefs,
                            savedDocCount = allDocs.size,
                            aiNotice = vm.aiRepository.statusNotice,
                            onToggleAutoSharpen = vm::setAutoSharpen,
                            onSetDefaultTargetKb = vm::setDefaultTargetKb,
                            onSetWorkerUrl = vm::setWorkerUrl,
                            onToggleDarkTheme = vm::setDarkTheme,
                            onDeleteAllScans = vm::deleteAllScans
                        )
                    }

                    // Document Detail Overlay
                    AnimatedVisibility(visible = openDoc != null, enter = fadeIn(), exit = fadeOut()) {
                        if (openDoc != null) {
                            DocumentDetailScreen(
                                doc = openDoc,
                                onBack = vm::closeDocument,
                                onDelete = { vm.deleteDocument(openDoc) },
                                onExportPdf = { vm.exportDocToPdf(openDoc) },
                                onSaveGallery = { idx -> vm.saveDocPageToGallery(openDoc, idx) },
                                onSharpen = { vm.sharpenDocumentPage(openDoc) },
                                onSendToCompressor = { vm.sendDocToCompressor(openDoc) },
                                onSendToPdfMaker = { vm.sendDocToPdfMaker(openDoc) },
                                onOpenOfficeStudio = { vm.sendDocToOfficeStudio(openDoc) }
                            )
                        }
                    }
                }
            }

            // Fullscreen Camera Scanner Overlay
            AnimatedVisibility(visible = ui.cameraOpen, enter = fadeIn(), exit = fadeOut()) {
                CameraScannerScreen(
                    initialMode = ui.cameraMode,
                    autoSharpenEnabled = ui.prefs.autoSharpenOnCapture,
                    onToggleAutoSharpen = vm::setAutoSharpen,
                    onClose = vm::closeCamera,
                    onCaptured = vm::onCapturedBitmaps
                )
            }

            // Fullscreen Post-Capture Scan Editor Overlay
            AnimatedVisibility(visible = ui.editorSession != null, enter = fadeIn(), exit = fadeOut()) {
                ui.editorSession?.let { session ->
                    ScanEditorScreen(
                        session = session,
                        hasWorkerUrl = ui.prefs.workerUrl.isNotBlank(),
                        onBack = vm::closeEditor,
                        onRetake = vm::retakeFromEditor,
                        onRotateLeft = vm::rotateEditorPageLeft,
                        onApplyFilter = vm::applyEditorFilter,
                        onCropApply = vm::cropEditorPage,
                        onWorkerDeblur = vm::runWorkerDeblurInEditor,
                        onShadowRemove = vm::applyShadowRemovalInEditor,
                        onInkBoost = vm::applyInkBoostInEditor,
                        onSplitBook = vm::splitBookSpreadInEditor,
                        onDeletePage = vm::deleteEditorPage,
                        onSelectPage = vm::setEditorActiveIndex,
                        onConfirm = vm::confirmEditorSession
                    )
                }
            }

            // Fullscreen Pro Suite Overlay
            AnimatedVisibility(visible = proSuiteOpen, enter = fadeIn(), exit = fadeOut()) {
                ProSuiteScreen(
                    state = proUi,
                    vm = proVm,
                    onBack = { proSuiteOpen = false }
                )
            }

            // Fullscreen PDF Editor & Sign Studio Overlay
            AnimatedVisibility(visible = pdfEditorOpen, enter = fadeIn(), exit = fadeOut()) {
                com.example.pdfeditor.PdfEditorApp(
                    onExitApp = { pdfEditorOpen = false }
                )
            }

            // Overlay SnackbarHost so feedback is visible above Camera, Editor, and Pro Suite
            if (hasFullscreenOverlay) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                )
            }

            // Global Busy Overlay
            BusyOverlay(ui.busyMessage)

            // Opening "Buy me a coffee" Ad overlay with Skip button
            AnimatedVisibility(visible = showAd, enter = fadeIn(), exit = fadeOut()) {
                BuyMeACoffeeAdDialog(onSkip = { showAd = false })
            }
        }
    }
}
