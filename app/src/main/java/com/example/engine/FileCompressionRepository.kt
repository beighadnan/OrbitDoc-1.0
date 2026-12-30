package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class FileCompressionRepository(
    private val context: Context,
    baseUrl: String
) {
    private val api: CompressionApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(2, TimeUnit.MINUTES)
            .readTimeout(5, TimeUnit.MINUTES)
            .build()
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .build()
            .create(CompressionApi::class.java)
    }

    fun compressWithProgress(
        uri: Uri,
        preset: CompressionPreset
    ): Flow<CompressionState> = channelFlow {
        val fileName = getFileName(uri) ?: "upload.bin"
        val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val tempUploadFile = File(context.cacheDir, "upload_${System.currentTimeMillis()}_$fileName")
        var outputFile: File? = null

        try {
            // 1. Copy ContentResolver URI to a temporary file
            send(CompressionState.Preparing)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempUploadFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        ensureActive()
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalArgumentException("Cannot read selected file")

            // 2. Wrap file in ProgressRequestBody for real-time upload tracking
            val progressBody = ProgressRequestBody(
                file = tempUploadFile,
                contentType = mimeType.toMediaTypeOrNull()
            ) { percent ->
                trySend(CompressionState.Uploading(percent))
                if (percent == 100) {
                    trySend(CompressionState.Processing)
                }
            }

            val filePart = MultipartBody.Part.createFormData(
                name = "file",
                filename = fileName,
                body = progressBody
            )
            val presetPart = preset.apiValue.toRequestBody("text/plain".toMediaType())

            // 3. Execute upload & wait for server compression
            val response = api.compressFile(filePart, presetPart)
            if (!response.isSuccessful) {
                val errorMsg = response.errorBody()?.string() ?: "Server error ${response.code()}"
                throw RuntimeException(errorMsg)
            }
            val body = response.body() ?: throw IllegalStateException("Empty response body")

            // 4. Stream compressed output to disk with real-time download tracking
            val outExt = if (mimeType.startsWith("video/")) "mp4" else "pdf"
            val baseName = fileName.substringBeforeLast(".")
            val targetFile = File(
                context.getExternalFilesDir(null) ?: context.cacheDir,
                "${baseName}_compressed.$outExt"
            )
            outputFile = targetFile

            val totalDownloadBytes = body.contentLength().takeIf { it > 0L }
                ?: response.headers()["X-Compressed-Size"]?.toLongOrNull()
                ?: -1L

            var downloadedBytes = 0L
            var lastDownloadPercent = -1

            if (totalDownloadBytes <= 0L) {
                send(CompressionState.Downloading(percent = null))
            }

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        ensureActive()
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalDownloadBytes > 0L) {
                            val percent = ((downloadedBytes * 100) / totalDownloadBytes)
                                .toInt()
                                .coerceIn(0, 100)
                            if (percent != lastDownloadPercent) {
                                lastDownloadPercent = percent
                                send(CompressionState.Downloading(percent))
                            }
                        }
                    }
                }
            }

            // 5. Emit final result
            val originalSize = response.headers()["X-Original-Size"]?.toLongOrNull()
                ?: tempUploadFile.length()
            val compressedSize = response.headers()["X-Compressed-Size"]?.toLongOrNull()
                ?: targetFile.length()
            val wasSkipped = response.headers()["X-Compression-Skipped"]
                .equals("true", ignoreCase = true)

            send(
                CompressionState.Success(
                    CompressionResult(
                        outputFile = targetFile,
                        originalBytes = originalSize,
                        compressedBytes = compressedSize,
                        wasSkipped = wasSkipped
                    )
                )
            )
        } catch (ce: CancellationException) {
            // Delete incomplete download if the user cancelled mid-stream
            outputFile?.takeIf { it.exists() }?.delete()
            throw ce
        } catch (e: Exception) {
            outputFile?.takeIf { it.exists() }?.delete()
            send(CompressionState.Error(e))
        } finally {
            if (tempUploadFile.exists()) tempUploadFile.delete()
        }
    }.flowOn(Dispatchers.IO)

    private fun getFileName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }
}
