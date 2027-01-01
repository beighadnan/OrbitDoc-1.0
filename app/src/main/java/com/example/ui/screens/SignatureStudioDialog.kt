package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.TealPrimary

data class SignaturePath(
    val points: List<androidx.compose.ui.geometry.Offset>,
    val color: Color
)

@Composable
fun SignatureStudioDialog(
    onDismiss: () -> Unit,
    onSignatureCreated: (Bitmap) -> Unit
) {
    val paths = remember { mutableStateListOf<SignaturePath>() }
    var currentPath = remember { mutableStateListOf<androidx.compose.ui.geometry.Offset>() }
    var selectedColor by remember { mutableStateOf(Color.Black) }

    val colors = listOf(Color.Black, Color.Blue, Color.Red, Color.DarkGray)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Create, contentDescription = null, tint = TealPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create Signature", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                }

                // Drawing Canvas box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentPath = mutableStateListOf(offset)
                                    paths.add(SignaturePath(currentPath, selectedColor))
                                },
                                onDrag = { change, _ ->
                                    currentPath.add(change.position)
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        paths.forEach { sig ->
                            if (sig.points.size > 1) {
                                val composePath = Path().apply {
                                    moveTo(sig.points.first().x, sig.points.first().y)
                                    for (i in 1 until sig.points.size) {
                                        lineTo(sig.points[i].x, sig.points[i].y)
                                    }
                                }
                                drawPath(
                                    path = composePath,
                                    color = sig.color,
                                    style = Stroke(width = 4.dp.toPx())
                                )
                            }
                        }
                    }
                    if (paths.isEmpty()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text("Sign here", style = MaterialTheme.typography.bodyLarge, color = Color.Gray.copy(alpha = 0.5f))
                        }
                    }
                }

                // Color picker & Clear
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        colors.forEach { c ->
                            val selected = selectedColor == c
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (selected) 2.dp else 0.dp, TealPrimary, CircleShape)
                                    .clickable { selectedColor = c }
                            )
                        }
                    }
                    OutlinedButton(onClick = { paths.clear() }) {
                        Text("Clear")
                    }
                }

                // Save button
                Button(
                    onClick = {
                        if (paths.isNotEmpty()) {
                            val bmp = Bitmap.createBitmap(800, 300, Bitmap.Config.ARGB_8888)
                            val canvas = AndroidCanvas(bmp)
                            canvas.drawColor(AndroidColor.TRANSPARENT)
                            val paint = Paint().apply {
                                isAntiAlias = true
                                strokeWidth = 6f
                                style = Paint.Style.STROKE
                                strokeCap = Paint.Cap.ROUND
                                strokeJoin = Paint.Join.ROUND
                            }
                            paths.forEach { sig ->
                                paint.color = android.graphics.Color.argb(
                                    (sig.color.alpha * 255).toInt(),
                                    (sig.color.red * 255).toInt(),
                                    (sig.color.green * 255).toInt(),
                                    (sig.color.blue * 255).toInt()
                                )
                                if (sig.points.size > 1) {
                                    val androidPath = AndroidPath().apply {
                                        moveTo(sig.points.first().x, sig.points.first().y)
                                        for (i in 1 until sig.points.size) {
                                            lineTo(sig.points[i].x, sig.points[i].y)
                                        }
                                    }
                                    canvas.drawPath(androidPath, paint)
                                }
                            }
                            onSignatureCreated(bmp)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Done & Insert Signature")
                }
            }
        }
    }
}
