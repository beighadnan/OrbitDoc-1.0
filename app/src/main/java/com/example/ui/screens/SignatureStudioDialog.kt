package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pdfeditor.*
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** Local persistent store for saved Signatures & Initials (add backend call for Cloud Sync). */
object SignatureRepository {
    private fun folder(context: Context, kind: SignatureKind): File =
        File(context.filesDir, "signatures/${kind.name.lowercase()}").apply { mkdirs() }

    fun loadAll(context: Context, kind: SignatureKind): List<SavedSignature> =
        folder(context, kind).listFiles { f -> f.extension == "png" }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                BitmapFactory.decodeFile(file.absolutePath)?.let { bmp ->
                    SavedSignature(id = file.nameWithoutExtension, kind = kind, filePath = file.absolutePath, bitmap = bmp)
                }
            }.orEmpty()

    fun save(context: Context, kind: SignatureKind, bitmap: Bitmap, cloudSync: Boolean): SavedSignature {
        val id = System.currentTimeMillis().toString()
        val file = File(folder(context, kind), "$id.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (cloudSync) {
            // Upload `file` to your authenticated cloud storage bucket (e.g., Firebase Storage / S3)
        }
        return SavedSignature(id = id, kind = kind, filePath = file.absolutePath, bitmap = bitmap)
    }

    fun delete(signature: SavedSignature) {
        File(signature.filePath).delete()
    }
}

