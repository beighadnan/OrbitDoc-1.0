package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.engine.ImageEngine
import com.example.engine.PORTAL_PRESETS
import com.example.engine.ProImageEngine
import com.example.ui.components.BusyOverlay
import com.example.ui.theme.CoralPdf
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.ProSuiteUiState
import com.example.viewmodel.ProSuiteViewModel
import com.example.viewmodel.ProToolSection

@Composable
fun ProSuiteScreen(
    state: ProSuiteUiState,
    vm: ProSuiteViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            // Header
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("pro_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("OrbitScan Pro Suite", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "100% offline · 300 DPI · OCR · AES-256 Vault",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = TealPrimary
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        ProToolSection.entries.forEach { sec ->
                            val selected = state.activeSection == sec
                            Surface(
                                color = if (selected) TealPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { vm.selectSection(sec) }
                                    .testTag("pro_tab_${sec.name.lowercase()}")
                            ) {
                                Text(
                                    text = sec.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section content
            when (state.activeSection) {
                ProToolSection.PORTALS -> PortalPresetsPane(state, vm)
                ProToolSection.SIGNATURE -> SignatureExtractorPane(state, vm)
                ProToolSection.SECURITY -> SecurityAndIdCardPane(state, vm)
                ProToolSection.RECIPES -> BatchRecipesPane(state, vm)
                ProToolSection.OCR_CSV -> OfflineOcrCsvPane(state, vm)
                ProToolSection.VAULT -> PinVaultPane(state, vm)
            }
        }
        BusyOverlay(state.busyMessage)
    }
}

@Composable
internal fun ProCard(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
        }
    }
}

