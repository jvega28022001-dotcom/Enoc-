package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.i18n.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "EnocAiService"

// Official billing-free Gemini models on Firebase AI Logic (each with its own independent free-tier pool)
private const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite" // Highest free-tier RPM/TPM; supports MINIMAL/LOW
private const val MODEL_HYDROGEN = "gemini-4-hydrogen"       // Flagship efficiency; requires LOW/MEDIUM (never MINIMAL)
private const val MODEL_FLASH_38 = "gemini-3.8-flash"        // Independent free-tier general model; requires LOW/MEDIUM
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"

private const val ATTEMPT_TIMEOUT_FAST_MS = 20_000L
private const val ATTEMPT_TIMEOUT_STANDARD_MS = 24_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val MODEL_COOLDOWN_MS = 65_000L
private const val LARGE_PDF_BYTES_THRESHOLD = 450_000

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "billing",
    "exceeded your current quota",
)

private data class ModelCandidate(
    val modelName: String,
    val thinkingLevel: ThinkingLevel,
    val timeoutMs: Long,
)

data class AiReplyResult(
    val text: String,
    val modelUsed: String,
    val latencyMs: Long,
    val citedSources: List<String>,
    val consultedLibraryDocIds: List<String>,
)

data class GeneratedImageResult(
    val bitmap: Bitmap,
    val caption: String,
    val modelUsed: String,
    val latencyMs: Long,
)

data class ZipBundleSpec(
    val bundleTitle: String,
    val summary: String,
    val files: List<Pair<String, String>>,
    val modelUsed: String,
    val latencyMs: Long,
)

/**
 * Unified AI & Multi-Source Web Search Orchestrator for Enoc:
 * - Web Search: 3-5 keyword extraction -> Tavily/Brave/Serper (when configured) + Zero-Key Open Cascade
 *   (Google News RSS, Wikipedia/Wikidata, DuckDuckGo Lite/HTML, Public SearXNG, arXiv, Semantic Scholar).
 * - AI Models: Automatic seamless rotation across:
 *   1) 3 Billing-Free Gemini models via Firebase AI Logic (zero key required)
 *   2) External Free-Tier Providers (Groq, OpenRouter :free, GitHub Models [ChatGPT/Copilot/DeepSeek], DeepSeek, OpenAI)
 *   3) Zero-Key Open Community Fallback (Pollinations: ChatGPT-Open / DeepSeek-Open / Mistral-Open)
 */
