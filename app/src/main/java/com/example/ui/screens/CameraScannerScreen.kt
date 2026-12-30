package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.CameraMode
import com.example.data.PASSPORT_PRESETS
import com.example.data.PassportPreset
import com.example.engine.ImageEngine
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.TealPrimary
import kotlinx.coroutines.launch

@Composable
fun CameraScannerScreen(
    initialMode: CameraMode,
    autoSharpenEnabled: Boolean,
    onToggleAutoSharpen: (Boolean) -> Unit,
    onClose: () -> Unit,
    onCaptured: (List<Bitmap>, CameraMode, PassportPreset?) -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var mode by remember { mutableStateOf(initialMode) }
    var flashOn by remember { mutableStateOf(false) }
    var hdEnabled by remember { mutableStateOf(true) }
    var batchMode by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf<PassportPreset?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val batchPages = remember { mutableStateListOf<Bitmap>() }

    // Zero-permission Photo Picker for importing images directly from scanner
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val bitmaps = uris.mapNotNull {
                    runCatching { ImageEngine.decodeUri(context, it, if (hdEnabled) 2048 else 1280) }.getOrNull()
                }
                if (bitmaps.isNotEmpty()) {
                    if (batchMode) {
                        batchPages.addAll(bitmaps)
                    } else {
                        onCaptured(bitmaps, mode, selectedPreset)
                    }
                }
            }
        }
    }

    val showPassportPicker = mode == CameraMode.ID_PHOTO && selectedPreset == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Top dark bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("camera_close_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close scanner", tint = Color.White)
            }
            IconButton(
                onClick = {
                    val next = !flashOn
                    flashOn = next
                    boundCamera?.cameraControl?.enableTorch(next)
                },
                modifier = Modifier.testTag("camera_flash_button")
            ) {
                Icon(
                    imageVector = if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = "Toggle flash",
                    tint = if (flashOn) TealPrimary else Color.White
                )
            }
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .border(1.5.dp, if (hdEnabled) Color.White else Color.Gray, RoundedCornerShape(6.dp))
                    .clickable { hdEnabled = !hdEnabled }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("camera_hd_toggle")
            ) {
                Text(
                    text = if (hdEnabled) "HD" else "SD",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (hdEnabled) Color.White else Color.Gray
                )
            }
            IconButton(
                onClick = { onToggleAutoSharpen(!autoSharpenEnabled) },
                modifier = Modifier.testTag("camera_autosharpen_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = "Toggle auto sharpen",
                    tint = if (autoSharpenEnabled) TealPrimary else Color(0xFF94A3B8)
                )
            }
            IconButton(
                onClick = { if (mode == CameraMode.ID_PHOTO) selectedPreset = null },
                modifier = Modifier.testTag("camera_options_button")
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Mode options", tint = Color.White)
            }
        }

        // Viewfinder area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (hasCameraPermission && cameraError == null) {
                val previewView = remember { PreviewView(context) }
                LaunchedEffect(previewView) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener({
                        runCatching {
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            imageCapture.targetRotation = view.display?.rotation ?: Surface.ROTATION_0
                            provider.unbindAll()
                            boundCamera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageCapture
                            )
                        }.onFailure { err ->
                            cameraError = err.message ?: "Camera unavailable on this device."
                        }
                    }, ContextCompat.getMainExecutor(context))
                }
                DisposableEffect(Unit) {
                    onDispose {
                        runCatching {
                            ProcessCameraProvider.getInstance(context).get().unbindAll()
                        }
                    }
                }
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Permission / fallback state
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Surface(
                        color = NavySurfaceVariant,
                        shape = CircleShape,
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                tint = TealPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (cameraError != null) "Camera unavailable" else stringResource(R.string.camera_permission_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = cameraError ?: stringResource(R.string.camera_permission_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCBD5E1),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    if (cameraError == null) {
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.testTag("camera_grant_permission_button")
                        ) {
                            Text(stringResource(R.string.grant_permission))
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("camera_import_fallback_button")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.import_from_gallery), color = Color.White)
                    }
                }
            }

            // Alignment overlay guides when viewfinder is active
            if (!showPassportPicker && hasCameraPermission && cameraError == null) {
                if (mode == CameraMode.ID_CARD) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(32.dp)) {
                        val w = size.width
                        val h = (w * 0.63f).coerceAtMost(size.height * 0.7f)
                        val top = (size.height - h) / 2f
                        drawRoundRect(
                            color = TealPrimary,
                            topLeft = Offset(0f, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(24f, 24f),
                            style = Stroke(
                                width = 6f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 12f), 0f)
                            )
                        )
                    }
                } else if (mode == CameraMode.ID_PHOTO && selectedPreset != null) {
                    val ratio = selectedPreset!!.heightMm.toFloat() / selectedPreset!!.widthMm.toFloat()
                    Box(
                        modifier = Modifier
                            .width(210.dp)
                            .height((210 * ratio).coerceAtMost(310f).dp)
                            .border(2.dp, TealPrimary, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            color = TealPrimary,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .padding(8.dp)
                                .clickable { selectedPreset = null }
                        ) {
                            Text(
                                text = "${selectedPreset!!.label} · Change",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Subtle hint pill at top of viewfinder
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = mode.hint,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Passport & ID Photo Preset Picker Card
            if (showPassportPicker) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Passport & ID Photo Size",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 4.dp),
                            modifier = Modifier.height(290.dp)
                        ) {
                            items(PASSPORT_PRESETS) { preset ->
                                Surface(
                                    color = MaterialTheme.colorScheme.background,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .clickable { selectedPreset = preset }
                                        .testTag("passport_preset_${preset.id}")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(width = 40.dp, height = 50.dp)
                                                .border(1.4.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = preset.tag.label.take(4),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.7f),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = preset.code,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = TealPrimary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = preset.sizeLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.85f
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom camera controls panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurface)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 14.dp)
        ) {
            // Horizontal mode selector strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                CameraMode.entries.forEach { m ->
                    val active = m == mode
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable {
                                mode = m
                                if (m != CameraMode.ID_PHOTO) selectedPreset = null
                            }
                            .padding(vertical = 8.dp)
                            .testTag("camera_mode_${m.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (active) 24.dp else 0.dp)
                                .height(3.dp)
                                .background(TealPrimary, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = m.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) TealPrimary else Color(0xFFCBD5E1)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Shutter & side controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            ) {
                // Gallery Import
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("camera_import_button")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Import photo", tint = Color.White, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Import", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                }

                // Shutter Button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(TealPrimary.copy(alpha = 0.28f))
                        .clickable {
                            if (hasCameraPermission && cameraError == null) {
                                captureCameraPhoto(context, imageCapture) { bmp ->
                                    if (bmp != null) {
                                        if (batchMode) {
                                            batchPages.add(bmp)
                                        } else {
                                            onCaptured(listOf(bmp), mode, selectedPreset)
                                        }
                                    }
                                }
                            } else {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        }
                        .testTag("camera_shutter_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(TealPrimary)
                    ) {
                        Icon(
                            imageVector = if (hasCameraPermission) Icons.Rounded.CameraAlt else Icons.Rounded.PhotoCamera,
                            contentDescription = "Capture photo",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Batch mode toggle or confirm batch pill
                if (batchMode && batchPages.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clickable { onCaptured(batchPages.toList(), mode, selectedPreset) }
                            .testTag("camera_batch_done_button")
                    ) {
                        Image(
                            bitmap = batchPages.last().asImageBitmap(),
                            contentDescription = "Review batch pages",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 48.dp, height = 56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(2.dp, TealPrimary, RoundedCornerShape(8.dp))
                        )
                        Surface(
                            color = TealPrimary,
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${batchPages.size}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { batchMode = !batchMode }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("camera_batch_toggle")
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            contentDescription = "Batch mode",
                            tint = if (batchMode) TealPrimary else Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (batchMode) "Batch ON" else "Batch",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (batchMode) TealPrimary else Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }
    }
}

private fun captureCameraPhoto(
    context: Context,
    imageCapture: ImageCapture,
    onResult: (Bitmap?) -> Unit
) {
    imageCapture.takePicture(
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bmp = imageProxyToBitmap(image)
                image.close()
                onResult(bmp)
            }

            override fun onError(exception: ImageCaptureException) {
                onResult(null)
            }
        }
    )
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    val buffer = image.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val rotation = image.imageInfo.rotationDegrees
    if (rotation == 0) return raw
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}
