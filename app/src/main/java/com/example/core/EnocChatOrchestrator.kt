package com.example.core

import com.example.data.AgenticApiEntry
import com.example.data.ConnectorPermission
import com.example.data.EnocSkill
import com.example.data.TaskPriority
import com.example.data.TaskRecurrence
import com.example.data.TaskType
import java.util.UUID

enum class EnocNavDestination(val labelEs: String) {
    CHAT("Chat"),
    PROJECTS("Proyectos"),
    LIBRARY("Biblioteca Viva"),
    TASKS("Tareas"),
    MEMORY("Memoria"),
    PANEL("Panel"),
}

data class EnocNavRequest(
    val id: String = UUID.randomUUID().toString(),
    val destination: EnocNavDestination,
    val tasksSubTab: Int? = null, // 0=Tareas, 1=Hoy, 2=Tríada, 3=APIs/Notion, 4=Auditoría, 5=Drive, 6=Estudio
    val openArchivedChats: Boolean = false,
)

enum class SentinelActionKind(val labelEs: String, val badgeEs: String) {
    CREATE_PERSISTENT_TASK("Programar tarea persistente", "SENTINEL · TAREA"),
    CREATE_LOCAL_TRIAD_TASK("Encolar tarea Tríada Local (offline)", "SENTINEL · OFFLINE"),
    ADD_API_CONNECTOR("Añadir conector API / MCP", "SENTINEL · CONECTOR"),
    OPEN_NOTION_SETUP("Configurar integración con Notion", "SENTINEL · NOTION"),
    OPEN_ZOTERO_SETUP("Configurar integración con Zotero", "SENTINEL · ZOTERO"),
    CALL_MCP_TOOL("Ejecutar herramienta MCP", "SENTINEL · MCP"),
}

enum class ChatIntentKind {
    CONVERSATION,
    IDENTITY_OR_CAPABILITIES,
    EXPLANATORY_QUESTION,
    WEB_SEARCH,
    DEEP_RESEARCH,
    LOCAL_TRIAD_TASK,
    PERSISTENT_TASK,
    CONNECTOR_SETUP,
    MEDIA_GENERATION,
    NAVIGATION,
    UNSUPPORTED,
}

data class SentinelActionProposal(
    val id: String = UUID.randomUUID().toString(),
    val kind: SentinelActionKind,
    val title: String,
    val summary: String,
    val detailLines: List<Pair<String, String>> = emptyList(),
    val instruction: String = "",
    val taskType: TaskType = TaskType.ONE_TIME,
    val recurrence: TaskRecurrence = TaskRecurrence.NONE,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val delayMinutes: Long = 10L,
    val endpointUrl: String = "",
    val httpMethod: String = "GET",
    val connectorPermission: ConnectorPermission = ConnectorPermission.READ_ONLY,
    val catalogEntry: AgenticApiEntry? = null,
    val mcpServerId: String = "",
    val mcpToolName: String = "",
    val mcpArgsJson: String = "{}",
    val conversationId: String = "",
)

sealed interface ChatAutoAction {
    data class OpenSection(val request: EnocNavRequest, val replyEs: String) : ChatAutoAction
    data class RequestSentinelApproval(val proposal: SentinelActionProposal, val chatNoteEs: String) : ChatAutoAction
    data class GenerateVideoInChat(val topic: String, val durationSec: Int) : ChatAutoAction
    data class GenerateVoiceInChat(val title: String, val script: String) : ChatAutoAction
    data class GenerateMusicInChat(val prompt: String, val durationSec: Int) : ChatAutoAction
    data class CapabilityReport(val requestedAction: String, val reportMarkdown: String) : ChatAutoAction
    data object DirectIdentityReply : ChatAutoAction
    data object None : ChatAutoAction
}

/**
 * Autonomous chat orchestrator giving Enoc live awareness of every section and rigorously
 * separating conversational/explanatory questions, web/research requests, direct identity queries,
 * navigation commands, media generation, and explicit task/connector commands requiring Sentinel.
 */
object EnocChatOrchestrator {

