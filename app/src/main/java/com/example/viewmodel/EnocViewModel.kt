package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ArtifactGenerator
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.core.GeneratedArtifact
import com.example.core.NetworkMonitor
import com.example.core.NetworkStatus
import com.example.core.NotificationHelper
import com.example.core.TaskScheduler
import com.example.data.ApiConnector
import com.example.data.ApiConnectorClient
import com.example.data.AuditLog
import com.example.data.ChatMessage
import com.example.data.ConnectorPermission
import com.example.data.Conversation
import com.example.data.CustomCommand
import com.example.data.EffortLevel
import com.example.data.EnocAiService
import com.example.data.EnocRepository
import com.example.data.LibraryCategory
import com.example.data.LibraryDocument
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.PersistentTask
import com.example.data.TaskPriority
import com.example.data.TaskRecurrence
import com.example.data.TaskStatus
import com.example.data.TaskType
import com.example.data.UiState
import com.example.data.UserSettings
import com.example.i18n.AppLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.Calendar

private const val TAG = "EnocViewModel"

enum class ChatCreationMode {
    CHAT,
    IMAGE,
    PDF,
    DOCUMENT,
    ZIP,
}

data class EnocStats(
    val totalConversations: Int = 0,
    val totalMessages: Long = 0L,
    val totalWebSearches: Long = 0L,
    val totalLibraryDocs: Int = 0,
    val totalLibraryQueries: Long = 0L,
    val completedTasks: Int = 0,
    val pendingTasks: Int = 0,
    val activeMemories: Int = 0,
    val activeCommands: Int = 0,
    val avgLatencyMs: Long = 0L,
    val last7DaysCounts: List<Pair<String, Int>> = emptyList(),
    val chatActions: Int = 0,
    val webActions: Int = 0,
    val libraryActions: Int = 0,
    val taskActions: Int = 0,
)