/** Bottom sheet with Signature / Initials tabs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignaturePickerSheet(
    signatures: List<SavedSignature>,
    initials: List<SavedSignature>,
    initialKind: SignatureKind = SignatureKind.SIGNATURE,
    onDismiss: () -> Unit,
    onPick: (SavedSignature) -> Unit,
    onDelete: (SavedSignature) -> Unit,
    onCreateNew: (SignatureKind) -> Unit
) {
    var selectedKind by remember { mutableStateOf(initialKind) }
    val activeList = if (selectedKind == SignatureKind.SIGNATURE) signatures else initials

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White, dragHandle = null) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close")
                }
                TabRow(
                    selectedTabIndex = selectedKind.ordinal,
                    modifier = Modifier.weight(1f),
                    containerColor = Color.White
                ) {
                    Tab(
                        selected = selectedKind == SignatureKind.SIGNATURE,
                        onClick = { selectedKind = SignatureKind.SIGNATURE },
                        text = { Text("Signature", fontWeight = FontWeight.Medium) }
                    )
                    Tab(
                        selected = selectedKind == SignatureKind.INITIALS,
                        onClick = { selectedKind = SignatureKind.INITIALS },
                        text = { Text("Initials", fontWeight = FontWeight.Medium) }
                    )
                }
            }
            HorizontalDivider()
            Box(
                modifier = Modifier.fillMaxWidth().height(180.dp).padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                if (activeList.isEmpty()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Empty", color = Color.Gray, fontSize = 15.sp)
                    }
                } else {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(activeList, key = { it.id }) { item ->
                            Box(
                                modifier = Modifier
                                    .width(150.dp)
                                    .height(96.dp)
                                    .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp))
                                    .clickable { onPick(item) }
                                    .padding(8.dp)
                            ) {
                                Image(
                                    bitmap = item.bitmap.asImageBitmap(),
                                    contentDescription = "Saved signature",
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { onDelete(item) },
                                    modifier = Modifier.align(Alignment.TopEnd).size(22.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Delete", tint = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
            Button(
                onClick = { onCreateNew(selectedKind) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(if (selectedKind == SignatureKind.SIGNATURE) "Create Signature" else "Create Initials")
            }
        }
    }
}

private data class DrawStroke(
    val points: List<Offset>,
    val color: Color,
    val widthPx: Float
)

/** Full-screen landscape Create Signature / Initials dialog. */
@Composable
fun CreateSignatureLandscapeDialog(
    kind: SignatureKind,
    onCancel: () -> Unit,
    onCreated: (bitmap: Bitmap, cloudSync: Boolean) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = prevOrientation
        }
    }

    var activeTab by remember { mutableStateOf(CreateSigTab.DRAW) }
    var selectedColor by remember { mutableStateOf(SignaturePalette[0]) }
    var selectedWidthIdx by remember { mutableIntStateOf(1) } // Medium default
    var cloudSyncEnabled by remember { mutableStateOf(false) }

    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    var typedText by remember { mutableStateOf("") }
    var pickedImageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = BitmapFactory.decodeStream(stream)
            pickedImageBitmap = raw?.let(::removeLightBackground)
        }
    }

    val strokeWidthPx = with(density) { SignatureStrokeWidthsDp[selectedWidthIdx].dp.toPx() }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Color.DarkGray)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    TabPill("Draw", Icons.Default.Create, activeTab == CreateSigTab.DRAW) { activeTab = CreateSigTab.DRAW }
                    TabPill("Type", Icons.Default.TextFields, activeTab == CreateSigTab.TYPE) { activeTab = CreateSigTab.TYPE }
                    TabPill("Image", Icons.Default.Image, activeTab == CreateSigTab.IMAGE) { activeTab = CreateSigTab.IMAGE }
                }
                TextButton(
                    onClick = {
                        val result: Bitmap? = when (activeTab) {
                            CreateSigTab.DRAW -> renderStrokesToTrimmedBitmap(strokes, canvasSize)
                            CreateSigTab.TYPE -> if (typedText.isBlank()) null else renderTypedSignature(typedText, selectedColor.toArgb())
                            CreateSigTab.IMAGE -> pickedImageBitmap?.let(::trimTransparentPadding)
                        }
                        if (result != null) onCreated(result, cloudSyncEnabled) else onCancel()
                    }
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }
            HorizontalDivider()

            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                when (activeTab) {
                    CreateSigTab.DRAW -> {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(selectedColor, strokeWidthPx) {
                                    detectDragGestures(
                                        onDragStart = { start -> activePoints = listOf(start) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activePoints = activePoints + change.position
                                        },
                                        onDragEnd = {
                                            if (activePoints.isNotEmpty()) {
                                                strokes.add(DrawStroke(activePoints, selectedColor, strokeWidthPx))
                                            }
                                            activePoints = emptyList()
                                        },
                                        onDragCancel = { activePoints = emptyList() }
                                    )
                                }
                        ) {
                            val drawOne = { s: DrawStroke ->
                                if (s.points.size == 1) {
                                    drawCircle(s.color, radius = s.widthPx / 2f, center = s.points.first())
                                } else {
                                    val path = Path().apply {
                                        moveTo(s.points.first().x, s.points.first().y)
                                        for (i in 1 until s.points.size) {
                                            val prev = s.points[i - 1]
                                            val cur = s.points[i]
                                            quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                                        }
                                    }
                                    drawPath(path, s.color, style = Stroke(s.widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                            strokes.forEach(drawOne)
                            if (activePoints.isNotEmpty()) {
                                drawOne(DrawStroke(activePoints, selectedColor, strokeWidthPx))
                            }
                        }
                    }
                    CreateSigTab.TYPE -> {
                        OutlinedTextField(
                            value = typedText,
                            onValueChange = { typedText = it },
                            placeholder = { Text(if (kind == SignatureKind.SIGNATURE) "Type your full signature" else "Type your initials") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(0.6f)
                        )
                    }
                    CreateSigTab.IMAGE -> {
                        val bmp = pickedImageBitmap
                        if (bmp == null) {
                            OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                                Text("Choose Signature Image")
                            }
                        } else {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Picked signature",
                                modifier = Modifier.fillMaxHeight(0.75f).clickable { imagePicker.launch("image/*") }
                            )
                        }
                    }
                }
            }
            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cloud Sync", fontSize = 13.sp, color = Color.DarkGray)
                    Switch(checked = cloudSyncEnabled, onCheckedChange = { cloudSyncEnabled = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SignatureStrokeWidthsDp.forEachIndexed { idx, widthDp ->
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selectedWidthIdx == idx) Color(0xFFE8F0FE) else Color(0xFFF3F4F6))
                                .clickable { selectedWidthIdx = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(20.dp)
                                    .height(widthDp.dp.coerceAtLeast(1.5.dp))
                                    .background(Color.Black, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SignaturePalette.forEach { color ->
                        val isSelected = color == selectedColor
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 24.dp else 20.dp)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF2563EB) else Color.LightGray,
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(2.dp)
                                .background(color, RoundedCornerShape(2.dp))
                                .clickable { selectedColor = color }
                        )
                    }
                }
                TextButton(
                    onClick = {
                        when (activeTab) {
                            CreateSigTab.DRAW -> { strokes.clear(); activePoints = emptyList() }
                            CreateSigTab.TYPE -> typedText = ""
                            CreateSigTab.IMAGE -> pickedImageBitmap = null
                        }
                    }
                ) {
                    Text("Clear", color = Color.DarkGray)
                }
            }
        }
    }
}

@Composable
private fun TabPill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color(0xFF2563EB) else Color.Gray, modifier = Modifier.size(18.dp))
        Text(label, color = if (selected) Color(0xFF2563EB) else Color.Gray, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

private fun renderStrokesToTrimmedBitmap(strokes: List<DrawStroke>, size: IntSize): Bitmap? {
    if (strokes.isEmpty() || size.width <= 0 || size.height <= 0) return null
    val bmp = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    strokes.forEach { s ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = s.color.toArgb()
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
            strokeWidth = s.widthPx
        }
        if (s.points.size == 1) {
            paint.style = android.graphics.Paint.Style.FILL
            canvas.drawCircle(s.points.first().x, s.points.first().y, s.widthPx / 2f, paint)
        } else {
            val path = android.graphics.Path().apply {
                moveTo(s.points.first().x, s.points.first().y)
                for (i in 1 until s.points.size) {
                    val p = s.points[i - 1]; val c = s.points[i]
                    quadTo(p.x, p.y, (p.x + c.x) / 2f, (p.y + c.y) / 2f)
                }
            }
            canvas.drawPath(path, paint)
        }
    }
    return trimTransparentPadding(bmp)
}

