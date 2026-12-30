package com.example.engine

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Streaming
import java.io.File

enum class CompressionPreset(val apiValue: String) {
    LIGHT("light"),
    BALANCED("balanced"),
    STRONG("strong")
}

data class CompressionResult(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val wasSkipped: Boolean
) {
    val savedPercent: Int
        get() = if (originalBytes > 0) {
            (((originalBytes - compressedBytes).toDouble() / originalBytes) * 100).toInt()
        } else 0
}

interface CompressionApi {
    @Streaming // Streams response directly to disk instead of loading into RAM
    @Multipart
    @POST("compress")
    suspend fun compressFile(
        @Part file: MultipartBody.Part,
        @Part("preset") preset: RequestBody
    ): Response<ResponseBody>
}