    private val INFORMATIONAL_START_REGEX = Regex(
        "^(¿|\\s)*(c[oó]mo|como|qu[eé]|que\\s+(es|son|significa|hace|sirve|puedes|sabes|tienes|tal)|cu[aá]l|cu[aá]les|por\\s+qu[eé]|para\\s+qu[eé]|d[oó]nde|cu[aá]ndo|qui[eé]n|quien|explica|expl[ií]came|explicame|dime|cu[eé]ntame|cuentame|h[aá]blame|hablame|describe|resumen\\s+de|funcionamiento|diferencia\\s+entre|how\\s+does|how\\s+do|how\\s+is|what\\s+is|what\\s+are|who\\s+are|why\\s+does|explain|tell\\s+me|describe)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val EXPLICIT_IMPERATIVE_PREFIX_REGEX = Regex(
        "^(por\\s+favor\\s+)?(programa(?:r)?|programame|progr[aá]mame|crea(?:r)?\\s+una\\s+tarea|crea\\s+tarea|encola(?:r)?|enc[oó]lame|deja(?:r)?\\s+una\\s+tarea|recu[eé]rdame|recordarme|agenda(?:r)?|ag[eé]ndame|añade\\s+un\\s+conector|agrega\\s+un\\s+conector|conecta(?:r)?|vincula(?:r)?|integra(?:r)?|configura(?:r)?|abre|ir\\s+a|ll[eé]vame|genera(?:r)?|gen[eé]rame|crea(?:r)?\\s+un\\s+(v[ií]deo|audio|video)|hazme\\s+un\\s+(v[ií]deo|audio|video|beat|instrumental)|/(video|explainer|audio|voz|musica|deep|pdf|doc|zip|imagen))\\b",
        RegexOption.IGNORE_CASE,
    )

    private val IDENTITY_DIRECT_REGEX = Regex(
        "\\b(qui[eé]n\\s+eres|quien\\s+eres|qu[eé]\\s+eres|que\\s+eres|qu[eé]\\s+modelo\\s+(usas|eres|tienes|ejecutas)|que\\s+modelo\\s+(usas|eres|tienes|ejecutas)|qui[eé]n\\s+te\\s+(hizo|cre[oó]|desarroll[oó]|entren[oó]|construy[oó])|quien\\s+te\\s+(hizo|creo|desarrollo|entreno|construyo)|eres\\s+(nemotron|gemini|gpt|llama|claude|nvidia)|te\\s+hizo\\s+nvidia|hecho\\s+por\\s+nvidia|tu\\s+identidad\\b|who\\s+are\\s+you|who\\s+(made|created|built|trained)\\s+you|what\\s+model\\s+are\\s+you|are\\s+you\\s+(nemotron|nvidia|gemini|gpt)|cu[aá]les\\s+son\\s+tus\\s+(funciones|capacidades|integraciones)|qu[eé]\\s+(funciones|integraciones)\\s+tienes)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun isInformationalQuestion(lower: String): Boolean {
        val trimmed = lower.trim()
        if (trimmed.isBlank()) return false
        // If user explicitly starts with a clear imperative action verb, do NOT treat as pure question
        if (EXPLICIT_IMPERATIVE_PREFIX_REGEX.containsMatchIn(trimmed)) return false
        if (INFORMATIONAL_START_REGEX.containsMatchIn(trimmed)) return true
        // Trailing question mark without explicit command prefix means conversational/explanatory question
        if (trimmed.endsWith("?") && !Regex("\\b(puedes\\s+(crear|programar|encolar|conectar|añadir|agregar))\\b").containsMatchIn(trimmed)) {
            return true
        }
        return false
    }

    fun isDirectIdentityOrCapabilitiesQuery(lower: String): Boolean {
        val trimmed = lower.trim()
        if (trimmed.length > 180) return false
        // Do not intercept if user is asking about someone else or attaching a long prompt
        if (trimmed.startsWith("/")) return false
        return IDENTITY_DIRECT_REGEX.containsMatchIn(trimmed)
    }

