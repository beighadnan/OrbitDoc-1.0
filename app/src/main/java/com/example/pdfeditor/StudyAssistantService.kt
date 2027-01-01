package com.example.pdfeditor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Flashcard(val question: String, val answer: String)
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

class StudyAssistantService(private val backendEndpoint: String) {
    /** 1) Study Assistant (Q&A grounded in extracted PDF text) */
    suspend fun askAboutPdf(pdfText: String, question: String): String =
        postPrompt(
            system = "Answer strictly using the provided PDF text. Be concise and cite relevant sections.",
            user = "PDF:\n${pdfText.take(24_000)}\n\nQuestion: $question"
        )

    /** 2) Create AI Flashcards */
    suspend fun generateFlashcards(pdfText: String, count: Int = 8): List<Flashcard> {
        val raw = postPrompt(
            system = "Return ONLY a JSON array of objects with keys 'question' and 'answer'.",
            user = "Create $count study flashcards from:\n${pdfText.take(24_000)}"
        )
        val arr = JSONArray(extractJsonArray(raw))
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            Flashcard(obj.getString("question"), obj.getString("answer"))
        }
    }

    /** 3) Create AI Quiz */
    suspend fun generateQuiz(pdfText: String, count: Int = 5): List<QuizQuestion> {
        val raw = postPrompt(
            system = "Return ONLY a JSON array of objects: {question, options (4 strings), correctIndex (0-3), explanation}.",
            user = "Create $count multiple-choice quiz questions from:\n${pdfText.take(24_000)}"
        )
        val arr = JSONArray(extractJsonArray(raw))
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val opts = obj.getJSONArray("options")
            QuizQuestion(
                question = obj.getString("question"),
                options = (0 until opts.length()).map { opts.getString(it) },
                correctIndex = obj.getInt("correctIndex"),
                explanation = obj.optString("explanation", "")
            )
        }
    }

    /** 4) Create AI Study Guide */
    suspend fun generateStudyGuide(pdfText: String): String =
        postPrompt(
            system = "Create a structured study guide with Key Topics, Important Dates/Figures, Definitions, and Quick Review Bullets.",
            user = pdfText.take(24_000)
        )

    private suspend fun postPrompt(system: String, user: String): String = withContext(Dispatchers.IO) {
        val conn = (URL(backendEndpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 15_000
            readTimeout = 45_000
        }
        val body = JSONObject().put("system", system).put("user", user).toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val responseText = stream.bufferedReader().use { it.readText() }
        conn.disconnect()
        JSONObject(responseText).optString("content", responseText)
    }

    private fun extractJsonArray(raw: String): String {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        return if (start >= 0 && end > start) raw.substring(start, end + 1) else "[]"
    }
}
