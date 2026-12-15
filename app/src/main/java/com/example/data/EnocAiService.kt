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

private const val TAG = "EnocAiService"

// Official billing-free Gemini models on Firebase AI Logic (each with its own independent free-tier pool)
private const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite" // Highest free-tier throughput; supports MINIMAL/LOW
private const val MODEL_HYDROGEN = "gemini-4-hydrogen"       // Flagship efficiency; requires LOW/MEDIUM (never MINIMAL)
private const val MODEL_FLASH_38 = "gemini-3.8-flash"        // Independent free-tier general model; requires LOW/MEDIUM
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"

private const val ATTEMPT_TIMEOUT_FAST_MS = 22_000L
private const val ATTEMPT_TIMEOUT_STANDARD_MS = 26_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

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

class EnocAiService(
    private val webSearchClient: FreeWebSearchClient = FreeWebSearchClient(),
) {

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
    }

    /**
     * Builds a pure free-tier Gemini model (NO paid/quota-restricted Tool.googleSearch() attached,
     * because live web search is performed at zero cost via FreeWebSearchClient and injected cleanly).
     */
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

    /**
     * Returns an ordered cascade of 3 independent billing-free Gemini models tailored to EffortLevel.
     * Starting with flash-lite in FAST mode and cascading across hydrogen -> 3.8-flash -> flash-lite
     * maximizes free-tier availability without hitting single-model RPM/TPM/RPD ceilings.
     */
    private fun candidateCascadeFor(effortLevel: EffortLevel): List<ModelCandidate> = when (effortLevel) {
        EffortLevel.FAST -> listOf(
            ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, ATTEMPT_TIMEOUT_FAST_MS),
            ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
        )
        EffortLevel.BALANCED -> listOf(
            ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, ATTEMPT_TIMEOUT_FAST_MS),
            ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
        )
        EffortLevel.DEEP -> listOf(
            ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.MEDIUM, ATTEMPT_TIMEOUT_STANDARD_MS),
            ModelCandidate(MODEL_FLASH_38, ThinkingLevel.MEDIUM, ATTEMPT_TIMEOUT_STANDARD_MS),
            ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
        )
    }

    private fun isFailoverEligible(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        val msg = e.message.orEmpty().lowercase()
        return "quota" in msg || "429" in msg || "rate limit" in msg || "503" in msg || "overloaded" in msg
    }

    private suspend fun <T> runAcrossFreeModelPool(
        candidates: List<ModelCandidate>,
        modelFactory: (ModelCandidate) -> GenerativeModel,
        block: suspend (GenerativeModel, String) -> T,
    ): T {
        var lastError: Exception? = null
        for ((index, candidate) in candidates.withIndex()) {
            try {
                val model = modelFactory(candidate)
                return withTimeout(candidate.timeoutMs) {
                    block(model, candidate.modelName)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Model ${candidate.modelName} timed out; rotating to next free-tier model", e)
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val hasMore = index < candidates.lastIndex
                if (!hasMore || !isFailoverEligible(e)) {
                    throw e
                }
                Log.w(TAG, "Model ${candidate.modelName} hit transient/quota error (${e.localizedMessage}); rotating to next free-tier model")
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Ningún modelo gratuito pudo responder en este momento.")
    }

    /**
     * Selects the most relevant enabled Biblioteca Viva documents for the user's prompt.
     */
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
        webHits: List<WebSearchHit> = emptyList(),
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
                appendLine(doc.content.take(8_000))
                appendLine("--- FIN DOCUMENTO ---")
            }
        }

        if (webHits.isNotEmpty()) {
            appendLine()
            appendLine("[Búsqueda Web en Vivo (resultados obtenidos en tiempo real, coste cero)]")
            appendLine("Usa estos resultados recientes para enriquecer, contrastar y citar fuentes con sus URLs cuando sean pertinentes:")
            webHits.forEachIndexed { idx, hit ->
                appendLine("${idx + 1}. ${hit.title} — ${hit.url}")
                if (hit.snippet.isNotBlank()) {
                    appendLine("   Extracto: ${hit.snippet}")
                }
            }
        }
    }

    private fun buildWebSearchQuery(userPrompt: String, attachments: List<ChatAttachment>): String {
        val fileHint = attachments.firstOrNull()?.fileName
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.take(60)
            .orEmpty()
        val cleaned = userPrompt
            .replace(Regex("(?i)\\b(analizame|analiza me|analiza|creame|créame|hazme|genera|elabora|el documento|un documento|con tus comparaciones|por favor)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return listOf(fileHint, cleaned)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .take(140)
            .ifBlank { userPrompt.take(140) }
    }

    private fun buildUserContent(
        userPrompt: String,
        attachments: List<ChatAttachment>,
        useInlinePdfBytes: Boolean,
    ): Content {
        val textualAttachmentsContext = buildString {
            attachments.forEach { att ->
                when (att.kind) {
                    AttachmentKind.ZIP, AttachmentKind.DOCUMENT -> {
                        if (att.extractedText.isNotBlank()) {
                            appendLine("\n[ARCHIVO ADJUNTO: ${att.fileName} (${att.mimeType})]")
                            appendLine(att.extractedText.take(30_000))
                            appendLine("[FIN ARCHIVO ADJUNTO]")
                        }
                    }
                    AttachmentKind.PDF -> {
                        if ((!useInlinePdfBytes || att.inlineBytes == null) && att.extractedText.isNotBlank()) {
                            appendLine("\n[PDF ADJUNTO (texto extraído): ${att.fileName}]")
                            appendLine(att.extractedText.take(35_000))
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

        // Zero-cost, zero-quota live web search executed directly over Wi-Fi / Mobile Data
        val webHits = if (enableWebSearch) {
            val searchQuery = buildWebSearchQuery(userPrompt, attachments)
            webSearchClient.search(searchQuery, language, maxResults = 5)
        } else {
            emptyList()
        }

        val systemText = buildSystemInstruction(
            language = language,
            settings = settings,
            activeMemories = activeMemories,
            consultedDocs = consultedDocs,
            activeCommand = activeCommand,
            webHits = webHits,
        )

        val candidates = candidateCascadeFor(effortLevel)
        val geminiHistory: List<Content> = historyMessages.takeLast(14).map { msg ->
            val role = if (msg.role == "USER") "user" else "model"
            content(role) { text(msg.content.take(4000)) }
        }

        val hasBinaryPdf = attachments.any { it.kind == AttachmentKind.PDF && it.inlineBytes != null }

        // First try full multimodal (native PDF bytes if attached); if all models hit TPM/quota on heavy binary PDF,
        // automatically retry using compact locally-extracted PDF text across the free-tier pool!
        val (fullText, usedModel) = try {
            val primaryContent = buildUserContent(userPrompt, attachments, useInlinePdfBytes = true)
            runAcrossFreeModelPool(
                candidates = candidates,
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
        } catch (e: Exception) {
            if (hasBinaryPdf && isFailoverEligible(e)) {
                Log.w(TAG, "Multimodal PDF hit free-tier TPM/quota; retrying with compact extracted PDF text", e)
                val compactContent = buildUserContent(userPrompt, attachments, useInlinePdfBytes = false)
                runAcrossFreeModelPool(
                    candidates = listOf(
                        ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, ATTEMPT_TIMEOUT_FAST_MS),
                        ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
                        ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
                    ),
                    modelFactory = { cand -> buildFreeTierModel(cand.modelName, cand.thinkingLevel, systemText) },
                ) { model, modelName ->
                    val chat = model.startChat(history = geminiHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(compactContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            onDelta(buffer.toString())
                        }
                    }
                    buffer.toString() to "$modelName (texto PDF)"
                }
            } else {
                throw e
            }
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val combinedCitations = buildList {
            attachments.forEach { add("Adjunto: ${it.fileName}") }
            consultedDocs.forEach { add("Biblioteca: ${it.title}") }
            webHits.forEach { add("${it.title} · ${it.url}") }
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
     * Synthesizes a structured multi-file ZIP bundle using Gemini structured JSON output across the 3 free models.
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
                            "fileName" to Schema.string(description = "Safe relative filename with extension, e.g. README.md, informe.md, datos.csv, codigo.py"),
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

        val candidates = listOf(
            ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, ATTEMPT_TIMEOUT_FAST_MS),
            ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
        )

        val (jsonString, usedModel) = runAcrossFreeModelPool(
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

        val json = JSONObject(jsonString)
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

        return ZipBundleSpec(
            bundleTitle = title,
            summary = summary,
            files = files,
            modelUsed = usedModel,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        )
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
        val webHits = if (settings.webSearchDefault) {
            webSearchClient.search("${task.title} ${task.instruction}".take(120), language, maxResults = 4)
        } else {
            emptyList()
        }
        val systemText = buildSystemInstruction(
            language = language,
            settings = settings,
            activeMemories = activeMemories,
            consultedDocs = consultedDocs,
            activeCommand = null,
            webHits = webHits,
        )

        val prompt = buildString {
            appendLine("Ejecuta la siguiente tarea persistente programada por el usuario y entrega un resultado claro, estructurado y accionable:")
            appendLine("Título: ${task.title}")
            appendLine("Tipo: ${task.taskType} | Prioridad: ${task.priority}")
            appendLine("Instrucción: ${task.instruction}")
        }

        val candidates = listOf(
            ModelCandidate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, ATTEMPT_TIMEOUT_FAST_MS),
            ModelCandidate(MODEL_HYDROGEN, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
            ModelCandidate(MODEL_FLASH_38, ThinkingLevel.LOW, ATTEMPT_TIMEOUT_STANDARD_MS),
        )

        val (text, usedModel) = runAcrossFreeModelPool(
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

        return AiReplyResult(
            text = text.trim(),
            modelUsed = usedModel,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            citedSources = buildList {
                consultedDocs.forEach { add("Biblioteca: ${it.title}") }
                webHits.forEach { add("${it.title} · ${it.url}") }
            }.take(15),
            consultedLibraryDocIds = consultedDocs.map { it.id }.filter { it.isNotBlank() },
        )
    }
}
