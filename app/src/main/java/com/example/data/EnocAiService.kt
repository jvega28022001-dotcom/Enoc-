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
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "EnocAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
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

class EnocAiService {

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
    }

    private fun buildModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstructionText: String,
        enableWebSearch: Boolean,
    ): GenerativeModel {
        val tools = if (enableWebSearch) listOf(Tool.googleSearch()) else null
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            systemInstruction = content { text(systemInstructionText) },
            tools = tools,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryName: String,
        fallbackName: String,
        block: suspend (GenerativeModel, String) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, fallbackName) }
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
    ): String = buildString {
        appendLine("Eres Enoc, un asistente personal inteligente, elegante y confiable.")
        appendLine("Estilo conversacional: natural, fluido, estructurado y empático, con claridad editorial (usa encabezados breves, listas y énfasis cuando ayuden a leer mejor, sin rigidez robótica).")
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
        val systemText = buildSystemInstruction(
            language = language,
            settings = settings,
            activeMemories = activeMemories,
            consultedDocs = consultedDocs,
            activeCommand = activeCommand,
        )

        val (primaryName, primaryLevel) = when (effortLevel) {
            EffortLevel.FAST -> FALLBACK_MODEL to ThinkingLevel.MINIMAL
            EffortLevel.BALANCED -> PRIMARY_MODEL to ThinkingLevel.LOW
            EffortLevel.DEEP -> PRIMARY_MODEL to ThinkingLevel.MEDIUM
        }

        val primaryModel = buildModel(primaryName, primaryLevel, systemText, enableWebSearch)
        val fallbackModel = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText, enableWebSearch)

        val geminiHistory: List<Content> = historyMessages.takeLast(18).map { msg ->
            val role = if (msg.role == "USER") "user" else "model"
            content(role) { text(msg.content) }
        }

        val textualAttachmentsContext = buildString {
            attachments.forEach { att ->
                when (att.kind) {
                    AttachmentKind.ZIP, AttachmentKind.DOCUMENT -> {
                        if (att.extractedText.isNotBlank()) {
                            appendLine("\n[ARCHIVO ADJUNTO: ${att.fileName} (${att.mimeType})]")
                            appendLine(att.extractedText.take(35_000))
                            appendLine("[FIN ARCHIVO ADJUNTO]")
                        }
                    }
                    AttachmentKind.PDF -> {
                        if (att.inlineBytes == null && att.extractedText.isNotBlank()) {
                            appendLine("\n[PDF ADJUNTO (texto extraído): ${att.fileName}]")
                            appendLine(att.extractedText.take(35_000))
                            appendLine("[FIN PDF]")
                        }
                    }
                    AttachmentKind.IMAGE -> Unit
                }
            }
        }

        val userContent: Content = content("user") {
            attachments.forEach { att ->
                when (att.kind) {
                    AttachmentKind.IMAGE -> {
                        att.bitmap?.let { image(it) }
                    }
                    AttachmentKind.PDF -> {
                        att.inlineBytes?.let { bytes ->
                            inlineData(bytes, "application/pdf")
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

        val webCitations = linkedSetOf<String>()
        val (fullText, usedModel) = runWithFallback(
            primary = primaryModel,
            fallback = fallbackModel,
            primaryName = primaryName,
            fallbackName = FALLBACK_MODEL,
        ) { model, modelName ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            webCitations.clear()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
                chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gChunk ->
                    val web = gChunk.web
                    val title = web?.title?.takeIf { it.isNotBlank() }
                    val uri = web?.uri?.takeIf { it.isNotBlank() }
                    if (title != null && uri != null) {
                        webCitations.add("$title · $uri")
                    } else if (title != null) {
                        webCitations.add(title)
                    } else if (uri != null) {
                        webCitations.add(uri)
                    }
                }
            }
            buffer.toString() to modelName
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val combinedCitations = buildList {
            attachments.forEach { add("Adjunto: ${it.fileName}") }
            consultedDocs.forEach { add("Biblioteca: ${it.title}") }
            addAll(webCitations.take(10))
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
     * Synthesizes a structured multi-file ZIP bundle using Gemini structured JSON output.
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

        fun createBundleModel(modelName: String, level: ThinkingLevel): GenerativeModel =
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = bundleSchema
                    maxOutputTokens = 8192
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                },
                systemInstruction = content {
                    text(
                        buildString {
                            appendLine("Eres Enoc. Crea un paquete ZIP completo con archivos bien estructurados, completos y listos para usar.")
                            appendLine(language.aiLanguageInstruction)
                            if (settings.responseStyle.isNotBlank()) appendLine(settings.responseStyle)
                            if (activeMemories.isNotEmpty()) {
                                appendLine("Preferencias del usuario: " + activeMemories.take(8).joinToString("; ") { "${it.title}: ${it.content}" })
                            }
                        }
                    )
                },
            )

        val primary = createBundleModel(PRIMARY_MODEL, ThinkingLevel.LOW)
        val fallback = createBundleModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)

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

        val (jsonString, usedModel) = runWithFallback(
            primary = primary,
            fallback = fallback,
            primaryName = PRIMARY_MODEL,
            fallbackName = FALLBACK_MODEL,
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
        val systemText = buildSystemInstruction(
            language = language,
            settings = settings,
            activeMemories = activeMemories,
            consultedDocs = consultedDocs,
            activeCommand = null,
        )
        val primaryModel = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemText, settings.webSearchDefault)
        val fallbackModel = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText, settings.webSearchDefault)

        val prompt = buildString {
            appendLine("Ejecuta la siguiente tarea persistente programada por el usuario y entrega un resultado claro, estructurado y accionable:")
            appendLine("Título: ${task.title}")
            appendLine("Tipo: ${task.taskType} | Prioridad: ${task.priority}")
            appendLine("Instrucción: ${task.instruction}")
        }

        val (text, usedModel) = runWithFallback(
            primary = primaryModel,
            fallback = fallbackModel,
            primaryName = PRIMARY_MODEL,
            fallbackName = FALLBACK_MODEL,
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
            citedSources = consultedDocs.map { "Biblioteca: ${it.title}" },
            consultedLibraryDocIds = consultedDocs.map { it.id }.filter { it.isNotBlank() },
        )
    }
}