    fun classifyIntent(rawPrompt: String, isOnline: Boolean): ChatIntentKind {
        val trimmed = rawPrompt.trim()
        if (trimmed.isBlank()) return ChatIntentKind.CONVERSATION
        val lower = trimmed.lowercase()
        if (detectUnsupportedRequest(lower) != null) return ChatIntentKind.UNSUPPORTED
        if (isDirectIdentityOrCapabilitiesQuery(lower)) return ChatIntentKind.IDENTITY_OR_CAPABILITIES
        if (lower.startsWith("/deep") || Regex("\\b(investiga\\s+a\\s+fondo|investigaci[oó]n\\s+profunda|deep\\s+research|dossier\\s+completo)\\b").containsMatchIn(lower)) {
            return ChatIntentKind.DEEP_RESEARCH
        }
        if (Regex("\\b(busca\\s+en\\s+(la\\s+)?web|buscar\\s+en\\s+internet|últimas\\s+noticias|ultimas\\s+noticias|en\\s+tiempo\\s+real|search\\s+the\\s+web)\\b").containsMatchIn(lower)) {
            return ChatIntentKind.WEB_SEARCH
        }
        if (isInformationalQuestion(lower)) return ChatIntentKind.EXPLANATORY_QUESTION
        if (Regex("^(abre|ir a|ll[eé]vame a|mu[eé]strame|ver)\\s+").containsMatchIn(lower)) return ChatIntentKind.NAVIGATION
        if (Regex("\\b(conecta|conectar|vincula|vincular|integra|integrar|configura|configurar|agrega|agregar|añade|anade)\\b.{0,28}\\b(notion|zotero|conector|api|endpoint|mcp)\\b").containsMatchIn(lower)) {
            return ChatIntentKind.CONNECTOR_SETUP
        }
        if (isExplicitLocalTriadTaskCommand(lower)) return ChatIntentKind.LOCAL_TRIAD_TASK
        if (isExplicitPersistentTaskCommand(lower)) return ChatIntentKind.PERSISTENT_TASK
        if (Regex("^(/(video|explainer|audio|voz|musica)\\b)").containsMatchIn(lower)) return ChatIntentKind.MEDIA_GENERATION
        return if (!isOnline) ChatIntentKind.EXPLANATORY_QUESTION else ChatIntentKind.CONVERSATION
    }

    private fun isExplicitLocalTriadTaskCommand(lower: String): Boolean {
        if (isInformationalQuestion(lower)) return false
        val mentionsTriadOrOffline = Regex("\\b(tr[ií]ada|offline|sin\\s+conexi[oó]n|modo\\s+local|cola\\s+local)\\b").containsMatchIn(lower)
        if (!mentionsTriadOrOffline) return false
        // Requires a genuine imperative verb directing Enoc to schedule/create/queue a task
        val hasActionCommand = Regex("\\b(programa(?:r)?|programame|progr[aá]mame|encola(?:r)?|enc[oó]lame|crea(?:r)?\\s+(una\\s+)?tarea|deja(?:r)?\\s+(una\\s+)?tarea|añade\\s+(una\\s+)?tarea|agrega\\s+(una\\s+)?tarea|guarda\\s+(una\\s+)?tarea)\\b")
            .containsMatchIn(lower)
        return hasActionCommand
    }

    private fun isExplicitPersistentTaskCommand(lower: String): Boolean {
        if (isInformationalQuestion(lower)) return false
        if (Regex("\\b(video|v[ií]deo|audio|m[uú]sica|canci[oó]n|cancion|pdf|zip|imagen|pptx)\\b").containsMatchIn(lower)) return false
        return Regex("\\b(programa(?:r)?|programame|progr[aá]mame|recu[eé]rdame|agenda(?:r)?|ag[eé]ndame|crea(?:r)?\\s+(una\\s+)?tarea|deja(?:r)?\\s+(una\\s+)?tarea|añade\\s+(una\\s+)?tarea|agrega\\s+(una\\s+)?tarea|automatiza(?:r)?)\\b")
            .containsMatchIn(lower)
    }