private fun renderTypedSignature(text: String, colorArgb: Int): Bitmap {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb
        textSize = 140f
        typeface = Typeface.create("cursive", Typeface.ITALIC)
    }
    val bounds = Rect()
    paint.getTextBounds(text, 0, text.length, bounds)
    val pad = 32
    val bmp = Bitmap.createBitmap(bounds.width() + pad * 2, bounds.height() + pad * 2, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawText(text, (pad - bounds.left).toFloat(), (pad - bounds.top).toFloat(), paint)
    return bmp
}

private fun removeLightBackground(src: Bitmap, threshold: Int = 215): Bitmap {
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val pixels = IntArray(out.width * out.height)
    out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = android.graphics.Color.red(p)
        val g = android.graphics.Color.green(p)
        val b = android.graphics.Color.blue(p)
        val luma = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        if (luma >= threshold) pixels[i] = android.graphics.Color.TRANSPARENT
    }
    out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
    return out
}

private fun trimTransparentPadding(src: Bitmap, paddingPx: Int = 16): Bitmap? {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    var minX = w; var minY = h; var maxX = -1; var maxY = -1
    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            if (android.graphics.Color.alpha(pixels[row + x]) > 15) {
                minX = min(minX, x); minY = min(minY, y)
                maxX = max(maxX, x); maxY = max(maxY, y)
            }
        }
    }
    if (maxX < minX || maxY < minY) return null
    val l = (minX - paddingPx).coerceAtLeast(0)
    val t = (minY - paddingPx).coerceAtLeast(0)
    val r = (maxX + paddingPx).coerceAtMost(w - 1)
    val b = (maxY + paddingPx).coerceAtMost(h - 1)
    return Bitmap.createBitmap(src, l, t, r - l + 1, b - t + 1)
}

@Composable
fun DraggableResizableImageOverlay(
    overlay: PageOverlay.ImageOverlay,
    pageWidthPx: Float,
    pageHeightPx: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onMove: (newXFraction: Float, newYFraction: Float) -> Unit,
    onResize: (newWidthFraction: Float) -> Unit,
    onDelete: () -> Unit
) {
    if (pageWidthPx <= 0f || pageHeightPx <= 0f) return
    val density = LocalDensity.current
    val currentOverlay by rememberUpdatedState(overlay)
    val currentW by rememberUpdatedState(pageWidthPx)
    val currentH by rememberUpdatedState(pageHeightPx)
    val boxWidthPx = overlay.widthFraction * pageWidthPx
    val boxHeightPx = boxWidthPx / overlay.aspectRatio.coerceAtLeast(0.05f)
    val offsetX = (overlay.xFraction * pageWidthPx).roundToInt()
    val offsetY = (overlay.yFraction * pageHeightPx).roundToInt()

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetX, offsetY) }
            .size(
                width = with(density) { boxWidthPx.toDp() },
                height = with(density) { boxHeightPx.toDp() }
            )
            .clickable { onSelect() }
            .pointerInput(overlay.id) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val nx = (currentOverlay.xFraction + drag.x / currentW)
                        .coerceIn(0f, (1f - currentOverlay.widthFraction).coerceAtLeast(0f))
                    val hFrac = (currentOverlay.widthFraction * currentW) /
                            (currentOverlay.aspectRatio * currentH).coerceAtLeast(1f)
                    val ny = (currentOverlay.yFraction + drag.y / currentH)
                        .coerceIn(0f, (1f - hFrac).coerceAtLeast(0f))
                    onMove(nx, ny)
                }
            }
    ) {
        Image(
            bitmap = overlay.bitmap.asImageBitmap(),
            contentDescription = "Placed signature or image",
            modifier = Modifier.fillMaxSize().padding(4.dp)
        )
        if (isSelected) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    color = Color(0xFF2563EB),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 10.dp, y = (-10).dp)
                    .size(22.dp)
                    .background(Color(0xFFDC2626), CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 10.dp, y = 10.dp)
                    .size(24.dp)
                    .background(Color.White, CircleShape)
                    .border(1.5.dp, Color(0xFF2563EB), CircleShape)
                    .pointerInput(overlay.id) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val deltaFrac = drag.x / currentW
                            val maxWidth = (1f - currentOverlay.xFraction).coerceAtLeast(0.10f)
                            onResize((currentOverlay.widthFraction + deltaFrac).coerceIn(0.08f, maxWidth))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.OpenInFull, contentDescription = "Resize", tint = Color(0xFF2563EB), modifier = Modifier.size(13.dp))
            }
        }
    }
}
