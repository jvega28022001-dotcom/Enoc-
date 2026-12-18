package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "AiHordeTextClient"
private val HORDE_JSON_TYPE = "application/json; charset=utf-8".toMediaType()

/**
 * Zero-cost, keyless (official anonymous key "0000000000") open GPU cluster text generation fallback.
 * Unlike Pollinations, AI Horde does NOT impose a 1-reply-per-45s shared network/VPN IP lock,
 * making it an essential independent backup when Gemini is throttled and VPN IPs trigger Pollinations 402.
 */
class AiHordeTextClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun generateFreeText(
        systemPrompt: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        maxNewTokens: Int = 512,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val formattedPrompt = buildChatMlPrompt(systemPrompt, historyMessages, userPrompt)

        val payload = JSONObject()
            .put("prompt", formattedPrompt)
            .put("trusted_workers", false)
            .put("slow_workers", true)
            .put(
                "params",
                JSONObject()
                    .put("max_context_length", 4096)
                    .put("max_length", maxNewTokens.coerceIn(180, 768))
                    .put("temperature", 0.65)
                    .put("top_p", 0.92)
                    .put("rep_pen", 1.12)
                    .put(
                        "stop_sequence",
                        JSONArray(listOf("<|im_end|>", "<|eot_id|>", "<|im_start|>", "</s>"))
                    )
            )

        val submitReq = Request.Builder()
            .url("https://aihorde.net/api/v2/generate/text/async")
            .header("apikey", "0000000000")
            .header("Client-Agent", "EnocAndroid:8.2:aistudio")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(HORDE_JSON_TYPE))
            .build()

        val jobId = client.newCall(submitReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AI Horde Texto HTTP ${resp.code}: ${raw.take(140)}")
            }
            JSONObject(raw).optString("id").ifBlank {
                throw IllegalStateException("AI Horde Texto no devolvió ID de trabajo")
            }
        }

        // Poll up to ~48 seconds (every 2.5s)
        val deadline = System.currentTimeMillis() + 48_000L
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            delay(2_500L)

            val statusReq = Request.Builder()
                .url("https://aihorde.net/api/v2/generate/text/status/$jobId")
                .header("Client-Agent", "EnocAndroid:8.2:aistudio")
                .get()
                .build()

            val obj = client.newCall(statusReq).execute().use { resp ->
                if (!resp.isSuccessful) null
                else runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
            } ?: continue

            if (obj.optBoolean("faulted", false) || !obj.optBoolean("is_possible", true)) {
                throw IllegalStateException("Trabajo de texto cancelado por cola de AI Horde")
            }

            if (obj.optBoolean("done", false)) {
                val gen = obj.optJSONArray("generations")?.optJSONObject(0)
                val rawText = gen?.optString("text").orEmpty()
                val modelName = gen?.optString("model").orEmpty()
                    .substringAfterLast('/')
                    .ifBlank { "OpenLLM" }
                val cleaned = cleanOutput(rawText)
                if (cleaned.isNotBlank()) {
                    return@withContext cleaned to "AI Horde · $modelName"
                }
                throw IllegalStateException("AI Horde devolvió texto vacío")
            }
        }

        throw IllegalStateException("AI Horde Texto superó el tiempo de espera en cola comunitaria")
    }

    private fun buildChatMlPrompt(
        systemPrompt: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
    ): String = buildString {
        append("<|im_start|>system\n")
        append(sanitizeForJson(systemPrompt).take(2_800))
        append("<|im_end|>\n")

        historyMessages.takeLast(4).forEach { msg ->
            val role = if (msg.role == "USER") "user" else "assistant"
            val snippet = sanitizeForJson(msg.content).take(500)
            if (snippet.isNotBlank()) {
                append("<|im_start|>$role\n$snippet<|im_end|>\n")
            }
        }

        append("<|im_start|>user\n")
        append(sanitizeForJson(userPrompt).take(4_000))
        append("<|im_end|>\n<|im_start|>assistant\n")
    }

    private fun sanitizeForJson(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\u0000' -> continue
                ch == '\n' || ch == '\r' || ch == '\t' -> sb.append(ch)
                ch.code in 1..31 || ch.code == 127 -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun cleanOutput(raw: String): String {
        return raw
            .replace("<|im_end|>", "")
            .replace("<|eot_id|>", "")
            .replace("</s>", "")
            .replace("<|endoftext|>", "")
            .replace(Regex("<think>.*?</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .trim()
    }
}