@Composable
private fun PortalPresetsPane(state: ProSuiteUiState, vm: ProSuiteViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickPortalImage(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProCard {
                Text("Exam, KYC & Visa Presets (300 DPI JFIF)", style = MaterialTheme.typography.titleMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    PORTAL_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = state.selectedPortal.id == preset.id,
                            onClick = { vm.selectPortalPreset(preset) },
                            label = { Text("${preset.shortCode} ≤${preset.maxKb}KB") }
                        )
                    }
                }
                Text(
                    text = "${state.selectedPortal.label}: ${state.selectedPortal.widthPx}×${state.selectedPortal.heightPx} px · ${state.selectedPortal.dpi} DPI · max ${state.selectedPortal.maxKb} KB",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("portal_pick_button")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                    OutlinedButton(onClick = vm::loadSampleForPortal, modifier = Modifier.height(48.dp)) {
                        Text("Sample")
                    }
                }
            }
        }

        if (!state.selectedPortal.isSignature) {
            item {
                ProCard {
                    Text("Optional Name & Date Strip", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.stampName,
                            onValueChange = { vm.updateStamp(it, state.stampDate) },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.stampDate,
                            onValueChange = { vm.updateStamp(state.stampName, it) },
                            label = { Text("Date (DD-MM-YYYY)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = vm::applySelectedPortalPreset,
                        enabled = state.portalSource != null,
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("portal_apply_button")
                    ) {
                        Text("Generate ${state.selectedPortal.shortCode} Photo")
                    }
                }
            }
        }

        state.portalResult?.let { res ->
            item {
                ProCard {
                    Text(
                        text = "${res.preset.label} · ${ImageEngine.formatBytes(res.bytes.size.toLong())} · Q${res.quality} · ${res.preset.dpi} DPI",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = TealPrimary
                    )
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                        Image(
                            bitmap = res.preview.asImageBitmap(),
                            contentDescription = res.preset.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(200.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.savePortalResult(share = false) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                        OutlinedButton(
                            onClick = { vm.savePortalResult(share = true) },
                            modifier = Modifier.weight(1f).height(48.dp)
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
private fun SignatureExtractorPane(state: ProSuiteUiState, vm: ProSuiteViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickSignatureImage(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProCard {
                Text("Wet-Ink Signature & Stamp Extractor", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Removes paper background, boosts ink contrast, trims empty margins, and exports transparent PNG or exact-KB JPEG @ 300 DPI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sig_pick_button")
                ) {
                    Icon(Icons.Outlined.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick Signature Photo")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Transparent PNG", style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = state.sigTransparent,
                        onCheckedChange = { vm.updateSigOptions(it, state.sigKeepInkColor, state.sigThreshold, state.sigTargetKb) }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Keep original ink color", style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = state.sigKeepInkColor,
                        onCheckedChange = { vm.updateSigOptions(state.sigTransparent, it, state.sigThreshold, state.sigTargetKb) }
                    )
                }
                Text("Paper Threshold (${state.sigThreshold})", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = state.sigThreshold.toFloat(),
                    onValueChange = { vm.updateSigOptions(state.sigTransparent, state.sigKeepInkColor, it.toInt(), state.sigTargetKb) },
                    valueRange = 100f..235f,
                    colors = SliderDefaults.colors(thumbColor = TealPrimary, activeTrackColor = TealPrimary)
                )
                if (!state.sigTransparent) {
                    OutlinedTextField(
                        value = state.sigTargetKb.toString(),
                        onValueChange = { txt ->
                            val parsed = txt.filter { it.isDigit() }.toIntOrNull()
                            if (parsed != null) vm.updateSigOptions(false, state.sigKeepInkColor, state.sigThreshold, parsed)
                        },
                        label = { Text("Max Size (KB, e.g. 20)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = vm::extractSignature,
                    enabled = state.sigSource != null,
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Extract Signature")
                }
            }
        }

        state.sigResult?.let { res ->
            item {
                ProCard {
                    Text(
                        text = "${res.extension.uppercase()} · ${ImageEngine.formatBytes(res.bytes.size.toLong())} · ${res.bitmap.width}×${res.bitmap.height}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = TealPrimary
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF1F5F9))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Image(
                            bitmap = res.bitmap.asImageBitmap(),
                            contentDescription = "Extracted signature",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.saveSignature(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Save")
                        }
                        OutlinedButton(onClick = { vm.saveSignature(true) }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchRecipesPane(state: ProSuiteUiState, vm: ProSuiteViewModel) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris -> if (uris.isNotEmpty()) vm.addRecipePages(uris) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProCard {
                Text("One-Tap Batch Action Recipe", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Pipeline: Remove Shadow → Boost Color Ink → Watermark → Compress under Target MB PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_add_pages_button")
                    ) {
                        Text("Add Pages (${state.recipePages.size})")
                    }
                    if (state.recipePages.isNotEmpty()) {
                        OutlinedButton(onClick = vm::clearRecipePages, modifier = Modifier.height(48.dp)) {
                            Text("Clear")
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Shadow & glare removal", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = state.recipeShadow, onCheckedChange = { vm.updateRecipeOptions(it, state.recipeInkBoost, state.recipeWatermark, state.recipeMaxMb) })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Color-preserving ink boost", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = state.recipeInkBoost, onCheckedChange = { vm.updateRecipeOptions(state.recipeShadow, it, state.recipeWatermark, state.recipeMaxMb) })
                }
                OutlinedTextField(
                    value = state.recipeWatermark,
                    onValueChange = { vm.updateRecipeOptions(state.recipeShadow, state.recipeInkBoost, it, state.recipeMaxMb) },
                    label = { Text("Optional watermark text (e.g. FOR KYC ONLY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.recipeMaxMb,
                    onValueChange = { vm.updateRecipeOptions(state.recipeShadow, state.recipeInkBoost, state.recipeWatermark, it) },
                    label = { Text("Max total PDF size (MB)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.recipeProgress > 0f && state.recipeProgress < 1f) {
                    LinearProgressIndicator(
                        progress = { state.recipeProgress },
                        color = TealPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = vm::executeBatchRecipe,
                    enabled = state.recipePages.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPdf),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("recipe_run_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run Recipe & Export PDF")
                }
            }
        }
    }
}

@Composable
private fun OfflineOcrCsvPane(state: ProSuiteUiState, vm: ProSuiteViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickOcrImage(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProCard {
                Text("Offline OCR → Table CSV & PDF", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Powered by bundled on-device ML Kit Text Recognition. Clusters word bounding boxes into Excel-ready CSV rows — zero uploads, zero API keys.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_pick_button")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Receipt / Table")
                    }
                    OutlinedButton(onClick = vm::runSampleOcr, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sample")
                    }
                }
            }
        }

        if (state.ocrCsvPreview.isNotBlank()) {
            item {
                ProCard {
                    Text(
                        text = "Detected ${state.ocrRowCount} row(s)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = TealPrimary
                    )
                    Surface(
                        color = TealContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.ocrCsvPreview.take(900),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = vm::shareOcrCsv,
                            colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_share_csv_button")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                        Button(
                            onClick = vm::shareSearchableOcrPdf,
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_share_pdf_button")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("OCR PDF")
                        }
                    }
                }
            }
        }
    }
}