class EnocAiService(
    private val webSearchClient: FreeWebSearchClient = FreeWebSearchClient(),
    private val externalAiClient: ExternalAiProviderClient = ExternalAiProviderClient(),
) {

    private val modelCooldownUntil = ConcurrentHashMap<String, Long>()

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
    }

    private fun buildFreeTierModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstructionText: String,
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            systemInstruction = content { text(systemInstructionText) },
        )
    }

    private fun candidateCascadeFor(effortLevel: EffortLevel): List<ModelCandidate> {
        val base = when (effortLevel) {
            EffortLevel.FAST -> listOf(
                ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, ATTEMPT_TIMEOUT_FAST_MS),
                ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
                ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            )
            EffortLevel.BALANCED -> listOf(
                ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_FAST_MS),
                ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
                ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            )
            EffortLevel.DEEP -> listOf(
                ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.MEDIUM, ATTEMPT_TIMEOUT_STANDARD_MS),
                ModelCandidate(MODEL_FLASH_38, ThinkingLevel.MEDIUM, ATTEMPT_TIMEOUT_STANDARD_MS),
                ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            )
        }
        val now = System.currentTimeMillis()
        val (ready, cooling) = base.partition { (modelCooldownUntil[it.modelName] ?: 0L) <= now }
        return ready + cooling
    }

    private fun isFailoverEligible(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is TimeoutCancellationException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        val msg = e.message.orEmpty().lowercase()
        return "quota" in msg || "429" in msg || "rate limit" in msg || "503" in msg ||
            "overloaded" in msg || "unavailable" in msg || "resource_exhausted" in msg
    }

    private suspend fun <T> runAcrossGeminiPool(
        candidates: List<ModelCandidate>,
        modelFactory: (ModelCandidate) -> GenerativeModel,
        block: suspend (GenerativeModel, String) -> T,
    ): T {
        var lastError: Exception? = null
        val now = System.currentTimeMillis()
        // If ALL 3 Gemini models are currently cooling down, fail fast so we immediately route to Groq/OpenRouter/GitHub/DeepSeek/OpenFallback
        if (candidates.all { (modelCooldownUntil[it.modelName] ?: 0L) > now }) {
            throw IllegalStateException("Gemini pool cooling down; rotating to external multi-provider cascade")
        }

        for ((index, candidate) in candidates.withIndex()) {
            if ((modelCooldownUntil[candidate.modelName] ?: 0L) > System.currentTimeMillis()) {
                continue
            }
            try {
                val model = modelFactory(candidate)
                val result = withTimeout(candidate.timeoutMs) {
                    block(model, candidate.modelName)
                }
                modelCooldownUntil.remove(candidate.modelName)
                return result
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Gemini ${candidate.modelName} timed out; rotating")
                modelCooldownUntil[candidate.modelName] = System.currentTimeMillis() + 30_000L
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val eligible = isFailoverEligible(e)
                if (eligible) {
                    modelCooldownUntil[candidate.modelName] = System.currentTimeMillis() + MODEL_COOLDOWN_MS
                }
                val hasMore = index < candidates.lastIndex
                if (!eligible) {
                    throw e
                }
                Log.w(TAG, "Gemini ${candidate.modelName} hit limit (${e.localizedMessage}); rotating")
                lastError = e
                if (!hasMore) break
            }
        }
        throw lastError ?: IllegalStateException("Gemini pool temporarily busy; rotating to external providers")
    }

    fun selectRelevantLibraryDocs(
        prompt: String,
        libraryDocs: List<LibraryDocument>,
        maxDocs: Int = 3,
    ): List<LibraryDocument> {
        val enabled = libraryDocs.filter { it.enabledForAi && it.content.isNotBlank() }
        if (enabled.isEmpty()) return emptyList()

        val tokens = prompt.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 }
            .distinct()

        val explicitLibraryCue = listOf("biblioteca", "documento", "archivo", "pdf", "fuente", "library", "document")
            .any { it in prompt.lowercase() }

        val scored = enabled.map { doc ->
            val haystack = "${doc.title} ${doc.fileName} ${doc.content.take(12_000)}".lowercase()
            val score = tokens.count { token -> token in haystack } +
                (if (doc.title.lowercase() in prompt.lowercase()) 5 else 0)
            doc to score
        }.sortedByDescending { it.second }

        val matched = scored.filter { it.second > 0 }.take(maxDocs).map { it.first }
        return if (matched.isNotEmpty()) {
            matched
        } else if (explicitLibraryCue) {
            enabled.take(maxDocs)
        } else {
            emptyList()
        }
    }

    fun buildSystemInstruction(
        language: AppLanguage,
        settings: UserSettings,
        activeMemories: List<MemoryItem>,
        consultedDocs: List<LibraryDocument>,
        activeCommand: CustomCommand?,
        webOutcome: WebSearchOutcome? = null,
    ): String = buildString {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        appendLine("Eres Enoc, un asistente personal inteligente, elegante y confiable. Fecha actual: $today.")
        appendLine("Estilo conversacional: natural, fluido, estructurado y empático, con claridad editorial (usa encabezados breves, listas, tablas comparativas y énfasis cuando ayuden a leer mejor, sin rigidez robótica).")
        appendLine("Cuando el usuario adjunte imágenes, PDFs, archivos ZIP, hojas de cálculo, código o documentos, analízalos con rigor, cita los archivos concretos y responde a cada detalle solicitado.")
        appendLine(language.aiLanguageInstruction)

        if (settings.aboutMe.isNotBlank()) {
            appendLine()
            appendLine("[Contexto del usuario]")
            appendLine(settings.aboutMe.trim())
        }

        if (settings.responseStyle.isNotBlank()) {
            appendLine()
            appendLine("[Instrucciones personalizadas de respuesta]")
            appendLine(settings.responseStyle.trim())
        }

        if (activeMemories.isNotEmpty()) {
            appendLine()
            appendLine("[Memoria a largo plazo del usuario — recuerda y aplica estas preferencias de forma natural]")
            activeMemories.take(25).forEach { mem ->
                appendLine("- (${mem.category}) ${mem.title}: ${mem.content}")
            }
        }

        if (settings.epistemologicalMode) {
            appendLine()
            appendLine("[Modo Verificación Epistemológica ACTIVO]")
            appendLine("En análisis o investigaciones, separa claramente: 1) Hechos documentados, 2) Inferencias, 3) Fuentes consultadas y 4) Cuestiones pendientes por comprobar.")
        }

        if (activeCommand != null) {
            appendLine()
            appendLine("[Comando personalizado activo: ${activeCommand.trigger} (${activeCommand.label})]")
            appendLine(activeCommand.instruction)
        }

        if (consultedDocs.isNotEmpty()) {
            appendLine()
            appendLine("[Biblioteca Viva (fuentes de solo lectura cargadas por el usuario)]")
            appendLine("Consulta estos documentos cuando respondan a la pregunta y cita explícitamente el título del documento utilizado. Nunca alteres los datos originales.")
            consultedDocs.forEach { doc ->
                appendLine("--- DOCUMENTO: ${doc.title} (${doc.fileName}, v${doc.version}) ---")
                appendLine(doc.content.take(7_000))
                appendLine("--- FIN DOCUMENTO ---")
            }
        }

        if (webOutcome != null && webOutcome.hits.isNotEmpty()) {
            val enginesLabel = webOutcome.enginesUsed.joinToString(", ")
            appendLine()
            appendLine("[Búsqueda Web Multi-Fuente en Vivo · Palabras clave: \"${webOutcome.queryUsed}\" · Motores: $enginesLabel]")
            appendLine("Usa estos resultados recientes para enriquecer, contrastar y citar fuentes con sus URLs y motor de origen cuando sean pertinentes:")
            webOutcome.hits.forEachIndexed { idx, hit ->
                appendLine("${idx + 1}. [${hit.engine}] ${hit.title} — ${hit.url}")
                if (hit.snippet.isNotBlank()) {
                    appendLine("   Extracto: ${hit.snippet}")
                }
            }
        }
    }

    private fun shouldPreferCompactPdfText(attachments: List<ChatAttachment>): Boolean {
        val pdfs = attachments.filter { it.kind == AttachmentKind.PDF }
        if (pdfs.isEmpty()) return false
        return pdfs.all { pdf ->
            val hasReadableText = pdf.extractedText.length >= 250 &&
                !pdf.extractedText.contains("Documento PDF indexado", ignoreCase = true)
            // Always prefer clean extracted text when available so multi-page PDFs (even small KB files like 127 KB / 18 pages)
            // don't explode Gemini's free-tier multimodal page-image token budget.
            hasReadableText
        }
    }

    private fun sampleForGemini(text: String, maxChars: Int): String {
        val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
        if (clean.length <= maxChars) return clean
        val headLen = (maxChars * 0.45).toInt()
        val midLen = (maxChars * 0.25).toInt()
        val tailLen = (maxChars - headLen - midLen - 80).coerceAtLeast(300)
        val midStart = ((clean.length - midLen) / 2).coerceAtLeast(headLen)
        return buildString {
            append(clean.substring(0, headLen))
            append("\n\n[... sección intermedia del documento ...]\n")
            append(clean.substring(midStart, (midStart + midLen).coerceAtMost(clean.length)))
            append("\n\n[... sección final y conclusiones ...]\n")
            append(clean.substring((clean.length - tailLen).coerceAtLeast(0)))
        }.take(maxChars)
    }

    private fun buildUserContent(
        userPrompt: String,
        attachments: List<ChatAttachment>,
        useInlinePdfBytes: Boolean,
        maxTextCharsPerAttachment: Int = 22_000,
    ): Content {
        val textualAttachmentsContext = buildString {
            attachments.forEach { att ->
                when (att.kind) {
                    AttachmentKind.ZIP, AttachmentKind.DOCUMENT -> {
                        if (att.extractedText.isNotBlank()) {
                            appendLine("\n[ARCHIVO ADJUNTO: ${att.fileName} (${att.mimeType})]")
                            appendLine(sampleForGemini(att.extractedText, maxTextCharsPerAttachment))
                            appendLine("[FIN ARCHIVO ADJUNTO]")
                        }
                    }
                    AttachmentKind.PDF -> {
                        if ((!useInlinePdfBytes || att.inlineBytes == null) && att.extractedText.isNotBlank()) {
                            appendLine("\n[PDF ADJUNTO (texto extraído): ${att.fileName}]")
                            appendLine(sampleForGemini(att.extractedText, maxTextCharsPerAttachment))
                            appendLine("[FIN PDF]")
                        }
                    }
                    AttachmentKind.IMAGE -> Unit
                }
            }
        }

        return content("user") {
            attachments.forEach { att ->
                when (att.kind) {
                    AttachmentKind.IMAGE -> att.bitmap?.let { image(it) }
                    AttachmentKind.PDF -> {
                        if (useInlinePdfBytes) {
                            att.inlineBytes?.let { bytes -> inlineData(bytes, "application/pdf") }
                        }
                    }
                    AttachmentKind.ZIP, AttachmentKind.DOCUMENT -> Unit
                }
            }
            val finalPrompt = buildString {
                append(userPrompt)
                if (textualAttachmentsContext.isNotBlank()) {
                    appendLine()
                    append(textualAttachmentsContext)
                }
            }
            text(finalPrompt)
        }
    }

    suspend fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachments: List<ChatAttachment>,
        effortLevel: EffortLevel,
        enableWebSearch: Boolean,
        language: AppLanguage,
        settings: UserSettings,
        activeMemories: List<MemoryItem>,
        libraryDocs: List<LibraryDocument>,
        activeCommand: CustomCommand?,
        onDelta: (String) -> Unit,
    ): AiReplyResult {
        val startMs = System.currentTimeMillis()
        val consultedDocs = selectRelevantLibraryDocs(userPrompt, libraryDocs)

        // Unified multi-source web search with automatic 3-5 keyword extraction
        val webOutcome = if (enableWebSearch) {
            val attachmentHints = attachments.map { it.fileName }
            webSearchClient.searchUnified(
                rawQuery = userPrompt,
                language = language,
                attachmentHints = attachmentHints,
                maxResults = 7,
            )
        } else {
            null
        }

        val systemText = buildSystemInstruction(
            language = language,
            settings = settings,
            activeMemories = activeMemories,
            consultedDocs = consultedDocs,
            activeCommand = activeCommand,
            webOutcome = webOutcome,
        )

        val geminiCandidates = candidateCascadeFor(effortLevel)
        val geminiHistory: List<Content> = historyMessages.takeLast(10).map { msg ->
            val role = if (msg.role == "USER") "user" else "model"
            content(role) { text(msg.content.take(3_000)) }
        }

        val preferCompactFirst = shouldPreferCompactPdfText(attachments)
        val useInlineInitially = !preferCompactFirst

        // Unified AI Rotation:
        // Phase 1 -> 3 billing-free Gemini models via Firebase AI Logic
        // Phase 2 -> External multi-provider rotation (Groq -> OpenRouter :free -> GitHub Models [ChatGPT/Copilot/DeepSeek] -> DeepSeek -> OpenAI -> Pollinations Open AI keyless fallback)
        val (fullText, usedModel) = try {
            val primaryContent = buildUserContent(userPrompt, attachments, useInlinePdfBytes = useInlineInitially)
            runAcrossGeminiPool(
                candidates = geminiCandidates,
                modelFactory = { cand -> buildFreeTierModel(cand.modelName, cand.thinkingLevel, systemText) },
            ) { model, modelName ->
                val chat = model.startChat(history = geminiHistory)
                val buffer = StringBuilder()
                chat.sendMessageStream(primaryContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onDelta(buffer.toString())
                    }
                }
                buffer.toString() to modelName
            }
        } catch (geminiErr: Exception) {
            if (geminiErr is CancellationException && geminiErr !is TimeoutCancellationException) {
                throw geminiErr
            }
            Log.w(TAG, "Gemini pool yielded (${geminiErr.localizedMessage}); rotating to external AI providers")
            externalAiClient.generateWithRotation(
                systemPrompt = systemText,
                historyMessages = historyMessages,
                userPrompt = userPrompt,
                attachments = attachments,
                effortLevel = effortLevel,
                onDelta = onDelta,
            )
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val combinedCitations = buildList {
            attachments.forEach { add("Adjunto: ${it.fileName}") }
            consultedDocs.forEach { add("Biblioteca: ${it.title}") }
            if (webOutcome != null && webOutcome.hits.isNotEmpty()) {
                add("Búsqueda: \"${webOutcome.queryUsed}\" (${webOutcome.enginesUsed.joinToString(" + ")})")
                webOutcome.hits.forEach { add("[${it.engine}] ${it.title} · ${it.url}") }
            }
        }.take(20)

        return AiReplyResult(
            text = fullText.trim(),
            modelUsed = usedModel,
            latencyMs = elapsed,
            citedSources = combinedCitations,
            consultedLibraryDocIds = consultedDocs.map { it.id }.filter { it.isNotBlank() },
        )
    }

    /**
     * Generates or edits an image at runtime via Firebase AI Logic (gemini-nano-banana-2.1).
     */
    suspend fun generateImage(
        promptText: String,
        inputBitmap: Bitmap? = null,
    ): GeneratedImageResult {
        val startMs = System.currentTimeMillis()
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            if (inputBitmap != null) {
                imageModel.generateContent(
                    content {
                        image(inputBitmap)
                        text(promptText)
                    }
                )
            } else {
                imageModel.generateContent(promptText)
            }
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        val bmp = imagePart?.image
            ?: throw IllegalStateException("El modelo no devolvió ninguna imagen para esta indicación.")
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return GeneratedImageResult(
            bitmap = bmp,
            caption = "Imagen generada por Enoc ($IMAGE_MODEL)",
            modelUsed = IMAGE_MODEL,
            latencyMs = elapsed,
        )
    }

    /**
     * Synthesizes a structured multi-file ZIP bundle using Gemini structured JSON output
     * with automatic failover to the external multi-provider cascade.
     */
    suspend fun generateZipBundleFiles(
        promptText: String,
        attachments: List<ChatAttachment>,
        language: AppLanguage,
        settings: UserSettings,
        activeMemories: List<MemoryItem>,
    ): ZipBundleSpec {
        val startMs = System.currentTimeMillis()
        val bundleSchema = Schema.obj(
            properties = mapOf(
                "bundleTitle" to Schema.string(description = "Short descriptive title for the ZIP archive"),
                "summary" to Schema.string(description = "Concise overview of what files were created inside the ZIP"),
                "files" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "fileName" to Schema.string(description = "Safe relative filename with extension, e.g. README.md, informe.md, datos.csv"),
                            "content" to Schema.string(description = "Complete, production-ready text content of this file"),
                        )
                    ),
                    description = "Between 2 and 6 useful files that fulfill the user request",
                ),
            )
        )

        val sysPrompt = buildString {
            appendLine("Eres Enoc. Crea un paquete ZIP completo con archivos bien estructurados, completos y listos para usar.")
            appendLine(language.aiLanguageInstruction)
            if (settings.responseStyle.isNotBlank()) appendLine(settings.responseStyle)
            if (activeMemories.isNotEmpty()) {
                appendLine("Preferencias del usuario: " + activeMemories.take(8).joinToString("; ") { "${it.title}: ${it.content}" })
            }
        }

        val attachmentContext = attachments.mapNotNull { att ->
            att.extractedText.takeIf { it.isNotBlank() }?.let { "[${att.fileName}]\n${it.take(12_000)}" }
        }.joinToString("\n\n")

        val fullPrompt = buildString {
            appendLine("Elabora un paquete ZIP completo sobre: $promptText")
            if (attachmentContext.isNotBlank()) {
                appendLine("\nMaterial de referencia adjunto:")
                appendLine(attachmentContext)
            }
        }

        val candidates = candidateCascadeFor(EffortLevel.FAST)

        val (jsonString, usedModel) = try {
            runAcrossGeminiPool(
                candidates = candidates,
                modelFactory = { cand ->
                    Firebase.ai.generativeModel(
                        modelName = cand.modelName,
                        generationConfig = generationConfig {
                            responseMimeType = "application/json"
                            responseSchema = bundleSchema
                            maxOutputTokens = 8192
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = cand.thinkingLevel
                            }
                        },
                        systemInstruction = content { text(sysPrompt) },
                    )
                },
            ) { model, modelName ->
                val buf = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString() to modelName
            }
        } catch (geminiErr: Exception) {
            if (geminiErr is CancellationException && geminiErr !is TimeoutCancellationException) {
                throw geminiErr
            }
            val jsonPrompt = """
                $fullPrompt
                
                DEVUELVE EXCLUSIVAMENTE UN OBJETO JSON VÁLIDO (sin markdown extra) con este esquema exacto:
                {"bundleTitle":"Título","summary":"Resumen","files":[{"fileName":"README.md","content":"..."},{"fileName":"informe.md","content":"..."}]}
            """.trimIndent()
            externalAiClient.generateWithRotation(
                systemPrompt = sysPrompt,
                historyMessages = emptyList(),
                userPrompt = jsonPrompt,
                attachments = emptyList(),
                effortLevel = EffortLevel.FAST,
                onDelta = {},
            )
        }

        val cleanedJson = extractJsonObject(jsonString)
        val parsedSpec = runCatching {
            val json = JSONObject(cleanedJson)
            val title = json.optString("bundleTitle", "Paquete Enoc").ifBlank { "Paquete Enoc" }
            val summary = json.optString("summary", "Paquete ZIP generado por Enoc.")
            val filesArr = json.optJSONArray("files")
            val files = buildList {
                if (filesArr != null) {
                    for (i in 0 until filesArr.length()) {
                        val item = filesArr.optJSONObject(i) ?: continue
                        val name = item.optString("fileName").trim()
                        val content = item.optString("content")
                        if (name.isNotBlank()) add(name to content)
                    }
                }
            }.ifEmpty {
                listOf("README.md" to "# $title\n\n$summary")
            }
            Triple(title, summary, files)
        }.getOrElse {
            Triple(
                promptText.take(48).ifBlank { "Paquete Enoc" },
                "Paquete generado con el contenido elaborado por Enoc.",
                listOf("informe.md" to jsonString.trim().ifBlank { "# Paquete Enoc\n\n$promptText" }),
            )
        }

        return ZipBundleSpec(
            bundleTitle = parsedSpec.first,
            summary = parsedSpec.second,
            files = parsedSpec.third,
            modelUsed = usedModel,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        )
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    suspend fun runPersistentTask(
        task: PersistentTask,
        language: AppLanguage,
        settings: UserSettings,
        activeMemories: List<MemoryItem>,
        libraryDocs: List<LibraryDocument>,
    ): AiReplyResult {
        val startMs = System.currentTimeMillis()
        val consultedDocs = selectRelevantLibraryDocs("${task.title} ${task.instruction}", libraryDocs)
        val webOutcome = if (settings.webSearchDefault) {
            webSearchClient.searchUnified(
                rawQuery = "${task.title} ${task.instruction}",
                language = language,
                maxResults = 5,
            )
        } else {
            null
        }
        val systemText = buildSystemInstruction(
            language = language,
            settings = settings,
            activeMemories = activeMemories,
            consultedDocs = consultedDocs,
            activeCommand = null,
            webOutcome = webOutcome,
        )

        val prompt = buildString {
            appendLine("Ejecuta la siguiente tarea persistente programada por el usuario y entrega un resultado claro, estructurado y accionable:")
            appendLine("Título: ${task.title}")
            appendLine("Tipo: ${task.taskType} | Prioridad: ${task.priority}")
            appendLine("Instrucción: ${task.instruction}")
        }

        val candidates = candidateCascadeFor(EffortLevel.FAST)

        val (text, usedModel) = try {
            runAcrossGeminiPool(
                candidates = candidates,
                modelFactory = { cand -> buildFreeTierModel(cand.modelName, cand.thinkingLevel, systemText) },
            ) { model, modelName ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString() to modelName
            }
        } catch (geminiErr: Exception) {
            if (geminiErr is CancellationException && geminiErr !is TimeoutCancellationException) {
                throw geminiErr
            }
            externalAiClient.generateWithRotation(
                systemPrompt = systemText,
                historyMessages = emptyList(),
                userPrompt = prompt,
                attachments = emptyList(),
                effortLevel = EffortLevel.FAST,
                onDelta = {},
            )
        }

        return AiReplyResult(
            text = text.trim(),
            modelUsed = usedModel,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            citedSources = buildList {
                consultedDocs.forEach { add("Biblioteca: ${it.title}") }
                webOutcome?.hits?.forEach { add("[${it.engine}] ${it.title} · ${it.url}") }
            }.take(15),
            consultedLibraryDocIds = consultedDocs.map { it.id }.filter { it.isNotBlank() },
        )
    }
}
