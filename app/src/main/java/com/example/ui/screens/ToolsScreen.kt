package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.FileCompressionRepository
import com.example.viewmodel.CompressionViewModel
import com.example.data.CompressFormatOption
import com.example.data.PASSPORT_PRESETS
import com.example.data.PassportPreset
import com.example.data.PdfPageSize
import com.example.data.QUICK_SIZE_PRESETS
import com.example.data.SizeUnit
import com.example.engine.ImageEngine
import com.example.ui.components.SharpnessBadge
import com.example.ui.components.SplitCompareView
import com.example.ui.theme.CoralPdf
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PptOrange
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.AiAssistantState
import com.example.viewmodel.CompressorState
import com.example.viewmodel.IdPhotoState
import com.example.viewmodel.OfficeStudioState
import com.example.viewmodel.PdfMakerState
import com.example.viewmodel.ToolsSubTab

@Composable
fun ToolsScreen(
    activeSubTab: ToolsSubTab,
    compressor: CompressorState,
    pdfMaker: PdfMakerState,
    idPhoto: IdPhotoState,
    office: OfficeStudioState,
    aiAssistant: AiAssistantState,
    currentApiKey: String,
    aiNotice: String,
    onSelectSubTab: (ToolsSubTab) -> Unit,
    // Compressor
    onPickCompressorUri: (android.net.Uri) -> Unit,
    onLoadSampleCompressor: () -> Unit,
    onCompressorTargetChange: (Int) -> Unit,
    onCompressorUnitChange: (SizeUnit) -> Unit,
    onCompressorFormatChange: (CompressFormatOption) -> Unit,
    onToggleSharpenFirst: (Boolean) -> Unit,
    onToggleSplitView: (Boolean) -> Unit,
    onRunCompression: () -> Unit,
    onSaveCompressed: () -> Unit,
    onShareCompressed: () -> Unit,
    // PDF Maker
    onAddPdfUris: (List<android.net.Uri>) -> Unit,
    onMovePdfPage: (Int, Int) -> Unit,
    onRemovePdfPage: (String) -> Unit,
    onPdfSizeChange: (PdfPageSize) -> Unit,
    onPdfLandscapeChange: (Boolean) -> Unit,
    onBuildPdf: () -> Unit,
    // ID Photo
    onPickIdPhotoUri: (android.net.Uri) -> Unit,
    onSelectIdPreset: (PassportPreset) -> Unit,
    onUpdateIdFraming: (Float, Float, Int) -> Unit,
    onBuildIdSheet: () -> Unit,
    onSaveIdPhoto: (Boolean) -> Unit,
    // Office
    onPickOfficeUri: (android.net.Uri) -> Unit,
    onExtractSampleOffice: () -> Unit,
    onUpdateOfficeEdits: (String, String) -> Unit,
    onExportOffice: (String) -> Unit,
    // AI Assistant
    onSaveApiKey: (String) -> Unit,
    onAiInputChanged: (String) -> Unit,
    onSendAiMessage: () -> Unit,
    onClearAiChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Text(
            text = stringResource(R.string.tools_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)
        )

        // Sub-tab segmented pill bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                ToolsSubTab.entries.forEach { tab ->
                    val active = tab == activeSubTab
                    Surface(
                        color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = if (active) 1.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectSubTab(tab) }
                            .testTag("tools_tab_${tab.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 11.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) TealPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (activeSubTab) {
            ToolsSubTab.COMPRESSOR -> CompressorPane(
                state = compressor,
                onPickUri = onPickCompressorUri,
                onLoadSample = onLoadSampleCompressor,
                onTargetChange = onCompressorTargetChange,
                onUnitChange = onCompressorUnitChange,
                onFormatChange = onCompressorFormatChange,
                onToggleSharpen = onToggleSharpenFirst,
                onToggleSplit = onToggleSplitView,
                onRun = onRunCompression,
                onSave = onSaveCompressed,
                onShare = onShareCompressed
            )
            ToolsSubTab.PDF_MAKER -> PdfMakerPane(
                state = pdfMaker,
                onAddUris = onAddPdfUris,
                onMove = onMovePdfPage,
                onRemove = onRemovePdfPage,
                onSizeChange = onPdfSizeChange,
                onLandscapeChange = onPdfLandscapeChange,
                onBuild = onBuildPdf
            )
            ToolsSubTab.ID_PHOTO -> IdPhotoPane(
                state = idPhoto,
                onPickUri = onPickIdPhotoUri,
                onSelectPreset = onSelectIdPreset,
                onUpdateFraming = onUpdateIdFraming,
                onBuildSheet = onBuildIdSheet,
                onSave = onSaveIdPhoto
            )
            ToolsSubTab.OFFICE -> OfficeStudioPane(
                state = office,
                aiNotice = aiNotice,
                onPickUri = onPickOfficeUri,
                onTrySample = onExtractSampleOffice,
                onUpdateEdits = onUpdateOfficeEdits,
                onExport = onExportOffice
            )
            ToolsSubTab.AI_ASSISTANT -> AiAssistantPane(
                state = aiAssistant,
                currentApiKey = currentApiKey,
                onSaveApiKey = onSaveApiKey,
                onInputChanged = onAiInputChanged,
                onSendMessage = onSendAiMessage,
                onClearChat = onClearAiChat
            )
            ToolsSubTab.MEDIA_COMPRESSOR -> {
                val context = LocalContext.current
                val repository = remember {
                    FileCompressionRepository(
                        context = context.applicationContext,
                        baseUrl = "http://10.0.2.2:8000/"
                    )
                }
                val vm = remember { CompressionViewModel(repository) }
                CompressionScreen(viewModel = vm)
            }
        }
    }
}

