package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ArtifactGenerator
import com.example.core.ArtifactKind
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.core.ChatAutoAction
import com.example.core.DocumentExtractor
import com.example.core.EnocChatOrchestrator
import com.example.core.EnocNavDestination
import com.example.core.EnocNavRequest
import com.example.core.EnocTechnicalDiagnostics
import com.example.core.GeneratedArtifact
import com.example.core.TechnicalDiagnosticsReport
import com.example.core.LocalPreferences
import com.example.core.LocalTriadScheduler
import com.example.core.NetworkMonitor
import com.example.core.NetworkStatus
import com.example.core.NotificationHelper
import com.example.core.PiiPrivacyShield
import com.example.core.PreferencesManager
import com.example.core.ProjectAttachmentMeta
import com.example.core.ProjectMediaStore
import com.example.core.SentinelActionKind
import com.example.core.SentinelActionProposal
import com.example.core.SlideDeckItem
import com.example.core.StructuredJsonValidator
import com.example.core.TaskExecutionHeader
import com.example.core.TaskScheduler
import com.example.core.TriadOrchestrationMode
import com.example.data.ArchivedChatsStore
import com.example.video.EnocMusicGenerator
import com.example.video.EnocVoiceCatalog
import com.example.video.ExplainerHtmlExporter
import com.example.video.StickmanProject
import com.example.video.StickmanScriptPlanner
import com.example.video.StickmanStyle
import com.example.video.StickmanVideoExporter
import com.example.video.VideoAspectRatio
import com.example.data.AdkWorkflowPattern
import com.example.data.AgenticApiCatalogState
import com.example.data.AgenticApiCatalogStore
import com.example.data.AgenticApiEntry
import com.example.data.ApiConnector
import com.example.data.ApiConnectorClient
import com.example.data.AuditLog
import com.example.data.BookToSkillConverter
import com.example.data.ChatMessage
import com.example.data.ComparisonOutcome
import com.example.data.ConnectorPermission
import com.example.data.Conversation
import com.example.data.CustomCommand
import com.example.data.EffortLevel
import com.example.data.DriveFileItem
import com.example.data.DriveWorkspaceUiState
import com.example.data.EnocAiService
import com.example.data.EnocDriveBridgeClient
import com.example.data.EnocEvaluatorEngine
import com.example.data.EnocProjectActionType
import com.example.data.EnocRepository
import com.example.data.EnocSkill
import com.example.data.EnocSkillsStore
import com.example.data.EnocVoiceSynthesizer
import com.example.data.EvaluationReport
import com.example.data.HarnessMemoryStore
import com.example.data.HarnessState
import com.example.data.LibraryCategory
import com.example.data.LightRagGraphEngine
import com.example.data.LightRagGraphSnapshot
import com.example.data.McpClientStore
import com.example.data.McpHubState
import com.example.data.McpRegistryItem
import com.example.data.OfflineModelHubState
import com.example.data.OfflineModelManager
import com.example.data.OfflineModelSpec
import com.example.data.RemoteSkillEntry
import com.example.data.SkillSource
import com.example.data.SkillsHubState
import com.example.data.SphereExecutionSnapshot
import com.example.data.VoicePlaybackState
import com.example.data.LibraryDocument
import com.example.data.LocalTriadQueueState
import com.example.data.LocalTriadTask
import com.example.data.LocalTriadTaskRunner
import com.example.data.LocalTriadTaskStore
import com.example.data.LocalWikiArticle
import com.example.data.LocalWikiSnapshot
import com.example.data.LocalWikipediaStore
import com.example.data.MemoryCategory
import com.example.data.MemoryConsolidationReport
import com.example.data.MemoryItem
import com.example.data.NotionClient
import com.example.data.NotionItemSummary
import com.example.data.NotionPermissionLevel
import com.example.data.NotionUiState
import com.example.data.AcceptanceSuiteReport
import com.example.data.AgentMemoryRuntime
import com.example.data.ClaimEvidenceEntry
import com.example.data.ClaimVerificationStatus
import com.example.data.DoiVerificationResult
import com.example.data.IiifManifestSummary
import com.example.data.MemoryContradiction
import com.example.data.OaiPmhRecord
import com.example.data.OssuCurriculumStore
import com.example.data.OssuProgressState
import com.example.data.PersistentTask
import com.example.data.PrimarySourceHit
import com.example.data.PrimarySourcesClient
import com.example.data.ResearchProvenanceClient
import com.example.data.ResearchProvenanceStore
import com.example.data.SourceEvidenceTier
import com.example.data.SourceProvenanceCard
import com.example.data.ZoteroClient
import com.example.data.ZoteroItemSummary
import com.example.data.ZoteroPermissionLevel
import com.example.data.ZoteroUiState
import com.example.data.ProjectActionProposal
import com.example.data.ProjectCoverTheme
import com.example.data.ProjectIconType
import com.example.data.ProjectPage
import com.example.data.ProjectPageStatus
import com.example.data.TaskPriority
import com.example.data.TaskRecurrence
import com.example.data.TaskStatus
import com.example.data.TaskType
import com.example.data.UiState
import com.example.data.UserSettings
import com.example.i18n.AppLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.charset.StandardCharsets
import java.util.Calendar

private const val TAG = "EnocViewModel"

enum class ChatCreationMode {
    CHAT,
    IMAGE,
    PDF,
    DOCUMENT,
    PPTX,
    ZIP,
    DEEP_RESEARCH,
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

data class LibraryUploadState(
    val isUploading: Boolean = false,
    val fileName: String = "",
    val sizeLabel: String = "",
    val stage: String = "",
    val errorMessage: String? = null,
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
    private var lastFailedUserSaved: Boolean = false
    private var lastFailedConvId: String? = null

    private val _artifacts = MutableStateFlow<List<GeneratedArtifact>>(emptyList())
    val artifacts: StateFlow<List<GeneratedArtifact>> = _artifacts.asStateFlow()

    private val archivedChatsStore = ArchivedChatsStore(appContext)
    val archivedChatIds: StateFlow<Set<String>> = archivedChatsStore.archivedIds

    private val _pendingSentinelAction = MutableStateFlow<SentinelActionProposal?>(null)
    val pendingSentinelAction: StateFlow<SentinelActionProposal?> = _pendingSentinelAction.asStateFlow()

    private val _navRequest = MutableStateFlow<EnocNavRequest?>(null)
    val navRequest: StateFlow<EnocNavRequest?> = _navRequest.asStateFlow()

    private val prefsManager = PreferencesManager(appContext)
    val localPreferences: StateFlow<LocalPreferences> = prefsManager.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = LocalPreferences(),
        )

    val localWikiStore = LocalWikipediaStore(appContext)
    val localWikiState: StateFlow<LocalWikiSnapshot> = localWikiStore.state

    val localTriadTaskStore = LocalTriadTaskStore(appContext)
    val localTriadQueueState: StateFlow<LocalTriadQueueState> = localTriadTaskStore.state
    private val _lastMemoryConsolidation = MutableStateFlow<MemoryConsolidationReport?>(null)
    val lastMemoryConsolidation: StateFlow<MemoryConsolidationReport?> = _lastMemoryConsolidation.asStateFlow()

    private val skillsStore = EnocSkillsStore(appContext)
    val skillsState: StateFlow<SkillsHubState> = skillsStore.state

    private val ossuStore = OssuCurriculumStore(appContext)
    val ossuProgressState: StateFlow<OssuProgressState> = ossuStore.state

    private val apiCatalogStore = AgenticApiCatalogStore(appContext)
    val apiCatalogState: StateFlow<AgenticApiCatalogState> = apiCatalogStore.state

    private val harnessStore = HarnessMemoryStore(appContext)
    val harnessState: StateFlow<HarnessState> = harnessStore.state

    val mcpStore = McpClientStore(appContext)
    val mcpState: StateFlow<McpHubState> = mcpStore.state

    val offlineModelManager = OfflineModelManager(appContext)
    val offlineModelsState: StateFlow<OfflineModelHubState> = offlineModelManager.state

    private val _lightRagSnapshot = MutableStateFlow(LightRagGraphSnapshot())
    val lightRagSnapshot: StateFlow<LightRagGraphSnapshot> = _lightRagSnapshot.asStateFlow()

    private val _lastEvalReport = MutableStateFlow<EvaluationReport?>(null)
    val lastEvalReport: StateFlow<EvaluationReport?> = _lastEvalReport.asStateFlow()

    private val _lastComparisonOutcome = MutableStateFlow<ComparisonOutcome?>(null)
    val lastComparisonOutcome: StateFlow<ComparisonOutcome?> = _lastComparisonOutcome.asStateFlow()

    private val driveBridgeClient = EnocDriveBridgeClient()
    private val _driveState = MutableStateFlow(DriveWorkspaceUiState())
    val driveState: StateFlow<DriveWorkspaceUiState> = _driveState.asStateFlow()

    private val notionClient = NotionClient(appContext)
    private val _notionState = MutableStateFlow(
        NotionUiState(
            isConfigured = runCatching { notionClient.getToken() != null }.getOrDefault(false),
            permissionLevel = notionClient.getPermissionLevel(),
            workspaceName = notionClient.getSavedWorkspaceName(),
            botName = notionClient.getSavedBotName(),
        )
    )
    val notionState: StateFlow<NotionUiState> = _notionState.asStateFlow()

    // ---- v39.0: Zotero Web API v3 + Provenance / DOI / Primary Archives + Diagnostics ----
    private val zoteroClient = ZoteroClient(appContext)
    private val _zoteroState = MutableStateFlow(
        ZoteroUiState(
            isConfigured = runCatching { zoteroClient.getApiKey() != null && zoteroClient.getUserId().isNotBlank() }.getOrDefault(false),
            userId = zoteroClient.getUserId(),
            username = zoteroClient.getUsername(),
            permissionLevel = zoteroClient.getPermissionLevel(),
        )
    )
    val zoteroState: StateFlow<ZoteroUiState> = _zoteroState.asStateFlow()

    private val provenanceClient = ResearchProvenanceClient()
    private val provenanceStore = ResearchProvenanceStore(appContext)
    val provenanceCards: StateFlow<List<SourceProvenanceCard>> = provenanceStore.cards
    val claimEntries: StateFlow<List<ClaimEvidenceEntry>> = provenanceStore.claims

    private val primarySourcesClient = PrimarySourcesClient()
    private val _rigourBusy = MutableStateFlow(false)
    val rigourBusy: StateFlow<Boolean> = _rigourBusy.asStateFlow()
    private val _primarySourceHits = MutableStateFlow<List<PrimarySourceHit>>(emptyList())
    val primarySourceHits: StateFlow<List<PrimarySourceHit>> = _primarySourceHits.asStateFlow()
    private val _iiifSummary = MutableStateFlow<IiifManifestSummary?>(null)
    val iiifSummary: StateFlow<IiifManifestSummary?> = _iiifSummary.asStateFlow()
    private val _oaiRecords = MutableStateFlow<List<OaiPmhRecord>>(emptyList())
    val oaiRecords: StateFlow<List<OaiPmhRecord>> = _oaiRecords.asStateFlow()
    private val _lastDoiResult = MutableStateFlow<DoiVerificationResult?>(null)
    val lastDoiResult: StateFlow<DoiVerificationResult?> = _lastDoiResult.asStateFlow()
    private val _rigourStatus = MutableStateFlow<String?>(null)
    val rigourStatus: StateFlow<String?> = _rigourStatus.asStateFlow()

    private val _lastDiagnostics = MutableStateFlow<TechnicalDiagnosticsReport?>(null)
    val lastDiagnostics: StateFlow<TechnicalDiagnosticsReport?> = _lastDiagnostics.asStateFlow()
    private val _lastAcceptanceSuite = MutableStateFlow<AcceptanceSuiteReport?>(null)
    val lastAcceptanceSuite: StateFlow<AcceptanceSuiteReport?> = _lastAcceptanceSuite.asStateFlow()
    private val _memoryContradictions = MutableStateFlow<List<MemoryContradiction>>(emptyList())
    val memoryContradictions: StateFlow<List<MemoryContradiction>> = _memoryContradictions.asStateFlow()

    private val voiceSynthesizer = EnocVoiceSynthesizer(appContext)
    val voiceState: StateFlow<VoicePlaybackState> = voiceSynthesizer.state

    val lastSphereSnapshot: StateFlow<SphereExecutionSnapshot> = aiService.lastSphereSnapshot

    fun toggleSpeakMessage(messageId: String, text: String, language: AppLanguage) {
        voiceSynthesizer.toggleSpeak(messageId, text, language)
    }

    fun stopSpeaking() {
        voiceSynthesizer.stop()
    }

    // ---- Hybrid Enoc Skills Hub (Offline ES + Live awesome-muse-skills MIT) ----

