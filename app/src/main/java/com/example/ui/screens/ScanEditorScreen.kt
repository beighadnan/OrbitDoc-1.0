package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ScanFilterType
import com.example.engine.ImageEngine
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.EditorSession

@Composable
fun ScanEditorScreen(
    session: EditorSession,
    hasWorkerUrl: Boolean,
    onBack: () -> Unit,
    onRetake: () -> Unit,
    onRotateLeft: () -> Unit,
    onApplyFilter: (ScanFilterType) -> Unit,
    onCropApply: (Float, Float, Float, Float) -> Unit,
    onWorkerDeblur: () -> Unit,
    onShadowRemove: () -> Unit,
    onInkBoost: () -> Unit,
    onSplitBook: () -> Unit,
    onDeletePage: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onConfirm: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    var title by remember { mutableStateOf(ImageEngine.formatTimestamp().first) }
    var showFilterDrawer by remember { mutableStateOf(false) }
    var showCropDrawer by remember { mutableStateOf(false) }
    var showTip by remember { mutableStateOf(true) }

    var cropTop by remember { mutableFloatStateOf(4f) }
    var cropBottom by remember { mutableFloatStateOf(4f) }
    var cropLeft by remember { mutableFloatStateOf(4f) }
    var cropRight by remember { mutableFloatStateOf(4f) }

    val currentBmp = session.pages.getOrNull(session.activeIndex) ?: return
    val currentFilter = session.activeFilters.getOrNull(session.activeIndex) ?: ScanFilterType.ORIGINAL

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F14))
    ) {
        // Top Bar with Editable Title
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    cursorBrush = SolidColor(TealPrimary),
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("editor_title_input")
                )
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.45f))
                )
            }
            Text(
                text = "${session.activeIndex + 1}/${session.pages.size}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = Color(0xFFCBD5E1),
                modifier = Modifier.padding(end = 14.dp)
            )
        }

        // Sharpness status strip
        val statusText = session.workerNote ?: session.sharpnessScore?.let {
            if (it < 120.0) "Soft focus detected (score ${it.toInt()}) · Tap Filter → Sharpen"
            else "Sharp scan (score ${it.toInt()})"
        }
        if (statusText != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavySurfaceVariant)
                    .padding(vertical = 6.dp, horizontal = 12.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = Color(0xFF5EEAD4)
                )
            }
        }

        // Main Canvas Preview
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Box {
                Image(
                    bitmap = currentBmp.asImageBitmap(),
                    contentDescription = "Scanned page preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = if (showCropDrawer) 2.dp else 1.dp,
                            color = if (showCropDrawer) TealPrimary else Color.White.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        )
                )
                // Delete page button
                Surface(
                    color = Color.White.copy(alpha = 0.9f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(36.dp)
                        .clickable(onClick = onDeletePage)
                        .testTag("editor_delete_page_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete page",
                            tint = Color(0xFF1E293B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Batch thumbnail strip + Continue adding pages
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            session.pages.forEachIndexed { idx, bmp ->
                val active = idx == session.activeIndex
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Page ${idx + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 44.dp, height = 56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            width = if (active) 2.dp else 1.dp,
                            color = if (active) TealPrimary else Color(0xFF475569),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelectPage(idx) }
                )
            }
            // Add more pages button tile
            Surface(
                color = Color(0xFF1E293B),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .size(width = 54.dp, height = 56.dp)
                    .border(1.dp, Color(0xFF475569), RoundedCornerShape(6.dp))
                    .clickable { onRetake() }
                    .testTag("editor_add_more_pages")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = "Continue adding pages",
                        tint = TealPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        // Filter Drawer
        AnimatedVisibility(visible = showFilterDrawer) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavySurfaceVariant)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                ScanFilterType.entries.forEach { filter ->
                    val selected = filter == currentFilter
                    Surface(
                        color = if (selected) TealPrimary else Color(0xFF334155),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .clickable { onApplyFilter(filter) }
                            .testTag("editor_filter_${filter.name.lowercase()}")
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
                Surface(
                    color = Color(0xFF0F766E),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clickable(onClick = onShadowRemove)
                        .testTag("editor_shadow_button")
                ) {
                    Text(
                        text = "Shadow Fix",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
                Surface(
                    color = Color(0xFF4338CA),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clickable(onClick = onInkBoost)
                        .testTag("editor_ink_boost_button")
                ) {
                    Text(
                        text = "Ink Boost",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
                Surface(
                    color = Color(0xFFB45309),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clickable(onClick = onSplitBook)
                        .testTag("editor_split_book_button")
                ) {
                    Text(
                        text = "Book Split",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
                if (hasWorkerUrl) {
                    Surface(
                        color = Color(0xFF2563EB),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .clickable(onClick = onWorkerDeblur)
                            .testTag("editor_worker_deblur_button")
                    ) {
                        Text(
                            text = "Cloud Deblur",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        // Crop Margin Drawer
        AnimatedVisibility(visible = showCropDrawer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavySurfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CropSlider("Top", cropTop, Modifier.weight(1f)) { cropTop = it }
                    CropSlider("Bottom", cropBottom, Modifier.weight(1f)) { cropBottom = it }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CropSlider("Left", cropLeft, Modifier.weight(1f)) { cropLeft = it }
                    CropSlider("Right", cropRight, Modifier.weight(1f)) { cropRight = it }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        onCropApply(cropTop, cropBottom, cropLeft, cropRight)
                        cropTop = 4f; cropBottom = 4f; cropLeft = 4f; cropRight = 4f
                        showCropDrawer = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("editor_apply_crop_button")
                ) {
                    Text("Apply Trim Margins")
                }
            }
        }

        // Dismissible tip banner
        AnimatedVisibility(visible = showTip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TealPrimary)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Text(
                    text = "Tap Filter for optical sharpening or Crop to trim edges",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showTip = false }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss tip", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Bottom 5-Action Toolbar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround,
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurface)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            EditorToolButton("Retake", Icons.Outlined.CameraAlt, false, onRetake, "editor_retake_button")
            EditorToolButton("Left", Icons.AutoMirrored.Rounded.RotateLeft, false, onRotateLeft, "editor_rotate_button")
            EditorToolButton(
                "Filter", Icons.Outlined.AutoAwesome, showFilterDrawer,
                { showFilterDrawer = !showFilterDrawer; showCropDrawer = false },
                "editor_filter_toggle"
            )
            EditorToolButton(
                "Crop", Icons.Outlined.Crop, showCropDrawer,
                { showCropDrawer = !showCropDrawer; showFilterDrawer = false },
                "editor_crop_toggle"
            )
            Surface(
                color = TealPrimary,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .size(width = 58.dp, height = 42.dp)
                    .clickable { onConfirm(title) }
                    .testTag("editor_confirm_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = "Save scan", tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@Composable
private fun EditorToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) TealPrimary else Color(0xFFE2E8F0),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) TealPrimary else Color(0xFFCBD5E1)
        )
    }
}

@Composable
private fun CropSlider(
    label: String,
    value: Float,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit
) {
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
            Text("${value.toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = Color.White)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..35f,
            colors = SliderDefaults.colors(thumbColor = TealPrimary, activeTrackColor = TealPrimary)
        )
    }
}
