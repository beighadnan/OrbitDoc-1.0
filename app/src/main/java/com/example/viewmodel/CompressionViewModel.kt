package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.CompressionPreset
import com.example.engine.CompressionState
import com.example.engine.FileCompressionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CompressionViewModel(
    private val repository: FileCompressionRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow<CompressionState?>(null)
    val uiState: StateFlow<CompressionState?> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun startCompression(uri: Uri, preset: CompressionPreset) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            repository.compressWithProgress(uri, preset).collect { state ->
                _uiState.value = state
            }
        }
    }

    fun cancelCompression() {
        activeJob?.cancel()
        _uiState.value = null
    }
}
