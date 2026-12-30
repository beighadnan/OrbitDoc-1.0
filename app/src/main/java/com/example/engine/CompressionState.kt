package com.example.engine

sealed interface CompressionState {
    /** Copying the picked URI into a temporary cache file */
    data object Preparing : CompressionState

    /** Streaming the original file to the server (0..100) */
    data class Uploading(val percent: Int) : CompressionState

    /** Upload finished; waiting for server-side FFmpeg / Ghostscript to finish */
    data object Processing : CompressionState

    /** Streaming the compressed file back to device storage (0..100, or null if size unknown) */
    data class Downloading(val percent: Int?) : CompressionState

    data class Success(val result: CompressionResult) : CompressionState

    data class Error(val throwable: Throwable) : CompressionState
}
