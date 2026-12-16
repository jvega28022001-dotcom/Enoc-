package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.core.SecretKeyResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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
    val maxTotalChars: Int = 24_000,
)

private class PayloadTooLargeException(message: String) : IllegalStateException(message)
private class FreeRateLimitException(val retryAfterSeconds: Int, message: String) : IllegalStateException(message)
private val RETRY_AFTER_REGEX = Regex("retry\\s+after\\s+(\\d+)\\s*s", RegexOption.IGNORE_CASE)

/**
 * OpenAI-compatible multi-provider client supporting automatic rotation across:
 * - Groq (Llama 3.3 70B / Llama 3.1 8B)
 * - OpenRouter :free (DeepSeek R1 / Llama 3.3 / openrouter/free)
 * - GitHub Models (ChatGPT gpt-4o-mini / Copilot ecosystem / DeepSeek)
 * - DeepSeek API (deepseek-chat)
 * - OpenAI ChatGPT API (gpt-4o-mini)
 * - Pollinations Open AI (keyless community fallback: openai / deepseek / mistral)
 *
 * Strictly enforces per-provider total character budgets (including Pollinations' 16,000-char cap)
 * with intelligent beginning+middle+end document sampling and automatic shrink-and-retry on HTTP 413.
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
                maxTotalChars = 20_000,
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
                maxTotalChars = 30_000,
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
                    maxTotalChars = 26_000,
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
                maxTotalChars = 24_000,
            )
            raw += ExternalAiTarget(
                providerId = "github_deepseek",
                displayLabel = "GitHub/Copilot · DeepSeek-V3",
                endpointUrl = "https://models.inference.ai.azure.com/chat/completions",
                modelId = "DeepSeek-V3-0324",
                apiKey = token,
                supportsVision = false,
                timeoutMs = 28_000L,
                maxTotalChars = 24_000,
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
                maxTotalChars = 32_000,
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
                maxTotalChars = 32_000,
            )
        }

        // 6. Zero-Key Community Open Fallback (Pollinations OpenAI-compatible endpoint)
        // Strict server limit: 16,000 total characters across all messages -> budget capped at 12,800 chars!
        raw += ExternalAiTarget(
            providerId = "pollinations_openai",
            displayLabel = "Open Fallback · ChatGPT-Open",
            endpointUrl = "https://text.pollinations.ai/openai",
            modelId = "openai",
            apiKey = null,
            supportsVision = false,
            supportsStreaming = false,
            timeoutMs = 24_000L,
            maxTotalChars = 12_800,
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
            maxTotalChars = 12_800,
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
            maxTotalChars = 12_800,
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
     * Automatically shrinks payload and retries immediately if any endpoint reports HTTP 413.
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
        var pollinationsGroupExhausted = false
        var waitedOnceForFreeLimit = false

        for (target in targets) {
            val isPollinations = target.providerId.startsWith("pollinations_")
            if (isPollinations && pollinationsGroupExhausted) {
                continue
            }
            try {
                val replyText = withTimeout(target.timeoutMs + 24_000L) {
                    try {
                        callOpenAiCompatible(
                            target = target,
                            systemPrompt = systemPrompt,
                            historyMessages = historyMessages,
                            userPrompt = userPrompt,
                            attachments = attachments,
                            charBudget = target.maxTotalChars,
                            onDelta = onDelta,
                        )
                    } catch (tooBig: PayloadTooLargeException) {
                        Log.w(TAG, "${target.displayLabel} returned 413; auto-shrinking payload to 8,000 chars and retrying")
                        callOpenAiCompatible(
                            target = target,
                            systemPrompt = systemPrompt,
                            historyMessages = emptyList(),
                            userPrompt = userPrompt,
                            attachments = attachments,
                            charBudget = 8_000,
                            onDelta = onDelta,
                        )
                    } catch (rateLim: FreeRateLimitException) {
                        if (!waitedOnceForFreeLimit && rateLim.retryAfterSeconds in 1..20) {
                            waitedOnceForFreeLimit = true
                            Log.w(TAG, "${target.displayLabel} free-limit hit; waiting ${rateLim.retryAfterSeconds + 1}s before clean retry")
                            delay((rateLim.retryAfterSeconds + 1) * 1_000L)
                            callOpenAiCompatible(
                                target = target,
                                systemPrompt = systemPrompt,
                                historyMessages = historyMessages,
                                userPrompt = userPrompt,
                                attachments = attachments,
                                charBudget = target.maxTotalChars,
                                onDelta = onDelta,
                            )
                        } else {
                            throw rateLim
                        }
                    }
                }
                if (replyText.isNotBlank()) {
                    cooldownUntil.remove(target.providerId)
                    return@withContext replyText.trim() to target.displayLabel
                }
            } catch (rateLim: FreeRateLimitException) {
                currentCoroutineContext().ensureActive()
                val coolMs = (rateLim.retryAfterSeconds.coerceAtLeast(30) * 1_000L)
                if (isPollinations) {
                    pollinationsGroupExhausted = true
                    listOf("pollinations_openai", "pollinations_deepseek", "pollinations_mistral").forEach { id ->
                        cooldownUntil[id] = System.currentTimeMillis() + coolMs
                    }
                } else {
                    cooldownUntil[target.providerId] = System.currentTimeMillis() + coolMs
                }
                Log.w(TAG, "Shared free limit reached on ${target.displayLabel} (retry ~${rateLim.retryAfterSeconds}s)")
                lastError = rateLim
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
        charBudget: Int,
        onDelta: (String) -> Unit,
    ): String {
        val safeBudget = charBudget.coerceAtLeast(4_000)

        // Allocate strict character budgets across system, history, user prompt, and attachments
        val systemBudget = (safeBudget * 0.28).toInt().coerceIn(1_200, 6_000)
        val historyBudget = (safeBudget * 0.14).toInt().coerceIn(600, 3_500)
        val trimmedSystem = compactSystemPrompt(systemPrompt, systemBudget)

        val messages = JSONArray()
        messages.put(
            JSONObject()
                .put("role", "system")
                .put("content", trimmedSystem)
        )

        var usedChars = trimmedSystem.length

        // Fit recent history inside historyBudget
        val selectedHistory = mutableListOf<Pair<String, String>>()
        var historyUsed = 0
        for (msg in historyMessages.takeLast(6).asReversed()) {
            val role = if (msg.role == "USER") "user" else "assistant"
            val snippet = msg.content.trim().take(700)
            if (snippet.isBlank()) continue
            if (historyUsed + snippet.length > historyBudget) break
            selectedHistory.add(0, role to snippet)
            historyUsed += snippet.length
        }
        selectedHistory.forEach { (role, text) ->
            messages.put(JSONObject().put("role", role).put("content", text))
            usedChars += text.length
        }

        // Remaining budget goes to userPrompt + sampled attachment excerpts (guaranteed under safeBudget!)
        val remainingForUser = (safeBudget - usedChars - 400).coerceAtLeast(1_500)
        val trimmedUserPrompt = userPrompt.trim().take((remainingForUser * 0.35).toInt().coerceAtLeast(800))
        val attachmentTotalBudget = (remainingForUser - trimmedUserPrompt.length - 120).coerceAtLeast(0)

        val textualAttachments = attachments.filter { it.extractedText.isNotBlank() }
        val perAttachmentBudget = if (textualAttachments.isNotEmpty() && attachmentTotalBudget > 300) {
            (attachmentTotalBudget / textualAttachments.size).coerceAtLeast(400)
        } else {
            0
        }

        val combinedUserText = buildString {
            append(trimmedUserPrompt)
            if (perAttachmentBudget > 0) {
                textualAttachments.forEach { att ->
                    val sampled = sampleDocumentSmart(att.extractedText, perAttachmentBudget)
                    appendLine("\n\n[ARCHIVO ADJUNTO: ${att.fileName}]")
                    appendLine(sampled)
                    appendLine("[FIN ARCHIVO]")
                }
            }
        }.take(remainingForUser)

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
            .header("User-Agent", "EnocAndroidAssistant/4.1")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))

        target.apiKey?.let { key ->
            reqBuilder.header("Authorization", "Bearer $key")
        }
        target.extraHeaders.forEach { (k, v) ->
            reqBuilder.header(k, v)
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty().take(280)
                if (resp.code == 413 ||
                    errBody.contains("PAYLOAD_TOO_LARGE", ignoreCase = true) ||
                    errBody.contains("Prompt too long", ignoreCase = true) ||
                    errBody.contains("context_length", ignoreCase = true)
                ) {
                    throw PayloadTooLargeException("HTTP ${resp.code} (${target.displayLabel}): $errBody")
                }
                if (resp.code == 402 ||
                    errBody.contains("FREE_LIMIT", ignoreCase = true) ||
                    errBody.contains("1 reply every", ignoreCase = true)
                ) {
                    val waitSec = RETRY_AFTER_REGEX.find(errBody)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 35
                    throw FreeRateLimitException(
                        retryAfterSeconds = waitSec,
                        message = "Límite temporal gratuito alcanzado (${target.displayLabel}). Espera unos ${waitSec}s y pulsa Reintentar."
                    )
                }
                throw IllegalStateException("HTTP ${resp.code} (${target.displayLabel}): $errBody")
            }

            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val body = resp.body ?: throw IllegalStateException("Respuesta vacía de ${target.displayLabel}")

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

    /**
     * Preserves core instructions AND live web search hits inside the system prompt budget.
     */
    private fun compactSystemPrompt(systemPrompt: String, maxChars: Int): String {
        if (systemPrompt.length <= maxChars) return systemPrompt
        val webMarker = "[Búsqueda Web Multi-Fuente"
        val webIdx = systemPrompt.indexOf(webMarker)
        if (webIdx > 0) {
            val webSection = systemPrompt.substring(webIdx).take((maxChars * 0.55).toInt())
            val headBudget = (maxChars - webSection.length - 12).coerceAtLeast(500)
            val head = systemPrompt.substring(0, webIdx).take(headBudget)
            return "$head\n\n$webSection".take(maxChars)
        }
        return systemPrompt.take(maxChars)
    }

    /**
     * Smart multi-section document sampler: preserves beginning (45%), middle (25%), and end (30%)
     * so long multi-page PDFs (e.g., 18 pages) remain thoroughly represented within any free API cap.
     */
    private fun sampleDocumentSmart(text: String, maxChars: Int): String {
        val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
        if (clean.length <= maxChars) return clean
        val headLen = (maxChars * 0.45).toInt()
        val midLen = (maxChars * 0.25).toInt()
        val tailLen = (maxChars - headLen - midLen - 80).coerceAtLeast(200)
        val midStart = ((clean.length - midLen) / 2).coerceAtLeast(headLen)
        val head = clean.substring(0, headLen)
        val mid = clean.substring(midStart, (midStart + midLen).coerceAtMost(clean.length))
        val tail = clean.substring((clean.length - tailLen).coerceAtLeast(0))
        return "$head\n\n[... sección intermedia del documento ...]\n$mid\n\n[... sección final y conclusiones ...]\n$tail"
            .take(maxChars)
    }

    private fun stripReasoningTags(text: String): String {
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
