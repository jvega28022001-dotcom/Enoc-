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
    val conversationId: String = "",
)

sealed interface ChatAutoAction {
    data class OpenSection(val request: EnocNavRequest, val replyEs: String) : ChatAutoAction
    data class RequestSentinelApproval(val proposal: SentinelActionProposal, val chatNoteEs: String) : ChatAutoAction
    data class GenerateVideoInChat(val topic: String, val durationSec: Int) : ChatAutoAction
    data class GenerateVoiceInChat(val title: String, val script: String) : ChatAutoAction
    data class GenerateMusicInChat(val prompt: String, val durationSec: Int) : ChatAutoAction
    data class CapabilityReport(val requestedAction: String, val reportMarkdown: String) : ChatAutoAction
    data object None : ChatAutoAction
}

/**
 * Autonomous chat orchestrator giving Enoc live awareness of every section and routing
 * natural-language commands into real actions (with mandatory Sentinel approval for tasks/connectors),
 * direct in-chat media generation (video, voice, music), navigation, or honest capability reports.
 */
object EnocChatOrchestrator {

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
        appendLine("- Acciones directas que SÍ puedes ejecutar o proponer desde este chat:")
        appendLine("  * Rigor documental: Archivos Primarios (Internet Archive, Library of Congress, OpenAIRE, Google Books), verificador DOI (Crossref + OpenAlex), lectores IIIF/OAI-PMH, fichas Dublin Core y mapa Afirmación ↔ Evidencia.")
        appendLine("  * Generar archivos reales: PDF (/pdf), Documento (.md/.docx), Presentación (/pptx), ZIP (/zip), Imagen (/imagen).")
        appendLine("  * Generar multimedia en Estudio o chat: Video MP4/HTML5 (Stickman/Explainer), Voz (.m4a, Kokoro/Qwen3/MOSS/VoxCPM2), Música (.m4a, ACE-Step), recorte PNG (BiRefNet).")
        appendLine("  * Programar tareas persistentes o tareas offline de la Tríada Local (con aprobación Sentinel).")
        appendLine("  * Añadir o abrir conectores API HTTPS / Notion / Zotero (con aprobación Sentinel).")
        appendLine("  * Escribir `/identidad` lleva al informe técnico honesto en Panel y Ajustes.")
        appendLine("- Si el usuario pide algo fuera de tus permisos o del dispositivo (ej. controlar ajustes del sistema, abrir WhatsApp/SMS, instalar programas de PC como Ghidra/Blender o publicar directo en redes sin API), responde honestamente indicando qué NO puedes hacer y ofrece 2-3 alternativas concretas que SÍ puedes ejecutar ahora mismo.")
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
        if (unsupported != null) {
            return ChatAutoAction.CapabilityReport(
                requestedAction = unsupported.first,
                reportMarkdown = unsupported.second,
            )
        }

        // 2) Direct navigation requests inside chat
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
        if (Regex("^(abre|ir a|llévame a|llevame a|muéstrame|muestrame)\\s+(las\\s+|los\\s+)?(apis|conectores|notion)\\b").containsMatchIn(lower)) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.TASKS, tasksSubTab = 3),
                "Abriendo **Tareas → APIs y Notion**.",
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
                "Abriendo **Memoria y Skills**.",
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

        if (lower == "/identidad" || lower.contains("identidad técnica") || lower.contains("identidad tecnica") || lower.contains("pruebas de aceptación") || lower.contains("pruebas de aceptacion")) {
            return ChatAutoAction.OpenSection(
                EnocNavRequest(destination = EnocNavDestination.PANEL),
                "Abriendo **Panel y Ajustes → Identidad técnica verificada y Pruebas de aceptación**.",
            )
        }

        // 3) Zotero connector request (opens Sentinel approval -> navigates to APIs tab)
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

        // 3b) Notion connector request (opens Sentinel approval -> navigates to Notion config)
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

        // 4) API Connector / MCP request from Chat (with mandatory Sentinel approval)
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
                    appendLine("3. Para **Notion**, escribe: *«Conecta Notion»*.")
                    if (!isOnline) appendLine("\n*(Nota: estás offline; podrás probar la conexión al recuperar red.)*")
                }
                return ChatAutoAction.CapabilityReport("Conector sin URL/nombre exacto", report)
            }
        }

        // 5) Local Triad Offline Task request from Chat (Sentinel approval)
        val wantsLocalTriad = Regex("\\b(tr[ií]ada|offline|sin conexi[oó]n|modo local|cola local)\\b").containsMatchIn(lower) &&
            Regex("\\b(tarea|programa|programar|encola|encolar|crea|crear|deja|dejar|pendiente|ejecuta)\\b").containsMatchIn(lower)
        if (wantsLocalTriad) {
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

        // 6) Persistent Cloud Task request from Chat (Sentinel approval)
        val wantsPersistentTask = Regex("\\b(programa(?:r)?|recu[eé]rdame|agenda(?:r)?|crea(?:r)?\\s+una\\s+tarea|deja(?:r)?\\s+una\\s+tarea|tarea\\s+persistente|automatiza(?:r)?)\\b").containsMatchIn(lower) &&
            !Regex("\\b(video|v[ií]deo|audio|m[uú]sica|cancion|canci[oó]n|pdf|zip|imagen|pptx)\\b").containsMatchIn(lower)
        if (wantsPersistentTask) {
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

        // 7) Direct Video generation inside Chat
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

        // 8) Direct Music generation inside Chat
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

        // 9) Direct Voice / Audio generation inside Chat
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
