package com.example.engine

import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.File

class ProgressRequestBody(
    private val file: File,
    private val contentType: MediaType?,
    private val onProgress: (percent: Int) -> Unit
) : RequestBody() {
    override fun contentType(): MediaType? = contentType

    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val totalBytes = contentLength()
        if (totalBytes <= 0L) {
            onProgress(100)
            return
        }
        var uploadedBytes = 0L
        var lastEmittedPercent = -1
        file.source().use { source ->
            var bytesRead: Long
            while (source.read(sink.buffer, CHUNK_SIZE).also { bytesRead = it } != -1L) {
                uploadedBytes += bytesRead
                sink.flush()
                val percent = ((uploadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                if (percent != lastEmittedPercent) {
                    lastEmittedPercent = percent
                    onProgress(percent)
                }
            }
        }
    }

    private companion object {
        const val CHUNK_SIZE = 16L * 1024L // 16 KB chunks
    }
}
