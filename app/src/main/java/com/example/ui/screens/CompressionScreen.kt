package com.example.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.CompressionPreset
import com.example.engine.CompressionResult
import com.example.engine.CompressionState
import com.example.engine.DownloadsSaver
import com.example.viewmodel.CompressionViewModel
import kotlinx.coroutines.launch

private data class PickedFileInfo(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressionScreen(
    viewModel: CompressionViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var selectedFile by remember { mutableStateOf<PickedFileInfo?>(null) }
    var selectedPreset by rememberSaveable { mutableStateOf(CompressionPreset.BALANCED) }
    var isSavingToDownloads by remember { mutableStateOf(false) }
    var savedToDownloads by remember { mutableStateOf(false) }

    val isRunning = uiState is CompressionState.Preparing ||
        uiState is CompressionState.Uploading ||
        uiState is CompressionState.Processing ||
        uiState is CompressionState.Downloading

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedFile = queryFileInfo(context, uri)
            savedToDownloads = false
            viewModel.cancelCompression()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("Compress Video or PDF") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 768.dp)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // 1. File Picker Section
                FilePickerCard(
                    pickedFile = selectedFile,
                    enabled = !isRunning,
                    onPickClick = {
                        filePickerLauncher.launch(arrayOf("video/*", "application/pdf"))
                    }
                )

                // 2. Preset Chips Section
                PresetSelectorSection(
                    selectedPreset = selectedPreset,
                    enabled = !isRunning,
                    onSelect = { selectedPreset = it }
                )

                // 3. Primary Action / Cancel Button
                if (!isRunning) {
                    Button(
                        onClick = {
                            selectedFile?.let { file ->
                                savedToDownloads = false
                                viewModel.startCompression(file.uri, selectedPreset)
                            }
                        },
                        enabled = selectedFile != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Compress File")
                    }
                }

                // 4. Progress, Result, or Error State
                AnimatedContent(
                    targetState = uiState,
                    label = "compression_state"
                ) { state ->
                    when (state) {
                        null -> Unit

                        is CompressionState.Preparing,
                        is CompressionState.Uploading,
                        is CompressionState.Processing,
                        is CompressionState.Downloading -> {
                            ProgressCard(
                                state = state,
                                onCancel = { viewModel.cancelCompression() }
                            )
                        }

                        is CompressionState.Success -> {
                            ResultCard(
                                result = state.result,
                                isSaving = isSavingToDownloads,
                                isSaved = savedToDownloads,
                                onSaveClick = {
                                    scope.launch {
                                        isSavingToDownloads = true
                                        DownloadsSaver.saveToDownloads(context, state.result.outputFile)
                                            .onSuccess {
                                                savedToDownloads = true
                                                snackbarHostState.showSnackbar(
                                                    "Saved ${state.result.outputFile.name} to Downloads"
                                                )
                                            }
                                            .onFailure { error ->
                                                snackbarHostState.showSnackbar(
                                                    error.localizedMessage ?: "Failed to save file"
                                                )
                                            }
                                        isSavingToDownloads = false
                                    }
                                }
                            )
                        }

                        is CompressionState.Error -> {
                            ErrorCard(
                                message = state.throwable.localizedMessage ?: "Compression failed",
                                onRetry = {
                                    selectedFile?.let { file ->
                                        viewModel.startCompression(file.uri, selectedPreset)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilePickerCard(
    pickedFile: PickedFileInfo?,
    enabled: Boolean,
    onPickClick: () -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Selected File",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (pickedFile != null) {
                Text(
                    text = pickedFile.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeLabel = if (pickedFile.sizeBytes > 0L) {
                    Formatter.formatShortFileSize(context, pickedFile.sizeBytes)
                } else {
                    "Unknown size"
                }
                Text(
                    text = "Original size: $sizeLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "No video or PDF selected",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            OutlinedButton(
                onClick = onPickClick,
                enabled = enabled
            ) {
                Text(if (pickedFile == null) "Choose Video or PDF" else "Change File")
            }
        }
    }
}

@Composable
private fun PresetSelectorSection(
    selectedPreset: CompressionPreset,
    enabled: Boolean,
    onSelect: (CompressionPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Compression Level",
            style = MaterialTheme.typography.titleSmall
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompressionPreset.entries.forEach { preset ->
                FilterChip(
                    selected = preset == selectedPreset,
                    onClick = { onSelect(preset) },
                    enabled = enabled,
                    label = {
                        Text(
                            when (preset) {
                                CompressionPreset.LIGHT -> "Light"
                                CompressionPreset.BALANCED -> "Balanced"
                                CompressionPreset.STRONG -> "Strong"
                            }
                        )
                    }
                )
            }
        }

        val hint = when (selectedPreset) {
            CompressionPreset.LIGHT -> "Best quality — minimal size reduction (original res / 300 DPI)."
            CompressionPreset.BALANCED -> "Recommended — great clarity with smaller size (720p / 150 DPI)."
            CompressionPreset.STRONG -> "Smallest file — ideal for messaging or slow networks (480p / 72 DPI)."
        }
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProgressCard(
    state: CompressionState,
    onCancel: () -> Unit
) {
    val (statusTitle, rawPercent) = when (state) {
        is CompressionState.Preparing -> "Preparing file..." to null
        is CompressionState.Uploading -> "Uploading... ${state.percent}%" to state.percent
        is CompressionState.Processing -> "Compressing on server..." to null
        is CompressionState.Downloading -> {
            val label = state.percent?.let { "Downloading... $it%" } ?: "Downloading compressed file..."
            label to state.percent
        }
        else -> "" to null
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = statusTitle,
                style = MaterialTheme.typography.titleSmall
            )

            if (rawPercent != null) {
                val animatedProgress by animateFloatAsState(
                    targetValue = rawPercent / 100f,
                    animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                    label = "transfer_progress"
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun ResultCard(
    result: CompressionResult,
    isSaving: Boolean,
    isSaved: Boolean,
    onSaveClick: () -> Unit
) {
    val context = LocalContext.current
    val beforeSize = Formatter.formatShortFileSize(context, result.originalBytes)
    val afterSize = Formatter.formatShortFileSize(context, result.compressedBytes)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (result.wasSkipped) "Already Optimized" else "Compression Complete",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = if (result.wasSkipped) {
                    "This file couldn't be reduced further ($beforeSize). Original file kept."
                } else {
                    "$beforeSize → $afterSize (${result.savedPercent}% smaller)"
                },
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSaveClick,
                enabled = !isSaving && !isSaved,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        isSaving -> "Saving..."
                        isSaved -> "Saved to Downloads"
                        else -> "Save to Downloads"
                    }
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Something went wrong",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            OutlinedButton(onClick = onRetry) {
                Text("Try Again")
            }
        }
    }
}

private fun queryFileInfo(context: Context, uri: Uri): PickedFileInfo {
    var name = uri.lastPathSegment ?: "Selected file"
    var size = -1L

    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
    }

    return PickedFileInfo(uri = uri, name = name, sizeBytes = size)
}