    fun buildAwarenessContext(
        projectCount: Int,
        enabledLibraryCount: Int,
        pendingTasksCount: Int,
        localTriadPending: Int,
        localWikiArticles: Int,
        activeMemoriesCount: Int,
        activeSkills: List<EnocSkill>,
        connectorsCount: Int,
        notionConnected: Boolean,
        notionPermissionLabel: String,
        archivedChatsCount: Int,
        isOnline: Boolean,
        zoteroConnected: Boolean = false,
        zoteroPermissionLabel: String = "Solo leer",
        provenanceCardsCount: Int = 0,
        lastModelUsed: String = "",
    ): String = buildString {
        appendLine("[CONCIENCIA INTERNA DE ENOC — Estado real de tus secciones]")
        appendLine("- Conexión: ${if (isOnline) "Online (Multi-IA + web)" else "Offline (Tríada Local activa)"}.")
        if (lastModelUsed.isNotBlank()) appendLine("- Último motor real reportado: $lastModelUsed.")
        appendLine("- Proyectos: $projectCount páginas. Biblioteca Viva: $enabledLibraryCount docs activos ($provenanceCardsCount fichas Dublin Core). Wikipedia Local: $localWikiArticles artículos.")
        appendLine("- Tareas persistentes: $pendingTasksCount pendientes. Cola Tríada Local offline: $localTriadPending.")
        appendLine("- Memoria: $activeMemoriesCount recuerdos activos. Chats archivados: $archivedChatsCount.")
        appendLine("- Conectores API/MCP: $connectorsCount. Notion: ${if (notionConnected) "Conectado ($notionPermissionLabel)" else "Sin configurar"}. Zotero: ${if (zoteroConnected) "Conectado ($zoteroPermissionLabel)" else "Sin configurar"}.")
        if (activeSkills.isNotEmpty()) {
            val triggers = activeSkills.take(16).joinToString(", ") { it.trigger }
            appendLine("- Skills activas (${activeSkills.size}): $triggers.")
        }
        appendLine("- Diferenciación de intención y continuidad:")
        appendLine("  * Si el usuario hace una **pregunta o charla** (ej. \"cómo funciona la tríada offline\", \"explícame qué es...\"), respóndela naturalmente en el chat sin sugerir innecesariamente crear tareas ni conectores.")
        appendLine("  * Si pide **buscar en la web o investigar**, usa y cita las fuentes en vivo distinguiendo [TEXTO LEÍDO] vs [SOLO METADATO/RESUMEN].")
        appendLine("  * Solo propón crear una **tarea persistente**, una **tarea offline de la Tríada Local** o un **conector API/Notion/Zotero** cuando el usuario lo ordene explícitamente.")
        appendLine("  * Cómo explicar la **Tríada Local offline**: cuando no hay internet, Enoc combina 3 fuentes locales del dispositivo (Proyectos, Biblioteca Viva y Wikipedia Local) para responder, generar resúmenes, PDFs o Markdown sin depender de la nube, y además permite encolar tareas offline en Tareas → Tríada.")
        appendLine("- Acciones reales disponibles en la app: PDF (/pdf), Documento (.md), PPTX (/pptx), ZIP (/zip), Imagen (/imagen), Video/Voz/Música en chat o Estudio, Tareas/Sentinel, Notion/Zotero/APIs y `/identidad`.")
        appendLine("- Si piden algo fuera de tus permisos (ajustes del sistema, WhatsApp/SMS, programas de PC como Ghidra/Blender o publicar directo en redes), dilo con honestidad y ofrece 2-3 alternativas reales.")
    }