    fun refreshSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar Muse Hub. Usa las 24 skills integradas offline.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshRemoteCatalog()
            res.onSuccess { count ->
                showMessage("Muse Hub sincronizado: $count skills disponibles")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo sincronizar Muse Hub")
            }
        }
    }

    suspend fun fetchRemoteSkillPreview(entry: RemoteSkillEntry): Result<String> {
        return skillsStore.fetchRemoteSkillMarkdown(entry)
    }

    fun installBundledSkill(skill: EnocSkill) {
        skillsStore.installBundledSkill(skill)
        showMessage("Skill ${skill.trigger} instalada en Enoc")
    }

    fun installRemoteSkill(entry: RemoteSkillEntry, preloadedMarkdown: String? = null) {
        viewModelScope.launch {
            val res = skillsStore.installRemoteSkill(entry, preloadedMarkdown)
            res.onSuccess { installed ->
                showMessage("Skill ${installed.trigger} instalada desde Muse Hub")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo descargar SKILL.md")
            }
        }
    }

    fun importCustomSkillMarkdown(rawMarkdown: String, preferredName: String, preferredTrigger: String) {
        val res = skillsStore.importCustomSkillMarkdown(rawMarkdown, preferredName, preferredTrigger)
        res.onSuccess { installed ->
            showMessage("Skill ${installed.trigger} importada y activa")
        }.onFailure { err ->
            showMessage(err.localizedMessage ?: "No se pudo importar la skill")
        }
    }

    fun toggleInstalledSkill(skillId: String) {
        skillsStore.toggleSkill(skillId)
    }

    fun refreshAnthropicSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar anthropics/skills (agentskills.io).")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshAnthropicSkillsCatalog()
            res.onSuccess { count ->
                showMessage("Anthropic agentskills.io sincronizado: $count skills oficiales (solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar anthropics/skills")
            }
        }
    }

    fun refreshAdkRecipesCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar google/adk-recipes.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshAdkRecipesCatalog()
            res.onSuccess { count ->
                showMessage("ADK Recipes sincronizado: $count recetas (Apache-2.0 · solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar google/adk-recipes")
            }
        }
    }

    fun refreshAwesomeLlmSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar awesome-llm-apps.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshAwesomeLlmSkillsCatalog()
            res.onSuccess { count ->
                showMessage("Awesome LLM sincronizado: $count agent skills (Apache-2.0 · solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar awesome-llm-apps")
            }
        }
    }

    fun refreshDeerFlowSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar bytedance/deer-flow.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshDeerFlowSkillsCatalog()
            res.onSuccess { count ->
                showMessage("DeerFlow sincronizado: $count skills (MIT · solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar bytedance/deer-flow")
            }
        }
    }

    fun refreshContentSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar blotato/contentskills.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshContentSkillsCatalog()
            res.onSuccess { count ->
                showMessage("ContentSkills sincronizado: $count playbooks (MIT · solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar blotato/contentskills")
            }
        }
    }

    fun refreshExplainerVideoCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar kaomei/explainer-video.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshExplainerVideoCatalog()
            res.onSuccess { count ->
                showMessage("Explainer Video sincronizado: $count guías (MIT · solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar kaomei/explainer-video")
            }
        }
    }

    fun refreshAudiovisualSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar Comfy · Vídeo · Canva · HyperFrames.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshAudiovisualSkillsCatalog()
            res.onSuccess { count ->
                showMessage("Skills de Producción sincronizadas: $count guías (solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo sincronizar el catálogo audiovisual")
            }
        }
    }

    fun refreshEccSkillsCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para consultar affaan-m/ECC.")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshEccSkillsCatalog()
            res.onSuccess { count ->
                showMessage("ECC sincronizado: $count skills (MIT · solo texto)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar affaan-m/ECC")
            }
        }
    }

    fun installHistoricalResearchSkills() {
        val count = skillsStore.installHistoricalResearchBundle()
        showMessage("$count skills de Investigación Histórica listas (offline · solo texto)")
    }

    // ---- Zotero Web API v3 Connector ----

    fun connectZotero(userId: String, apiKey: String) {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _zoteroState.value = _zoteroState.value.copy(statusMessage = "Error: Sin conexión para verificar Zotero.")
            return
        }
        viewModelScope.launch {
            runCatching { zoteroClient.saveCredentials(userId, apiKey) }
                .onFailure { err ->
                    _zoteroState.value = _zoteroState.value.copy(statusMessage = "Error: ${err.localizedMessage}")
                    return@launch
                }
            _zoteroState.value = _zoteroState.value.copy(isBusy = true, statusMessage = "Verificando en api.zotero.org…")
            zoteroClient.verifyAndLoad()
                .onSuccess { (username, cols, items) ->
                    _zoteroState.value = _zoteroState.value.copy(
                        isConfigured = true,
                        userId = zoteroClient.getUserId(),
                        username = username,
                        permissionLevel = zoteroClient.getPermissionLevel(),
                        collections = cols,
                        items = items,
                        isBusy = false,
                        statusMessage = "Conectado: $username · ${cols.size} colecciones · ${items.size} referencias.",
                    )
                    showMessage("Zotero conectado ($username)")
                }
                .onFailure { err ->
                    zoteroClient.clearConnection()
                    _zoteroState.value = ZoteroUiState(statusMessage = "Error: ${err.localizedMessage}")
                }
        }
    }

    fun disconnectZotero() {
        zoteroClient.clearConnection()
        _zoteroState.value = ZoteroUiState(statusMessage = "Zotero desconectado y clave eliminada.")
        showMessage("Zotero desconectado")
    }

    fun setZoteroPermission(level: ZoteroPermissionLevel) {
        zoteroClient.setPermissionLevel(level)
        _zoteroState.value = _zoteroState.value.copy(
            permissionLevel = level,
            statusMessage = "Permiso Zotero: ${level.labelEs}",
        )
    }

    fun searchZotero(query: String) {
        viewModelScope.launch {
            _zoteroState.value = _zoteroState.value.copy(isBusy = true, statusMessage = null)
            zoteroClient.searchItems(query)
                .onSuccess { items ->
                    _zoteroState.value = _zoteroState.value.copy(
                        items = items,
                        isBusy = false,
                        statusMessage = "${items.size} referencia(s) encontradas.",
                    )
                }
                .onFailure { err ->
                    _zoteroState.value = _zoteroState.value.copy(isBusy = false, statusMessage = "Error: ${err.localizedMessage}")
                }
        }
    }

    fun exportZotero(format: String) {
        val items = _zoteroState.value.items
        if (items.isEmpty()) return
        val out = when (format) {
            "BIBTEX" -> zoteroClient.exportBibTex(items)
            "RIS" -> zoteroClient.exportRis(items)
            else -> zoteroClient.exportCslJson(items)
        }
        _zoteroState.value = _zoteroState.value.copy(exportedText = out, exportedFormat = format)
    }

    fun importZoteroItemAsCard(item: ZoteroItemSummary) {
        provenanceStore.addOrUpdateCard(
            SourceProvenanceCard(
                title = item.title,
                creator = item.creators,
                date = item.date,
                publisherOrInstitution = item.publicationTitle.ifBlank { "Zotero" },
                identifierOrUrl = item.doi.takeIf { it.isNotBlank() }?.let { "https://doi.org/$it" } ?: item.url,
                sourceTier = SourceEvidenceTier.ABSTRACT_ONLY,
                editionOrVersion = "Zotero · ${item.itemType}",
                fullTextAvailable = false,
                notes = "Importado desde Zotero (${item.key}). Solo metadato hasta leer el documento completo.",
            )
        )
        showMessage("Ficha Dublin Core guardada en Biblioteca Viva")
    }

    // ---- Primary Historical Archives + DOI + Dublin Core + Claim-Evidence ----

    fun searchPrimaryArchives(query: String) {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _rigourStatus.value = "Sin conexión para consultar archivos primarios."
            return
        }
        viewModelScope.launch {
            _rigourBusy.value = true
            _rigourStatus.value = "Consultando Internet Archive, Library of Congress, OpenAIRE y Google Books…"
            val hits = primarySourcesClient.searchAll(query)
            _primarySourceHits.value = hits
            _rigourBusy.value = false
            _rigourStatus.value = if (hits.isEmpty()) "Sin resultados para «$query»." else "${hits.size} registro(s) encontrados."
        }
    }

    fun inspectIiifManifest(url: String) {
        viewModelScope.launch {
            _rigourBusy.value = true
            primarySourcesClient.inspectIiifManifest(url)
                .onSuccess { summary ->
                    _iiifSummary.value = summary
                    _rigourStatus.value = "IIIF leído: ${summary.canvasCount} folios."
                }
                .onFailure { err -> _rigourStatus.value = "Error IIIF: ${err.localizedMessage}" }
            _rigourBusy.value = false
        }
    }

    fun queryOaiPmh(url: String) {
        viewModelScope.launch {
            _rigourBusy.value = true
            primarySourcesClient.queryOaiPmh(url)
                .onSuccess { records ->
                    _oaiRecords.value = records
                    _rigourStatus.value = "OAI-PMH: ${records.size} registro(s) Dublin Core."
                }
                .onFailure { err -> _rigourStatus.value = "Error OAI-PMH: ${err.localizedMessage}" }
            _rigourBusy.value = false
        }
    }

    fun verifyDoi(rawDoi: String) {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _rigourStatus.value = "Sin conexión para verificar DOI en Crossref/OpenAlex."
            return
        }
        viewModelScope.launch {
            _rigourBusy.value = true
            _rigourStatus.value = "Contrastando DOI en Crossref y OpenAlex…"
            provenanceClient.verifyDoi(rawDoi)
                .onSuccess { res ->
                    _lastDoiResult.value = res
                    _rigourStatus.value = res.statusLabelEs
                }
                .onFailure { err ->
                    _lastDoiResult.value = null
                    _rigourStatus.value = err.localizedMessage ?: "No se pudo verificar el DOI."
                }
            _rigourBusy.value = false
        }
    }

    fun savePrimaryHitAsCard(hit: PrimarySourceHit) {
        provenanceStore.addOrUpdateCard(hit.toProvenanceCard())
        showMessage("Ficha Dublin Core añadida")
    }

    fun saveDoiAsCard(result: DoiVerificationResult) {
        provenanceStore.addOrUpdateCard(result.toProvenanceCard())
        showMessage("Ficha DOI guardada en Biblioteca")
    }

    fun deleteProvenanceCard(id: String) = provenanceStore.removeCard(id)

    fun addClaimEvidence(claim: String, sourceRef: String, location: String) {
        provenanceStore.addOrUpdateClaim(
            ClaimEvidenceEntry(claim = claim.trim(), sourceRef = sourceRef.trim(), location = location.trim())
        )
        showMessage("Vínculo Afirmación ↔ Fuente registrado")
    }

    fun cycleClaimStatus(entry: ClaimEvidenceEntry) {
        val next = when (entry.status) {
            ClaimVerificationStatus.PENDING -> ClaimVerificationStatus.PARTIAL
            ClaimVerificationStatus.PARTIAL -> ClaimVerificationStatus.VERIFIED
            ClaimVerificationStatus.VERIFIED -> ClaimVerificationStatus.DISPUTED
            ClaimVerificationStatus.DISPUTED -> ClaimVerificationStatus.PENDING
        }
        provenanceStore.updateClaimStatus(entry.id, next)
    }

    fun deleteClaimEvidence(id: String) = provenanceStore.removeClaim(id)

    // ---- Stage 1 & 4: Verified Technical Diagnostics + Acceptance Suite ----

    fun refreshDiagnosticsAndAcceptance() {
        val memTexts = (memoriesState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.active }
            .map { "${it.title}: ${it.content}" }
        val lastModel = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
            .lastOrNull { it.role == "MODEL" && it.modelUsed.isNotBlank() }?.modelUsed.orEmpty()
        val prefs = localPreferences.value
        val keyCount = listOf(prefs.customLlmApiKey).count { it.isNotBlank() }
        val isOnline = NetworkMonitor.currentStatus(appContext).isOnline

        _memoryContradictions.value = AgentMemoryRuntime.detectPotentialContradictions(memTexts)
        _lastDiagnostics.value = EnocTechnicalDiagnostics.buildReport(
            userSettings = userSettings.value,
            localPrefs = prefs,
            notionConnected = _notionState.value.isConfigured,
            notionPermissionLabel = _notionState.value.permissionLevel.labelEs,
            zoteroConnected = _zoteroState.value.isConfigured,
            zoteroPermissionLabel = _zoteroState.value.permissionLevel.labelEs,
            lastModelUsed = lastModel,
            configuredExternalKeyCount = keyCount,
            activeSkillsCount = skillsStore.state.value.installedSkills.count { it.active },
            isOnline = isOnline,
        )
        _lastAcceptanceSuite.value = EnocEvaluatorEngine.runAcceptanceSuite(activeMemories = memTexts)
    }

    // ---- Notion Direct Connector (Android Keystore AES-GCM + granular permissions) ----

    fun connectNotion(rawToken: String) {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _notionState.value = _notionState.value.copy(statusMessage = "Sin conexión para verificar el token de Notion.")
            return
        }
        viewModelScope.launch {
            _notionState.value = _notionState.value.copy(isBusy = true, statusMessage = "Verificando token en api.notion.com…")
            notionClient.saveToken(rawToken)
            val testRes = notionClient.testConnection()
            testRes.onSuccess { (bot, workspace) ->
                val searchRes = notionClient.searchWorkspace("")
                _notionState.value = _notionState.value.copy(
                    isConfigured = true,
                    botName = bot,
                    workspaceName = workspace,
                    permissionLevel = notionClient.getPermissionLevel(),
                    items = searchRes.getOrDefault(emptyList()),
                    isBusy = false,
                    statusMessage = "Conectado a $workspace (${searchRes.getOrDefault(emptyList()).size} elementos visibles)",
                )
                showMessage("Notion conectado: $workspace")
            }.onFailure { err ->
                notionClient.clearConnection()
                _notionState.value = NotionUiState(
                    isConfigured = false,
                    permissionLevel = NotionPermissionLevel.READ_ONLY,
                    isBusy = false,
                    statusMessage = err.localizedMessage ?: "Token inválido o sin conexión",
                )
                showMessage("No se pudo conectar Notion")
            }
        }
    }

    fun disconnectNotion() {
        notionClient.clearConnection()
        _notionState.value = NotionUiState(
            isConfigured = false,
            permissionLevel = NotionPermissionLevel.READ_ONLY,
            statusMessage = "Notion desconectado y token eliminado del dispositivo.",
        )
        showMessage("Notion desconectado")
    }

    fun setNotionPermission(level: NotionPermissionLevel) {
        notionClient.setPermissionLevel(level)
        _notionState.value = _notionState.value.copy(
            permissionLevel = level,
            statusMessage = "Permisos de Enoc en Notion: ${level.labelEs}",
        )
        showMessage("Notion: ${level.labelEs}")
    }

    fun searchNotion(query: String) {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _notionState.value = _notionState.value.copy(statusMessage = "Sin conexión para buscar en Notion.")
            return
        }
        viewModelScope.launch {
            _notionState.value = _notionState.value.copy(isBusy = true, statusMessage = null)
            notionClient.searchWorkspace(query)
                .onSuccess { results ->
                    _notionState.value = _notionState.value.copy(
                        items = results,
                        isBusy = false,
                        statusMessage = if (results.isEmpty()) {
                            "Sin resultados. Comparte las páginas con tu integración en Notion."
                        } else {
                            "${results.size} elementos encontrados."
                        },
                    )
                }
                .onFailure { err ->
                    _notionState.value = _notionState.value.copy(
                        isBusy = false,
                        statusMessage = err.localizedMessage ?: "Error buscando en Notion",
                    )
                }
        }
    }

    fun readNotionPage(item: NotionItemSummary) {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            _notionState.value = _notionState.value.copy(statusMessage = "Sin conexión para leer la página.")
            return
        }
        viewModelScope.launch {
            _notionState.value = _notionState.value.copy(isBusy = true, statusMessage = null)
            notionClient.readPageText(item.id)
                .onSuccess { text ->
                    _notionState.value = _notionState.value.copy(
                        selectedPageId = item.id,
                        selectedPageTitle = item.title,
                        selectedPageText = text,
                        isBusy = false,
                    )
                }
                .onFailure { err ->
                    _notionState.value = _notionState.value.copy(
                        isBusy = false,
                        statusMessage = err.localizedMessage ?: "Error leyendo página",
                    )
                }
        }
    }

    fun createNotionPage(parent: NotionItemSummary, title: String, lines: List<String>, asTodos: Boolean) {
        viewModelScope.launch {
            _notionState.value = _notionState.value.copy(isBusy = true, statusMessage = null)
            notionClient.createPage(
                parentId = parent.id,
                parentIsDatabase = parent.objectType == "database",
                title = title,
                contentLines = lines,
                asTodos = asTodos,
            ).onSuccess { created ->
                val updated = listOf(created) + _notionState.value.items.filterNot { it.id == created.id }
                _notionState.value = _notionState.value.copy(
                    items = updated,
                    isBusy = false,
                    statusMessage = "Página creada: ${created.title}",
                )
                showMessage("Creada en Notion: ${created.title}")
            }.onFailure { err ->
                _notionState.value = _notionState.value.copy(
                    isBusy = false,
                    statusMessage = err.localizedMessage ?: "No se pudo crear la página",
                )
            }
        }
    }

    fun appendNotionBlocks(page: NotionItemSummary, lines: List<String>, asTodos: Boolean) {
        viewModelScope.launch {
            _notionState.value = _notionState.value.copy(isBusy = true, statusMessage = null)
            notionClient.appendBlocks(page.id, lines, asTodos)
                .onSuccess {
                    _notionState.value = _notionState.value.copy(
                        isBusy = false,
                        statusMessage = "Bloques añadidos a ${page.title}",
                    )
                    showMessage("Texto guardado en Notion")
                    readNotionPage(page)
                }.onFailure { err ->
                    _notionState.value = _notionState.value.copy(
                        isBusy = false,
                        statusMessage = err.localizedMessage ?: "No se pudo editar la página",
                    )
                }
        }
    }

    fun archiveNotionPage(item: NotionItemSummary) {
        viewModelScope.launch {
            _notionState.value = _notionState.value.copy(isBusy = true, statusMessage = null)
            notionClient.archivePage(item.id)
                .onSuccess {
                    val remaining = _notionState.value.items.filterNot { it.id == item.id }
                    val clearPreview = _notionState.value.selectedPageId == item.id
                    _notionState.value = _notionState.value.copy(
                        items = remaining,
                        selectedPageId = if (clearPreview) "" else _notionState.value.selectedPageId,
                        selectedPageTitle = if (clearPreview) "" else _notionState.value.selectedPageTitle,
                        selectedPageText = if (clearPreview) "" else _notionState.value.selectedPageText,
                        isBusy = false,
                        statusMessage = "Página archivada: ${item.title}",
                    )
                    showMessage("Archivada en Notion: ${item.title}")
                }.onFailure { err ->
                    _notionState.value = _notionState.value.copy(
                        isBusy = false,
                        statusMessage = err.localizedMessage ?: "No se pudo archivar la página",
                    )
                }
        }
    }

    fun refreshPromptsChatPersonas() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para sincronizar prompts.chat (CC0).")
            return
        }
        viewModelScope.launch {
            val res = skillsStore.refreshPromptsChatPersonas()
            res.onSuccess { count ->
                showMessage("Personas CC0 actualizadas: $count estilos listos offline")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo sincronizar f/prompts.chat")
            }
        }
    }

    fun convertDocumentToSkill(uri: android.net.Uri) {
        viewModelScope.launch {
            val online = NetworkMonitor.currentStatus(appContext).isOnline
            showMessage("Compilando documento en SKILL.md…")
            val res = BookToSkillConverter.convertDocumentToSkillMarkdown(appContext, uri, online, aiService)
            res.onSuccess { (name, trigger, markdown) ->
                val saved = skillsStore.importCustomSkillMarkdown(
                    rawMarkdown = markdown,
                    preferredName = name,
                    preferredTrigger = trigger,
                    source = SkillSource.BOOK_TO_SKILL,
                    attribution = "Book-to-Skill · compilado de $name",
                )
                saved.onSuccess { skill ->
                    showMessage("Skill ${skill.trigger} creada desde documento")
                }.onFailure { err ->
                    showMessage(err.localizedMessage ?: "Error guardando skill")
                }
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo convertir el documento")
            }
        }
    }

    fun toggleHarnessEnabled(enabled: Boolean) {
        harnessStore.setEnabled(enabled)
        showMessage(if (enabled) "Auto-mejora Harness2 activada" else "Auto-mejora Harness2 pausada")
    }

    fun resetHarnessLessons() {
        harnessStore.resetLessons()
        showMessage("Lecciones Harness2 reiniciadas")
    }

    fun recordHarnessOutcome(
        prompt: String,
        snapshot: SphereExecutionSnapshot,
    ) {
        val trace = snapshot.adkTrace ?: return
        harnessStore.recordRunOutcome(
            prompt = prompt,
            patternCode = trace.pattern.code,
            hadCritiquePass = trace.pattern == AdkWorkflowPattern.GENERATOR_CRITIC_LOOP,
            hadWebSources = snapshot.webSourcesCount > 0,
            hadLocalHits = snapshot.localTriadHits > 0,
        )
    }

    fun deleteInstalledSkill(skillId: String) {
        skillsStore.deleteSkill(skillId)
        showMessage("Skill desinstalada")
    }

    // ---- Google Drive Permanent Workspace (Free Apps Script Bridge) ----

    fun saveAndConnectDriveBridge(
        url: String,
        token: String,
        autoSyncArtifacts: Boolean,
        autoSyncTasks: Boolean,
    ) {
        viewModelScope.launch {
            prefsManager.setDriveBridgeConfig(url, token, autoSyncArtifacts, autoSyncTasks)
            val cfg = com.example.core.DriveBridgeConfig(url, token, autoSyncArtifacts, autoSyncTasks)
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            val initRes = driveBridgeClient.ensureStructure(cfg)
            initRes.onSuccess { snap ->
                _driveState.value = _driveState.value.copy(
                    isBusy = false,
                    isConnected = true,
                    rootFolderUrl = snap.rootFolderUrl,
                    sections = snap.sections,
                    lastSyncedAtMs = System.currentTimeMillis(),
                    errorMessage = null,
                )
                showMessage("Google Drive conectado · secciones de Enoc Workspace listas")
                refreshDriveFiles()
            }.onFailure { err ->
                _driveState.value = _driveState.value.copy(
                    isBusy = false,
                    isConnected = false,
                    errorMessage = err.localizedMessage ?: "No se pudo conectar al puente Apps Script",
                )
                showMessage(err.localizedMessage ?: "Error al conectar Google Drive")
            }
        }
    }

    fun disconnectDriveBridge() {
        viewModelScope.launch {
            prefsManager.clearDriveBridgeConfig()
            _driveState.value = DriveWorkspaceUiState()
            showMessage("Google Drive desconectado de Enoc")
        }
    }

    fun refreshDriveFiles(sectionFilter: String? = null) {
        viewModelScope.launch {
            val cfg = localPreferences.value.driveBridgeConfig
            if (!cfg.isConfigured) return@launch
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            val res = driveBridgeClient.listFiles(cfg, sectionFilter)
            res.onSuccess { snap ->
                _driveState.value = _driveState.value.copy(
                    isBusy = false,
                    isConnected = true,
                    rootFolderUrl = snap.rootFolderUrl,
                    sections = snap.sections,
                    files = snap.files,
                    lastSyncedAtMs = System.currentTimeMillis(),
                    errorMessage = null,
                )
            }.onFailure { err ->
                _driveState.value = _driveState.value.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "No se pudo listar Enoc Workspace",
                )
            }
        }
    }

    fun createDriveSection(name: String) {
        viewModelScope.launch {
            val cfg = localPreferences.value.driveBridgeConfig
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            val res = driveBridgeClient.createSection(cfg, name)
            res.onSuccess { createdName ->
                showMessage("Sección \"$createdName\" creada en Google Drive")
                refreshDriveFiles()
            }.onFailure { err ->
                _driveState.value = _driveState.value.copy(isBusy = false, errorMessage = err.localizedMessage)
                showMessage(err.localizedMessage ?: "No se pudo crear la sección")
            }
        }
    }

    fun writeNoteToDrive(section: String, title: String, content: String) {
        viewModelScope.launch {
            val cfg = localPreferences.value.driveBridgeConfig
            val safeName = if (title.endsWith(".md", ignoreCase = true) || title.endsWith(".txt", ignoreCase = true)) {
                title
            } else {
                "$title.md"
            }
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            val res = driveBridgeClient.uploadTextFile(
                config = cfg,
                section = section,
                fileName = safeName,
                mimeType = "text/markdown; charset=utf-8",
                textContent = content,
                overwrite = false,
            )
            res.onSuccess {
                showMessage("Guardado en Drive: $section/$safeName")
                refreshDriveFiles()
            }.onFailure { err ->
                _driveState.value = _driveState.value.copy(isBusy = false, errorMessage = err.localizedMessage)
                showMessage(err.localizedMessage ?: "No se pudo escribir en Drive")
            }
        }
    }

    fun uploadArtifactToDrive(artifact: GeneratedArtifact, silentIfUnconfigured: Boolean = false) {
        val cfg = localPreferences.value.driveBridgeConfig
        if (!cfg.isConfigured) {
            if (!silentIfUnconfigured) {
                showMessage("Configura Google Drive primero en Tareas → Drive")
            }
            return
        }
        viewModelScope.launch {
            val section = EnocDriveBridgeClient.sectionForArtifact(artifact.kind)
            val file = java.io.File(artifact.filePath)
            val res = driveBridgeClient.uploadBinaryFile(
                config = cfg,
                section = section,
                fileName = artifact.fileName,
                mimeType = artifact.mimeType,
                file = file,
                overwrite = true,
            )
            res.onSuccess {
                if (!silentIfUnconfigured) {
                    showMessage("Subido a Drive: $section/${artifact.fileName}")
                }
            }.onFailure { err ->
                if (!silentIfUnconfigured) {
                    showMessage(err.localizedMessage ?: "No se pudo subir a Drive")
                }
            }
        }
    }

    fun uploadAllArtifactsToDrive() {
        val cfg = localPreferences.value.driveBridgeConfig
        val list = _artifacts.value
        if (!cfg.isConfigured || list.isEmpty()) return
        viewModelScope.launch {
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            var okCount = 0
            list.take(25).forEach { art ->
                val sec = EnocDriveBridgeClient.sectionForArtifact(art.kind)
                val res = driveBridgeClient.uploadBinaryFile(
                    config = cfg,
                    section = sec,
                    fileName = art.fileName,
                    mimeType = art.mimeType,
                    file = java.io.File(art.filePath),
                    overwrite = true,
                )
                if (res.isSuccess) okCount++
            }
            showMessage("Respaldados $okCount de ${list.take(25).size} artefactos en Drive")
            refreshDriveFiles()
        }
    }

    fun moveDriveFile(item: DriveFileItem, targetSection: String) {
        viewModelScope.launch {
            val cfg = localPreferences.value.driveBridgeConfig
            _driveState.value = _driveState.value.copy(isBusy = true)
            val res = driveBridgeClient.moveFile(cfg, item.id, targetSection)
            res.onSuccess {
                showMessage("Movido a $targetSection")
                refreshDriveFiles()
            }.onFailure { err ->
                _driveState.value = _driveState.value.copy(isBusy = false, errorMessage = err.localizedMessage)
                showMessage(err.localizedMessage ?: "No se pudo mover el archivo")
            }
        }
    }

    fun trashDriveFile(item: DriveFileItem) {
        viewModelScope.launch {
            val cfg = localPreferences.value.driveBridgeConfig
            _driveState.value = _driveState.value.copy(isBusy = true)
            val res = driveBridgeClient.trashFile(cfg, item.id)
            res.onSuccess {
                showMessage("Enviado a papelera de Drive")
                refreshDriveFiles()
            }.onFailure { err ->
                _driveState.value = _driveState.value.copy(isBusy = false, errorMessage = err.localizedMessage)
                showMessage(err.localizedMessage ?: "No se pudo eliminar")
            }
        }
    }

    suspend fun readDriveFilePreview(fileId: String): Result<String> {
        val cfg = localPreferences.value.driveBridgeConfig
        return driveBridgeClient.readFile(cfg, fileId).map { it.content }
    }

    val networkStatus: StateFlow<NetworkStatus> = NetworkMonitor.observe(appContext)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = NetworkMonitor.currentStatus(appContext),
        )

    val authUserId: String get() = currentUserId
    private val rescheduledTaskIds = mutableSetOf<String>()

    private val _runningTaskIds = MutableStateFlow<Set<String>>(emptySet())
    val runningTaskIds: StateFlow<Set<String>> = _runningTaskIds.asStateFlow()

    private val _testingConnectorIds = MutableStateFlow<Set<String>>(emptySet())
    val testingConnectorIds: StateFlow<Set<String>> = _testingConnectorIds.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _libraryUploadState = MutableStateFlow(LibraryUploadState())
    val libraryUploadState: StateFlow<LibraryUploadState> = _libraryUploadState.asStateFlow()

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

    val projectPagesState: StateFlow<UiState<List<ProjectPage>>> =
        repository.observeProjectPages(currentUserId).toUiState("No se pudieron cargar los proyectos")

    private val _activeProjectPageId = MutableStateFlow<String?>(null)
    val activeProjectPageId: StateFlow<String?> = _activeProjectPageId.asStateFlow()

    private val _pendingProjectProposal = MutableStateFlow<ProjectActionProposal?>(null)
    val pendingProjectProposal: StateFlow<ProjectActionProposal?> = _pendingProjectProposal.asStateFlow()

    private val _isPlanningProjectAction = MutableStateFlow(false)
    val isPlanningProjectAction: StateFlow<Boolean> = _isPlanningProjectAction.asStateFlow()

    private val _isExecutingProjectAction = MutableStateFlow(false)
    val isExecutingProjectAction: StateFlow<Boolean> = _isExecutingProjectAction.asStateFlow()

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
        viewModelScope.launch {
            localPreferences.collect { prefs ->
                aiService.configureCustomLlmServer(
                    baseUrl = prefs.customLlmUrl,
                    modelId = prefs.customLlmModel,
                    apiKey = prefs.customLlmApiKey,
                )
                aiService.configureCustomSearxngUrl(prefs.customSearxngUrl)
            }
        }
        viewModelScope.launch {
            val loaded = localTriadTaskStore.reloadFromDisk()
            LocalTriadScheduler.syncPeriodicSchedule(appContext, loaded.autoRunEnabled)
            if (loaded.pendingTasks.isNotEmpty() && loaded.autoRunEnabled) {
                LocalTriadScheduler.enqueueImmediateRun(appContext)
            }
        }
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            combine(
                projectPagesState,
                libraryState,
                memoriesState,
                userSettings,
                commandsState,
            ) { projectsUi, libUi, memUi, settingsVal, cmdsUi ->
                val projects = (projectsUi as? UiState.Success)?.data
                val docs = (libUi as? UiState.Success)?.data
                val mems = (memUi as? UiState.Success)?.data
                val cmds = (cmdsUi as? UiState.Success)?.data
                Triple(projects to docs, mems to cmds, settingsVal)
            }
                .debounce(1_000L)
                .collect { (projLib, memCmd, settingsVal) ->
                    withContext(Dispatchers.IO) {
                        localTriadTaskStore.updateSharedContext(
                            projects = projLib.first,
                            libraryDocs = projLib.second,
                            memories = memCmd.first,
                            settings = settingsVal,
                            commands = memCmd.second,
                        )
                    }
                }
        }
    }

    // ---- 100% Local Triad 24/7 Task Queue (WorkManager offline) ----

    private fun pushLatestSharedContextSync() {
        val projects = (projectPagesState.value as? UiState.Success)?.data
        val docs = (libraryState.value as? UiState.Success)?.data
        val mems = (memoriesState.value as? UiState.Success)?.data
        val cmds = (commandsState.value as? UiState.Success)?.data
        val settingsVal = userSettings.value
        localTriadTaskStore.updateSharedContext(projects, docs, mems, settingsVal, cmds)
    }

    fun refreshLocalTriadQueue(showToast: Boolean = false) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                pushLatestSharedContextSync()
                localTriadTaskStore.reloadFromDisk()
            }
            if (showToast) {
                val st = localTriadQueueState.value
                showMessage("Tríada Local: ${st.pendingTasks.size} pendientes · ${st.completedTasks.size} realizadas")
            }
        }
    }

    fun runMemoryConsolidationNow() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                pushLatestSharedContextSync()
                localTriadTaskStore.runSleepTimeConsolidation()
            }
            _lastMemoryConsolidation.value = report
            showMessage("agent-memory: ${report.summaryEs}")
        }
    }

    fun toggleLocalTriadAutoRun(enabled: Boolean) {
        localTriadTaskStore.setAutoRunEnabled(enabled)
        LocalTriadScheduler.syncPeriodicSchedule(appContext, enabled)
        showMessage(
            if (enabled) "Rondas offline activas cada 15 min (WorkManager)"
            else "Rondas automáticas pausadas"
        )
    }

    fun toggleLocalTriadNotify(enabled: Boolean) {
        localTriadTaskStore.setNotifyOnComplete(enabled)
        showMessage(
            if (enabled) "Notificaciones de Tríada Local activadas"
            else "Notificaciones silenciadas"
        )
    }

    private fun trustedLocalCreatorOrigin(): String =
        "user:${authUserId.ifBlank { "local" }}"

    fun addLocalTriadTask(
        title: String,
        instruction: String,
        useProjects: Boolean,
        useLibrary: Boolean,
        useWikipedia: Boolean,
        useInstructions: Boolean,
        runImmediatelyInApp: Boolean,
        language: AppLanguage,
        importedExternally: Boolean = false,
    ) {
        viewModelScope.launch {
            val origin = trustedLocalCreatorOrigin()
            val zoneId = java.util.TimeZone.getDefault().id.ifBlank { "UTC" }
            val task = withContext(Dispatchers.IO) {
                pushLatestSharedContextSync()
                localTriadTaskStore.addTask(
                    title = title,
                    instruction = instruction,
                    useProjects = useProjects,
                    useLibrary = useLibrary,
                    useWikipedia = useWikipedia,
                    useInstructions = useInstructions,
                    creatorOrigin = if (importedExternally) "external:import" else origin,
                    scheduleZoneId = if (importedExternally) "UTC" else zoneId,
                    importedExternally = importedExternally,
                )
            }
            if (importedExternally || task.isPaused) {
                showMessage("Tarea guardada en PAUSA (UTC) para revisión manual")
            } else if (runImmediatelyInApp) {
                runLocalTriadTaskNow(task, language)
            } else {
                LocalTriadScheduler.enqueueImmediateRun(appContext)
                if (localTriadQueueState.value.autoRunEnabled) {
                    LocalTriadScheduler.syncPeriodicSchedule(appContext, true)
                }
                showMessage("Tarea encolada para la Tríada Local 24/7")
            }
        }
    }

    fun pauseLocalTriadTask(taskId: String, reason: String = "Pausada manualmente desde Enoc") {
        localTriadTaskStore.pauseTask(taskId, reason)
        showMessage("Tarea pausada (no correrá en segundo plano)")
    }

    fun resumeLocalTriadTask(taskId: String) {
        val ok = localTriadTaskStore.resumeTask(taskId, trustedLocalCreatorOrigin())
        if (ok) {
            if (localTriadQueueState.value.autoRunEnabled) {
                LocalTriadScheduler.enqueueImmediateRun(appContext)
            }
            showMessage("Tarea reanudada y vinculada a tu sesión")
        } else {
            showMessage("No se pudo reanudar: origen no confiable")
        }
    }

    fun runLocalTriadTaskNow(task: LocalTriadTask, language: AppLanguage) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                pushLatestSharedContextSync()
            }
            val done = LocalTriadTaskRunner.executeTask(
                context = appContext,
                store = localTriadTaskStore,
                task = task,
                executedBy = "Ejecución local inmediata",
                language = language,
                approvedByOperator = true,
            )
            showMessage("Realizada: ${done.title} (${done.totalHits} citas · ${done.latencyMs}ms)")
        }
    }

    fun runAllPendingLocalTriadTasks(language: AppLanguage) {
        viewModelScope.launch {
            val pending = withContext(Dispatchers.IO) {
                pushLatestSharedContextSync()
                localTriadTaskStore.readPendingTasksSnapshot()
            }
            if (pending.isEmpty()) {
                showMessage("No hay tareas activas pendientes (revisa si hay pausadas)")
                return@launch
            }
            var count = 0
            for (t in pending) {
                LocalTriadTaskRunner.executeTask(
                    context = appContext,
                    store = localTriadTaskStore,
                    task = t,
                    executedBy = "Ronda local manual",
                    language = language,
                    approvedByOperator = true,
                )
                count++
            }
            localTriadTaskStore.recordRoundSummary(count)
            showMessage("Tríada Local completó $count tarea(s)")
        }
    }

    fun rerunLocalTriadTask(taskId: String, language: AppLanguage) {
        val reset = localTriadTaskStore.resetTaskToPending(taskId) ?: return
        runLocalTriadTaskNow(reset, language)
    }

    fun deleteLocalTriadTask(taskId: String) {
        localTriadTaskStore.deleteTask(taskId)
        showMessage("Tarea local eliminada")
    }

    fun exportLocalTriadResultAsPdf(task: LocalTriadTask) {
        viewModelScope.launch {
            runCatching {
                val artifact = ArtifactGenerator.createPdf(
                    context = appContext,
                    conversationId = "local_triad",
                    title = task.title.take(72),
                    bodyText = task.resultMarkdown,
                    sources = task.citations,
                )
                registerArtifact(artifact)
                artifact
            }.onSuccess {
                showMessage("PDF creado: ${it.fileName}")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo exportar PDF")
            }
        }
    }

    fun exportLocalTriadResultAsDocx(task: LocalTriadTask) {
        exportTextToDocx(
            title = task.title.take(72),
            body = task.resultMarkdown,
            sources = task.citations,
        )
    }

    fun saveLocalTriadResultToMemory(task: LocalTriadTask) {
        addMemory(
            title = "Tríada: ${task.title.take(56)}",
            content = task.resultMarkdown.take(1_400),
            category = MemoryCategory.PROJECT,
        )
    }

    fun saveLocalTriadResultToProject(task: LocalTriadTask) {
        createProjectPageDirect(
            title = "Tríada · ${task.title.take(64)}",
            iconType = ProjectIconType.LIGHTBULB,
            content = task.resultMarkdown,
            tags = listOf("triada-local", "offline"),
        )
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // ---- Chat Controls & Attachments ----

    fun selectConversation(convId: String?) {
        lastFailedPrompt = null
        lastFailedAttachments = emptyList()
        lastFailedMode = ChatCreationMode.CHAT
        lastFailedUserSaved = false
        lastFailedConvId = null
        _chatUiState.value = _chatUiState.value.copy(
            activeConversationId = convId,
            errorMessage = null,
            streamingText = "",
            canRetryLast = false,
        )
    }

    fun startNewChat() {
        lastFailedPrompt = null
        lastFailedAttachments = emptyList()
        lastFailedMode = ChatCreationMode.CHAT
        lastFailedUserSaved = false
        lastFailedConvId = null
        _chatUiState.value = _chatUiState.value.copy(
            activeConversationId = null,
            errorMessage = null,
            streamingText = "",
            attachments = emptyList(),
            creationMode = ChatCreationMode.CHAT,
            canRetryLast = false,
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
        val cfg = localPreferences.value.driveBridgeConfig
        if (cfg.isConfigured && cfg.autoSyncArtifacts) {
            uploadArtifactToDrive(artifact, silentIfUnconfigured = true)
        }
    }

    fun registerExternalArtifact(artifact: GeneratedArtifact, syncToDriveIfEnabled: Boolean = true) {
        _artifacts.value = listOf(artifact) + _artifacts.value.filterNot { it.id == artifact.id }
        val cfg = localPreferences.value.driveBridgeConfig
        if (syncToDriveIfEnabled && cfg.isConfigured && cfg.autoSyncArtifacts) {
            uploadArtifactToDrive(artifact, silentIfUnconfigured = true)
        }
    }

    fun deleteArtifact(artifact: GeneratedArtifact) {
        viewModelScope.launch {
            ArtifactGenerator.deleteArtifact(appContext, artifact.id)
            _artifacts.value = _artifacts.value.filterNot { it.id == artifact.id }
            showMessage("Archivo eliminado de Enoc")
        }
    }

    suspend fun planStickmanProject(
        rawInput: String,
        style: StickmanStyle,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Int,
        includeVoiceover: Boolean,
        includeSfx: Boolean,
        isOnline: Boolean,
        selectedVoiceId: String = "Charon",
        useAiBackgrounds: Boolean = false,
        backgroundMusicPath: String = "",
        motionPersonality: com.example.video.MotionPersonality = com.example.video.MotionPersonality.PREMIUM,
        references: List<com.example.video.StudioReferenceAttachment> = emptyList(),
        includeStickman: Boolean = true,
    ): StickmanProject {
        return StickmanScriptPlanner.planProject(
            rawInput = rawInput,
            style = style,
            aspectRatio = aspectRatio,
            targetDurationSec = targetDurationSec,
            includeVoiceover = includeVoiceover,
            includeSfx = includeSfx,
            isOnline = isOnline,
            aiService = aiService,
            selectedVoiceId = selectedVoiceId,
            useAiBackgrounds = useAiBackgrounds,
            backgroundMusicPath = backgroundMusicPath,
            motionPersonality = motionPersonality,
            references = references,
            includeStickman = includeStickman,
        )
    }

    suspend fun regenerateStickmanScene(
        project: StickmanProject,
        scene: com.example.video.StickmanScene,
        reviewNote: String,
        isOnline: Boolean,
    ): com.example.video.StickmanScene {
        return StickmanScriptPlanner.regenerateSingleScene(
            project = project,
            scene = scene,
            reviewNote = reviewNote,
            isOnline = isOnline,
            aiService = aiService,
        )
    }

    suspend fun generateSceneBackground(
        style: StickmanStyle,
        scene: com.example.video.StickmanScene,
        projectTitle: String,
    ): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val styleHint = style.stylePromptEn.ifBlank { "${style.labelEs} illustration, no text" }
        val sceneHint = scene.externalPrompt.ifBlank { "${scene.headline}: ${scene.narration.take(120)}" }
        val prompt = "$sceneHint. Visual style: $styleHint. Concept: $projectTitle. Keep center clean for foreground animation, no text, no letters, no watermarks."
        runCatching {
            val res = aiService.generateImage(prompt)
            val dir = java.io.File(appContext.filesDir, "enoc_artifacts")
            if (!dir.exists()) dir.mkdirs()
            val outFile = java.io.File(dir, "bg_${System.currentTimeMillis()}_${scene.index}.jpg")
            java.io.FileOutputStream(outFile).use { fos ->
                res.bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, fos)
            }
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun planMusicFromPrompt(
        prompt: String,
        durationSec: Int,
        isOnline: Boolean,
        forcedBpm: Int? = null,
        forcedKeyLabel: String = "Auto",
        instrumentalOnly: Boolean = true,
    ): com.example.video.MusicPlan {
        return com.example.video.EnocMusicGenerator.planMusicFromPrompt(
            prompt = prompt,
            durationSec = durationSec,
            isOnline = isOnline,
            aiService = aiService,
            forcedBpm = forcedBpm,
            forcedKeyLabel = forcedKeyLabel,
            instrumentalOnly = instrumentalOnly,
        )
    }

    fun sendChatMessage(rawPrompt: String, language: AppLanguage) {
        sendChatMessageInternal(rawPrompt, language, skipSaveUserMessage = false)
    }

    private fun sendChatMessageInternal(
        rawPrompt: String,
        language: AppLanguage,
        skipSaveUserMessage: Boolean,
    ) {
        val trimmed = rawPrompt.trim()
        val attachments = _chatUiState.value.attachments
        if ((trimmed.isEmpty() && attachments.isEmpty()) || _chatUiState.value.isGenerating) return

        val isOnline = NetworkMonitor.currentStatus(appContext).isOnline
        val wikiEnabled = localPreferences.value.localWikipediaEnabled
        val wikiHasArticles = localWikiStore.state.value.totalArticles > 0
        val cachedProjects = (projectPagesState.value as? UiState.Success)?.data.orEmpty()
        val cachedLibrary = (libraryState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.enabledForAi && it.content.isNotBlank() }
        val hasAnyLocalSource = cachedProjects.isNotEmpty() || cachedLibrary.isNotEmpty() || (wikiEnabled && wikiHasArticles)
        val useOfflineLocalTriad = !isOnline && hasAnyLocalSource

        // Autonomous Chat Orchestrator: handles navigation, Sentinel proposals (tasks, offline Triad,
        // API connectors, Notion), honest capability reports, and direct in-chat video/voice/music.
        if (!isExplicitProjectWorkspaceCommand(trimmed)) {
            val autoAction = EnocChatOrchestrator.detectAction(
                rawPrompt = trimmed,
                catalogEntries = apiCatalogState.value.entries,
                activeConversationId = _chatUiState.value.activeConversationId,
                isOnline = isOnline,
            )
            if (autoAction !is ChatAutoAction.None) {
                handleAutoChatAction(
                    action = autoAction,
                    rawPrompt = trimmed,
                    isOnline = isOnline,
                    language = language,
                )
                return
            }
        }

        if (!isOnline && !useOfflineLocalTriad && !isExplicitProjectWorkspaceCommand(trimmed)) {
            _chatUiState.value = _chatUiState.value.copy(
                errorMessage = "Sin conexión a Internet y sin fuentes locales cargadas. Descarga paquetes en Memoria → Wikipedia o guarda documentos en Proyectos/Biblioteca para activar la Tríada Local offline.",
            )
            return
        }

        // If the user explicitly instructs Enoc from Chat to manage their Proyectos workspace,
        // plan the action and open the mandatory Aceptar / Denegar Sentinel Permission Dialog!
        if (isExplicitProjectWorkspaceCommand(trimmed)) {
            val activePage = (_activeProjectPageId.value)?.let { pid ->
                (projectPagesState.value as? UiState.Success)?.data.orEmpty().firstOrNull { it.id == pid }
            }
            val attText = attachments.joinToString("\n\n") { "[${it.fileName}]\n${it.extractedText.take(4000)}" }
            requestEnocProjectAction(
                instruction = trimmed,
                currentPage = activePage,
                language = language,
                attachedSourceText = attText,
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

        val activeCommands = (commandsState.value as? UiState.Success)?.data.orEmpty().filter { it.active } +
            skillsStore.activeSkillsAsCommands()
        val matchedCommand = activeCommands
            .sortedByDescending { it.trigger.length }
            .firstOrNull { cmd ->
                val p = promptText.trim()
                p.equals(cmd.trigger, ignoreCase = true) ||
                    p.startsWith("${cmd.trigger} ", ignoreCase = true) ||
                    p.startsWith("${cmd.trigger}\n", ignoreCase = true)
            }
        val cleanedPrompt = if (matchedCommand != null) {
            promptText.removePrefix(matchedCommand.trigger).trim()
                .ifBlank { "Aplica el comando ${matchedCommand.trigger} (${matchedCommand.label})." }
        } else {
            promptText
        }

        val rawHistory = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
        val currentHistory = if (skipSaveUserMessage && rawHistory.lastOrNull()?.role == "USER") {
            rawHistory.dropLast(1)
        } else {
            rawHistory
        }
        val effort = _chatUiState.value.effortLevel
        val useWeb = _chatUiState.value.webSearchEnabled
        val settings = userSettings.value
        val activeMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty().filter { it.active }
        val libraryDocs = (libraryState.value as? UiState.Success)?.data.orEmpty()

        if (!skipSaveUserMessage) {
            lastFailedUserSaved = false
            lastFailedConvId = null
        }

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

                val shouldPersistUser = !skipSaveUserMessage || !lastFailedUserSaved || convId != lastFailedConvId
                if (shouldPersistUser) {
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
                        ChatCreationMode.PPTX -> "[Elaborar PPTX] "
                        ChatCreationMode.ZIP -> "[Elaborar ZIP] "
                        ChatCreationMode.DEEP_RESEARCH -> "[Deep Research] "
                        ChatCreationMode.CHAT -> ""
                    }
                    repository.addMessage(
                        userId = currentUserId,
                        convId = convId,
                        role = "USER",
                        content = "$modeTag$attachmentPrefix$promptText".trim(),
                        usedWebSearch = (useWeb && effectiveMode == ChatCreationMode.CHAT) || effectiveMode == ChatCreationMode.DEEP_RESEARCH,
                        modelUsed = "",
                        latencyMs = 0L,
                        citedSources = emptyList(),
                        commandUsed = matchedCommand?.trigger ?: if (effectiveMode == ChatCreationMode.DEEP_RESEARCH) "/deep" else null,
                        updatedTitle = if (isFirstMessage) cleanedPrompt.replace("\n", " ").take(64) else null,
                        effortLevel = effort,
                    )
                    lastFailedConvId = convId
                    lastFailedUserSaved = true
                }

                when {
                    useOfflineLocalTriad && (effectiveMode == ChatCreationMode.IMAGE || effectiveMode == ChatCreationMode.ZIP) -> {
                        _chatUiState.value = _chatUiState.value.copy(
                            isGenerating = false,
                            isGeneratingImage = false,
                            streamingText = "",
                            errorMessage = "Sin conexión a Internet: generar imágenes o paquetes ZIP requiere conexión, pero la Tríada Local sí puede responder en chat y elaborar PDF/Documentos (.md) desde Proyectos, Biblioteca Viva y Wikipedia Local.",
                        )
                        return@launch
                    }

                    useOfflineLocalTriad -> {
                        val offlineStart = System.currentTimeMillis()
                        val wikiHits = if (wikiEnabled && wikiHasArticles) {
                            localWikiStore.searchLocalArticles(cleanedPrompt, limit = 6)
                        } else {
                            emptyList()
                        }
                        val analysis = aiService.localTriadEngine.analyze(
                            rawQuery = cleanedPrompt,
                            projectPages = cachedProjects,
                            libraryDocs = libraryDocs,
                            wikiArticles = wikiHits,
                            maxPerSource = 4,
                        )
                        aiService.recordOfflineTriadSnapshot(analysis)
                        val offlineReply = aiService.localTriadEngine.buildOfflineTriadReply(
                            analysis = analysis,
                            totalProjectPages = cachedProjects.size,
                            totalLibraryDocs = cachedLibrary.size,
                            totalWikiArticles = localWikiStore.state.value.totalArticles,
                            language = language,
                        )
                        val offlineLatency = (System.currentTimeMillis() - offlineStart).coerceAtLeast(1L)
                        val cited = analysis.allCitations

                        if (effectiveMode == ChatCreationMode.PDF) {
                            val pdfArtifact = ArtifactGenerator.createPdf(
                                context = appContext,
                                conversationId = convId,
                                title = cleanedPrompt.take(72),
                                bodyText = offlineReply,
                                sources = cited,
                            )
                            registerArtifact(pdfArtifact)
                        } else if (effectiveMode == ChatCreationMode.DOCUMENT) {
                            val docArtifact = ArtifactGenerator.createDocument(
                                context = appContext,
                                conversationId = convId,
                                title = cleanedPrompt.take(72),
                                bodyText = offlineReply,
                                extension = "md",
                                sources = cited,
                            )
                            registerArtifact(docArtifact)
                        } else if (effectiveMode == ChatCreationMode.PPTX) {
                            val slides = parseMarkdownToSlides(offlineReply, cleanedPrompt.take(64))
                            val pptxArtifact = ArtifactGenerator.createPptx(
                                context = appContext,
                                conversationId = convId,
                                deckTitle = cleanedPrompt.take(72),
                                slides = slides,
                            )
                            registerArtifact(pptxArtifact)
                        }

                        repository.addMessage(
                            userId = currentUserId,
                            convId = convId,
                            role = "ASSISTANT",
                            content = offlineReply,
                            usedWebSearch = false,
                            modelUsed = "Tríada Local Offline (${analysis.totalHits} hallazgos)",
                            latencyMs = offlineLatency,
                            citedSources = cited.take(20),
                            commandUsed = matchedCommand?.trigger,
                            effortLevel = effort,
                        )
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = "LOCAL_TRIAD_OFFLINE",
                            summary = "Tríada Local (${analysis.projectHits.size} proy · ${analysis.libraryHits.size} bib · ${analysis.wikiHits.size} wiki): ${cleanedPrompt.take(90)}",
                            status = "COMPLETED",
                            latencyMs = offlineLatency,
                        )
                    }

                    effectiveMode == ChatCreationMode.IMAGE -> {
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

                    effectiveMode == ChatCreationMode.ZIP -> {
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

                    effectiveMode == ChatCreationMode.DEEP_RESEARCH -> {
                        val piiRes = PiiPrivacyShield.maskSensitiveData(
                            rawText = cleanedPrompt,
                            enabled = localPreferences.value.piiShieldEnabled,
                        )
                        if (piiRes.maskedCount > 0) {
                            showMessage("Escudo PII protegió ${piiRes.maskedCount} dato(s): ${piiRes.categoriesDetected.joinToString(", ")}")
                        }
                        val localWikiExchange = if (wikiEnabled && wikiHasArticles) {
                            localWikiStore.searchLocalArticles(cleanedPrompt, limit = 4)
                        } else emptyList()
                        val reply = aiService.runDeepResearch(
                            topic = piiRes.sanitizedText,
                            attachments = attachments,
                            language = language,
                            settings = settings,
                            activeMemories = activeMemories,
                            libraryDocs = libraryDocs,
                            projectPages = cachedProjects,
                            localWikiArticles = localWikiExchange,
                            triadMode = localPreferences.value.triadOrchestrationMode,
                            onDelta = { accumulated ->
                                _chatUiState.value = _chatUiState.value.copy(streamingText = accumulated)
                            },
                        )

                        if (reply.text.isBlank()) {
                            _chatUiState.value = _chatUiState.value.copy(
                                isGenerating = false,
                                isGeneratingImage = false,
                                streamingText = "",
                                errorMessage = "Deep Research no devolvió contenido. Intenta nuevamente.",
                            )
                            return@launch
                        }

                        repository.addMessage(
                            userId = currentUserId,
                            convId = convId,
                            role = "ASSISTANT",
                            content = reply.text,
                            usedWebSearch = true,
                            modelUsed = reply.modelUsed,
                            latencyMs = reply.latencyMs,
                            citedSources = reply.citedSources.take(20),
                            commandUsed = "/deep",
                            effortLevel = EffortLevel.DEEP,
                        )

                        val libDelta = reply.consultedLibraryDocIds.size.toLong()
                        repository.incrementUsageCounters(currentUserId, 1L, libDelta)
                        reply.consultedLibraryDocIds.forEach { docId ->
                            repository.incrementLibraryDocQueryCount(currentUserId, docId)
                        }
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = "WEB_SEARCH",
                            summary = "Deep Research (${reply.modelUsed}): ${cleanedPrompt.take(120)}",
                            status = "COMPLETED",
                            latencyMs = reply.latencyMs,
                        )
                        recordHarnessOutcome(cleanedPrompt, aiService.lastSphereSnapshot.value)
                        harnessStore.recordOrganScore(cleanedPrompt, reply.modelUsed, reply.latencyMs, true)
                        showMessage("Deep Research completado con fuentes en tiempo real")
                    }

                    else -> {
                        val harnessNote = harnessStore.lessonsPromptSnippet(cleanedPrompt)
                        val piiRes = PiiPrivacyShield.maskSensitiveData(
                            rawText = cleanedPrompt,
                            enabled = localPreferences.value.piiShieldEnabled,
                        )
                        if (piiRes.maskedCount > 0) {
                            showMessage("Escudo PII protegió ${piiRes.maskedCount} dato(s): ${piiRes.categoriesDetected.joinToString(", ")}")
                        }
                        val graphNote = _lightRagSnapshot.value.buildPromptContext(maxConcepts = 6)
                        val basePrompt = when (effectiveMode) {
                            ChatCreationMode.PDF ->
                                "Redacta un documento editorial completo, claro y bien estructurado (con título, secciones, puntos clave y conclusiones) listo para compilar en PDF sobre: ${piiRes.sanitizedText}"
                            ChatCreationMode.DOCUMENT ->
                                "Elabora un documento profesional completo en formato Markdown limpio y estructurado sobre: ${piiRes.sanitizedText}"
                            ChatCreationMode.PPTX ->
                                "Diseña una presentación ejecutiva lista para exportar a PowerPoint (.pptx). Usa encabezados `## Título de la diapositiva` (entre 5 y 8 diapositivas) y de 3 a 5 viñetas cortas `- ` por diapositiva, sobre: ${piiRes.sanitizedText}"
                            else -> piiRes.sanitizedText
                        }
                        val awarenessNote = EnocChatOrchestrator.buildAwarenessContext(
                            projectCount = cachedProjects.size,
                            enabledLibraryCount = cachedLibrary.size,
                            pendingTasksCount = (tasksState.value as? UiState.Success)?.data.orEmpty()
                                .count { it.status == TaskStatus.PENDING.name || it.status == TaskStatus.AWAITING_APPROVAL.name },
                            localTriadPending = localTriadQueueState.value.pendingTasks.size,
                            localWikiArticles = localWikiStore.state.value.totalArticles,
                            activeMemoriesCount = activeMemories.size,
                            activeSkills = skillsStore.state.value.installedSkills.filter { it.active },
                            connectorsCount = (connectorsState.value as? UiState.Success)?.data.orEmpty().size,
                            notionConnected = _notionState.value.isConfigured,
                            notionPermissionLabel = _notionState.value.permissionLevel.labelEs,
                            archivedChatsCount = archivedChatIds.value.size,
                            isOnline = isOnline,
                            zoteroConnected = _zoteroState.value.isConfigured,
                            zoteroPermissionLabel = _zoteroState.value.permissionLevel.labelEs,
                            provenanceCardsCount = provenanceStore.cards.value.size,
                            lastModelUsed = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
                                .lastOrNull { it.role == "MODEL" && it.modelUsed.isNotBlank() }?.modelUsed.orEmpty(),
                        )
                        val contextPrefix = listOf(awarenessNote, harnessNote, graphNote).filter { it.isNotBlank() }.joinToString("\n")
                        val augmentedPrompt = if (contextPrefix.isNotBlank()) {
                            "$contextPrefix\n\n$basePrompt"
                        } else {
                            basePrompt
                        }

                        val localWikiExchange = if (wikiEnabled && wikiHasArticles) {
                            localWikiStore.searchLocalArticles(cleanedPrompt, limit = 4)
                        } else emptyList()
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
                            projectPages = cachedProjects,
                            localWikiArticles = localWikiExchange,
                            triadMode = localPreferences.value.triadOrchestrationMode,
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
                        } else if (effectiveMode == ChatCreationMode.PPTX) {
                            val slides = parseMarkdownToSlides(reply.text, cleanedPrompt.take(64))
                            val pptxArtifact = ArtifactGenerator.createPptx(
                                context = appContext,
                                conversationId = convId,
                                deckTitle = cleanedPrompt.take(72),
                                slides = slides,
                            )
                            registerArtifact(pptxArtifact)
                            extraCitations.add("Presentación PPTX generada: ${pptxArtifact.fileName}")
                            showMessage("Presentación PPTX creada (${slides.size} diapositivas)")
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
                        recordHarnessOutcome(cleanedPrompt, aiService.lastSphereSnapshot.value)
                        harnessStore.recordOrganScore(cleanedPrompt, reply.modelUsed, reply.latencyMs, true)
                    }
                }

                lastFailedPrompt = null
                lastFailedAttachments = emptyList()
                lastFailedMode = ChatCreationMode.CHAT
                lastFailedUserSaved = false
                lastFailedConvId = null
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
                val attNote = if (attachments.isNotEmpty()) " (pulsa Reintentar para reenviar con tus adjuntos)" else ""
                _chatUiState.value = _chatUiState.value.copy(
                    isGenerating = false,
                    isGeneratingImage = false,
                    streamingText = "",
                    canRetryLast = true,
                    errorMessage = "La generación tardó demasiado. Verifica tu conexión Wi-Fi o datos móviles e intenta nuevamente$attNote.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                lastFailedPrompt = rawPrompt
                lastFailedAttachments = attachments
                lastFailedMode = effectiveMode
                val rawErr = e.localizedMessage ?: "Error al conectar con el modelo de IA."
                val attNote = if (attachments.isNotEmpty()) "\n(Pulsa Reintentar para conservar tus archivos adjuntos)" else ""
                val friendlyErr = when {
                    rawErr.contains("Gemini:", ignoreCase = true) -> rawErr
                    rawErr.contains("FREE_LIMIT", ignoreCase = true) || rawErr.contains("402") -> {
                        "El motor gratuito de respaldo alcanzó su pausa temporal (1 consulta cada 45 segundos por red). Espera unos segundos o configura una clave gratuita en Secrets."
                    }
                    rawErr.contains("quota", ignoreCase = true) || rawErr.contains("429") -> {
                        if (effectiveMode == ChatCreationMode.IMAGE) {
                            "Los motores de generación de imágenes estuvieron ocupados temporalmente. Espera unos segundos y pulsa Reintentar."
                        } else {
                            "Todos los motores IA de la rotación estuvieron ocupados temporalmente. Espera unos segundos y pulsa Reintentar."
                        }
                    }
                    else -> rawErr
                } + attNote
                _chatUiState.value = _chatUiState.value.copy(
                    isGenerating = false,
                    isGeneratingImage = false,
                    streamingText = "",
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
        val skipSaveUser = lastFailedUserSaved &&
            lastFailedConvId != null &&
            _chatUiState.value.activeConversationId == lastFailedConvId
        _chatUiState.value = _chatUiState.value.copy(
            attachments = savedAttachments,
            creationMode = savedMode,
            errorMessage = null,
            canRetryLast = false,
        )
        sendChatMessageInternal(prompt, language, skipSaveUserMessage = skipSaveUser)
    }

    fun dismissError() {
        _chatUiState.value = _chatUiState.value.copy(errorMessage = null, canRetryLast = false)
    }

    private fun detectCreationMode(raw: String, currentMode: ChatCreationMode): Pair<ChatCreationMode, String> {
        val lower = raw.lowercase()
        val isAnalysisOnly = Regex("\\b(analiza|analízame|analizame|describe|descríbeme|lee|extrae|qué dice|que dice)\\b").containsMatchIn(lower)
        val wantsImage = !isAnalysisOnly && Regex(
            "\\b(crea|créame|creame|genera|generame|genérame|dibuja|dibújame|dibujame|pinta|píntame|pintame|ilustra|diseña|disena|hazme|draw|paint|create|generate)\\b.{0,36}\\b(imagen|imágenes|imagenes|foto|fotografía|fotografia|ilustración|ilustracion|cuadro|pintura|retrato|dibujo|logo|boceto|portada|paisaje|image|picture|artwork|illustration)\\b"
        ).containsMatchIn(lower)

        return when {
            lower.startsWith("/deep ") || lower.startsWith("/deepresearch ") || lower.startsWith("/investigar ") ->
                ChatCreationMode.DEEP_RESEARCH to raw.substringAfter(" ").trim()
            lower.startsWith("/imagen ") || lower.startsWith("/image ") ->
                ChatCreationMode.IMAGE to raw.substringAfter(" ").trim()
            lower.startsWith("/pdf ") ->
                ChatCreationMode.PDF to raw.substringAfter(" ").trim()
            lower.startsWith("/pptx ") || lower.startsWith("/slides ") || lower.startsWith("/presentacion ") ->
                ChatCreationMode.PPTX to raw.substringAfter(" ").trim()
            lower.startsWith("/doc ") || lower.startsWith("/documento ") ->
                ChatCreationMode.DOCUMENT to raw.substringAfter(" ").trim()
            lower.startsWith("/zip ") ->
                ChatCreationMode.ZIP to raw.substringAfter(" ").trim()
            currentMode != ChatCreationMode.CHAT -> currentMode to raw
            Regex("\\b(deep\\s*research|investigaci[oó]n\\s+profunda|investiga(?:r)?\\s+a\\s+fondo|b[uú]squeda\\s+profunda|an[aá]lisis\\s+en\\s+tiempo\\s+real|research\\s+in\\s+depth)\\b").containsMatchIn(lower) ->
                ChatCreationMode.DEEP_RESEARCH to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|armame|ármame|build|create|generate)\\b.{0,30}\\b(zip|archivo zip|paquete zip)\\b").containsMatchIn(lower) ->
                ChatCreationMode.ZIP to raw
            wantsImage ->
                ChatCreationMode.IMAGE to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|arma|ármame|exporta|redacta|diseña|disena|create|generate|build)\\b.{0,30}\\b(presentaci[oó]n|diapositivas|powerpoint|pptx|slides)\\b").containsMatchIn(lower) ->
                ChatCreationMode.PPTX to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|exporta|redacta|create|generate)\\b.{0,30}\\b(pdf|informe pdf|documento pdf|informe|reporte)\\b").containsMatchIn(lower) ->
                ChatCreationMode.PDF to raw
            Regex("\\b(crea|créame|creame|genera|generame|genérame|elabora|hazme|redacta|create|generate)\\b.{0,30}\\b(documento|archivo de texto|markdown|archivo md|archivo)\\b").containsMatchIn(lower) ->
                ChatCreationMode.DOCUMENT to raw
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

    fun exportMessageAsDocx(message: ChatMessage) {
        val title = message.content.lines()
            .firstOrNull { it.isNotBlank() }
            ?.trimStart('#', '*', ' ')
            ?.take(64)
            ?: "Documento Enoc"
        exportTextToDocx(title = title, body = message.content, sources = message.citedSources)
    }

    fun exportMessageAsPptx(message: ChatMessage) {
        val convId = _chatUiState.value.activeConversationId ?: "general"
        viewModelScope.launch {
            try {
                val title = message.content.lines()
                    .firstOrNull { it.isNotBlank() }
                    ?.trimStart('#', '*', ' ')
                    ?.take(64)
                    ?: "Presentación Enoc"
                val slides = parseMarkdownToSlides(message.content, title)
                val artifact = ArtifactGenerator.createPptx(
                    context = appContext,
                    conversationId = convId,
                    deckTitle = title,
                    slides = slides,
                )
                registerArtifact(artifact)
                showMessage("Presentación PPTX creada (${slides.size} diapositivas)")
            } catch (e: Exception) {
                showMessage(e.localizedMessage ?: "No se pudo crear el archivo PPTX")
            }
        }
    }

    private fun parseMarkdownToSlides(markdown: String, fallbackTitle: String): List<SlideDeckItem> {
        val lines = markdown.lines()
        val slides = mutableListOf<SlideDeckItem>()
        var currentTitle: String? = null
        val currentBullets = mutableListOf<String>()

        fun flush() {
            val t = currentTitle?.trim().orEmpty()
            if (t.isNotEmpty() || currentBullets.isNotEmpty()) {
                val cleanedBullets = currentBullets
                    .map { it.trim().trimStart('-', '*', '•', ' ').replace("**", "") }
                    .filter { it.isNotBlank() }
                    .take(6)
                slides.add(
                    SlideDeckItem(
                        title = t.ifBlank { "Diapositiva ${slides.size + 1}" }.replace("**", "").take(90),
                        bullets = cleanedBullets.ifEmpty { listOf("Resumen generado por Enoc") },
                        speakerNote = "Enoc · Presentación local",
                    )
                )
            }
            currentTitle = null
            currentBullets.clear()
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("## ") || trimmed.startsWith("### ") || (trimmed.startsWith("# ") && slides.isNotEmpty())) {
                flush()
                currentTitle = trimmed.trimStart('#', ' ')
            } else if (trimmed.startsWith("# ") && currentTitle == null) {
                currentTitle = trimmed.trimStart('#', ' ')
            } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") || Regex("^\\d+\\.\\s+").containsMatchIn(trimmed)) {
                currentBullets.add(trimmed.replaceFirst(Regex("^\\d+\\.\\s+"), ""))
            } else if (currentBullets.size < 6) {
                currentBullets.add(trimmed.take(220))
            }
        }
        flush()

        if (slides.size <= 1) {
            val paragraphs = markdown.split(Regex("\\n\\s*\\n"))
                .map { it.replace(Regex("[#*`]+"), "").trim() }
                .filter { it.isNotBlank() }
            if (paragraphs.size >= 2) {
                return paragraphs.take(10).mapIndexed { idx, para ->
                    val parts = para.lines().filter { it.isNotBlank() }
                    val heading = if (parts.size > 1 && parts[0].length <= 80) parts[0] else "$fallbackTitle (${idx + 1})"
                    val bullets = parts.drop(if (parts.size > 1 && parts[0].length <= 80) 1 else 0)
                        .flatMap { it.split(Regex("(?<=\\.)\\s+")) }
                        .map { it.trim().trimStart('-', '*', '•', ' ') }
                        .filter { it.isNotBlank() }
                        .take(5)
                    SlideDeckItem(
                        title = heading.take(90),
                        bullets = bullets.ifEmpty { listOf(para.take(220)) },
                        speakerNote = "Enoc · Presentación local",
                    )
                }
            }
        }

        return slides.take(14).ifEmpty {
            listOf(
                SlideDeckItem(
                    title = fallbackTitle.take(90),
                    bullets = listOf(markdown.replace(Regex("[#*`]+"), "").take(240).ifBlank { "Generado con Enoc" }),
                    speakerNote = "Enoc · Presentación local",
                )
            )
        }
    }

    fun togglePinConversation(conv: Conversation) {
        viewModelScope.launch {
            repository.togglePinConversation(currentUserId, conv.id, !conv.pinned)
        }
    }

    fun archiveConversation(convId: String) {
        archivedChatsStore.archive(convId)
        if (_chatUiState.value.activeConversationId == convId) {
            startNewChat()
        }
        showMessage("Conversación movida a Chats Archivados")
    }

    fun unarchiveConversation(convId: String) {
        archivedChatsStore.unarchive(convId)
        showMessage("Conversación restaurada al historial")
    }

    fun consumeNavRequest() {
        _navRequest.value = null
    }

    fun requestNavigation(request: EnocNavRequest) {
        _navRequest.value = request
    }

    fun deleteConversation(convId: String) {
        viewModelScope.launch {
            archivedChatsStore.removeDeleted(convId)
            if (_chatUiState.value.activeConversationId == convId) {
                startNewChat()
            }
            repository.deleteConversation(currentUserId, convId)
        }
    }

    private fun emitSentinelActionNotification(proposal: SentinelActionProposal) {
        if (!localPreferences.value.notificationsEnabled) return
        NotificationHelper.showNotification(
            context = appContext,
            channelId = NotificationHelper.CHANNEL_SENTINEL,
            notificationId = proposal.id.hashCode(),
            title = "Sentinel · ${proposal.kind.labelEs}",
            body = "${proposal.title} — Pulsa Aceptar o Denegar en Enoc.".take(200),
        )
    }

    fun acceptPendingSentinelAction(language: AppLanguage) {
        val proposal = _pendingSentinelAction.value ?: return
        _pendingSentinelAction.value = null
        viewModelScope.launch {
            when (proposal.kind) {
                SentinelActionKind.CREATE_PERSISTENT_TASK -> {
                    createPersistentTask(
                        title = proposal.title,
                        instruction = proposal.instruction,
                        taskType = proposal.taskType,
                        recurrence = proposal.recurrence,
                        priority = proposal.priority,
                        requiresApproval = true,
                        delayMinutes = proposal.delayMinutes,
                    )
                    repository.addAuditLog(
                        userId = currentUserId,
                        actionType = "SENTINEL_CHAT",
                        summary = "Aprobada tarea persistente: ${proposal.title}",
                        status = "APPROVED",
                    )
                    showMessage("Tarea persistente aprobada y programada")
                }
                SentinelActionKind.CREATE_LOCAL_TRIAD_TASK -> {
                    addLocalTriadTask(
                        title = proposal.title,
                        instruction = proposal.instruction,
                        useProjects = true,
                        useLibrary = true,
                        useWikipedia = true,
                        useInstructions = true,
                        runImmediatelyInApp = false,
                        language = language,
                    )
                    repository.addAuditLog(
                        userId = currentUserId,
                        actionType = "SENTINEL_CHAT",
                        summary = "Encolada tarea Tríada Local offline: ${proposal.title}",
                        status = "APPROVED",
                    )
                    showMessage("Tarea encolada en la Tríada Local (offline)")
                }
                SentinelActionKind.ADD_API_CONNECTOR -> {
                    val catalog = proposal.catalogEntry
                    if (catalog != null) {
                        addCatalogApiConnector(catalog)
                    } else if (proposal.endpointUrl.startsWith("https://")) {
                        addConnector(
                            name = proposal.title.removePrefix("Conector HTTPS:").trim().ifBlank { "Conector API" },
                            endpointUrl = proposal.endpointUrl,
                            method = proposal.httpMethod,
                            permission = proposal.connectorPermission,
                        )
                    }
                    repository.addAuditLog(
                        userId = currentUserId,
                        actionType = "SENTINEL_CHAT",
                        summary = "Aprobado conector API desde chat: ${proposal.title}",
                        status = "APPROVED",
                    )
                }
                SentinelActionKind.OPEN_NOTION_SETUP -> {
                    repository.addAuditLog(
                        userId = currentUserId,
                        actionType = "SENTINEL_CHAT",
                        summary = "Abierta configuración segura de Notion",
                        status = "APPROVED",
                    )
                    requestNavigation(EnocNavRequest(destination = EnocNavDestination.TASKS, tasksSubTab = 3))
                }
                SentinelActionKind.OPEN_ZOTERO_SETUP -> {
                    repository.addAuditLog(
                        userId = currentUserId,
                        actionType = "SENTINEL_CHAT",
                        summary = "Abierta configuración segura de Zotero",
                        status = "APPROVED",
                    )
                    requestNavigation(EnocNavRequest(destination = EnocNavDestination.TASKS, tasksSubTab = 3))
                }
                SentinelActionKind.CALL_MCP_TOOL -> {
                    val argsObj = runCatching { org.json.JSONObject(proposal.mcpArgsJson.ifBlank { "{}" }) }
                        .getOrDefault(org.json.JSONObject())
                    val callRes = mcpStore.callTool(
                        serverId = proposal.mcpServerId,
                        toolName = proposal.mcpToolName,
                        argumentsJson = argsObj,
                    )
                    callRes.onSuccess { rawOut ->
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = "SENTINEL_MCP",
                            summary = "Ejecutada herramienta MCP: ${proposal.mcpToolName}",
                            status = "APPROVED",
                        )
                        val convId = proposal.conversationId.ifBlank { _chatUiState.value.activeConversationId.orEmpty() }
                        val safeOutput = EnocTechnicalDiagnostics.wrapUntrusted(
                            sourceLabel = "MCP:${proposal.mcpToolName}",
                            content = rawOut.take(3500),
                        )
                        if (convId.isNotBlank()) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "MODEL",
                                content = "Resultado MCP aprobado por Sentinel (**${proposal.mcpToolName}**):\n\n```json\n${safeOutput.take(3200)}\n```",
                                usedWebSearch = false,
                                modelUsed = "MCP:${proposal.mcpToolName}",
                                latencyMs = 0L,
                                citedSources = emptyList(),
                                effortLevel = _chatUiState.value.effortLevel,
                            )
                        }
                        showMessage("Herramienta MCP ejecutada: ${proposal.mcpToolName}")
                    }.onFailure { err ->
                        repository.addAuditLog(
                            userId = currentUserId,
                            actionType = "SENTINEL_MCP",
                            summary = "Error en MCP ${proposal.mcpToolName}: ${err.localizedMessage}",
                            status = "ERROR",
                        )
                        showMessage(err.localizedMessage ?: "Error ejecutando herramienta MCP")
                    }
                }
            }
        }
    }

    fun denyPendingSentinelAction() {
        val proposal = _pendingSentinelAction.value ?: return
        _pendingSentinelAction.value = null
        viewModelScope.launch {
            repository.addAuditLog(
                userId = currentUserId,
                actionType = "SENTINEL_CHAT",
                summary = "Denegada acción desde chat: ${proposal.title}",
                status = "DENIED",
            )
        }
        showMessage("Acción denegada por Sentinel")
    }

    private suspend fun ensureActiveConversationForChat(titleHint: String): String? {
        val current = _chatUiState.value.activeConversationId
        if (!current.isNullOrBlank()) return current
        val effort = _chatUiState.value.effortLevel
        val cleanTitle = titleHint.replace("\n", " ").trim().take(64).ifBlank { "Enoc Chat" }
        val created = repository.createConversation(currentUserId, cleanTitle, effort)
        val newId = created.getOrNull() ?: return null
        _chatUiState.value = _chatUiState.value.copy(activeConversationId = newId)
        return newId
    }

    private fun handleAutoChatAction(
        action: ChatAutoAction,
        rawPrompt: String,
        isOnline: Boolean,
        language: AppLanguage,
    ) {
        viewModelScope.launch {
            _chatUiState.value = _chatUiState.value.copy(
                isGenerating = true,
                isGeneratingImage = false,
                streamingText = "",
                errorMessage = null,
                canRetryLast = false,
            )
            val effort = _chatUiState.value.effortLevel
            try {
                val convId = ensureActiveConversationForChat(rawPrompt)
                if (convId != null) {
                    repository.addMessage(
                        userId = currentUserId,
                        convId = convId,
                        role = "USER",
                        content = rawPrompt,
                        usedWebSearch = false,
                        modelUsed = "",
                        latencyMs = 0L,
                        citedSources = emptyList(),
                        commandUsed = null,
                        updatedTitle = null,
                        effortLevel = effort,
                    )
                }

                when (action) {
                    is ChatAutoAction.OpenSection -> {
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = action.replyEs,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Navegación",
                                latencyMs = 20L,
                                citedSources = emptyList(),
                                commandUsed = null,
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                        _navRequest.value = action.request
                    }
                    is ChatAutoAction.RequestSentinelApproval -> {
                        val proposal = action.proposal.copy(conversationId = convId.orEmpty())
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = action.chatNoteEs,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Sentinel",
                                latencyMs = 30L,
                                citedSources = emptyList(),
                                commandUsed = null,
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                        _pendingSentinelAction.value = proposal
                        emitSentinelActionNotification(proposal)
                    }
                    is ChatAutoAction.CapabilityReport -> {
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = action.reportMarkdown,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Informe de capacidades",
                                latencyMs = 25L,
                                citedSources = emptyList(),
                                commandUsed = null,
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                    }
                    ChatAutoAction.DirectIdentityReply -> {
                        val projectCount = (projectPagesState.value as? UiState.Success)?.data?.size ?: 0
                        val enabledLibraryCount = (libraryState.value as? UiState.Success)?.data?.count { it.enabledForAi } ?: 0
                        val pendingTasksCount = (tasksState.value as? UiState.Success)?.data?.count {
                            it.status != TaskStatus.COMPLETED.name
                        } ?: 0
                        val activeMemoriesCount = (memoriesState.value as? UiState.Success)?.data?.count { it.active } ?: 0
                        val connectorsCount = (connectorsState.value as? UiState.Success)?.data?.size ?: 0
                        val lastRealModel = (activeMessagesState.value as? UiState.Success)?.data
                            ?.lastOrNull {
                                (it.role == "MODEL" || it.role == "ASSISTANT") &&
                                    it.modelUsed.isNotBlank() &&
                                    !it.modelUsed.startsWith("Enoc ·")
                            }
                            ?.modelUsed.orEmpty()
                        val reply = EnocTechnicalDiagnostics.buildVerifiedIdentityChatReply(
                            language = language,
                            projectCount = projectCount,
                            enabledLibraryCount = enabledLibraryCount,
                            localWikiArticles = localWikiStore.state.value.totalArticles,
                            pendingTasksCount = pendingTasksCount,
                            localTriadPending = localTriadQueueState.value.pendingTasks.size,
                            activeMemoriesCount = activeMemoriesCount,
                            activeSkillsCount = skillsStore.state.value.installedSkills.count { it.active },
                            connectorsCount = connectorsCount,
                            notionConnected = _notionState.value.isConfigured,
                            notionPermissionLabel = _notionState.value.permissionLevel.labelEs,
                            zoteroConnected = _zoteroState.value.isConfigured,
                            zoteroPermissionLabel = _zoteroState.value.permissionLevel.labelEs,
                            isOnline = isOnline,
                            lastModelUsed = lastRealModel,
                        )
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = reply,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Identidad verificada",
                                latencyMs = 15L,
                                citedSources = emptyList(),
                                commandUsed = null,
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                    }
                    is ChatAutoAction.GenerateVideoInChat -> {
                        _chatUiState.value = _chatUiState.value.copy(
                            streamingText = "Planificando guion y escenas para el video…",
                        )
                        val startMs = System.currentTimeMillis()
                        val project = StickmanScriptPlanner.planProject(
                            rawInput = action.topic,
                            style = StickmanStyle.EXPLAINER_VOX,
                            aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
                            targetDurationSec = action.durationSec,
                            includeVoiceover = true,
                            includeSfx = true,
                            isOnline = isOnline,
                            aiService = aiService,
                        )
                        _chatUiState.value = _chatUiState.value.copy(
                            streamingText = "Renderizando video MP4 y versión HTML5…",
                        )
                        val mp4Res = StickmanVideoExporter.exportToMp4(
                            context = appContext,
                            project = project,
                            previewOnly20s = true,
                            onProgress = { pct, label ->
                                _chatUiState.value = _chatUiState.value.copy(
                                    streamingText = "$label (${(pct * 100).toInt()}%)",
                                )
                            },
                        )
                        val htmlRes = ExplainerHtmlExporter.exportToHtmlFile(appContext, project)
                        val targetConv = convId ?: "stickman_studio"
                        val createdLabels = mutableListOf<String>()
                        mp4Res.getOrNull()?.let { mp4File ->
                            val art = ArtifactGenerator.registerExistingFile(
                                context = appContext,
                                title = "Video: ${project.title}",
                                file = mp4File,
                                mimeType = "video/mp4",
                                kind = ArtifactKind.VIDEO,
                                conversationId = targetConv,
                            )
                            registerArtifact(art)
                            createdLabels.add("MP4 (${mp4File.name})")
                        }
                        htmlRes.getOrNull()?.let { htmlFile ->
                            val art = ArtifactGenerator.registerExistingFile(
                                context = appContext,
                                title = "HTML5: ${project.title}",
                                file = htmlFile,
                                mimeType = "text/html",
                                kind = ArtifactKind.DOCUMENT,
                                conversationId = targetConv,
                            )
                            registerArtifact(art)
                            createdLabels.add("HTML5 animado (${htmlFile.name})")
                        }
                        val replyText = if (createdLabels.isNotEmpty()) {
                            "Generé el video **«${project.title}»** (${project.scenes.size} escenas) directamente aquí en el chat:\n" +
                                createdLabels.joinToString("\n") { "- **$it**" } +
                                "\n\nPuedes abrirlo, guardarlo o compartirlo en las tarjetas de abajo, o editarlo a fondo en **Menú ≡ → Tareas → Estudio**."
                        } else {
                            "No se pudo renderizar el video en este intento (${mp4Res.exceptionOrNull()?.localizedMessage ?: "error desconocido"}). Puedes abrir **Menú ≡ → Tareas → Estudio** para reintentarlo."
                        }
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = replyText,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Estudio Video",
                                latencyMs = System.currentTimeMillis() - startMs,
                                citedSources = emptyList(),
                                commandUsed = "/video",
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                    }
                    is ChatAutoAction.GenerateVoiceInChat -> {
                        _chatUiState.value = _chatUiState.value.copy(
                            streamingText = "Grabando narración de voz (.m4a)…",
                        )
                        val startMs = System.currentTimeMillis()
                        val voice = EnocVoiceCatalog.findById("Charon")
                        val res = EnocVoiceCatalog.exportStandaloneVoiceM4a(
                            context = appContext,
                            title = action.title,
                            script = action.script,
                            voice = voice,
                            maxDurationSec = 120,
                            onProgress = { pct, label ->
                                _chatUiState.value = _chatUiState.value.copy(
                                    streamingText = "$label (${(pct * 100).toInt()}%)",
                                )
                            },
                        )
                        val replyText = res.fold(
                            onSuccess = { (file, engine) ->
                                val art = ArtifactGenerator.registerExistingFile(
                                    context = appContext,
                                    title = "Audio: ${action.title}",
                                    file = file,
                                    mimeType = "audio/mp4",
                                    kind = ArtifactKind.AUDIO,
                                    conversationId = convId ?: "stickman_studio",
                                )
                                registerArtifact(art)
                                "Listo, generé la narración **«${action.title}»** (${voice.displayName} · $engine) en formato `.m4a`. Toca la tarjeta de audio aquí abajo para reproducirla, guardarla o compartirla."
                            },
                            onFailure = { err ->
                                "No se pudo generar el audio de voz: ${err.localizedMessage ?: "intenta en Menú ≡ → Tareas → Estudio → Voces"}."
                            },
                        )
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = replyText,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Estudio Voz",
                                latencyMs = System.currentTimeMillis() - startMs,
                                citedSources = emptyList(),
                                commandUsed = "/voz",
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                    }
                    is ChatAutoAction.GenerateMusicInChat -> {
                        _chatUiState.value = _chatUiState.value.copy(
                            streamingText = "Componiendo pista musical (.m4a)…",
                        )
                        val startMs = System.currentTimeMillis()
                        val plan = EnocMusicGenerator.planMusicFromPrompt(
                            prompt = action.prompt,
                            durationSec = action.durationSec,
                            isOnline = isOnline,
                            aiService = aiService,
                        )
                        val res = EnocMusicGenerator.generateMusicM4a(
                            context = appContext,
                            plan = plan,
                            durationSec = action.durationSec,
                            onProgress = { pct, label ->
                                _chatUiState.value = _chatUiState.value.copy(
                                    streamingText = "$label (${(pct * 100).toInt()}%)",
                                )
                            },
                        )
                        val replyText = res.fold(
                            onSuccess = { file ->
                                val art = ArtifactGenerator.registerExistingFile(
                                    context = appContext,
                                    title = "Música: ${plan.title}",
                                    file = file,
                                    mimeType = "audio/mp4",
                                    kind = ArtifactKind.AUDIO,
                                    conversationId = convId ?: "stickman_studio",
                                )
                                registerArtifact(art)
                                "Listo, compuse **«${plan.title}»** (${plan.bpm} BPM · ${plan.mood} · ${action.durationSec} s) en `.m4a`. Toca la tarjeta aquí abajo para escucharla, guardarla o compartirla."
                            },
                            onFailure = { err ->
                                "No se pudo componer la pista musical: ${err.localizedMessage ?: "intenta en Menú ≡ → Tareas → Estudio → Música"}."
                            },
                        )
                        if (convId != null) {
                            repository.addMessage(
                                userId = currentUserId,
                                convId = convId,
                                role = "ASSISTANT",
                                content = replyText,
                                usedWebSearch = false,
                                modelUsed = "Enoc · Estudio Música",
                                latencyMs = System.currentTimeMillis() - startMs,
                                citedSources = emptyList(),
                                commandUsed = "/musica",
                                updatedTitle = null,
                                effortLevel = effort,
                            )
                        }
                    }
                    ChatAutoAction.None -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto chat action failed", e)
                _chatUiState.value = _chatUiState.value.copy(
                    errorMessage = e.localizedMessage ?: "No se pudo completar la acción desde el chat.",
                )
            } finally {
                _chatUiState.value = _chatUiState.value.copy(
                    isGenerating = false,
                    isGeneratingImage = false,
                    streamingText = "",
                )
            }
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

    // ---- Wikipedia Local (Offline Auto-Switch + On-Demand Downloader) ----

    fun setLocalWikipediaEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.setLocalWikipediaEnabled(enabled)
            val statusMsg = if (enabled) {
                "Wikipedia Local activada (se usará automáticamente sin conexión y se pausará al volver online)"
            } else {
                "Búsqueda de Enoc en Wikipedia Local desactivada"
            }
            showMessage(statusMsg)
        }
    }

    fun setTriadOrchestrationMode(mode: TriadOrchestrationMode) {
        viewModelScope.launch {
            prefsManager.setTriadOrchestrationMode(mode)
            showMessage("Orquestación triádica: ${mode.labelEs}")
        }
    }

    // ---- Enoc v30.0: Privacy Shield, Custom Self-Hosted LLM, SearXNG, LightRAG, MCP, Offline Models, Evaluator & OOXML ----

    fun setPiiShieldEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.setPiiShieldEnabled(enabled)
            showMessage(if (enabled) "Escudo de Privacidad PII activado" else "Escudo PII desactivado")
        }
    }

    fun saveCustomLlmConfig(url: String, model: String, apiKey: String) {
        viewModelScope.launch {
            prefsManager.setCustomLlmConfig(url, model, apiKey)
            aiService.configureCustomLlmServer(url, model, apiKey)
            showMessage(
                if (url.isBlank() || model.isBlank()) "Servidor propio desactivado"
                else "Servidor propio configurado: ${model.trim()}"
            )
        }
    }

    fun saveCustomSearxngUrl(url: String) {
        viewModelScope.launch {
            prefsManager.setCustomSearxngUrl(url)
            aiService.configureCustomSearxngUrl(url)
            showMessage(
                if (url.isBlank()) "Usando cascada pública SearXNG"
                else "Instancia SearXNG privada guardada"
            )
        }
    }

    fun refreshLightRagGraph(silent: Boolean = false) {
        viewModelScope.launch {
            val projects = (projectPagesState.value as? UiState.Success)?.data.orEmpty()
            val libraryDocs = (libraryState.value as? UiState.Success)?.data.orEmpty()
            val wiki = if (localPreferences.value.localWikipediaEnabled) {
                localWikiStore.searchLocalArticles("historia ciencia tecnologia ia", limit = 40)
            } else emptyList()
            val snap = LightRagGraphEngine.buildGraph(projects, libraryDocs, wiki)
            _lightRagSnapshot.value = snap
            if (!silent) {
                showMessage("Grafo LightRAG actualizado: ${snap.topNodes.size} conceptos, ${snap.crossSourceBridges} puentes")
            }
        }
    }

    fun addMcpServer(name: String, endpointUrl: String, bearerToken: String) {
        val res = mcpStore.addServer(name, endpointUrl, bearerToken)
        res.onSuccess { showMessage("Servidor MCP añadido: ${it.name}") }
            .onFailure { showMessage(it.localizedMessage ?: "URL MCP inválida") }
    }

    fun discoverMcpTools(serverId: String) {
        viewModelScope.launch {
            val res = mcpStore.discoverTools(serverId)
            res.onSuccess { showMessage("MCP: ${it.size} herramienta(s) descubiertas") }
                .onFailure { showMessage(it.localizedMessage ?: "Error conectando al servidor MCP") }
        }
    }

    fun deleteMcpServer(serverId: String) {
        mcpStore.deleteServer(serverId)
        showMessage("Servidor MCP eliminado")
    }

    fun searchMcpRegistry(query: String, remoteOnly: Boolean = mcpState.value.registryRemoteOnly) {
        viewModelScope.launch {
            val res = mcpStore.searchOfficialRegistry(query = query, remoteOnly = remoteOnly)
            res.onSuccess { list ->
                showMessage("Registro oficial MCP: ${list.size} servidor(es)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo consultar el Registro MCP")
            }
        }
    }

    fun setMcpRegistryRemoteOnly(remoteOnly: Boolean) {
        mcpStore.setRegistryRemoteOnly(remoteOnly)
        if (mcpState.value.hasSearchedRegistry) {
            searchMcpRegistry(mcpState.value.registryQuery, remoteOnly)
        }
    }

    fun quickAddMcpFromRegistry(item: McpRegistryItem) {
        val res = mcpStore.quickAddFromRegistry(item)
        res.onSuccess { srv ->
            showMessage("MCP añadido: ${srv.name}. Descubriendo herramientas…")
            viewModelScope.launch {
                val disc = mcpStore.discoverTools(srv.id)
                disc.onSuccess { tools ->
                    showMessage("${srv.name} listo (${tools.size} herramientas)")
                }.onFailure { err ->
                    showMessage("${srv.name} añadido (aviso: ${err.localizedMessage?.take(60) ?: "requiere auth o prueba"})")
                }
            }
        }.onFailure { err ->
            showMessage(err.localizedMessage ?: "No se pudo añadir el servidor MCP")
        }
    }

    fun requestMcpToolApproval(
        serverId: String,
        serverName: String,
        toolName: String,
        argsJson: String,
    ) {
        val cleanArgs = argsJson.trim().ifBlank { "{}" }
        val proposal = SentinelActionProposal(
            kind = SentinelActionKind.CALL_MCP_TOOL,
            title = "$serverName → $toolName",
            summary = "Enoc solicita permiso Sentinel para ejecutar esta herramienta MCP externa con los parámetros indicados.",
            detailLines = listOf(
                "Servidor" to serverName.take(40),
                "Herramienta" to toolName.take(40),
                "Args" to cleanArgs.take(48),
            ),
            mcpServerId = serverId,
            mcpToolName = toolName,
            mcpArgsJson = cleanArgs,
            conversationId = _chatUiState.value.activeConversationId.orEmpty(),
        )
        _pendingSentinelAction.value = proposal
    }

    fun refreshOfflineModels() {
        offlineModelManager.refreshSnapshot()
    }

    fun downloadOfflineModel(spec: OfflineModelSpec) {
        viewModelScope.launch {
            val res = offlineModelManager.downloadModel(spec)
            res.onSuccess { showMessage("Modelo descargado fuera del APK: ${spec.name}") }
                .onFailure { showMessage(it.localizedMessage ?: "No se pudo descargar ${spec.name}") }
        }
    }

    fun deleteOfflineModel(spec: OfflineModelSpec) {
        offlineModelManager.deleteModel(spec)
        showMessage("Modelo eliminado del almacenamiento")
    }

    fun evaluateChatAnswer(question: String, answer: String, referenceContext: String, expectJson: Boolean) {
        _lastComparisonOutcome.value = null
        val report = EnocEvaluatorEngine.evaluateResponse(question, answer, referenceContext, expectJson)
        _lastEvalReport.value = report
        showMessage("Evaluación: ${report.overallScore}/100 · ${report.verdictEs}")
    }

    fun compareChatAnswers(question: String, answerA: String, answerB: String, referenceContext: String) {
        _lastEvalReport.value = null
        val outcome = EnocEvaluatorEngine.compareSideBySide(question, answerA, answerB, referenceContext)
        _lastComparisonOutcome.value = outcome
        showMessage("Ganador: ${outcome.winnerLabel}")
    }

    fun validateJsonSnippet(raw: String): String {
        val objRes = StructuredJsonValidator.parseAndValidateObject(raw)
        return if (objRes.isValid) {
            val note = if (objRes.repaired) " (auto-reparado)" else ""
            "JSON válido$note · ${objRes.rawCleaned.take(180)}"
        } else {
            objRes.errors.joinToString("; ").ifBlank { "JSON inválido" }
        }
    }

    fun exportTextToDocx(title: String, body: String, sources: List<String> = emptyList()) {
        viewModelScope.launch {
            runCatching {
                val artifact = ArtifactGenerator.createDocx(
                    context = appContext,
                    conversationId = _chatUiState.value.activeConversationId ?: "enoc_docx",
                    title = title,
                    bodyText = body,
                    sources = sources,
                )
                registerArtifact(artifact)
                artifact
            }.onSuccess {
                showMessage("DOCX editable creado: ${it.fileName}")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo crear el archivo DOCX")
            }
        }
    }

    fun exportStoryboardToPptx(project: StickmanProject) {
        if (project.scenes.isEmpty()) {
            showMessage("Genera al menos 1 escena antes de exportar PPTX")
            return
        }
        viewModelScope.launch {
            runCatching {
                val slides = project.scenes.map { sc ->
                    val bullets = buildList {
                        if (sc.narration.isNotBlank()) add(sc.narration.take(240))
                        if (sc.caption.isNotBlank()) add("Subtítulo: ${sc.caption.take(120)}")
                        add("Escena ${sc.index + 1} · ${sc.durationSec.toInt().coerceAtLeast(1)}s · Cámara: ${sc.cameraMove.labelEs}")
                        if (sc.reviewNote.isNotBlank()) add("Nota de revisión: ${sc.reviewNote.take(120)}")
                    }
                    SlideDeckItem(
                        title = sc.headline.ifBlank { "Escena ${sc.index + 1}" },
                        bullets = bullets,
                        speakerNote = "Enoc Studio · ${project.style.labelEs}",
                    )
                }
                val artifact = ArtifactGenerator.createPptx(
                    context = appContext,
                    conversationId = "stickman_studio",
                    deckTitle = project.title.ifBlank { "Presentación Enoc" },
                    slides = slides,
                )
                registerArtifact(artifact)
                artifact
            }.onSuccess {
                showMessage("Presentación PPTX creada: ${it.fileName}")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo exportar PPTX")
            }
        }
    }

    fun downloadWikipediaPack(packId: String, language: AppLanguage) {
        if (localWikiStore.state.value.isDownloading) return
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Necesitas Wi-Fi o datos móviles para descargar paquetes de Wikipedia.")
            return
        }
        viewModelScope.launch {
            val res = localWikiStore.downloadCuratedPack(packId, language)
            res.onSuccess { count -> showMessage("Wikipedia Local: $count artículos guardados") }
                .onFailure { err -> showMessage(err.localizedMessage ?: "No se pudo descargar el paquete") }
        }
    }

    fun downloadAllWikipediaPacks(language: AppLanguage) {
        if (localWikiStore.state.value.isDownloading) return
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Necesitas Wi-Fi o datos móviles para descargar Wikipedia Local.")
            return
        }
        viewModelScope.launch {
            val res = localWikiStore.downloadAllCuratedPacks(language)
            res.onSuccess { count -> showMessage("Enciclopedia descargada ($count artículos disponibles sin conexión)") }
                .onFailure { err -> showMessage(err.localizedMessage ?: "Error al descargar Wikipedia") }
        }
    }

    fun updateAllWikipediaPacks(language: AppLanguage) {
        if (localWikiStore.state.value.isDownloading) return
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Necesitas conexión a internet para actualizar los artículos de Wikipedia.")
            return
        }
        viewModelScope.launch {
            val res = localWikiStore.updateAllDownloadedPacks(language)
            res.onSuccess { count -> showMessage("Wikipedia Local actualizada ($count artículos frescos)") }
                .onFailure { err -> showMessage(err.localizedMessage ?: "Error al actualizar Wikipedia") }
        }
    }

    fun downloadCustomWikipediaTopic(topic: String, language: AppLanguage) {
        if (localWikiStore.state.value.isDownloading) return
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Necesitas Wi-Fi o datos móviles para descargar el tema de Wikipedia.")
            return
        }
        viewModelScope.launch {
            val res = localWikiStore.downloadCustomTopic(topic, language)
            res.onSuccess { count -> showMessage("Tema \"$topic\" guardado ($count artículos offline)") }
                .onFailure { err -> showMessage(err.localizedMessage ?: "No se pudo descargar el tema") }
        }
    }

    fun deleteWikipediaPack(packId: String) {
        viewModelScope.launch {
            localWikiStore.deletePack(packId)
            showMessage("Paquete eliminado de Wikipedia Local")
        }
    }

    fun clearAllWikipedia() {
        viewModelScope.launch {
            localWikiStore.clearAll()
            showMessage("Base local de Wikipedia vaciada")
        }
    }

    suspend fun searchLocalWikipediaArticles(query: String, limit: Int = 8): List<LocalWikiArticle> =
        localWikiStore.searchLocalArticles(query, limit)

    // ---- Independent Expandable Biblioteca Viva ----

    fun dismissLibraryUploadError() {
        _libraryUploadState.value = _libraryUploadState.value.copy(errorMessage = null)
    }

    fun uploadLibraryFile(uri: Uri) {
        if (_libraryUploadState.value.isUploading) {
            showMessage("Ya se está subiendo otro documento. Espera un momento.")
            return
        }
        viewModelScope.launch {
            val (rawName, rawSize) = DocumentExtractor.readFileInfo(appContext, uri)
            val sizeLabel = if (rawSize > 0L) DocumentExtractor.formatBytes(rawSize) else ""
            _libraryUploadState.value = LibraryUploadState(
                isUploading = true,
                fileName = rawName,
                sizeLabel = sizeLabel,
                stage = if (sizeLabel.isNotBlank()) "Leyendo y extrayendo texto ($sizeLabel)…" else "Leyendo y extrayendo texto…",
                errorMessage = null,
            )

            val extractedResult = withTimeoutOrNull(45_000L) {
                DocumentExtractor.extractFromUri(appContext, uri)
            }

            if (extractedResult == null) {
                val msg = "Tiempo agotado al leer \"$rawName\". Si es un archivo muy pesado o en la nube, descárgalo al dispositivo o divídelo."
                _libraryUploadState.value = LibraryUploadState(isUploading = false, errorMessage = msg)
                showMessage(msg)
                return@launch
            }

            val doc = extractedResult.getOrElse { err ->
                val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "No se pudo leer \"$rawName\"."
                _libraryUploadState.value = LibraryUploadState(isUploading = false, errorMessage = msg)
                showMessage(msg)
                return@launch
            }

            val finalSizeLabel = if (doc.sizeBytes > 0L) DocumentExtractor.formatBytes(doc.sizeBytes) else sizeLabel
            _libraryUploadState.value = LibraryUploadState(
                isUploading = true,
                fileName = doc.fileName,
                sizeLabel = finalSizeLabel,
                stage = "Guardando en la Biblioteca Viva…",
                errorMessage = null,
            )

            val saveResult = withTimeoutOrNull(18_000L) {
                repository.addLibraryDocument(
                    userId = currentUserId,
                    title = doc.title,
                    fileName = doc.fileName,
                    mimeType = doc.mimeType,
                    category = if (doc.mimeType.contains("pdf", ignoreCase = true) ||
                        doc.fileName.endsWith(".pdf", ignoreCase = true)
                    ) {
                        LibraryCategory.RESEARCH
                    } else {
                        LibraryCategory.DOCUMENT
                    },
                    content = doc.content,
                    wordCount = doc.wordCount.toLong(),
                    readOnly = true,
                )
            }

            when {
                saveResult == null -> {
                    val isOnline = NetworkMonitor.currentStatus(appContext).isOnline
                    val msg = if (!isOnline) {
                        "\"${doc.fileName}\" se guardó localmente; se sincronizará cuando vuelva la conexión."
                    } else {
                        "Tiempo de espera agotado al sincronizar \"${doc.fileName}\". Revisa tu conexión e inténtalo de nuevo."
                    }
                    _libraryUploadState.value = LibraryUploadState(
                        isUploading = false,
                        errorMessage = if (isOnline) msg else null,
                    )
                    showMessage(msg)
                }
                saveResult.isSuccess -> {
                    _libraryUploadState.value = LibraryUploadState(isUploading = false)
                    val okMsg = if (doc.note.isNotBlank()) {
                        "Añadido: ${doc.fileName}. ${doc.note}"
                    } else {
                        "Documento añadido a la Biblioteca Viva: ${doc.fileName}"
                    }
                    showMessage(okMsg)
                }
                else -> {
                    val msg = saveResult.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Error al guardar \"${doc.fileName}\" en la Biblioteca Viva."
                    _libraryUploadState.value = LibraryUploadState(isUploading = false, errorMessage = msg)
                    showMessage(msg)
                }
            }
        }
    }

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
            else {
                val msg = res.exceptionOrNull()?.localizedMessage ?: "Error al subir documento"
                _libraryUploadState.value = _libraryUploadState.value.copy(errorMessage = msg)
                showMessage(msg)
            }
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
                rescheduledTaskIds.add(taskId)
                taskScheduler.scheduleTask(
                    taskId = taskId,
                    title = title,
                    instruction = instruction,
                    recurrence = recurrence.name,
                    requiresApproval = requiresApproval,
                    scheduledAtMillis = scheduledAt,
                    userId = currentUserId,
                    languageCode = userSettings.value.preferredLanguage.ifBlank { "ES" },
                )
                showMessage("Tarea programada (Opción A: Teléfono · Opción B: Nube)")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo crear la tarea")
            }
        }
    }

    fun syncPendingTaskSchedules(tasks: List<PersistentTask>, language: AppLanguage) {
        val nowMs = System.currentTimeMillis()
        tasks.forEach { task ->
            if (task.id.isBlank() || task.id in rescheduledTaskIds) return@forEach
            val isCompletedOneTime = task.taskType == TaskType.ONE_TIME.name &&
                task.status == TaskStatus.COMPLETED.name
            if (isCompletedOneTime || task.status == TaskStatus.PAUSED.name) return@forEach
            if (task.requiresApproval || task.status == TaskStatus.AWAITING_APPROVAL.name) return@forEach
            rescheduledTaskIds.add(task.id)
            val targetMs = if (task.scheduledAtMillis > nowMs) task.scheduledAtMillis else nowMs + 60_000L
            taskScheduler.scheduleTask(
                taskId = task.id,
                title = task.title,
                instruction = task.instruction,
                recurrence = task.recurrence,
                requiresApproval = false,
                scheduledAtMillis = targetMs,
                userId = currentUserId,
                languageCode = language.code,
            )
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
                val formattedResult = TaskExecutionHeader.formatResult(
                    executorLabel = TaskExecutionHeader.EXECUTOR_APP,
                    modelUsed = reply.modelUsed,
                    body = reply.text,
                )
                repository.updateTaskExecution(
                    userId = currentUserId,
                    taskId = task.id,
                    status = finalStatus,
                    progressPercent = 100L,
                    lastResult = formattedResult,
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

    // ---- OSSU Computer Science Progress Tracker ----

    fun toggleOssuCourseCompleted(courseId: String) {
        ossuStore.toggleCompleted(courseId)
    }

    fun resetOssuProgress() {
        ossuStore.resetProgress()
        showMessage("Progreso OSSU reiniciado")
    }

    // ---- Agentic AI APIs & MCP Catalog (cporter202/agentic-ai-apis) ----

    fun syncAgenticApiCatalog() {
        if (!NetworkMonitor.currentStatus(appContext).isOnline) {
            showMessage("Sin conexión para sincronizar el catálogo. Mostrando APIs curadas offline.")
            return
        }
        viewModelScope.launch {
            apiCatalogStore.syncFromGitHub()
                .onSuccess { count -> showMessage("Catálogo sincronizado: $count APIs y servidores MCP") }
                .onFailure { err -> showMessage(err.localizedMessage ?: "Error al sincronizar catálogo") }
        }
    }

    fun addCatalogApiConnector(entry: AgenticApiEntry) {
        viewModelScope.launch {
            val res = repository.addConnector(
                userId = currentUserId,
                name = entry.name,
                endpointUrl = entry.endpointUrl,
                method = entry.method,
                permissionMode = entry.recommendedPermission,
            )
            if (res.isSuccess) {
                val permText = if (entry.recommendedPermission == ConnectorPermission.READ_ONLY) "Solo lectura" else "Aprobación Sentinel"
                showMessage("${entry.name} añadido ($permText)")
            } else {
                showMessage(res.exceptionOrNull()?.localizedMessage ?: "No se pudo añadir el conector")
            }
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

    // ---- Personal Projects Workspace (Notion-inspired, Enoc-managed with Aceptar/Denegar Permission Gate) ----

    private fun isExplicitProjectWorkspaceCommand(prompt: String): Boolean {
        val lower = prompt.lowercase()
        val mentionsSpace = listOf(
            "en proyectos", "en mi proyecto", "en el proyecto", "sección proyectos", "seccion proyectos",
            "la página", "la pagina", "esta página", "esta pagina", "esa página", "esa pagina",
            "una página", "una pagina", "subpágina", "subpagina", "de proyectos", "página llamada", "pagina llamada"
        ).any { it in lower }
        val mentionsAction = Regex("\\b(crea|creame|créame|edita|modifica|elimina|eliminar|borra|borrar|quita|quitar|duplica|duplicar|copia|transcribe|transcribir|agrega|añade|adjunta|cambia|genera)\\b")
            .containsMatchIn(lower)
        return mentionsSpace && mentionsAction
    }

    fun openProjectPage(pageId: String?) {
        _activeProjectPageId.value = pageId
    }

    fun navigateUpInProjects() {
        val currentId = _activeProjectPageId.value ?: return
        val allPages = (projectPagesState.value as? UiState.Success)?.data.orEmpty()
        val current = allPages.firstOrNull { it.id == currentId }
        val parentId = current?.parentId?.takeIf { it.isNotBlank() && allPages.any { p -> p.id == it } }
        _activeProjectPageId.value = parentId
    }

    fun createProjectPageDirect(
        parentId: String = "",
        title: String,
        iconType: ProjectIconType = ProjectIconType.FOLDER,
        coverTheme: ProjectCoverTheme = ProjectCoverTheme.OBSIDIAN_GOLD,
        content: String = "",
        tags: List<String> = emptyList(),
    ) {
        viewModelScope.launch {
            val res = repository.createProjectPage(
                userId = currentUserId,
                parentId = parentId,
                title = title,
                iconType = iconType,
                coverTheme = coverTheme,
                content = content,
                tags = tags,
            )
            res.onSuccess { newId ->
                _activeProjectPageId.value = newId
                showMessage(if (parentId.isBlank()) "Página creada en Proyectos" else "Subpágina creada")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo crear la página")
            }
        }
    }

    fun updateProjectPageDirect(
        pageId: String,
        title: String? = null,
        iconType: ProjectIconType? = null,
        coverTheme: ProjectCoverTheme? = null,
        coverImagePath: String? = null,
        status: ProjectPageStatus? = null,
        progressPercent: Long? = null,
        tags: List<String>? = null,
        content: String? = null,
        pinned: Boolean? = null,
        silent: Boolean = false,
    ) {
        viewModelScope.launch {
            val res = repository.updateProjectPage(
                userId = currentUserId,
                pageId = pageId,
                title = title,
                iconType = iconType,
                coverTheme = coverTheme,
                coverImagePath = coverImagePath,
                status = status,
                progressPercent = progressPercent,
                tags = tags,
                content = content,
                pinned = pinned,
            )
            if (!silent) {
                if (res.isSuccess) showMessage("Cambios guardados en la nube")
                else showMessage(res.exceptionOrNull()?.localizedMessage ?: "No se pudieron guardar los cambios")
            }
        }
    }

    fun setProjectCoverFromUri(page: ProjectPage, uri: Uri) {
        viewModelScope.launch {
            val saved = ProjectMediaStore.saveCoverFromUri(appContext, uri)
            saved.onSuccess { path ->
                repository.updateProjectPage(
                    userId = currentUserId,
                    pageId = page.id,
                    coverTheme = ProjectCoverTheme.CUSTOM_IMAGE,
                    coverImagePath = path,
                )
                showMessage("Portada actualizada")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo cargar la portada")
            }
        }
    }

    fun attachUserFileDirect(page: ProjectPage, uri: Uri) {
        viewModelScope.launch {
            val imported = ProjectMediaStore.importAttachmentFromUri(appContext, uri)
            imported.onSuccess { meta ->
                val updated = listOf(meta) + ProjectMediaStore.parseAttachments(page.attachmentsJson)
                repository.updateProjectPage(
                    userId = currentUserId,
                    pageId = page.id,
                    attachmentsJson = ProjectMediaStore.serializeAttachments(updated),
                )
                showMessage("Adjuntado: ${meta.fileName}")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo adjuntar el archivo")
            }
        }
    }

    fun removeProjectAttachment(page: ProjectPage, attachmentId: String) {
        viewModelScope.launch {
            val all = ProjectMediaStore.parseAttachments(page.attachmentsJson)
            val removed = all.firstOrNull { it.id == attachmentId }
            val remaining = all.filterNot { it.id == attachmentId }
            removed?.let { ProjectMediaStore.deleteLocalFiles("", listOf(it)) }
            repository.updateProjectPage(
                userId = currentUserId,
                pageId = page.id,
                attachmentsJson = ProjectMediaStore.serializeAttachments(remaining),
            )
            showMessage("Archivo retirado de la página")
        }
    }

    fun appendVoiceTranscriptionDirect(page: ProjectPage, spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isBlank()) return
        val stamp = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        val updatedContent = buildString {
            if (page.content.isNotBlank()) {
                append(page.content.trimEnd())
                appendLine()
                appendLine()
            }
            appendLine("> **Transcripción de voz ($stamp):**")
            append(clean)
        }
        updateProjectPageDirect(pageId = page.id, content = updatedContent)
    }

    fun duplicateProjectPageDirect(page: ProjectPage) {
        viewModelScope.launch {
            val copiedAtts = ProjectMediaStore.duplicateAttachments(appContext, ProjectMediaStore.parseAttachments(page.attachmentsJson))
            val copiedCover = ProjectMediaStore.duplicateCover(appContext, page.coverImagePath)
            val res = repository.createProjectPage(
                userId = currentUserId,
                parentId = page.parentId,
                title = "${page.title} (Copia)",
                iconType = ProjectIconType.fromRaw(page.iconName),
                coverTheme = ProjectCoverTheme.fromRaw(page.coverTheme),
                coverImagePath = copiedCover,
                status = ProjectPageStatus.fromRaw(page.status),
                progressPercent = page.progressPercent,
                tags = page.tags,
                content = page.content,
                pinned = false,
                attachmentsJson = ProjectMediaStore.serializeAttachments(copiedAtts),
            )
            res.onSuccess { newId ->
                _activeProjectPageId.value = newId
                showMessage("Página duplicada")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo duplicar la página")
            }
        }
    }

    fun deleteProjectPageDirect(page: ProjectPage) {
        viewModelScope.launch {
            val allPages = (projectPagesState.value as? UiState.Success)?.data.orEmpty()
            val tree = ProjectActionExecutor.collectPageTree(page, allPages)
            tree.forEach { item ->
                ProjectMediaStore.deleteLocalFiles(item.coverImagePath, ProjectMediaStore.parseAttachments(item.attachmentsJson))
                repository.deleteProjectPage(currentUserId, item.id)
            }
            if (_activeProjectPageId.value == page.id) {
                _activeProjectPageId.value = page.parentId.takeIf { it.isNotBlank() && allPages.any { p -> p.id == it } }
            }
            showMessage("Página eliminada")
        }
    }

    /**
     * Step 1 of Enoc-managed Proyectos workflow:
     * Enoc analyzes the user's instruction and prepares a ProjectActionProposal WITHOUT modifying anything.
     * The UI immediately displays the mandatory Sentinel Permission Dialog with "Aceptar" and "Denegar".
     */
    fun requestEnocProjectAction(
        instruction: String,
        currentPage: ProjectPage?,
        language: AppLanguage,
        attachedSourceText: String = "",
        pendingFileUri: String = "",
        pendingCoverUri: String = "",
    ) {
        val clean = instruction.trim()
        if (clean.isBlank() || _isPlanningProjectAction.value || _isExecutingProjectAction.value) return
        val norm = clean.lowercase()
        val isLocalDeterministic = Regex("\\b(elimina|eliminar|borra|borrar|quita|quitar|duplica|duplicar|copia|copiar|clona)\\b")
            .containsMatchIn(norm)
        if (!NetworkMonitor.currentStatus(appContext).isOnline && !isLocalDeterministic) {
            showMessage("Sin conexión Wi-Fi ni datos móviles para planificar la acción con Enoc.")
            return
        }

        viewModelScope.launch {
            _isPlanningProjectAction.value = true
            try {
                val allPages = (projectPagesState.value as? UiState.Success)?.data.orEmpty()
                val settings = userSettings.value
                val activeMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty().filter { it.active }

                val proposal = aiService.planProjectAction(
                    instruction = clean,
                    allPages = allPages,
                    currentPage = currentPage,
                    attachedSourceText = attachedSourceText,
                    language = language,
                    settings = settings,
                    activeMemories = activeMemories,
                ).copy(
                    pendingUserAttachmentUri = pendingFileUri,
                    pendingCoverImageUri = pendingCoverUri,
                )

                val needsTarget = proposal.actionType in listOf(
                    EnocProjectActionType.DELETE_PAGE,
                    EnocProjectActionType.DUPLICATE_PAGE,
                    EnocProjectActionType.EDIT_PAGE,
                    EnocProjectActionType.UPDATE_COVER,
                )
                if (needsTarget && proposal.targetPageId.isBlank()) {
                    showMessage(
                        if (allPages.isEmpty()) "Tu espacio de Proyectos está vacío; no hay páginas disponibles para esa acción."
                        else "Indica el nombre de la página o ábrela primero para que Enoc sepa cuál ${proposal.actionType.labelEs.lowercase()}."
                    )
                    return@launch
                }

                _pendingProjectProposal.value = proposal
                emitSentinelProposalNotification(proposal)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error planning project action", e)
                showMessage("Enoc no pudo planificar la acción: ${e.localizedMessage ?: "Intenta nuevamente"}")
            } finally {
                _isPlanningProjectAction.value = false
            }
        }
    }

    /**
     * Proposes a pre-built action (e.g., transcribing a specific attached file or generating an AI cover)
     * through the exact same mandatory Aceptar / Denegar permission dialog + Sentinel notification.
     */
    fun proposeProjectActionDirectly(proposal: ProjectActionProposal) {
        _pendingProjectProposal.value = proposal
        emitSentinelProposalNotification(proposal)
    }

    private fun emitSentinelProposalNotification(proposal: ProjectActionProposal) {
        if (!localPreferences.value.notificationsEnabled) return
        NotificationHelper.showNotification(
            context = appContext,
            channelId = NotificationHelper.CHANNEL_SENTINEL,
            notificationId = proposal.id.hashCode(),
            title = "Sentinel · Permiso requerido (Aceptar / Denegar)",
            body = "${proposal.summaryTitle} — ${proposal.humanExplanation}".take(200),
        )
    }

    /**
     * User tapped "Aceptar" -> Enoc executes the exact approved action and records it in Sentinel Audit Log.
     */
    fun acceptPendingProjectProposal(language: AppLanguage) {
        val proposal = _pendingProjectProposal.value ?: return
        if (_isExecutingProjectAction.value) return

        viewModelScope.launch {
            _isExecutingProjectAction.value = true
            val startMs = System.currentTimeMillis()
            try {
                val allPages = (projectPagesState.value as? UiState.Success)?.data.orEmpty()
                val settings = userSettings.value
                val activeMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty().filter { it.active }

                val outcome = ProjectActionExecutor.execute(
                    context = appContext,
                    userId = currentUserId,
                    proposal = proposal,
                    allPages = allPages,
                    repository = repository,
                    aiService = aiService,
                    language = language,
                    settings = settings,
                    activeMemories = activeMemories,
                ).getOrThrow()

                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                repository.addAuditLog(
                    userId = currentUserId,
                    actionType = "PROJECT_ACTION",
                    summary = "Aceptado: ${proposal.summaryTitle}",
                    status = "APPROVED",
                    latencyMs = elapsed,
                )
                _pendingProjectProposal.value = null
                if (outcome.clearedDeletedPage || outcome.navigateToPageId != null) {
                    _activeProjectPageId.value = outcome.navigateToPageId
                }
                showMessage(outcome.summaryMessage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Approved project action failed", e)
                repository.addAuditLog(
                    userId = currentUserId,
                    actionType = "PROJECT_ACTION",
                    summary = "Error al ejecutar ${proposal.summaryTitle}: ${e.localizedMessage?.take(120)}",
                    status = "ERROR",
                )
                showMessage(e.localizedMessage ?: "No se pudo completar la acción aprobada")
                _pendingProjectProposal.value = null
            } finally {
                _isExecutingProjectAction.value = false
            }
        }
    }

    /**
     * User tapped "Denegar" -> Cancels cleanly without making ANY change and logs DENIED in Sentinel Audit Log.
     */
    fun denyPendingProjectProposal() {
        val proposal = _pendingProjectProposal.value ?: return
        _pendingProjectProposal.value = null
        viewModelScope.launch {
            repository.addAuditLog(
                userId = currentUserId,
                actionType = "PROJECT_ACTION",
                summary = "Denegado por usuario: ${proposal.summaryTitle}",
                status = "DENIED",
            )
            showMessage("Permiso denegado · Enoc no realizó ningún cambio")
        }
    }

    override fun onCleared() {
        voiceSynthesizer.release()
        super.onCleared()
    }
}

