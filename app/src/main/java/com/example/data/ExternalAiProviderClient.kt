package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.core.SecretKeyResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "ExternalAiProviderClient"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private const val PROVIDER_COOLDOWN_MS = 75_000L

data class ExternalAiTarget(
    val providerId: String,
    val displayLabel: String,
    val endpointUrl: String,
    val modelId: String,
    val apiKey: String?,
    val extraHeaders: Map<String, String> = emptyMap(),
    val supportsVision: Boolean = false,
    val supportsStreaming: Boolean = true,
    val timeoutMs: Long = 26_000L,
)

/**
 * OpenAI-compatible multi-provider client supporting automatic rotation across:
 * - Groq (Llama 3.3 70B / Llama 3.1 8B)
 * - OpenRouter :free (DeepSeek R1 / Llama 3.3 / openrouter/free)
 * - GitHub Models (ChatGPT gpt-4o-mini / Copilot ecosystem / DeepSeek)
 * - DeepSeek API (deepseek-chat)
 * - OpenAI ChatGPT API (gpt-4o-mini)
 * - Pollinations Open AI (keyless community fallback: openai / deepseek / mistral)
 */
class ExternalAiProviderClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val cooldownUntil = ConcurrentHashMap<String, Long>()

    fun buildRotationTargets(
        effortLevel: EffortLevel,
        hasImages: Boolean,
    ): List<ExternalAiTarget> {
        val raw = mutableListOf<ExternalAiTarget>()

        // 1. Groq (ultra-fast free tier when GROQ_API_KEY is configured in Secrets)
        SecretKeyResolver.groqApiKey?.let { key ->
            val model = if (effortLevel == EffortLevel.FAST) "llama-3.1-8b-instant" else "llama-3.3-70b-versatile"
            raw += ExternalAiTarget(
                providerId = "groq",
                displayLabel = "Groq · $model",
                endpointUrl = "https://api.groq.com/openai/v1/chat/completions",
                modelId = model,
                apiKey = key,
                supportsVision = false,
                timeoutMs = 22_000L,
            )
        }

        // 2. OpenRouter :free (DeepSeek / Llama / Auto free router when OPENROUTER_API_KEY is configured)
        SecretKeyResolver.openRouterApiKey?.let { key ->
            val headers = mapOf(
                "HTTP-Referer" to "https://enoc.aistudio.app",
                "X-Title" to "Enoc AI Assistant",
            )
            val preferredModel = when (effortLevel) {
                EffortLevel.DEEP -> "deepseek/deepseek-r1:free"
                EffortLevel.BALANCED -> "meta-llama/llama-3.3-70b-instruct:free"
                EffortLevel.FAST -> "openrouter/free"
            }
            raw += ExternalAiTarget(
                providerId = "openrouter_primary",
                displayLabel = "OpenRouter · $preferredModel",
                endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
                modelId = preferredModel,
                apiKey = key,
                extraHeaders = headers,
                supportsVision = false,
                timeoutMs = 28_000L,
            )
            if (preferredModel != "openrouter/free") {
                raw += ExternalAiTarget(
                    providerId = "openrouter_auto",
                    displayLabel = "OpenRouter · auto:free",
                    endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
                    modelId = "openrouter/free",
                    apiKey = key,
                    extraHeaders = headers,
                    supportsVision = false,
                    timeoutMs = 26_000L,
                )
            }
        }

        // 3. GitHub Models (Official free developer inference for ChatGPT gpt-4o-mini / Copilot ecosystem / DeepSeek)
        SecretKeyResolver.githubModelsToken?.let { token ->
            raw += ExternalAiTarget(
                providerId = "github_gpt4o_mini",
                displayLabel = "GitHub/Copilot · gpt-4o-mini",
                endpointUrl = "https://models.inference.ai.azure.com/chat/completions",
                modelId = "gpt-4o-mini",
                apiKey = token,
                supportsVision = true,
                timeoutMs = 26_000L,
            )
            raw += ExternalAiTarget(
                providerId = "github_deepseek",
                displayLabel = "GitHub/Copilot · DeepSeek-V3",
                endpointUrl = "https://models.inference.ai.azure.com/chat/completions",
                modelId = "DeepSeek-V3-0324",
                apiKey = token,
                supportsVision = false,
                timeoutMs = 28_000L,
            )
        }

        // 4. DeepSeek Direct API (when DEEPSEEK_API_KEY is configured)
        SecretKeyResolver.deepSeekApiKey?.let { key ->
            raw += ExternalAiTarget(
                providerId = "deepseek",
                displayLabel = "DeepSeek · deepseek-chat",
                endpointUrl = "https://api.deepseek.com/chat/completions",
                modelId = "deepseek-chat",
                apiKey = key,
                supportsVision = false,
                timeoutMs = 28_000L,
            )
        }

        // 5. OpenAI ChatGPT API (when OPENAI_API_KEY is configured)
        SecretKeyResolver.openAiApiKey?.let { key ->
            raw += ExternalAiTarget(
                providerId = "openai",
                displayLabel = "ChatGPT · gpt-4o-mini",
                endpointUrl = "https://api.openai.com/v1/chat/completions",
                modelId = "gpt-4o-mini",
                apiKey = key,
                supportsVision = true,
                timeoutMs = 26_000L,
            )
        }

        // 6. Zero-Key Community Open Fallback (Pollinations OpenAI-compatible endpoint: ChatGPT / DeepSeek / Mistral)
        // Always available with zero API key when Gemini hits temporary rate limits.
        raw += ExternalAiTarget(
            providerId = "pollinations_openai",
            displayLabel = "Open Fallback · ChatGPT-Open",
            endpointUrl = "https://text.pollinations.ai/openai",
            modelId = "openai",
            apiKey = null,
            supportsVision = false,
            supportsStreaming = false,
            timeoutMs = 24_000L,
        )
        raw += ExternalAiTarget(
            providerId = "pollinations_deepseek",
            displayLabel = "Open Fallback · DeepSeek-Open",
            endpointUrl = "https://text.pollinations.ai/openai",
            modelId = "deepseek",
            apiKey = null,
            supportsVision = false,
            supportsStreaming = false,
            timeoutMs = 24_000L,
        )
        raw += ExternalAiTarget(
            providerId = "pollinations_mistral",
            displayLabel = "Open Fallback · Mistral-Open",
            endpointUrl = "https://text.pollinations.ai/openai",
            modelId = "mistral",
            apiKey = null,
            supportsVision = false,
            supportsStreaming = false,
            timeoutMs = 22_000L,
        )

        val now = System.currentTimeMillis()
        val ordered = if (hasImages) {
            raw.sortedByDescending { it.supportsVision }
        } else {
            raw
        }
        val (ready, cooling) = ordered.partition { (cooldownUntil[it.providerId] ?: 0L) <= now }
        return ready + cooling
    }

    /**
     * Rotates through available external providers until one succeeds cleanly.
     */
    suspend fun generateWithRotation(
        systemPrompt: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachments: List<ChatAttachment>,
        effortLevel: EffortLevel,
        onDelta: (String) -> Unit,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val hasImages = attachments.any { it.kind == AttachmentKind.IMAGE && it.bitmap != null }
        val targets = buildRotationTargets(effortLevel, hasImages)
        var lastError: Exception? = null

        for (target in targets) {
            try {
                val replyText = withTimeout(target.timeoutMs) {
                    callOpenAiCompatible(
                        target = target,
                        systemPrompt = systemPrompt,
                        historyMessages = historyMessages,
                        userPrompt = userPrompt,
                        attachments = attachments,
                        onDelta = onDelta,
                    )
                }
                if (replyText.isNotBlank()) {
                    cooldownUntil.remove(target.providerId)
                    return@withContext replyText.trim() to target.displayLabel
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                cooldownUntil[target.providerId] = System.currentTimeMillis() + PROVIDER_COOLDOWN_MS
                Log.w(TAG, "External provider ${target.displayLabel} failed (${e.localizedMessage}); rotating")
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Ningún proveedor externo estuvo disponible en este intento.")
    }

    private suspend fun callOpenAiCompatible(
        target: ExternalAiTarget,
        systemPrompt: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachments: List<ChatAttachment>,
        onDelta: (String) -> Unit,
    ): String {
        val messages = JSONArray()
        messages.put(
            JSONObject()
                .put("role", "system")
                .put("content", systemPrompt.take(12_000))
        )

        historyMessages.takeLast(8).forEach { msg ->
            val role = if (msg.role == "USER") "user" else "assistant"
            messages.put(
                JSONObject()
                    .put("role", role)
                    .put("content", msg.content.take(2_400))
            )
        }

        val combinedUserText = buildString {
            append(userPrompt)
            attachments.forEach { att ->
                if (att.extractedText.isNotBlank()) {
                    appendLine("\n[ARCHIVO ADJUNTO: ${att.fileName}]")
                    appendLine(att.extractedText.take(16_000))
                    appendLine("[FIN ARCHIVO]")
                }
            }
        }

        val imageAttachments = if (target.supportsVision) {
            attachments.filter { it.kind == AttachmentKind.IMAGE && it.bitmap != null }.take(2)
        } else {
            emptyList()
        }

        if (imageAttachments.isNotEmpty()) {
            val parts = JSONArray()
            parts.put(JSONObject().put("type", "text").put("text", combinedUserText))
            imageAttachments.forEach { imgAtt ->
                val bmp = imgAtt.bitmap ?: return@forEach
                val b64 = bitmapToBase64Jpeg(bmp)
                parts.put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                )
            }
            messages.put(JSONObject().put("role", "user").put("content", parts))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", combinedUserText))
        }

        val payload = JSONObject()
            .put("model", target.modelId)
            .put("messages", messages)
            .put("temperature", 0.6)
            .put("stream", target.supportsStreaming)

        val reqBuilder = Request.Builder()
            .url(target.endpointUrl)
            .header("Content-Type", "application/json")
            .header("User-Agent", "EnocAndroidAssistant/4.0")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))

        target.apiKey?.let { key ->
            reqBuilder.header("Authorization", "Bearer $key")
        }
        target.extraHeaders.forEach { (k, v) ->
            reqBuilder.header(k, v)
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty().take(240)
                throw IllegalStateException("HTTP ${resp.code} (${target.displayLabel}): $errBody")
            }

            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val body = resp.body ?: throw IllegalStateException("Respuesta vacía de ${target.displayLabel}")

            // Handle SSE streaming response when supported
            if (target.supportsStreaming && "text/event-stream" in contentType) {
                val buffer = StringBuilder()
                val source = body.source()
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]" || data.isBlank()) break
                    runCatching {
                        val obj = JSONObject(data)
                        val delta = obj.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?.optString("content")
                            .orEmpty()
                        if (delta.isNotEmpty()) {
                            buffer.append(delta)
                            onDelta(buffer.toString())
                        }
                    }
                }
                return stripReasoningTags(buffer.toString())
            }

            // Standard JSON Chat Completion response (or plain text fallback)
            val rawStr = body.string().trim()
            if (rawStr.isBlank()) return ""
            val parsed = if (rawStr.startsWith("{")) {
                val root = JSONObject(rawStr)
                root.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.ifBlank {
                        root.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optString("text")
                            .orEmpty()
                    }
                    .orEmpty()
            } else {
                rawStr
            }
            val cleaned = stripReasoningTags(parsed)
            if (cleaned.isNotBlank()) {
                onDelta(cleaned)
            }
            return cleaned
        }
    }

    private fun stripReasoningTags(text: String): String {
        // Some DeepSeek R1 models emit <think>...</think> blocks; strip internal tags cleanly
        return text.replace(Regex("<think>.*?</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .trim()
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val scaled = if (bitmap.width > 1024 || bitmap.height > 1024) {
            val ratio = 1024f / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
