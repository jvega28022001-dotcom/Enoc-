package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.core.EnocTechnicalDiagnostics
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

/**
 * Optional self-hosted OpenAI-compatible LLM server (Ollama, llama.cpp, vLLM,
 * SGLang, LM Studio, exo). Allows HTTPS remotely or HTTP only on loopback/LAN.
 */
data class CustomLlmServerConfig(
    val baseUrl: String,
    val modelId: String,
    val apiKey: String = "",
) {
    fun normalizedEndpoint(): String? {
        val raw = baseUrl.trim().trimEnd('/')
        if (raw.isBlank() || modelId.isBlank()) return null
        val lower = raw.lowercase()
        val isHttps = lower.startsWith("https://")
        val isLocalHttp = lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("http://10.") ||
            lower.startsWith("http://192.168.") ||
            lower.startsWith("http://172.16.") ||
            lower.startsWith("http://172.17.") ||
            lower.startsWith("http://172.18.") ||
            lower.startsWith("http://172.19.") ||
            lower.startsWith("http://172.2") ||
            lower.startsWith("http://172.30.") ||
            lower.startsWith("http://172.31.")
        if (!isHttps && !isLocalHttp) return null
        return when {
            lower.endsWith("/chat/completions") -> raw
            lower.endsWith("/v1") -> "$raw/chat/completions"
            else -> "$raw/v1/chat/completions"
        }
    }
}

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
class ExternalAiProviderClient(
    private val aiHordeTextClient: AiHordeTextClient = AiHordeTextClient(),
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val cooldownUntil = ConcurrentHashMap<String, Long>()

    @Volatile
    var customServer: CustomLlmServerConfig? = null

    fun buildRotationTargets(
        effortLevel: EffortLevel,
        hasImages: Boolean,
    ): List<ExternalAiTarget> {
        val raw = mutableListOf<ExternalAiTarget>()

        // 0. User's own self-hosted OpenAI-compatible server (Ollama / vLLM / LM Studio / llama.cpp)
        customServer?.let { cfg ->
            val endpoint = cfg.normalizedEndpoint()
            if (endpoint != null && cfg.modelId.isNotBlank()) {
                raw += ExternalAiTarget(
                    providerId = "custom_self_hosted",
                    displayLabel = "Servidor Propio · ${cfg.modelId.trim()}",
                    endpointUrl = endpoint,
                    modelId = cfg.modelId.trim(),
                    apiKey = cfg.apiKey.trim().ifBlank { null },
                    supportsVision = false,
                    timeoutMs = 35_000L,
                    maxTotalChars = 24_000,
                )
            }
        }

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

        // 3. Cerebras (ultra-fast free tier when CEREBRAS_API_KEY is configured in Secrets)
        SecretKeyResolver.cerebrasApiKey?.let { key ->
            val model = if (effortLevel == EffortLevel.FAST) "llama3.1-8b" else "llama-3.3-70b"
            raw += ExternalAiTarget(
                providerId = "cerebras",
                displayLabel = "Cerebras · $model",
                endpointUrl = "https://api.cerebras.ai/v1/chat/completions",
                modelId = model,
                apiKey = key,
                supportsVision = false,
                timeoutMs = 20_000L,
                maxTotalChars = 22_000,
            )
        }

        // 4. Cloudflare Workers AI (10,000 free Neurons/day when CLOUDFLARE_API_TOKEN + ACCOUNT_ID are set)
        val cfToken = SecretKeyResolver.cloudflareApiToken
        val cfAccount = SecretKeyResolver.cloudflareAccountId
        if (!cfToken.isNullOrBlank() && !cfAccount.isNullOrBlank()) {
            raw += ExternalAiTarget(
                providerId = "cloudflare_llama",
                displayLabel = "Cloudflare AI · Llama-3.3-70B",
                endpointUrl = "https://api.cloudflare.com/client/v4/accounts/$cfAccount/ai/v1/chat/completions",
                modelId = "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
                apiKey = cfToken,
                supportsVision = false,
                timeoutMs = 26_000L,
                maxTotalChars = 20_000,
            )
        }

        // 5. Cohere Compatibility API (optional evaluation trial when COHERE_API_KEY is configured)
        SecretKeyResolver.cohereApiKey?.let { key ->
            raw += ExternalAiTarget(
                providerId = "cohere",
                displayLabel = "Cohere · command-r-plus",
                endpointUrl = "https://api.cohere.com/compatibility/v1/chat/completions",
                modelId = "command-r-plus-08-2024",
                apiKey = key,
                supportsVision = false,
                timeoutMs = 26_000L,
                maxTotalChars = 24_000,
            )
        }

        // 6. DeepSeek Direct API (when DEEPSEEK_API_KEY is configured)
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

        // 7. OpenAI ChatGPT API (when OPENAI_API_KEY is configured)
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
            supportsVision = true,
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
        // Never blindly retry all 3 Pollinations aliases while their shared IP limit is cooling down
        val pollinationsReady = ready.any { it.providerId.startsWith("pollinations_") }
        val filteredCooling = if (pollinationsReady) {
            cooling.filterNot { it.providerId.startsWith("pollinations_") }
        } else {
            cooling.filterNot { it.providerId.startsWith("pollinations_") } +
                cooling.filter { it.providerId.startsWith("pollinations_") }
                    .filter { (cooldownUntil[it.providerId] ?: 0L) - now <= 10_000L }
                    .take(1)
        }
        return ready + filteredCooling
    }

    /**
     * Rotates through available external providers until one succeeds cleanly:
     *  1) Configured free-tier APIs (Groq, OpenRouter :free, GitHub Models, DeepSeek, OpenAI)
     *  2) Pollinations OpenAI-compatible keyless endpoints (1 short retry only if <=12s)
     *  3) AI Horde Text (100% keyless open GPU cluster, immune to Pollinations' VPN/IP limit)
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
        var pollinationsRateLimit: FreeRateLimitException? = null
        var pollinationsGroupExhausted = false
        var waitedOnceForFreeLimit = false

        for (target in targets) {
            val isPollinations = target.providerId.startsWith("pollinations_")
            if (isPollinations && pollinationsGroupExhausted) {
                continue
            }
            try {
                val (replyText, servedModel) = withTimeout(target.timeoutMs + 16_000L) {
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
                        Log.w(TAG, "${target.displayLabel} returned 413; auto-shrinking payload without heavy media and retrying")
                        callOpenAiCompatible(
                            target = target.copy(supportsVision = false),
                            systemPrompt = systemPrompt,
                            historyMessages = emptyList(),
                            userPrompt = userPrompt,
                            attachments = attachments,
                            charBudget = 7_500,
                            onDelta = onDelta,
                        )
                    } catch (rateLim: FreeRateLimitException) {
                        // Only wait inline if the server asks for <= 12s; otherwise fail fast to AI Horde
                        if (!waitedOnceForFreeLimit && rateLim.retryAfterSeconds in 1..12) {
                            waitedOnceForFreeLimit = true
                            Log.w(TAG, "${target.displayLabel} short free-limit; waiting ${rateLim.retryAfterSeconds + 1}s before clean retry")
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
                    val resolvedLabel = if (servedModel.isNotBlank() &&
                        !target.displayLabel.contains(servedModel, ignoreCase = true)
                    ) {
                        "${target.displayLabel} · $servedModel"
                    } else {
                        target.displayLabel
                    }
                    return@withContext replyText.trim() to resolvedLabel
                }
            } catch (rateLim: FreeRateLimitException) {
                currentCoroutineContext().ensureActive()
                val coolMs = (rateLim.retryAfterSeconds.coerceIn(25, 65) * 1_000L)
                if (isPollinations) {
                    pollinationsGroupExhausted = true
                    pollinationsRateLimit = rateLim
                    listOf("pollinations_openai", "pollinations_deepseek", "pollinations_mistral").forEach { id ->
                        cooldownUntil[id] = System.currentTimeMillis() + coolMs
                    }
                } else {
                    cooldownUntil[target.providerId] = System.currentTimeMillis() + coolMs
                }
                Log.w(TAG, "Shared free limit reached on ${target.displayLabel} (retry ~${rateLim.retryAfterSeconds}s); rotating next")
                lastError = rateLim
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                cooldownUntil[target.providerId] = System.currentTimeMillis() + PROVIDER_COOLDOWN_MS
                Log.w(TAG, "External provider ${target.displayLabel} failed (${e.localizedMessage}); rotating")
                lastError = e
            }
        }

        // Independent keyless open fallback (AI Horde Text — no shared VPN IP 45s lock)
        val hordeActive = (cooldownUntil["ai_horde_text"] ?: 0L) <= System.currentTimeMillis()
        if (hordeActive) {
            try {
                val condensedAttachmentUser = buildString {
                    append(sanitizeForJson(userPrompt))
                    val imageAtts = attachments.filter { it.kind == AttachmentKind.IMAGE }
                    if (imageAtts.isNotEmpty()) {
                        imageAtts.forEach { img ->
                            append("\n\n[IMAGEN ADJUNTA POR EL USUARIO: \"${img.fileName}\" (${img.summaryBadge}). Nota del sistema: Gemini Vision no respondió en este intento y AI Horde solo procesa texto. NO afirmes que el usuario no adjuntó la imagen; confirma que se recibió \"${img.fileName}\", explica brevemente la limitación visual temporal del respaldo y responde con lo que el usuario indicó o pídele una descripción breve si necesita análisis visual.]")
                        }
                    }
                    val textAtts = attachments.filter { it.extractedText.isNotBlank() }.take(2)
                    if (textAtts.isNotEmpty()) {
                        textAtts.forEach { att ->
                            append("\n\n[ARCHIVO ADJUNTO: ${att.fileName}]\n")
                            append(sampleDocumentSmart(sanitizeForJson(att.extractedText), 1_500))
                        }
                    }
                }
                val (hordeReply, hordeModel) = withTimeout(52_000L) {
                    aiHordeTextClient.generateFreeText(
                        systemPrompt = compactSystemPrompt(sanitizeForJson(systemPrompt), 2_400),
                        historyMessages = historyMessages,
                        userPrompt = condensedAttachmentUser,
                    )
                }
                if (hordeReply.isNotBlank()) {
                    cooldownUntil.remove("ai_horde_text")
                    val safeReply = EnocTechnicalDiagnostics.sanitizeAndGuardIdentityResponse(hordeReply, hordeModel)
                    onDelta(safeReply)
                    return@withContext safeReply to hordeModel
                }
            } catch (hordeErr: Exception) {
                currentCoroutineContext().ensureActive()
                cooldownUntil["ai_horde_text"] = System.currentTimeMillis() + 45_000L
                Log.w(TAG, "AI Horde Text fallback failed: ${hordeErr.localizedMessage}")
                val polliNote = pollinationsRateLimit?.let {
                    "Pollinations bloqueado por límite compartido de red/VPN (${it.retryAfterSeconds}s)"
                }
                val combined = listOfNotNull(polliNote, "AI Horde: ${hordeErr.localizedMessage?.take(100)}")
                    .joinToString(" · ")
                throw IllegalStateException(combined.ifBlank { lastError?.localizedMessage ?: "Proveedores externos ocupados" })
            }
        }

        throw pollinationsRateLimit ?: lastError ?: IllegalStateException("Ningún proveedor externo estuvo disponible en este intento.")
    }

    private suspend fun callOpenAiCompatible(
        target: ExternalAiTarget,
        systemPrompt: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachments: List<ChatAttachment>,
        charBudget: Int,
        onDelta: (String) -> Unit,
    ): Pair<String, String> {
        val safeBudget = charBudget.coerceAtLeast(4_000)

        // Allocate strict character budgets across system, history, user prompt, and attachments
        val systemBudget = (safeBudget * 0.28).toInt().coerceIn(1_200, 6_000)
        val historyBudget = (safeBudget * 0.14).toInt().coerceIn(600, 3_500)
        val trimmedSystem = compactSystemPrompt(sanitizeForJson(systemPrompt), systemBudget)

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
            val snippet = sanitizeForJson(msg.content).take(700)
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
        val trimmedUserPrompt = sanitizeForJson(userPrompt).take((remainingForUser * 0.35).toInt().coerceAtLeast(800))
        val attachmentTotalBudget = (remainingForUser - trimmedUserPrompt.length - 120).coerceAtLeast(0)

        val textualAttachments = attachments.filter { it.extractedText.isNotBlank() }
        val perAttachmentBudget = if (textualAttachments.isNotEmpty() && attachmentTotalBudget > 300) {
            (attachmentTotalBudget / textualAttachments.size).coerceAtLeast(400)
        } else {
            0
        }

        val imageAttachments = if (target.supportsVision) {
            attachments.filter { it.kind == AttachmentKind.IMAGE && it.bitmap != null }.take(2)
        } else {
            emptyList()
        }
        val allImageAttachments = attachments.filter { it.kind == AttachmentKind.IMAGE }

        val combinedUserText = buildString {
            append(trimmedUserPrompt)
            if (imageAttachments.isEmpty() && allImageAttachments.isNotEmpty()) {
                allImageAttachments.forEach { img ->
                    appendLine("\n\n[IMAGEN ADJUNTA POR EL USUARIO: \"${img.fileName}\" (${img.summaryBadge}). Nota del sistema: el motor actual solo lee texto porque Vision está en pausa temporal. Confirma que recibiste la imagen \"${img.fileName}\" sin decir que falta el archivo.]")
                }
            }
            if (perAttachmentBudget > 0) {
                textualAttachments.forEach { att ->
                    val sampled = sampleDocumentSmart(sanitizeForJson(att.extractedText), perAttachmentBudget)
                    appendLine("\n\n[ARCHIVO ADJUNTO: ${att.fileName}]")
                    appendLine(sampled)
                    appendLine("[FIN ARCHIVO]")
                }
            }
        }.take(remainingForUser)

        if (imageAttachments.isNotEmpty()) {
            val isPolli = target.providerId.startsWith("pollinations_")
            val maxImgDim = if (isPolli) 420 else 960
            val jpegQ = if (isPolli) 60 else 80
            val parts = JSONArray()
            parts.put(JSONObject().put("type", "text").put("text", combinedUserText))
            imageAttachments.forEach { imgAtt ->
                val bmp = imgAtt.bitmap ?: return@forEach
                val b64 = bitmapToBase64Jpeg(bmp, maxDim = maxImgDim, quality = jpegQ)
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
                    (resp.code == 400 && imageAttachments.isNotEmpty()) ||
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
                var reportedModel = ""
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
                        if (reportedModel.isBlank()) {
                            reportedModel = obj.optString("model").trim().take(64)
                        }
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
                val safeStreamed = EnocTechnicalDiagnostics.sanitizeAndGuardIdentityResponse(
                    stripReasoningTags(buffer.toString()),
                    reportedModel.ifBlank { target.displayLabel },
                )
                return safeStreamed to reportedModel
            }

            val rawStr = body.string().trim()
            if (rawStr.isBlank()) return "" to ""
            var reportedModel = ""
            val parsed = if (rawStr.startsWith("{")) {
                val root = JSONObject(rawStr)
                reportedModel = root.optString("model").trim().take(64)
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
            val cleaned = EnocTechnicalDiagnostics.sanitizeAndGuardIdentityResponse(
                stripReasoningTags(parsed),
                reportedModel.ifBlank { target.displayLabel },
            )
            if (cleaned.isNotBlank()) {
                onDelta(cleaned)
            }
            return cleaned to reportedModel
        }
    }

    /**
     * Preserves core instructions AND live web search hits inside the system prompt budget.
     */
    private fun compactSystemPrompt(systemPrompt: String, maxChars: Int): String {
        if (systemPrompt.length <= maxChars) return systemPrompt
        val idStart = systemPrompt.indexOf(EnocTechnicalDiagnostics.IDENTITY_OPEN)
        val idEndRaw = systemPrompt.indexOf(EnocTechnicalDiagnostics.IDENTITY_CLOSE)
        val identityBlock = if (idStart >= 0 && idEndRaw > idStart) {
            systemPrompt.substring(idStart, idEndRaw + EnocTechnicalDiagnostics.IDENTITY_CLOSE.length).trim()
        } else {
            EnocTechnicalDiagnostics.verifiedIdentityPromptBlock().trim()
        }
        val remainingBudget = (maxChars - identityBlock.length - 8).coerceAtLeast(300)
        val bodyWithoutId = if (idStart >= 0 && idEndRaw > idStart) {
            (systemPrompt.substring(0, idStart) + "\n" + systemPrompt.substring(idEndRaw + EnocTechnicalDiagnostics.IDENTITY_CLOSE.length)).trim()
        } else {
            systemPrompt
        }
        val webMarker = "[Búsqueda Web Multi-Fuente"
        val webIdx = bodyWithoutId.indexOf(webMarker)
        val compactedBody = if (webIdx > 0) {
            val webSection = bodyWithoutId.substring(webIdx).take((remainingBudget * 0.55).toInt())
            val headBudget = (remainingBudget - webSection.length - 8).coerceAtLeast(200)
            val head = bodyWithoutId.substring(0, webIdx).take(headBudget)
            "$head\n\n$webSection"
        } else {
            bodyWithoutId.take(remainingBudget)
        }
        return "$identityBlock\n\n$compactedBody".take(maxChars)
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

    private fun stripReasoningTags(text: String): String {
        return text.replace(Regex("<think>.*?</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .trim()
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap, maxDim: Int = 960, quality: Int = 80): String {
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat()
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
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