data class ChatUiState(
    val activeConversationId: String? = null,
    val isGenerating: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val streamingText: String = "",
    val effortLevel: EffortLevel = EffortLevel.BALANCED,
    val webSearchEnabled: Boolean = true,
    val creationMode: ChatCreationMode = ChatCreationMode.CHAT,
    val attachments: List<ChatAttachment> = emptyList(),
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val canRetryLast: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class EnocViewModel(
    private val appContext: Context,
    private val repository: EnocRepository,
    private val aiService: EnocAiService,
    private val connectorClient: ApiConnectorClient,
    private val taskScheduler: TaskScheduler,
    private val currentUserId: String,
) : ViewModel() {

    private val _chatUiState = MutableStateFlow(ChatUiState())
    val chatUiState: StateFlow<ChatUiState> = _chatUiState.asStateFlow()

    private var lastFailedPrompt: String? = null
    private var lastFailedAttachments: List<ChatAttachment> = emptyList()
    private var lastFailedMode: ChatCreationMode = ChatCreationMode.CHAT

    private val _artifacts = MutableStateFlow<List<GeneratedArtifact>>(emptyList())
    val artifacts: StateFlow<List<GeneratedArtifact>> = _artifacts.asStateFlow()

    val networkStatus: StateFlow<NetworkStatus> = NetworkMonitor.observe(appContext)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = NetworkMonitor.currentStatus(appContext),
        )

    private val _runningTaskIds = MutableStateFlow<Set<String>>(emptySet())
    val runningTaskIds: StateFlow<Set<String>> = _runningTaskIds.asStateFlow()

    private val _testingConnectorIds = MutableStateFlow<Set<String>>(emptySet())
    val testingConnectorIds: StateFlow<Set<String>> = _testingConnectorIds.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private fun <T> Flow<T>.toUiState(defaultError: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, defaultError, root)
                emit(UiState.Error(root.message ?: defaultError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val userSettings: StateFlow<UserSettings> = repository.observeUserSettings(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing userSettings", firestoreError ?: error)
            emit(UserSettings(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserSettings(userId = currentUserId),
        )

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId).toUiState("No se pudo cargar el historial")

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _chatUiState
            .map { it.activeConversationId }
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf(emptyList())
                } else {
                    repository.observeMessages(currentUserId, convId)
                }
            }
            .toUiState("No se pudieron cargar los mensajes")

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId).toUiState("No se pudo cargar la memoria")

    val commandsState: StateFlow<UiState<List<CustomCommand>>> =
        repository.observeCommands(currentUserId).toUiState("No se pudieron cargar los comandos")

    val libraryState: StateFlow<UiState<List<LibraryDocument>>> =
        repository.observeLibraryDocs(currentUserId).toUiState("No se pudo cargar la Biblioteca")

    val tasksState: StateFlow<UiState<List<PersistentTask>>> =
        repository.observeTasks(currentUserId).toUiState("No se pudieron cargar las tareas")

    val connectorsState: StateFlow<UiState<List<ApiConnector>>> =
        repository.observeConnectors(currentUserId).toUiState("No se pudieron cargar los conectores")

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        repository.observeAuditLogs(currentUserId).toUiState("No se pudo cargar el registro de auditoría")

    val stats: StateFlow<EnocStats> = combine(
        conversationsState,
        userSettings,
        libraryState,
        tasksState,
        memoriesState,
    ) { convsUi, settings, libUi, tasksUi, memUi ->
        val convs = (convsUi as? UiState.Success)?.data.orEmpty()
        val libs = (libUi as? UiState.Success)?.data.orEmpty()
        val tasks = (tasksUi as? UiState.Success)?.data.orEmpty()
        val mems = (memUi as? UiState.Success)?.data.orEmpty()
        EnocStats(
            totalConversations = convs.size,
            totalMessages = convs.sumOf { it.messageCount },
            totalWebSearches = settings.totalWebSearches,
            totalLibraryDocs = libs.size,
            totalLibraryQueries = settings.totalLibraryQueries + libs.sumOf { it.queryCount },
            completedTasks = tasks.count { it.status == TaskStatus.COMPLETED.name },
            pendingTasks = tasks.count { it.status != TaskStatus.COMPLETED.name },
            activeMemories = mems.count { it.active },
        )
    }.combine(combine(commandsState, auditLogsState) { c, a -> c to a }) { base, (cmdsUi, logsUi) ->
        val cmds = (cmdsUi as? UiState.Success)?.data.orEmpty()
        val logs = (logsUi as? UiState.Success)?.data.orEmpty()
        val latencies = logs.map { it.latencyMs }.filter { it > 0L }
        val avgLat = if (latencies.isNotEmpty()) latencies.average().toLong() else 0L

        val dayLabels = listOf("D", "L", "M", "X", "J", "V", "S")
        val cal = Calendar.getInstance()
        val buckets = (6 downTo 0).map { offset ->
            val target = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val y = target.get(Calendar.YEAR)
            val d = target.get(Calendar.DAY_OF_YEAR)
            val count = logs.count { log ->
                val date = log.createdAt?.toDate() ?: return@count false
                cal.time = date
                cal.get(Calendar.YEAR) == y && cal.get(Calendar.DAY_OF_YEAR) == d
            }
            val label = dayLabels[(target.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            label to count
        }

        base.copy(
            activeCommands = cmds.count { it.active },
            avgLatencyMs = avgLat,
            last7DaysCounts = buckets,
            chatActions = logs.count { it.actionType == "CHAT" },
            webActions = logs.count { it.actionType == "WEB_SEARCH" },
            libraryActions = logs.count { it.actionType == "LIBRARY_QUERY" },
            taskActions = logs.count { it.actionType == "TASK_RUN" || it.actionType == "SENTINEL_APPROVAL" },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = EnocStats(),
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialSetup(currentUserId)
        }
        viewModelScope.launch {
            _artifacts.value = ArtifactGenerator.loadAllArtifacts(appContext)
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // ---- Chat Controls & Attachments ----

    fun selectConversation(convId: String?) {
        _chatUiState.value = _chatUiState.value.copy(
            activeConversationId = convId,
            errorMessage = null,
            streamingText = "",
        )
    }

    fun startNewChat() {
        _chatUiState.value = _chatUiState.value.copy(
            activeConversationId = null,
            errorMessage = null,
            streamingText = "",
            attachments = emptyList(),
            creationMode = ChatCreationMode.CHAT,
        )
    }

    fun setEffortLevel(level: EffortLevel) {
        _chatUiState.value = _chatUiState.value.copy(effortLevel = level)
    }

    fun toggleWebSearch() {
        _chatUiState.value = _chatUiState.value.copy(
            webSearchEnabled = !_chatUiState.value.webSearchEnabled
        )
    }

    fun setCreationMode(mode: ChatCreationMode) {
        _chatUiState.value = _chatUiState.value.copy(creationMode = mode, errorMessage = null)
    }

    fun addAttachment(attachment: ChatAttachment) {
        val current = _chatUiState.value.attachments
        if (current.size >= 5) {
            showMessage("Máximo 5 archivos adjuntos por mensaje")
            return
        }
        _chatUiState.value = _chatUiState.value.copy(
            attachments = current + attachment,
            errorMessage = null,
        )
    }

    fun removeAttachment(attachmentId: String) {
        _chatUiState.value = _chatUiState.value.copy(
            attachments = _chatUiState.value.attachments.filterNot { it.id == attachmentId }
        )
    }

    fun saveAttachmentToLibrary(attachment: ChatAttachment) {
        if (attachment.extractedText.isBlank()) {
            showMessage("Este archivo es visual; puedes analizarlo directamente en el chat.")
            return
        }
        val words = attachment.extractedText.split(Regex("\\s+")).count { it.isNotBlank() }.toLong()
        val cat = when (attachment.kind) {
            AttachmentKind.PDF -> LibraryCategory.RESEARCH
            AttachmentKind.ZIP -> LibraryCategory.DATASET
            else -> LibraryCategory.DOCUMENT
        }
        addLibraryDocument(
            title = attachment.fileName.substringBeforeLast('.').ifBlank { attachment.fileName },
            fileName = attachment.fileName,
            mimeType = attachment.mimeType,
            category = cat,
            content = attachment.extractedText,
            wordCount = words,
            readOnly = true,
        )
    }

    private fun registerArtifact(artifact: GeneratedArtifact) {
        _artifacts.value = listOf(artifact) + _artifacts.value.filterNot { it.id == artifact.id }
    }

    fun sendChatMessage(rawPrompt: String, language: AppLanguage) {
        val trimmed = rawPrompt.trim()
        val attachments = _chatUiState.value.attachments
        if ((trimmed.isEmpty() && attachments.isEmpty()) || _chatUiState.value.isGenerating) return

        // Immediate connectivity check (works seamlessly over both Wi-Fi and Mobile Data)
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _chatUiState.value = _chatUiState.value.copy(
                errorMessage = "Sin conexión a Internet. Verifica tu Wi-Fi o datos móviles para conectar con Enoc.",
            )
            return
        }

        // Detect built-in artifact slash shortcuts (/imagen, /pdf, /doc, /zip)
        val (effectiveMode, promptAfterBuiltin) = detectCreationMode(trimmed, _chatUiState.value.creationMode)

        val defaultPromptForAttachments = when {
            attachments.any { it.kind == AttachmentKind.PDF } -> "Analiza en detalle el PDF adjunto y extrae los puntos clave."
            attachments.any { it.kind == AttachmentKind.ZIP } -> "Analiza la estructura y el contenido del archivo ZIP adjunto."
            attachments.any { it.kind == AttachmentKind.IMAGE } -> "Analiza detalladamente la imagen adjunta."
            attachments.isNotEmpty() -> "Analiza detalladamente los documentos adjuntos."
            else -> ""
        }
        val promptText = promptAfterBuiltin.ifBlank { defaultPromptForAttachments }
        if (promptText.isBlank()) return

        val activeCommands = (commandsState.value as? UiState.Success)?.data.orEmpty().filter { it.active }
        val matchedCommand = activeCommands.firstOrNull { cmd ->
            promptText.startsWith(cmd.trigger, ignoreCase = true)
        }
        val cleanedPrompt = if (matchedCommand != null) {
            promptText.removePrefix(matchedCommand.trigger).trim()
                .ifBlank { "Aplica el comando ${matchedCommand.trigger} (${matchedCommand.label})." }
        } else {
            promptText
        }

        val currentHistory = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
        val effort = _chatUiState.value.effortLevel
        val useWeb = _chatUiState.value.webSearchEnabled
        val settings = userSettings.value
        val activeMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty().filter { it.active }
        val libraryDocs = (libraryState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _chatUiState.value = _chatUiState.value.copy(
                isGenerating = true,
                isGeneratingImage = effectiveMode == ChatCreationMode.IMAGE,
                streamingText = "",
                errorMessage = null,
                canRetryLast = false,
                attachments = emptyList(),
                creationMode = ChatCreationMode.CHAT,
            )

            try {
                // Ensure conversation exists in Firestore
                var convId = _chatUiState.value.activeConversationId
                var isFirstMessage = false
                if (convId.isNullOrBlank()) {
                    isFirstMessage = true
                    val title = cleanedPrompt.replace("\n", " ").take(64)
                    val created = repository.createConversation(currentUserId, title, effort)
                    convId = created.getOrElse { err ->
                        _chatUiState.value = _chatUiState.value.copy(
                            isGenerating = false,
                            isGeneratingImage = false,
                            errorMessage = err.localizedMessage ?: "No se pudo crear la conversación.",
                        )
                        return@launch
                    }
                    _chatUiState.value = _chatUiState.value.copy(activeConversationId = convId)
                }

                // Persist user message with attachment badges
                val attachmentPrefix = if (attachments.isNotEmpty()) {
                    attachments.joinToString(" ") { "[${it.kind.name}: ${it.fileName}]" } + "\n"
                } else {
                    ""
                }
                val modeTag = when (effectiveMode) {
                    ChatCreationMode.IMAGE -> "[Crear Imagen] "
                    ChatCreationMode.PDF -> "[Elaborar PDF] "
                    ChatCreationMode.DOCUMENT -> "[Elaborar Documento] "
                    ChatCreationMode.ZIP -> "[Elaborar ZIP] "
                    ChatCreationMode.CHAT -> ""
                }
                repository.addMessage(
                    userId = currentUserId,
                    convId = convId,
                    role = "USER",
                    content = "$modeTag$attachmentPrefix$promptText".trim(),
                    usedWebSearch = useWeb && effectiveMode == ChatCreationMode.CHAT,
                    modelUsed = "",
                    latencyMs = 0L,
                    citedSources = emptyList(),
                    commandUsed = matchedCommand?.trigger,
                    updatedTitle = if (isFirstMessage) cleanedPrompt.replace("\n", " ").take(64) else null,
                    effortLevel = effort,
                )

                when (effectiveMode) {
                    ChatCreationMode.IMAGE -> {
                        val inputBitmap = attachments.firstOrNull { it.bitmap != null }?.bitmap
                        val imgRes = aiService.generateImage(
                            promptText = cleanedPrompt,
                            inputBitmap = inputBitmap,
                        )
                        val artifact = ArtifactGenerator.saveGeneratedImage(
                            context = appContext,
                            conversationId = convId,
                            title = cleanedPrompt.take(60),
                            bitmap = imgRes.bitmap,
                        )
                        registerArtifact(artifact)

                        repository.addMessage(
                            userId = currentUserId,
                            convId = convId,
                            role = "ASSISTANT",
                            content = "He generado la imagen solicitada: **${artifact.fileName}**.\nPuedes previsualizarla, guardarla en tu dispositivo o compartirla directamente desde la tarjeta de archivo.",
                            usedWebSearch = false,
                            modelUsed = imgRes.modelUsed,
                            latencyMs = imgRes.latencyMs,
                            citedSources = listOf("Artefacto: ${artifact.fileName}"),
                            effortLevel = effort,
                        )
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = "CHAT",
                            summary = "Imagen generada: ${cleanedPrompt.take(100)}",
                            status = "COMPLETED",
                            latencyMs = imgRes.latencyMs,
                        )
                        showMessage("Imagen generada y lista para guardar o compartir")
                    }

                    ChatCreationMode.ZIP -> {
                        val spec = aiService.generateZipBundleFiles(
                            promptText = cleanedPrompt,
                            attachments = attachments,
                            language = language,
                            settings = settings,
                            activeMemories = activeMemories,
                        )
                        val byteEntries = spec.files.map { (name, text) ->
                            name to text.toByteArray(StandardCharsets.UTF_8)
                        }
                        val artifact = ArtifactGenerator.createZipFromFiles(
                            context = appContext,
                            conversationId = convId,
                            title = spec.bundleTitle,
                            files = byteEntries,
                        )
                        registerArtifact(artifact)

                        val replyMarkdown = buildString {
                            appendLine("### Paquete ZIP elaborado: ${spec.bundleTitle}")
                            appendLine()
                            appendLine(spec.summary)
                            appendLine()
                            appendLine("**Archivos incluidos en `${artifact.fileName}`:**")
                            spec.files.forEach { (name, content) ->
                                appendLine("- `$name` (${content.length} caracteres)")
                            }
                        }
                        repository.addMessage(
                            userId = currentUserId,
                            convId = convId,
                            role = "ASSISTANT",
                            content = replyMarkdown,
                            usedWebSearch = false,
                            modelUsed = spec.modelUsed,
                            latencyMs = spec.latencyMs,
                            citedSources = listOf("ZIP: ${artifact.fileName}"),
                            effortLevel = effort,
                        )
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = "CHAT",
                            summary = "ZIP elaborado (${spec.files.size} archivos): ${spec.bundleTitle}",
                            status = "COMPLETED",
                            latencyMs = spec.latencyMs,
                        )
                        showMessage("Archivo ZIP creado (${spec.files.size} archivos)")
                    }

                    ChatCreationMode.PDF, ChatCreationMode.DOCUMENT, ChatCreationMode.CHAT -> {
                        val augmentedPrompt = when (effectiveMode) {
                            ChatCreationMode.PDF ->
                                "Redacta un documento editorial completo, claro y bien estructurado (con título, secciones, puntos clave y conclusiones) listo para compilar en PDF sobre: $cleanedPrompt"
                            ChatCreationMode.DOCUMENT ->
                                "Elabora un documento profesional completo en formato Markdown limpio y estructurado sobre: $cleanedPrompt"
                            else -> cleanedPrompt
                        }

                        val reply = aiService.streamChatReply(
                            historyMessages = currentHistory,
                            userPrompt = augmentedPrompt,
                            attachments = attachments,
                            effortLevel = effort,
                            enableWebSearch = useWeb,
                            language = language,
                            settings = settings,
                            activeMemories = activeMemories,
                            libraryDocs = libraryDocs,
                            activeCommand = matchedCommand,
                            onDelta = { accumulated ->
                                _chatUiState.value = _chatUiState.value.copy(streamingText = accumulated)
                            },
                        )

                        if (reply.text.isBlank()) {
                            _chatUiState.value = _chatUiState.value.copy(
                                isGenerating = false,
                                isGeneratingImage = false,
                                streamingText = "",
                                errorMessage = "El modelo devolvió una respuesta vacía. Intenta nuevamente.",
                            )
                            return@launch
                        }

                        val extraCitations = mutableListOf<String>()
                        if (effectiveMode == ChatCreationMode.PDF) {
                            val pdfArtifact = ArtifactGenerator.createPdf(
                                context = appContext,
                                conversationId = convId,
                                title = cleanedPrompt.take(72),
                                bodyText = reply.text,
                                sources = reply.citedSources,
                            )
                            registerArtifact(pdfArtifact)
                            extraCitations.add("PDF generado: ${pdfArtifact.fileName}")
                            showMessage("PDF elaborado y listo para abrir, guardar o compartir")
                        } else if (effectiveMode == ChatCreationMode.DOCUMENT) {
                            val docArtifact = ArtifactGenerator.createDocument(
                                context = appContext,
                                conversationId = convId,
                                title = cleanedPrompt.take(72),
                                bodyText = reply.text,
                                extension = "md",
                                sources = reply.citedSources,
                            )
                            registerArtifact(docArtifact)
                            extraCitations.add("Documento generado: ${docArtifact.fileName}")
                            showMessage("Documento creado y listo para guardar o compartir")
                        }

                        repository.addMessage(
                            userId = currentUserId,
                            convId = convId,
                            role = "ASSISTANT",
                            content = reply.text,
                            usedWebSearch = useWeb,
                            modelUsed = reply.modelUsed,
                            latencyMs = reply.latencyMs,
                            citedSources = (extraCitations + reply.citedSources).take(20),
                            commandUsed = matchedCommand?.trigger,
                            effortLevel = effort,
                        )

                        val webDelta = if (useWeb) 1L else 0L
                        val libDelta = reply.consultedLibraryDocIds.size.toLong()
                        if (webDelta > 0L || libDelta > 0L) {
                            repository.incrementUsageCounters(currentUserId, webDelta, libDelta)
                        }
                        reply.consultedLibraryDocIds.forEach { docId ->
                            repository.incrementLibraryDocQueryCount(currentUserId, docId)
                        }

                        val auditType = when {
                            reply.consultedLibraryDocIds.isNotEmpty() -> "LIBRARY_QUERY"
                            useWeb -> "WEB_SEARCH"
                            else -> "CHAT"
                        }
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = auditType,
                            summary = "Chat (${reply.modelUsed}): ${cleanedPrompt.take(120)}",
                            status = "COMPLETED",
                            latencyMs = reply.latencyMs,
                        )
                    }
                }

                lastFailedPrompt = null
                lastFailedAttachments = emptyList()
                lastFailedMode = ChatCreationMode.CHAT
                _chatUiState.value = _chatUiState.value.copy(
                    isGenerating = false,
                    isGeneratingImage = false,
                    streamingText = "",
                    canRetryLast = false,
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                lastFailedPrompt = rawPrompt
                lastFailedAttachments = attachments
                lastFailedMode = effectiveMode
                _chatUiState.value = _chatUiState.value.copy(
                    isGenerating = false,
                    isGeneratingImage = false,
                    streamingText = "",
                    attachments = attachments,
                    canRetryLast = true,
                    errorMessage = "La generación tardó demasiado. Verifica tu conexión Wi-Fi o datos móviles e intenta nuevamente.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                lastFailedPrompt = rawPrompt
                lastFailedAttachments = attachments
                lastFailedMode = effectiveMode
                val rawErr = e.localizedMessage ?: "Error al conectar con el modelo de IA."
                val friendlyErr = if (rawErr.contains("quota", ignoreCase = true) || rawErr.contains("429")) {
                    if (effectiveMode == ChatCreationMode.IMAGE) {
                        "La generación de imágenes IA (gemini-nano-banana-2.1) requiere facturación Blaze en tu proyecto Firebase. Detalle: $rawErr"
                    } else {
                        "Todos los motores IA de la rotación (Gemini, Groq, OpenRouter, ChatGPT/Copilot, DeepSeek y respaldo abierto) estuvieron ocupados temporalmente. Espera unos segundos y pulsa Reintentar. Detalle: $rawErr"
                    }
                } else {
                    rawErr
                }
                _chatUiState.value = _chatUiState.value.copy(
                    isGenerating = false,
                    isGeneratingImage = false,
                    streamingText = "",
                    attachments = attachments,
                    canRetryLast = true,
                    errorMessage = friendlyErr,
                )
                repository.addAuditLog(
                    userId = currentUserId,
                    actionType = "CHAT",
                    summary = "Error IA: ${rawErr.take(140)}",
                    status = "ERROR",
                )
            }
        }
    }

    fun retryLastFailedMessage(language: AppLanguage) {
        val prompt = lastFailedPrompt ?: return
        val savedAttachments = lastFailedAttachments
        val savedMode = lastFailedMode
        _chatUiState.value = _chatUiState.value.copy(
            attachments = savedAttachments,
            creationMode = savedMode,
            errorMessage = null,
            canRetryLast = false,
        )
        sendChatMessage(prompt, language)
    }

    fun dismissError() {
        _chatUiState.value = _chatUiState.value.copy(errorMessage = null, canRetryLast = false)
    }

    private fun detectCreationMode(raw: String, currentMode: ChatCreationMode): Pair<ChatCreationMode, String> {
        val lower = raw.lowercase()
        return when {
            lower.startsWith("/imagen ") || lower.startsWith("/image ") ->
                ChatCreationMode.IMAGE to raw.substringAfter(" ").trim()
            lower.startsWith("/pdf ") ->
                ChatCreationMode.PDF to raw.substringAfter(" ").trim()
            lower.startsWith("/doc ") || lower.startsWith("/documento ") ->
                ChatCreationMode.DOCUMENT to raw.substringAfter(" ").trim()
            lower.startsWith("/zip ") ->
                ChatCreationMode.ZIP to raw.substringAfter(" ").trim()
            currentMode != ChatCreationMode.CHAT -> currentMode to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|armame|ármame|build|create|generate)\\b.{0,28}\\b(zip|archivo zip|paquete zip)\\b").containsMatchIn(lower) ->
                ChatCreationMode.ZIP to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|exporta|create|generate)\\b.{0,28}\\b(pdf|informe pdf|documento pdf)\\b").containsMatchIn(lower) ->
                ChatCreationMode.PDF to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|redacta|create|generate)\\b.{0,28}\\b(documento|informe|reporte|archivo)\\b").containsMatchIn(lower) ->
                ChatCreationMode.PDF to raw
            else -> ChatCreationMode.CHAT to raw
        }
    }

    // ---- On-demand export of ANY assistant message to PDF / Document / ZIP ----

    fun exportMessageAsPdf(message: ChatMessage) {
        val convId = _chatUiState.value.activeConversationId ?: "general"
        viewModelScope.launch {
            try {
                val title = message.content.lines()
                    .firstOrNull { it.isNotBlank() }
                    ?.trimStart('#', '*', ' ')
                    ?.take(64)
                    ?: "Informe Enoc"
                val artifact = ArtifactGenerator.createPdf(
                    context = appContext,
                    conversationId = convId,
                    title = title,
                    bodyText = message.content,
                    sources = message.citedSources,
                )
                registerArtifact(artifact)
                showMessage("PDF generado: ${artifact.fileName}")
            } catch (e: Exception) {
                showMessage(e.localizedMessage ?: "No se pudo generar el PDF")
            }
        }
    }

    fun exportMessageAsDocument(message: ChatMessage, extension: String = "md") {
        val convId = _chatUiState.value.activeConversationId ?: "general"
        viewModelScope.launch {
            try {
                val title = message.content.lines()
                    .firstOrNull { it.isNotBlank() }
                    ?.trimStart('#', '*', ' ')
                    ?.take(64)
                    ?: "Documento Enoc"
                val artifact = ArtifactGenerator.createDocument(
                    context = appContext,
                    conversationId = convId,
                    title = title,
                    bodyText = message.content,
                    extension = extension,
                    sources = message.citedSources,
                )
                registerArtifact(artifact)
                showMessage("Documento generado: ${artifact.fileName}")
            } catch (e: Exception) {
                showMessage(e.localizedMessage ?: "No se pudo generar el documento")
            }
        }
    }

    fun exportMessageAsZip(message: ChatMessage) {
        val convId = _chatUiState.value.activeConversationId ?: "general"
        viewModelScope.launch {
            try {
                val title = message.content.lines()
                    .firstOrNull { it.isNotBlank() }
                    ?.trimStart('#', '*', ' ')
                    ?.take(64)
                    ?: "Paquete Enoc"
                val artifact = ArtifactGenerator.createBundleZipFromReply(
                    context = appContext,
                    conversationId = convId,
                    title = title,
                    bodyText = message.content,
                    sources = message.citedSources,
                )
                registerArtifact(artifact)
                showMessage("Paquete ZIP creado (PDF + MD + HTML + TXT)")
            } catch (e: Exception) {
                showMessage(e.localizedMessage ?: "No se pudo crear el ZIP")
            }
        }
    }

    fun togglePinConversation(conv: Conversation) {
        viewModelScope.launch {
            repository.togglePinConversation(currentUserId, conv.id, !conv.pinned)
        }
    }

    fun deleteConversation(convId: String) {
        viewModelScope.launch {
            if (_chatUiState.value.activeConversationId == convId) {
                startNewChat()
            }
            repository.deleteConversation(currentUserId, convId)
        }
    }

    // ---- Long-Term Memory & Custom Commands & Personalization ----

    fun addMemory(title: String, content: String, category: MemoryCategory) {
        viewModelScope.launch {
            val res = repository.addMemory(currentUserId, title, content, category)
            if (res.isSuccess) showMessage("Guardado en Memoria a largo plazo")
            else showMessage(res.exceptionOrNull()?.localizedMessage ?: "No se pudo guardar el recuerdo")
        }
    }

    fun toggleMemory(item: MemoryItem) {
        viewModelScope.launch {
            repository.toggleMemoryActive(currentUserId, item.id, !item.active)
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, memoryId)
        }
    }

    fun addCommand(trigger: String, label: String, instruction: String) {
        viewModelScope.launch {
            val res = repository.addCommand(currentUserId, trigger, label, instruction)
            if (res.isSuccess) showMessage("Comando personalizado creado")
            else showMessage(res.exceptionOrNull()?.localizedMessage ?: "No se pudo crear el comando")
        }
    }

    fun toggleCommand(cmd: CustomCommand) {
        viewModelScope.launch {
            repository.toggleCommandActive(currentUserId, cmd.id, !cmd.active)
        }
    }

    fun deleteCommand(cmdId: String) {
        viewModelScope.launch {
            repository.deleteCommand(currentUserId, cmdId)
        }
    }

    fun savePersonalization(
        aboutMe: String,
        responseStyle: String,
        epistemologicalMode: Boolean,
        webSearchDefault: Boolean,
        languageCode: String,
    ) {
        viewModelScope.launch {
            val res = repository.saveUserSettings(
                userId = currentUserId,
                aboutMe = aboutMe,
                responseStyle = responseStyle,
                epistemologicalMode = epistemologicalMode,
                webSearchDefault = webSearchDefault,
                preferredLanguage = languageCode,
            )
            if (res.isSuccess) {
                _chatUiState.value = _chatUiState.value.copy(webSearchEnabled = webSearchDefault)
                showMessage("Personalización sincronizada en la nube")
            } else {
                showMessage(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar personalización")
            }
        }
    }

    // ---- Independent Expandable Biblioteca Viva ----

    fun addLibraryDocument(
        title: String,
        fileName: String,
        mimeType: String,
        category: LibraryCategory,
        content: String,
        wordCount: Long,
        readOnly: Boolean = true,
    ) {
        viewModelScope.launch {
            val res = repository.addLibraryDocument(
                userId = currentUserId,
                title = title,
                fileName = fileName,
                mimeType = mimeType,
                category = category,
                content = content,
                wordCount = wordCount,
                readOnly = readOnly,
            )
            if (res.isSuccess) showMessage("Documento añadido a la Biblioteca Viva")
            else showMessage(res.exceptionOrNull()?.localizedMessage ?: "Error al subir documento")
        }
    }

    fun toggleLibraryDocForAi(doc: LibraryDocument) {
        viewModelScope.launch {
            repository.toggleLibraryDocForAi(currentUserId, doc.id, !doc.enabledForAi)
        }
    }

    fun deleteLibraryDoc(docId: String) {
        viewModelScope.launch {
            repository.deleteLibraryDoc(currentUserId, docId)
        }
    }

    // ---- Muse-Style Persistent Tasks, Sentinel & API Connectors ----

    fun createPersistentTask(
        title: String,
        instruction: String,
        taskType: TaskType,
        recurrence: TaskRecurrence,
        priority: TaskPriority,
        requiresApproval: Boolean,
        delayMinutes: Long,
    ) {
        viewModelScope.launch {
            val scheduledAt = System.currentTimeMillis() + (delayMinutes.coerceAtLeast(1L) * 60_000L)
            val res = repository.addTask(
                userId = currentUserId,
                title = title,
                instruction = instruction,
                taskType = taskType,
                recurrence = recurrence,
                priority = priority,
                requiresApproval = requiresApproval,
                scheduledAtMillis = scheduledAt,
            )
            res.onSuccess { taskId ->
                taskScheduler.scheduleTask(
                    taskId = taskId,
                    title = title,
                    instruction = instruction,
                    recurrence = recurrence.name,
                    requiresApproval = requiresApproval,
                    scheduledAtMillis = scheduledAt,
                )
                showMessage("Tarea persistente programada en segundo plano")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo crear la tarea")
            }
        }
    }

    fun runTaskNow(context: Context, task: PersistentTask, language: AppLanguage, notifyUser: Boolean) {
        if (task.id in _runningTaskIds.value) return
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión Wi-Fi ni datos móviles para ejecutar la tarea con Enoc.")
            return
        }
        if (task.taskType == TaskType.ONE_TIME.name && task.status == TaskStatus.COMPLETED.name) {
            showMessage("Esta tarea única ya se completó.")
            return
        }
        viewModelScope.launch {
            _runningTaskIds.value = _runningTaskIds.value + task.id
            try {
                repository.updateTaskExecution(
                    userId = currentUserId,
                    taskId = task.id,
                    status = TaskStatus.RUNNING,
                    progressPercent = 40L,
                    lastResult = task.lastResult,
                )
                val settings = userSettings.value
                val activeMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty().filter { it.active }
                val libraryDocs = (libraryState.value as? UiState.Success)?.data.orEmpty()
                val reply = aiService.runPersistentTask(task, language, settings, activeMemories, libraryDocs)

                val finalStatus = if (task.taskType == TaskType.ONE_TIME.name) {
                    TaskStatus.COMPLETED
                } else {
                    TaskStatus.PENDING
                }
                repository.updateTaskExecution(
                    userId = currentUserId,
                    taskId = task.id,
                    status = finalStatus,
                    progressPercent = 100L,
                    lastResult = reply.text,
                )
                repository.addAuditLog(
                    userId = currentUserId,
                    actionType = "TASK_RUN",
                    summary = "Tarea ejecutada: ${task.title}",
                    status = "COMPLETED",
                    latencyMs = reply.latencyMs,
                )
                if (notifyUser) {
                    NotificationHelper.showNotification(
                        context = context,
                        channelId = NotificationHelper.CHANNEL_TASKS,
                        notificationId = task.id.hashCode(),
                        title = "Enoc completó: ${task.title}",
                        body = reply.text.take(160),
                    )
                }
                showMessage("Tarea ejecutada por Enoc")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Task execution failed", e)
                repository.updateTaskExecution(
                    userId = currentUserId,
                    taskId = task.id,
                    status = TaskStatus.PAUSED,
                    progressPercent = task.progressPercent,
                    lastResult = "Error: ${e.localizedMessage ?: "No se pudo ejecutar"}",
                )
                showMessage(e.localizedMessage ?: "Error al ejecutar la tarea")
            } finally {
                _runningTaskIds.value = _runningTaskIds.value - task.id
            }
        }
    }

    fun approveSentinelTask(context: Context, task: PersistentTask, language: AppLanguage, notifyUser: Boolean) {
        viewModelScope.launch {
            repository.addAuditLog(
                userId = currentUserId,
                actionType = "SENTINEL_APPROVAL",
                summary = "Aprobado por usuario: ${task.title}",
                status = "APPROVED",
            )
            runTaskNow(context, task, language, notifyUser)
        }
    }

    fun denySentinelTask(task: PersistentTask) {
        viewModelScope.launch {
            repository.updateTaskExecution(
                userId = currentUserId,
                taskId = task.id,
                status = TaskStatus.PAUSED,
                progressPercent = task.progressPercent,
                lastResult = "Acción pausada por supervisión humana (Sentinel).",
            )
            repository.addAuditLog(
                userId = currentUserId,
                actionType = "SENTINEL_APPROVAL",
                summary = "Denegado por usuario: ${task.title}",
                status = "DENIED",
            )
            showMessage("Acción pausada por Sentinel")
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            taskScheduler.cancelTask(taskId)
            repository.deleteTask(currentUserId, taskId)
        }
    }

    // ---- Real-Time API Connectors ----

    fun addConnector(name: String, endpointUrl: String, method: String, permission: ConnectorPermission) {
        viewModelScope.launch {
            val res = repository.addConnector(currentUserId, name, endpointUrl, method, permission)
            if (res.isSuccess) showMessage("Conector API guardado")
            else showMessage(res.exceptionOrNull()?.localizedMessage ?: "Verifica que la URL inicie con https://")
        }
    }

    fun testConnector(connector: ApiConnector) {
        if (connector.id in _testingConnectorIds.value) return
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión Wi-Fi ni datos móviles para probar el conector API.")
            return
        }
        if (connector.permissionMode == ConnectorPermission.DISABLED.name) {
            showMessage("Conector desactivado por Sentinel")
            return
        }
        viewModelScope.launch {
            _testingConnectorIds.value = _testingConnectorIds.value + connector.id
            try {
                val result = connectorClient.testConnector(connector)
                repository.updateConnectorStatus(currentUserId, connector.id, result.summary)
                repository.addAuditLog(
                    userId = currentUserId,
                    actionType = "API_CONNECTOR",
                    summary = "${connector.method} ${connector.name}: ${result.summary}",
                    status = if (result.success) "COMPLETED" else "ERROR",
                    latencyMs = result.latencyMs,
                )
                showMessage("${connector.name}: ${result.summary}")
            } finally {
                _testingConnectorIds.value = _testingConnectorIds.value - connector.id
            }
        }
    }

    fun deleteConnector(connectorId: String) {
        viewModelScope.launch {
            repository.deleteConnector(currentUserId, connectorId)
        }
    }
}
