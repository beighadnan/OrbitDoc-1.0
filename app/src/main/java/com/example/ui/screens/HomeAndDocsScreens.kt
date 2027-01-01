package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CameraMode
import com.example.data.EMPTY_SCANS_RES
import com.example.data.SavedDocument
import com.example.ui.components.DocumentRowCard
import com.example.ui.components.SharpnessBadge
import com.example.ui.theme.CoralPdf
import com.example.ui.theme.CoralPdfBg
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueBg
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.ToolsSubTab
import java.io.File

private data class HomeShortcut(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val bg: Color,
    val onClick: () -> Unit
)

@Composable
fun HomeScreen(
    searchQuery: String,
    docs: List<SavedDocument>,
    selectedIds: Set<Long>,
    onSearchChange: (String) -> Unit,
    onOpenCamera: (CameraMode) -> Unit,
    onImportPhotos: () -> Unit,
    onOpenTools: (ToolsSubTab) -> Unit,
    onOpenProSuite: () -> Unit,
    onTrySample: () -> Unit,
    onOpenDoc: (Long) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shortcuts = listOf(
        HomeShortcut("smart", stringResource(R.string.shortcut_smart_scan), Icons.Outlined.DocumentScanner, TealPrimary, TealContainer) {
            onOpenCamera(CameraMode.DOCS)
        },
        HomeShortcut("pdf", stringResource(R.string.shortcut_pdf_tools), Icons.Outlined.PictureAsPdf, CoralPdf, CoralPdfBg) {
            onOpenTools(ToolsSubTab.PDF_MAKER)
        },
        HomeShortcut("import", stringResource(R.string.shortcut_import_pic), Icons.Outlined.PhotoLibrary, TealPrimary, TealContainer, onImportPhotos),
        HomeShortcut("compress", stringResource(R.string.shortcut_size_changer), Icons.Outlined.Compress, RoyalBlue, RoyalBlueBg) {
            onOpenTools(ToolsSubTab.COMPRESSOR)
        },
        HomeShortcut("idcard", stringResource(R.string.shortcut_id_card), Icons.Outlined.CreditCard, RoyalBlue, RoyalBlueBg) {
            onOpenCamera(CameraMode.ID_CARD)
        },
        HomeShortcut("idphoto", stringResource(R.string.shortcut_id_photo), Icons.Outlined.Badge, CoralPdf, CoralPdfBg) {
            onOpenTools(ToolsSubTab.ID_PHOTO)
        },
        HomeShortcut("ocr", stringResource(R.string.shortcut_to_text), Icons.Outlined.TextFields, TealPrimary, TealContainer) {
            onOpenCamera(CameraMode.TO_TEXT)
        },
        HomeShortcut("office", stringResource(R.string.shortcut_to_office), Icons.Outlined.TableChart, RoyalBlue, RoyalBlueBg) {
            onOpenTools(ToolsSubTab.OFFICE)
        }
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        // Brand Header + Tagline
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("home_brand_title")
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.labelSmall,
                    color = TealPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_brand_tagline")
                )
            }
        }

        // Search Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchChange,
                                singleLine = true,
                                cursorBrush = SolidColor(TealPrimary),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("home_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    color = TealContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Local private storage active",
                            tint = TealPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = GoldAccent.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(44.dp)
                        .clickable(onClick = onTrySample)
                        .testTag("home_try_sample_icon")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Try sample scan",
                            tint = GoldAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        // 3 Featured Top Folders (Edit PDF / Sign, Convert File, Media Compressor)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                TopDashboardFolder(
                    title = "Edit & Sign PDF",
                    subtitle = "Draw & Stamp",
                    icon = Icons.Outlined.Description,
                    color = CoralPdf,
                    bg = CoralPdfBg,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenTools(ToolsSubTab.OFFICE) }
                )
                TopDashboardFolder(
                    title = "Convert File",
                    subtitle = "Word, Excel, PPT",
                    icon = Icons.Outlined.TableChart,
                    color = RoyalBlue,
                    bg = RoyalBlueBg,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenTools(ToolsSubTab.OFFICE) }
                )
                TopDashboardFolder(
                    title = "Media Comp",
                    subtitle = "Video & PDF KB/MB",
                    icon = Icons.Outlined.Compress,
                    color = TealPrimary,
                    bg = TealContainer,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenTools(ToolsSubTab.MEDIA_COMPRESSOR) }
                )
            }
        }

        // 2x4 Circular Tool Shortcuts Grid (CamScanner style)
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                for (rowIdx in 0..1) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        shortcuts.subList(rowIdx * 4, rowIdx * 4 + 4).forEach { item ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = item.onClick)
                                    .padding(vertical = 8.dp, horizontal = 2.dp)
                                    .testTag("shortcut_${item.id}")
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = CircleShape,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(item.bg.copy(alpha = 0.5f))
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.label,
                                            tint = item.tint,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(7.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Pro Suite quick launcher strip
        item {
            Surface(
                color = com.example.ui.theme.NavyDeep,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable(onClick = onOpenProSuite)
                    .testTag("home_open_pro_suite_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Surface(
                        color = TealPrimary,
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OrbitScan Pro Suite",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "Exam 300 DPI · Signature · Redact · OCR/CSV · PIN Vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "OPEN",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TealPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Rounded White Recent Docs Sheet
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.recent_docs_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (selectedIds.isNotEmpty()) {
                            Surface(
                                color = ErrorRed.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .clickable(onClick = onDeleteSelected)
                                    .testTag("home_delete_selected_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Delete (${selectedIds.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ErrorRed
                                    )
                                }
                            }
                        } else if (docs.isNotEmpty()) {
                            Text(
                                text = "${docs.size} saved",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (docs.isEmpty()) {
                        EmptyScansCard(onTrySample = onTrySample, onScanNow = { onOpenCamera(CameraMode.DOCS) })
                    } else {
                        docs.forEachIndexed { idx, doc ->
                            DocumentRowCard(
                                doc = doc,
                                selected = doc.id in selectedIds,
                                onClick = { onOpenDoc(doc.id) },
                                onToggleSelect = { onToggleSelect(doc.id) }
                            )
                            if (idx < docs.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 82.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyScansCard(onTrySample: () -> Unit, onScanNow: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(EMPTY_SCANS_RES) else null
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp, horizontal = 8.dp)
    ) {
        AsyncImage(
            model = EMPTY_SCANS_RES,
            contentDescription = "No scanned documents yet",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .aspectRatio(4f / 3f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Ready to scan & compress",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Snap a page, import a photo to hit 50 KB, or try a crisp sample invoice right away.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onScanNow,
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp).testTag("empty_scan_button")
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Scan Page")
            }
            OutlinedButton(
                onClick = onTrySample,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp).testTag("empty_try_sample_button")
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sample Scan")
            }
        }
    }
}

@Composable
fun DocsLibraryScreen(
    docs: List<SavedDocument>,
    selectedIds: Set<Long>,
    onOpenDoc: (Long) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onDeleteSelected: () -> Unit,
    onTrySample: () -> Unit,
    onScanNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                Column {
                    Text(stringResource(R.string.all_docs_title), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "${docs.size} stored privately on device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedIds.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onDeleteSelected,
                        modifier = Modifier.height(44.dp).testTag("docs_delete_selected_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete (${selectedIds.size})", color = ErrorRed)
                    }
                }
            }
        }

        if (docs.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EmptyScansCard(onTrySample = onTrySample, onScanNow = onScanNow)
                }
            }
        } else {
            items(docs, key = { it.id }) { doc ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    DocumentRowCard(
                        doc = doc,
                        selected = doc.id in selectedIds,
                        onClick = { onOpenDoc(doc.id) },
                        onToggleSelect = { onToggleSelect(doc.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentDetailScreen(
    doc: SavedDocument,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onExportPdf: () -> Unit,
    onSaveGallery: (Int) -> Unit,
    onSharpen: () -> Unit,
    onSendToCompressor: () -> Unit,
    onSendToPdfMaker: () -> Unit,
    onOpenOfficeStudio: () -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${doc.createdAtLabel} · ${doc.pagePaths.size} page(s)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("detail_delete_button")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete document", tint = ErrorRed)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Action Chips Bar
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    DetailChip("PDF", Icons.Outlined.PictureAsPdf, true, onExportPdf, "detail_export_pdf")
                    DetailChip("Save JPG", Icons.Outlined.SaveAlt, false, { onSaveGallery(0) }, "detail_save_jpg")
                    DetailChip("Sharpen", Icons.Outlined.AutoAwesome, false, onSharpen, "detail_sharpen")
                    DetailChip("MB ↔ KB", Icons.Outlined.Compress, false, onSendToCompressor, "detail_compress")
                    DetailChip("Add to PDF", Icons.Outlined.Description, false, onSendToPdfMaker, "detail_add_pdf")
                    DetailChip("Word / Excel / PPT", Icons.Outlined.TableChart, false, onOpenOfficeStudio, "detail_office")
                }
            }

            if (doc.sharpnessScore != null) {
                item {
                    SharpnessBadge(doc.sharpnessScore)
                }
            }

            if (!doc.extractedText.isNullOrBlank()) {
                item {
                    Surface(
                        color = TealContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TealPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Extracted Text Preview",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = doc.extractedText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            items(doc.pagePaths.indices.toList()) { idx ->
                val path = doc.pagePaths[idx]
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = "Page ${idx + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Save Page",
                                style = MaterialTheme.typography.labelMedium,
                                color = TealPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSaveGallery(idx) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (File(path).exists()) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = "Scanned page ${idx + 1}",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailChip(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        color = if (primary) TealPrimary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .border(
                width = if (primary) 0.dp else 1.dp,
                color = if (primary) Color.Transparent else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) Color.White else TealPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (primary) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun TopDashboardFolder(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = color,
                shape = CircleShape,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