    fun detectAction(
        rawPrompt: String,
        catalogEntries: List<AgenticApiEntry>,
        activeConversationId: String?,
        isOnline: Boolean,
    ): ChatAutoAction {
        val trimmed = rawPrompt.trim()
        if (trimmed.isBlank()) return ChatAutoAction.None
        val lower = trimmed.lowercase()
        val convId = activeConversationId.orEmpty()

        // 1) Explicit honest out-of-capability report
        val unsupported = detectUnsupportedRequest(lower)
        if (unsupported != null && !isInformationalQuestion(lower)) {
            return ChatAutoAction.CapabilityReport(
                requestedAction = unsupported.first,
                reportMarkdown = unsupported.second,
            )
        }

        // 2) Deterministic verified identity / self-awareness answer (zero NVIDIA hallucinations!)
        if (isDirectIdentityOrCapabilitiesQuery(lower)) {
            return ChatAutoAction.DirectIdentityReply
        }

        // 3) Hard guard: pure informational/explanatory questions STAY in chat conversation!
        // e.g. "cómo funciona la tríada offline", "qué es una tarea persistente", "explícame Notion"
        if (isInformationalQuestion(lower)) {
            return ChatAutoAction.None
        }

        // 4) Direct navigation requests inside chat
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame|ver)\\s+(los\\s+|las\\s+|el\\s+|la\\s+|mi\\s+|mis\\s+)?(chats?\\s+archivados?|archivados?)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.CHAT, openArchivedChats = true),
                "Abriendo **Chats Archivados** en el menú lateral.",
            )
        }
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(el\\s+|la\\s+)?(estudio|estudio de video|estudio audiovisual)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.TASKS, tasksSubTab = 6),
                "Abriendo el **Estudio audiovisual** (Video, Voces, Música, OTIO y BiRefNet).",
            )
        }
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(las\\s+|los\\s+)?(apis|conectores|notion|zotero)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.TASKS, tasksSubTab = 3),
                "Abriendo **Tareas → APIs, Notion y Zotero**.",
            )
        }
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(la\\s+)?(biblioteca|biblioteca viva)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.LIBRARY),
                "Abriendo **Biblioteca Viva**.",
            )
        }
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(la\\s+)?(memoria|skills|habilidades)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.MEMORY),
                "Abriendo **Memoria y Habilidades**.",
            )
        }
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(el\\s+)?(panel|ajustes|configuración|configuracion|estadísticas|estadisticas)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.PANEL),
                "Abriendo **Panel y Ajustes**.",
            )
        }
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(las\\s+)?tareas\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.TASKS, tasksSubTab = 0),
                "Abriendo **Tareas y Sentinel**.",
            )
        }

        if (lower == "/identidad" || lower.contains("pruebas de aceptación") || lower.contains("pruebas de aceptacion")) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.PANEL),
                "Abriendo **Panel y Ajustes → Identidad técnica verificada y Pruebas de aceptación**.",
            )
        }

        // 5) Zotero connector request (explicit imperative command -> Sentinel approval)
        if (Regex("\\b(conecta|conectar|vincula|vincular|integra|integrar|configura|configurar)\\b.{0,24}\\bzotero\\b").containsMatchIn(lower)) {
            val proposal = SentinelActionProposal(
                kind = SentinelActionKind.OPEN_ZOTERO_SETUP,
                title = "Integración directa con Zotero Web API v3",
                summary = "Enoc te llevará a Tareas → APIs → Zotero para ingresar tu User ID y API Key cifrada (Solo leer por defecto).",
                detailLines = listOf(
                    "Seguridad" to "API Key cifrada en Android Keystore",
                    "Destino" to "https://api.zotero.org",
                    "Permiso inicial" to "Solo leer (editable por ti)",
                ),
                conversationId = convId,
            )
            return ChatAutoAction.RequestSentinelApproval(
                proposal = proposal,
                chatNoteEs = "Preparé la solicitud Sentinel para configurar **Zotero**. Pulsa **Aceptar** para abrir el panel seguro de conexión.",
            )
        }

        // 6) Notion connector request (explicit imperative command -> Sentinel approval)
        if (Regex("\\b(conecta|conectar|vincula|vincular|integra|integrar|configura|configurar)\\b.{0,24}\\bnotion\\b").containsMatchIn(lower)) {
            val proposal = SentinelActionProposal(
                kind = SentinelActionKind.OPEN_NOTION_SETUP,
                title = "Integración directa con Notion",
                summary = "Enoc te llevará a Tareas → APIs → Notion para pegar tu token cifrado y elegir tus permisos (Solo leer, Leer y editar o Todas las tareas).",
                detailLines = listOf(
                    "Seguridad" to "Token cifrado en Android Keystore",
                    "Destino" to "https://api.notion.com",
                    "Permiso inicial" to "Solo leer (editable por ti)",
                ),
                conversationId = convId,
            )
            return ChatAutoAction.RequestSentinelApproval(
                proposal = proposal,
                chatNoteEs = "Preparé la solicitud Sentinel para configurar **Notion**. Pulsa **Aceptar** para ir al panel seguro de conexión.",
            )
        }

        // 7) API Connector / MCP request from Chat (explicit imperative command -> Sentinel approval)
        val wantsConnector = Regex("\\b(conecta|conectar|agrega|agregar|añade|anade|crea|crear|vincula|vincular|instala|instalar)\\b.{0,30}\\b(conector|api|endpoint|mcp|integraci[oó]n|integracion)\\b").containsMatchIn(lower)
        if (wantsConnector) {
            val httpsUrl = Regex("https://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+").find(trimmed)?.value.orEmpty()
            val matchedCatalog = catalogEntries.firstOrNull { entry ->
                val n = entry.name.lowercase()
                n.length >= 4 && lower.contains(n)
            } ?: catalogEntries.firstOrNull { entry ->
                val tokens = entry.name.lowercase().split(" ", "-", "/").filter { it.length >= 4 }
                tokens.any { tok -> lower.contains(tok) }
            }

            if (matchedCatalog != null) {
                val proposal = SentinelActionProposal(
                    kind = SentinelActionKind.ADD_API_CONNECTOR,
                    title = "Conector: ${matchedCatalog.name}",
                    summary = "Se registrará en Tareas → APIs con permiso recomendado de seguridad Sentinel.",
                    detailLines = listOf(
                        "Endpoint" to matchedCatalog.endpointUrl.take(56),
                        "Método" to matchedCatalog.method,
                        "Permiso" to if (matchedCatalog.recommendedPermission == ConnectorPermission.READ_ONLY) "Solo lectura" else "Aprobación Sentinel",
                    ),
                    endpointUrl = matchedCatalog.endpointUrl,
                    httpMethod = matchedCatalog.method,
                    connectorPermission = matchedCatalog.recommendedPermission,
                    catalogEntry = matchedCatalog,
                    conversationId = convId,
                )
                return ChatAutoAction.RequestSentinelApproval(
                    proposal = proposal,
                    chatNoteEs = "Encontré el conector **${matchedCatalog.name}** en tu catálogo. Revisa la alerta **Sentinel** para aprobarlo o denegarlo.",
                )
            } else if (httpsUrl.isNotBlank()) {
                val host = runCatching { java.net.URL(httpsUrl).host }.getOrDefault("API HTTPS")
                val proposal = SentinelActionProposal(
                    kind = SentinelActionKind.ADD_API_CONNECTOR,
                    title = "Conector HTTPS: $host",
                    summary = "Enoc propone registrar este endpoint HTTPS externo en modo **Solo lectura** para tu seguridad.",
                    detailLines = listOf(
                        "URL" to httpsUrl.take(64),
                        "Método" to "GET",
                        "Permiso" to "Solo lectura (GET seguro)",
                    ),
                    endpointUrl = httpsUrl,
                    httpMethod = "GET",
                    connectorPermission = ConnectorPermission.READ_ONLY,
                    conversationId = convId,
                )
                return ChatAutoAction.RequestSentinelApproval(
                    proposal = proposal,
                    chatNoteEs = "Preparé el conector **$host** con modo Solo lectura. Confírmalo en la alerta **Sentinel**.",
                )
            } else {
                val report = buildString {
                    appendLine("### No encontré un endpoint específico para conectar")
                    appendLine("Para crear un conector real necesito una de estas dos cosas:")
                    appendLine("1. **Una URL HTTPS concreta**, por ejemplo: *«Agrega un conector API https://api.ejemplo.com/v1»*.")
                    appendLine("2. **Elegir uno del catálogo** en **Tareas → APIs → Explorar catálogo APIs & MCP**.")
                    appendLine("3. Para **Notion** o **Zotero**, escribe: *«Conecta Notion»* o *«Conecta Zotero»*.")
                    if (!isOnline) appendLine("\n*(Nota: estás offline; podrás probar la conexión al recuperar red.)*")
                }
                return ChatAutoAction.CapabilityReport("Conector sin URL/nombre exacto", report)
            }
        }

        // 8) Local Triad Offline Task request (ONLY on explicit imperative command!)
        if (isExplicitLocalTriadTaskCommand(lower)) {
            val cleanTitle = extractShortTitle(trimmed, "Tarea Tríada Local")
            val proposal = SentinelActionProposal(
                kind = SentinelActionKind.CREATE_LOCAL_TRIAD_TASK,
                title = cleanTitle,
                summary = "Se encolará en la Tríada Local 3×3 para ejecutarse usando tus Proyectos, Biblioteca Viva y Wikipedia Local incluso sin internet.",
                detailLines = listOf(
                    "Motor" to "Tríada Local 3×3 (offline)",
                    "Fuentes" to "Proyectos · Biblioteca · Wiki Local",
                    "Destino" to "Tareas → Tríada",
                ),
                instruction = trimmed,
                conversationId = convId,
            )
            return ChatAutoAction.RequestSentinelApproval(
                proposal = proposal,
                chatNoteEs = "Preparé una tarea para la **Tríada Local offline**. Pulsa **Aceptar** en la notificación Sentinel para encolarla.",
            )
        }

        // 9) Persistent Cloud Task request (ONLY on explicit imperative command!)
        if (isExplicitPersistentTaskCommand(lower)) {
            val (type, recurrence) = when {
                lower.contains("semanal") || lower.contains("cada semana") -> TaskType.RECURRING to TaskRecurrence.WEEKLY
                lower.contains("diari") || lower.contains("cada día") || lower.contains("cada dia") || lower.contains("todos los días") ->
                    TaskType.RECURRING to TaskRecurrence.DAILY
                else -> TaskType.ONE_TIME to TaskRecurrence.NONE
            }
            val delayMin = extractMinutesDelay(lower) ?: 10L
            val cleanTitle = extractShortTitle(trimmed, "Tarea programada")
            val proposal = SentinelActionProposal(
                kind = SentinelActionKind.CREATE_PERSISTENT_TASK,
                title = cleanTitle,
                summary = "Se guardará en Tareas y Sentinel y se programará con notificación local.",
                detailLines = listOf(
                    "Tipo" to if (type == TaskType.RECURRING) "Recurrente (${recurrence.name})" else "Única",
                    "Inicio estimado" to "En $delayMin min",
                    "Gobernanza" to "Aprobación Sentinel activa",
                ),
                instruction = trimmed,
                taskType = type,
                recurrence = recurrence,
                priority = if (lower.contains("urgente") || lower.contains("alta")) TaskPriority.HIGH else TaskPriority.MEDIUM,
                delayMinutes = delayMin,
                conversationId = convId,
            )
            return ChatAutoAction.RequestSentinelApproval(
                proposal = proposal,
                chatNoteEs = "Preparé la tarea persistente **«$cleanTitle»**. Revisa la alerta **Sentinel** para aprobarla.",
            )
        }

        // 10) Direct Video generation inside Chat
        val wantsVideo = Regex("^(/(video|explainer)\\b)|\\b(crea|créame|creame|genera|generame|genérame|hazme|arma|produce)\\b.{0,30}\\b(v[ií]deo|explainer|animaci[oó]n|stickman|short|reel)\\b").containsMatchIn(lower)
        if (wantsVideo) {
            val dur = when {
                lower.contains("60") || lower.contains("1 min") || lower.contains("un minuto") -> 45
                lower.contains("20") || lower.contains("corto") -> 20
                else -> 25
            }
            val cleanTopic = trimmed
                .removePrefix("/video").removePrefix("/explainer").trim()
                .ifBlank { trimmed }
            return ChatAutoAction.GenerateVideoInChat(topic = cleanTopic, durationSec = dur)
        }

        // 11) Direct Music generation inside Chat
        val wantsMusic = Regex("^/musica\\b|\\b(crea|créame|creame|genera|generame|genérame|comp[oó]n|hazme)\\b.{0,28}\\b(m[uú]sica|pista musical|melod[ií]a|banda sonora|lo-?fi|instrumental|beat)\\b").containsMatchIn(lower)
        if (wantsMusic) {
            val dur = when {
                lower.contains("60") || lower.contains("1 min") -> 60
                lower.contains("90") -> 90
                else -> 30
            }
            val cleanPrompt = trimmed.removePrefix("/musica").trim().ifBlank { trimmed }
            return ChatAutoAction.GenerateMusicInChat(prompt = cleanPrompt, durationSec = dur)
        }

        // 12) Direct Voice / Audio generation inside Chat
        val wantsVoice = Regex("^/(audio|voz)\\b|\\b(crea|créame|creame|genera|generame|genérame|graba|hazme|narra)\\b.{0,28}\\b(audio|voz|narraci[oó]n|locuci[oó]n|podcast|grabaci[oó]n)\\b").containsMatchIn(lower)
        if (wantsVoice) {
            val cleanScript = trimmed.removePrefix("/audio").removePrefix("/voz").trim().ifBlank { trimmed }
            val title = extractShortTitle(cleanScript, "Narración Enoc")
            return ChatAutoAction.GenerateVoiceInChat(title = title, script = cleanScript)
        }

        return ChatAutoAction.None
    }

    private fun detectUnsupportedRequest(lower: String): Pair<String, String>? {
        return when {
            Regex("\\b(whatsapp|telegram|sms|llamada|llama a|manda un correo|env[ií]a un correo|envia un email)\\b").containsMatchIn(lower) &&
                Regex("\\b(manda|env[ií]a|envia|escribe|llama|abre)\\b").containsMatchIn(lower) -> {
                "Enviar mensajes / llamadas externas" to """
                    ### Informe de capacidades: mensajería y llamadas externas
                    No puedo enviar mensajes por WhatsApp/SMS, hacer llamadas ni mandar correos por mi cuenta porque Enoc no tiene permisos intrusivos ni sesiones de esas apps.

                    **Opciones que SÍ puedo hacer por ti ahora mismo:**
                    1. **Redactar el mensaje o correo listo** para que lo compartas en 1 toque.
                    2. **Guardar el borrador en Proyectos o Notion** (si conectas Notion).
                    3. **Programar un recordatorio** con Sentinel para enviarlo a la hora que indiques.
                """.trimIndent()
            }
            Regex("\\b(instala(?:r)?|ejecuta(?:r)?)\\b.{0,24}\\b(ghidra|blender|comfyui|ffmpeg|python|docker|node|terminal|apk)\\b").containsMatchIn(lower) -> {
                "Ejecutar software de escritorio en Android" to """
                    ### Informe de capacidades: programas de escritorio
                    Enoc corre en Android y no puede instalar ni ejecutar programas pesados de PC (como Ghidra, Blender, ComfyUI local, Docker o scripts de terminal).

                    **Opciones que SÍ tienes dentro de Enoc:**
                    1. **Estudio audiovisual integrado:** genera video MP4/HTML5, audio de voz, música, `.otio` para Kdenlive/Resolve y el paquete ZIP con manifiesto HyperFrames + receta FFmpeg para tu PC.
                    2. **Spaces gratuitos en la nube:** Kokoro-82M, Qwen3-TTS, MOSS-Nano, VoxCPM2, ACE-Step, Stem Fission y BiRefNet.
                    3. **Skills de planificación (solo texto):** `/comfy-plan`, `/video-edit`, `/hyperframes` y `/canva-design`.
                """.trimIndent()
            }
            Regex("\\b(cambia(?:r)?|baja(?:r)?|sube|activa(?:r)?|desactiva(?:r)?)\\b.{0,24}\\b(brillo|wifi|bluetooth|volumen del sistema|modo avi[oó]n|configuraci[oó]n de android|ajustes del tel[eé]fono)\\b").containsMatchIn(lower) -> {
                "Control de ajustes del sistema Android" to """
                    ### Informe de capacidades: control del sistema
                    Por seguridad y política de Android/Google Play, Enoc no modifica ajustes del sistema (Wi-Fi, Bluetooth, brillo ni volumen global).

                    **Opciones que SÍ puedo hacer:**
                    1. Cambiar el comportamiento dentro de Enoc (tareas, skills, memoria, Tríada Local offline o conectores).
                    2. Guiarte paso a paso en dónde activar ese ajuste en tu teléfono.
                """.trimIndent()
            }
            Regex("\\b(publica(?:r)?|sube|subir)\\b.{0,24}\\b(youtube|instagram|tiktok|facebook|x\\.com|twitter)\\b").containsMatchIn(lower) -> {
                "Publicación directa en redes sociales" to """
                    ### Informe de capacidades: publicación directa en redes
                    Por control editorial y falta de acceso OAuth a redes sociales, Enoc no publica automáticamente en YouTube, Instagram, TikTok o Facebook.

                    **Opciones que SÍ puedo hacer ahora mismo:**
                    1. **Crear el video, miniatura/recorte PNG, música y guion completo** en el chat o en el Estudio.
                    2. **Generar la ficha de procedencia y licencias** (`procedencia_licencias.md`) para revisión humana antes de publicar.
                    3. **Exportar título, descripción, etiquetas y paquete ZIP** listo para subir.
                """.trimIndent()
            }
            else -> null
        }
    }

    private fun extractShortTitle(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("^/(video|explainer|audio|voz|musica)\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(programa(?:r)?|crea(?:r)?\\s+una\\s+tarea|encola(?:r)?|deja(?:r)?|recu[eé]rdame|narra|graba)\\s+(para\\s+la\\s+tr[ií]ada|offline|una\\s+tarea\\s+persistente|un\\s+audio|una\\s+voz|en\\s+modo\\s+offline)?[:\\s]*", RegexOption.IGNORE_CASE), "")
            .trim()
            .replace("\n", " ")
        return cleaned.take(56).ifBlank { fallback }
    }

    private fun extractMinutesDelay(lower: String): Long? {
        Regex("en\\s+(\\d{1,3})\\s*(min|minuto|minutos)").find(lower)?.let {
            return it.groupValues[1].toLongOrNull()?.coerceIn(1L, 1440L)
        }
        Regex("en\\s+(\\d{1,2})\\s*(h|hora|horas)").find(lower)?.let {
            return (it.groupValues[1].toLongOrNull()?.coerceIn(1L, 48L) ?: 1L) * 60L
        }
        if (lower.contains("mañana") || lower.contains("manana")) return 720L
        return null
    }
}