@Composable
private fun CompressorPane(
    state: CompressorState,
    onPickUri: (android.net.Uri) -> Unit,
    onLoadSample: () -> Unit,
    onTargetChange: (Int) -> Unit,
    onUnitChange: (SizeUnit) -> Unit,
    onFormatChange: (CompressFormatOption) -> Unit,
    onToggleSharpen: (Boolean) -> Unit,
    onToggleSplit: (Boolean) -> Unit,
    onRun: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickUri(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ToolCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("compressor_pick_button")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                    OutlinedButton(
                        onClick = onLoadSample,
                        modifier = Modifier.height(48.dp).testTag("compressor_sample_button")
                    ) {
                        Text("Sample")
                    }
                }
                if (state.sourceBitmap != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${state.sourceLabel} · ${ImageEngine.formatBytes(state.sourceBytesEstimate)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SharpnessBadge(state.sharpnessScore)
                    }
                }
            }
        }

        item {
            ToolCard {
                Text("Target Size", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    QUICK_SIZE_PRESETS.forEach { preset ->
                        val active = state.targetValue == preset.value && state.targetUnit == preset.unit
                        FilterChip(
                            selected = active,
                            onClick = {
                                onTargetChange(preset.value)
                                onUnitChange(preset.unit)
                            },
                            label = {
                                Text(preset.label, style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily))
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = state.targetValue.toString(),
                        onValueChange = { txt ->
                            val parsed = txt.filter { it.isDigit() }.toIntOrNull()
                            if (parsed != null) onTargetChange(parsed)
                        },
                        label = { Text("Value") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("compressor_target_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SizeUnit.entries.forEach { u ->
                            FilterChip(
                                selected = state.targetUnit == u,
                                onClick = { onUnitChange(u) },
                                label = { Text(u.label) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompressFormatOption.entries.forEach { fmt ->
                            FilterChip(
                                selected = state.format == fmt,
                                onClick = { onFormatChange(fmt) },
                                label = { Text(fmt.label) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sharpen", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(
                            checked = state.sharpenFirst,
                            onCheckedChange = onToggleSharpen,
                            modifier = Modifier.testTag("compressor_sharpen_switch")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRun,
                    enabled = state.sourceBitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("compressor_run_button")
                ) {
                    Text(
                        text = "Compress to ${state.targetValue} ${state.targetUnit.label} (${state.format.label})",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }

        if (state.sourceBitmap != null && state.result != null && state.resultPreview != null) {
            item {
                val res = state.result
                ToolCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text("Result Ready", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${ImageEngine.formatBytes(res.bytes.size.toLong())} · ${res.width}×${res.height} · Q${res.quality}" +
                                    if (res.padded) " · Exact-pad" else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = TealPrimary
                            )
                        }
                        FilterChip(
                            selected = state.useSplitView,
                            onClick = { onToggleSplit(!state.useSplitView) },
                            label = { Text(if (state.useSplitView) "Split" else "Side") }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (state.useSplitView) {
                        SplitCompareView(original = state.sourceBitmap, processed = state.resultPreview)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Original", style = MaterialTheme.typography.labelSmall)
                                Image(
                                    bitmap = state.sourceBitmap.asImageBitmap(),
                                    contentDescription = "Original image",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Compressed", style = MaterialTheme.typography.labelSmall)
                                Image(
                                    bitmap = state.resultPreview.asImageBitmap(),
                                    contentDescription = "Compressed image",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onSave,
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("compressor_save_button")
                        ) {
                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("compressor_share_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfMakerPane(
    state: PdfMakerState,
    onAddUris: (List<android.net.Uri>) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (String) -> Unit,
    onSizeChange: (PdfPageSize) -> Unit,
    onLandscapeChange: (Boolean) -> Unit,
    onBuild: () -> Unit
) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris -> if (uris.isNotEmpty()) onAddUris(uris) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ToolCard {
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pdf_add_pages_button")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Photos to PDF")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PdfPageSize.entries.forEach { sz ->
                        FilterChip(
                            selected = state.pageSize == sz,
                            onClick = { onSizeChange(sz) },
                            label = { Text(sz.label) }
                        )
                    }
                    FilterChip(
                        selected = state.landscape,
                        onClick = { onLandscapeChange(!state.landscape) },
                        label = { Text(if (state.landscape) "Landscape" else "Portrait") }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onBuild,
                    enabled = state.pages.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPdf),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pdf_build_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create & Share PDF (${state.pages.size})")
                }
            }
        }

        if (state.pages.isEmpty()) {
            item {
                ToolCard {
                    Text(
                        text = "No pages queued yet. Add multiple photos from your gallery or send pages from any saved scan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(state.pages, key = { _, p -> p.id }) { idx, page ->
                ToolCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            bitmap = page.bitmap.asImageBitmap(),
                            contentDescription = page.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 56.dp, height = 70.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Page ${idx + 1}", style = MaterialTheme.typography.titleSmall)
                            Text(page.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        IconButton(onClick = { onMove(idx, -1) }, enabled = idx > 0) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move page up")
                        }
                        IconButton(onClick = { onMove(idx, 1) }, enabled = idx < state.pages.lastIndex) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move page down")
                        }
                        IconButton(onClick = { onRemove(page.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove page", tint = CoralPdf)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IdPhotoPane(
    state: IdPhotoState,
    onPickUri: (android.net.Uri) -> Unit,
    onSelectPreset: (PassportPreset) -> Unit,
    onUpdateFraming: (Float, Float, Int) -> Unit,
    onBuildSheet: () -> Unit,
    onSave: (Boolean) -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickUri(uri)
    }
    val bgChoices = listOf(
        "White" to AndroidColor.WHITE,
        "Light Blue" to AndroidColor.parseColor("#E3F0FB"),
        "Soft Gray" to AndroidColor.parseColor("#ECEFF3")
    )

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ToolCard {
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("id_pick_portrait_button")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choose Portrait Photo")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    PASSPORT_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = state.selectedPreset.id == preset.id,
                            onClick = { onSelectPreset(preset) },
                            label = { Text("${preset.code} · ${preset.sizeLabel}") }
                        )
                    }
                }
            }
        }

        if (state.resultBitmap != null) {
            item {
                ToolCard {
                    Text(
                        text = "${state.selectedPreset.label} (${state.selectedPreset.sizeLabel}) · 300 DPI",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                        Image(
                            bitmap = state.resultBitmap.asImageBitmap(),
                            contentDescription = "Cropped passport photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(210.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Zoom (${String.format("%.1f×", state.zoom)})", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = state.zoom,
                        onValueChange = { onUpdateFraming(it, state.offsetY, state.bgColorInt) },
                        valueRange = 1f..2.2f,
                        colors = SliderDefaults.colors(thumbColor = TealPrimary, activeTrackColor = TealPrimary)
                    )
                    Text("Vertical Framing", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = state.offsetY,
                        onValueChange = { onUpdateFraming(state.zoom, it, state.bgColorInt) },
                        valueRange = -80f..80f,
                        colors = SliderDefaults.colors(thumbColor = TealPrimary, activeTrackColor = TealPrimary)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Backing:", style = MaterialTheme.typography.labelSmall)
                        bgChoices.forEach { (name, colorInt) ->
                            val selected = state.bgColorInt == colorInt
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) TealPrimary else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onUpdateFraming(state.zoom, state.offsetY, colorInt) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorInt))
                                        .border(1.dp, Color.Gray, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(name, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onSave(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("id_save_single_button")
                        ) {
                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save Single")
                        }
                        OutlinedButton(
                            onClick = onBuildSheet,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("id_build_sheet_button")
                        ) {
                            Icon(Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("4×6 Sheet")
                        }
                    }
                }
            }
        }

        if (state.printSheetBitmap != null) {
            item {
                ToolCard {
                    Text("4×6 Inch Print Sheet (300 DPI)", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Image(
                        bitmap = state.printSheetBitmap.asImageBitmap(),
                        contentDescription = "4x6 tiled print sheet",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onSave(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("id_save_sheet_button")
                    ) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save 4×6 Sheet to Gallery")
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficeStudioPane(
    state: OfficeStudioState,
    aiNotice: String,
    onPickUri: (android.net.Uri) -> Unit,
    onTrySample: () -> Unit,
    onUpdateEdits: (String, String) -> Unit,
    onExport: (String) -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickUri(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Transparent Firebase-declined notice banner
        item {
            Surface(
                color = TealContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TealPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = aiNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item {
            ToolCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("office_pick_button")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Scan")
                    }
                    OutlinedButton(
                        onClick = onTrySample,
                        modifier = Modifier.height(48.dp).testTag("office_sample_button")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sample")
                    }
                }
            }
        }

        if (state.extracted != null) {
            item {
                ToolCard {
                    Text("Editable Export Preview", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.editableTitle,
                        onValueChange = { onUpdateEdits(it, state.editableBody) },
                        label = { Text("Document Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("office_title_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.editableBody,
                        onValueChange = { onUpdateEdits(state.editableTitle, it) },
                        label = { Text("Extracted Paragraphs (Editable)") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("office_body_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Export Real Office Files", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ExportButton("Word .docx", Icons.Outlined.Description, RoyalBlue, Modifier.weight(1f), "export_docx") {
                                onExport("docx")
                            }
                            ExportButton("Excel .xlsx", Icons.Outlined.TableChart, ExcelGreen, Modifier.weight(1f), "export_xlsx") {
                                onExport("xlsx")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ExportButton("PPT .pptx", Icons.Outlined.Slideshow, PptOrange, Modifier.weight(1f), "export_pptx") {
                                onExport("pptx")
                            }
                            ExportButton("Doc PDF", Icons.Outlined.PictureAsPdf, CoralPdf, Modifier.weight(1f), "export_doc_pdf") {
                                onExport("pdf")
                            }
                        }
                        ExportButton("16:9 Slide Deck PDF", Icons.Outlined.Slideshow, TealPrimary, Modifier.fillMaxWidth(), "export_slide_pdf") {
                            onExport("slide-pdf")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = tint.copy(alpha = 0.1f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(48.dp)
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}

@Composable
fun ToolCard(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}
