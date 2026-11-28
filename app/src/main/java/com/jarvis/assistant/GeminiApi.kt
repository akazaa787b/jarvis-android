package com.jarvis.assistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal object GeminiApi {
    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"
    private val client = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()

    suspend fun generate(
        apiKey: String,
        prompt: String,
        imageBase64: String? = null,
        googleSearch: Boolean = false,
        jsonResponse: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Add your Gemini API key in AI setup." }
        val parts = JSONArray()
        if (!imageBase64.isNullOrBlank()) {
            parts.put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", imageBase64)))
        }
        parts.put(JSONObject().put("text", prompt))
        val content = JSONObject().put("role", "user").put("parts", parts)
        val payload = JSONObject().put("contents", JSONArray().put(content))
            .put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 4096))
        if (jsonResponse) payload.getJSONObject("generationConfig").put("responseMimeType", "application/json")
        // Google Search grounding is not included in the Gemini free tier for this model.
        val request = Request.Builder().url(ENDPOINT)
            .header("x-goog-api-key", apiKey.trim())
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = try { JSONObject(raw).getJSONObject("error").optString("message") } catch (_: Exception) { "" }
                val reason = when (response.code) {
                    400 -> "Gemini rejected the request. Check the API key and request."
                    401, 403 -> "Gemini API key was rejected. Check that it is active and has Gemini API access."
                    404 -> "The selected Gemini model is unavailable for this API key or project."
                    429 -> "Gemini free-tier quota or rate limit reached. Wait and try again later."
                    500, 503 -> "Gemini is temporarily unavailable. Try again later."
                    else -> "Gemini API error (HTTP ${response.code})."
                }
                throw IllegalStateException(if (detail.isBlank()) reason else "$reason $detail".take(420))
            }
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates") ?: JSONArray()
            val candidate = candidates.optJSONObject(0) ?: throw IllegalStateException("Gemini returned no answer. The request may have been blocked.")
            val responseParts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            val answer = buildString {
                for (i in 0 until responseParts.length()) {
                    val part = responseParts.optJSONObject(i) ?: continue
                    if (!part.optBoolean("thought", false)) append(part.optString("text"))
                }
            }.trim()
            if (answer.isBlank()) {
                val reason = candidate.optString("finishReason")
                throw IllegalStateException("Gemini returned no text (reason: ${reason.ifBlank { "unknown" }}).")
            }
            val sources = linkedMapOf<String, String>()
            val grounding = candidate.optJSONObject("groundingMetadata")
            val chunks = grounding?.optJSONArray("groundingChunks") ?: JSONArray()
            for (i in 0 until chunks.length()) {
                val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                val uri = web.optString("uri")
                if (uri.startsWith("https://") || uri.startsWith("http://")) {
                    sources[uri] = "- ${web.optString("title", uri)}: $uri"
                }
            }
            if (sources.isNotEmpty()) {
                answer + "\n\nSources:\n" + sources.values.joinToString("\n")
            } else if (googleSearch) {
                answer + "\n\nNote: Live Google Search grounding is not available on this free-tier configuration, so current prices and latest facts have not been independently verified."
            } else answer
        }
    }
}
