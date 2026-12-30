package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.ImageEngine
import com.example.engine.RedactionBox
import com.example.engine.VaultEntry
import com.example.ui.theme.CoralPdf
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.ProSuiteUiState
import com.example.viewmodel.ProSuiteViewModel
import kotlin.math.abs
import kotlin.math.min

@Composable
internal fun SecurityAndIdCardPane(state: ProSuiteUiState, vm: ProSuiteViewModel) {
    val frontPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickIdFront(uri)
    }
    val backPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickIdBack(uri)
    }
    val secPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickSecurityImage(uri)
    }

    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1:1 Physical ID Card A4 PDF
        item {
            ProCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Badge, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("1:1 Physical ID Card A4 PDF", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Places Front & Back scans at exact ISO/IEC 7810 ID-1 size (85.6 × 53.98 mm) centered on printable A4.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { frontPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(if (state.idFront != null) "Front ✓" else "Pick Front")
                    }
                    OutlinedButton(
                        onClick = { backPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(if (state.idBack != null) "Back ✓" else "Pick Back")
                    }
                }
                Button(
                    onClick = vm::buildIdCardA4Pdf,
                    enabled = state.idFront != null,
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("id_card_a4_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create 1:1 A4 ID PDF")
                }
            }
        }

        // Permanent Visual Redaction & Purpose Watermark
        item {
            ProCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Security, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Watermark & Permanent Redaction", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Burn a diagonal KYC watermark (strips EXIF/GPS metadata) and drag across the preview to draw permanent black redaction boxes before flattening to PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { secPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sec_pick_doc_button")
                ) {
                    Text("Pick Sensitive Document")
                }
                OutlinedTextField(
                    value = state.watermarkText,
                    onValueChange = vm::updateWatermarkText,
                    label = { Text("Purpose Watermark Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = vm::previewPurposeWatermark,
                        enabled = state.securitySource != null,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Apply Watermark")
                    }
                    if (state.redactionBoxes.isNotEmpty()) {
                        OutlinedButton(onClick = vm::clearRedactionBoxes, modifier = Modifier.height(46.dp)) {
                            Text("Clear (${state.redactionBoxes.size})")
                        }
                    }
                }

                state.securityPreview?.let { bmp ->
                    val aspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.6f, 1.5f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .pointerInput(bmp) {
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        dragStart = pos
                                        dragEnd = pos
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        dragEnd = change.position
                                    },
                                    onDragEnd = {
                                        val s = dragStart
                                        val e = dragEnd
                                        if (s != null && e != null && size.width > 0 && size.height > 0) {
                                            val x = (min(s.x, e.x) / size.width).coerceIn(0f, 1f)
                                            val y = (min(s.y, e.y) / size.height).coerceIn(0f, 1f)
                                            val w = (abs(e.x - s.x) / size.width).coerceIn(0.02f, 1f - x)
                                            val h = (abs(e.y - s.y) / size.height).coerceIn(0.02f, 1f - y)
                                            vm.addRedactionBox(RedactionBox(x, y, w, h))
                                        }
                                        dragStart = null
                                        dragEnd = null
                                    }
                                )
                            }
                            .testTag("redaction_canvas")
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Drag to draw black redaction boxes",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            state.redactionBoxes.forEach { b ->
                                drawRect(
                                    color = Color.Black,
                                    topLeft = Offset(b.x * size.width, b.y * size.height),
                                    size = Size(b.w * size.width, b.h * size.height)
                                )
                            }
                            val s = dragStart
                            val e = dragEnd
                            if (s != null && e != null) {
                                drawRect(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    topLeft = Offset(min(s.x, e.x), min(s.y, e.y)),
                                    size = Size(abs(e.x - s.x), abs(e.y - s.y))
                                )
                            }
                        }
                    }
                    Button(
                        onClick = vm::exportFlattenedRedactedPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = CoralPdf),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_redacted_pdf_button")
                    ) {
                        Text("Flatten & Export Safe PDF")
                    }
                }
            }
        }
    }
}

@Composable
internal fun PinVaultPane(state: ProSuiteUiState, vm: ProSuiteViewModel) {
    var titleDraft by remember { mutableStateOf("Protected ID Document") }
    var pinDraft by remember { mutableStateOf("") }
    var unlockTarget by remember { mutableStateOf<VaultEntry?>(null) }
    var unlockPin by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.lockUriInVault(uri, titleDraft, pinDraft)
            pinDraft = ""
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Encrypted On-Device PIN Vault", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Encrypts files locally with AES-256-GCM + PBKDF2 (100,000 rounds). Your PIN is never stored on disk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Document Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { pinDraft = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text("4–8 Digit Vault PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("vault_pin_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { filePicker.launch(arrayOf("application/pdf", "image/*")) },
                        enabled = pinDraft.length >= 4,
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("vault_lock_file_button")
                    ) {
                        Text("Lock Any File")
                    }
                    OutlinedButton(
                        onClick = {
                            vm.lockLastPdfInVault(titleDraft, pinDraft)
                            pinDraft = ""
                        },
                        enabled = pinDraft.length >= 4 && state.lastGeneratedPdf != null,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Lock Last PDF")
                    }
                }
            }
        }

        if (state.vaultEntries.isEmpty()) {
            item {
                ProCard {
                    Text(
                        text = "No encrypted documents yet. Set a 4–8 digit PIN above to lock a PDF or image privately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.vaultEntries, key = { it.id }) { entry ->
                ProCard {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${ImageEngine.formatBytes(entry.sizeBytes)} · AES-256 encrypted",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { unlockPin = ""; unlockTarget = entry }) {
                            Icon(Icons.Outlined.LockOpen, contentDescription = "Unlock ${entry.title}", tint = TealPrimary)
                        }
                        IconButton(onClick = { vm.deleteVaultEntry(entry) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${entry.title}", tint = ErrorRed)
                        }
                    }
                }
            }
        }
    }

    unlockTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { unlockTarget = null },
            title = { Text("Unlock \"${entry.title}\"") },
            text = {
                OutlinedTextField(
                    value = unlockPin,
                    onValueChange = { unlockPin = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text("Enter Vault PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val pin = unlockPin
                    unlockTarget = null
                    vm.unlockVaultEntry(entry, pin)
                }) { Text("Unlock & Open") }
            },
            dismissButton = {
                TextButton(onClick = { unlockTarget = null }) { Text("Cancel") }
            }
        )
    }
}
