package com.example.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: ChatSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class ChatSender {
    USER,
    GEMINI,
    SYSTEM
}

object GeminiChatEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun sendMessage(apiKey: String, history: List<ChatMessage>, userPrompt: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            throw IllegalArgumentException("Please enter your Gemini API key first.")
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        
        val contentsArray = JSONArray()
        // Build conversation history
        for (msg in history) {
            if (msg.sender == ChatSender.SYSTEM) continue
            val role = if (msg.sender == ChatSender.USER) "user" else "model"
            val parts = JSONArray().put(JSONObject().put("text", msg.text))
            contentsArray.put(JSONObject().put("role", role).put("parts", parts))
        }
        // Add current user prompt
        val currentParts = JSONArray().put(JSONObject().put("text", userPrompt))
        contentsArray.put(JSONObject().put("role", "user").put("parts", currentParts))

        val bodyJson = JSONObject().put("contents", contentsArray)
        val body = bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(url)
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val responseString = response.body?.string() ?: throw IllegalStateException("Empty response from Gemini API")
            if (!response.isSuccessful) {
                throw IllegalStateException("Gemini API Error (${response.code}): $responseString")
            }
            val json = JSONObject(responseString)
            val candidates = json.optJSONArray("candidates")
            if (candidates != null && candidates.length() > 0) {
                val candidate = candidates.getJSONObject(0)
                val content = candidate.optJSONObject("content")
                val parts = content?.optJSONArray("parts")
                if (parts != null && parts.length() > 0) {
                    return@withContext parts.getJSONObject(0).optString("text", "").trim()
                }
            }
            throw IllegalStateException("No text returned in Gemini response.")
        }
    }
}
