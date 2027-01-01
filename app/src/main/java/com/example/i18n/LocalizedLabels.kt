package com.example.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.core.EnocNavDestination
import com.example.data.ConnectorPermission
import com.example.data.EffortLevel
import com.example.data.LibraryCategory
import com.example.data.MemoryCategory
import com.example.data.ProjectPageStatus
import com.example.data.TaskPriority
import com.example.data.TaskRecurrence
import com.example.data.TaskStatus
import com.example.data.TaskType

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ES }

fun MemoryCategory.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        MemoryCategory.PREFERENCE -> "Preferencia"
        MemoryCategory.GOAL -> "Objetivo"
        MemoryCategory.PROJECT -> "Proyecto"
        MemoryCategory.STYLE -> "Estilo"
        MemoryCategory.FACT -> "Dato"
    }
    AppLanguage.EN -> when (this) {
        MemoryCategory.PREFERENCE -> "Preference"
        MemoryCategory.GOAL -> "Goal"
        MemoryCategory.PROJECT -> "Project"
        MemoryCategory.STYLE -> "Style"
        MemoryCategory.FACT -> "Fact"
    }
    AppLanguage.PT -> when (this) {
        MemoryCategory.PREFERENCE -> "Preferência"
        MemoryCategory.GOAL -> "Objetivo"
        MemoryCategory.PROJECT -> "Projeto"
        MemoryCategory.STYLE -> "Estilo"
        MemoryCategory.FACT -> "Fato"
    }
    AppLanguage.FR -> when (this) {
        MemoryCategory.PREFERENCE -> "Préférence"
        MemoryCategory.GOAL -> "Objectif"
        MemoryCategory.PROJECT -> "Projet"
        MemoryCategory.STYLE -> "Style"
        MemoryCategory.FACT -> "Fait"
    }
}

fun LibraryCategory.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        LibraryCategory.DOCUMENT -> "Documento"
        LibraryCategory.RESEARCH -> "Investigación"
        LibraryCategory.NOTES -> "Notas"
        LibraryCategory.REFERENCE -> "Referencia"
        LibraryCategory.DATASET -> "Datos"
    }
    AppLanguage.EN -> when (this) {
        LibraryCategory.DOCUMENT -> "Document"
        LibraryCategory.RESEARCH -> "Research"
        LibraryCategory.NOTES -> "Notes"
        LibraryCategory.REFERENCE -> "Reference"
        LibraryCategory.DATASET -> "Dataset"
    }
    AppLanguage.PT -> when (this) {
        LibraryCategory.DOCUMENT -> "Documento"
        LibraryCategory.RESEARCH -> "Pesquisa"
        LibraryCategory.NOTES -> "Notas"
        LibraryCategory.REFERENCE -> "Referência"
        LibraryCategory.DATASET -> "Dados"
    }
    AppLanguage.FR -> when (this) {
        LibraryCategory.DOCUMENT -> "Document"
        LibraryCategory.RESEARCH -> "Recherche"
        LibraryCategory.NOTES -> "Notes"
        LibraryCategory.REFERENCE -> "Référence"
        LibraryCategory.DATASET -> "Données"
    }
}

fun TaskType.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        TaskType.ONE_TIME -> "Única"
        TaskType.RECURRING -> "Recurrente"
        TaskType.MONITOR -> "Monitoreo"
        TaskType.GOAL -> "Objetivo"
    }
    AppLanguage.EN -> when (this) {
        TaskType.ONE_TIME -> "One-time"
        TaskType.RECURRING -> "Recurring"
        TaskType.MONITOR -> "Monitor"
        TaskType.GOAL -> "Goal"
    }
    AppLanguage.PT -> when (this) {
        TaskType.ONE_TIME -> "Única"
        TaskType.RECURRING -> "Recorrente"
        TaskType.MONITOR -> "Monitoramento"
        TaskType.GOAL -> "Meta"
    }
    AppLanguage.FR -> when (this) {
        TaskType.ONE_TIME -> "Unique"
        TaskType.RECURRING -> "Récurrente"
        TaskType.MONITOR -> "Suivi"
        TaskType.GOAL -> "Objectif"
    }
}

fun TaskRecurrence.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        TaskRecurrence.NONE -> "Sin repetición"
        TaskRecurrence.DAILY -> "Diaria"
        TaskRecurrence.WEEKLY -> "Semanal"
    }
    AppLanguage.EN -> when (this) {
        TaskRecurrence.NONE -> "None"
        TaskRecurrence.DAILY -> "Daily"
        TaskRecurrence.WEEKLY -> "Weekly"
    }
    AppLanguage.PT -> when (this) {
        TaskRecurrence.NONE -> "Sem repetição"
        TaskRecurrence.DAILY -> "Diária"
        TaskRecurrence.WEEKLY -> "Semanal"
    }
    AppLanguage.FR -> when (this) {
        TaskRecurrence.NONE -> "Aucune"
        TaskRecurrence.DAILY -> "Quotidienne"
        TaskRecurrence.WEEKLY -> "Hebdomadaire"
    }
}

fun TaskPriority.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        TaskPriority.HIGH -> "Alta"
        TaskPriority.MEDIUM -> "Media"
        TaskPriority.LOW -> "Baja"
    }
    AppLanguage.EN -> when (this) {
        TaskPriority.HIGH -> "High"
        TaskPriority.MEDIUM -> "Medium"
        TaskPriority.LOW -> "Low"
    }
    AppLanguage.PT -> when (this) {
        TaskPriority.HIGH -> "Alta"
        TaskPriority.MEDIUM -> "Média"
        TaskPriority.LOW -> "Baixa"
    }
    AppLanguage.FR -> when (this) {
        TaskPriority.HIGH -> "Haute"
        TaskPriority.MEDIUM -> "Moyenne"
        TaskPriority.LOW -> "Basse"
    }
}

fun TaskStatus.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        TaskStatus.PENDING -> "Pendiente"
        TaskStatus.RUNNING -> "En curso"
        TaskStatus.AWAITING_APPROVAL -> "Esperando aprobación"
        TaskStatus.COMPLETED -> "Completada"
        TaskStatus.PAUSED -> "Pausada"
    }
    AppLanguage.EN -> when (this) {
        TaskStatus.PENDING -> "Pending"
        TaskStatus.RUNNING -> "Running"
        TaskStatus.AWAITING_APPROVAL -> "Awaiting approval"
        TaskStatus.COMPLETED -> "Completed"
        TaskStatus.PAUSED -> "Paused"
    }
    AppLanguage.PT -> when (this) {
        TaskStatus.PENDING -> "Pendente"
        TaskStatus.RUNNING -> "Em execução"
        TaskStatus.AWAITING_APPROVAL -> "Aguardando aprovação"
        TaskStatus.COMPLETED -> "Concluída"
        TaskStatus.PAUSED -> "Pausada"
    }
    AppLanguage.FR -> when (this) {
        TaskStatus.PENDING -> "En attente"
        TaskStatus.RUNNING -> "En cours"
        TaskStatus.AWAITING_APPROVAL -> "En attente d'approbation"
        TaskStatus.COMPLETED -> "Terminée"
        TaskStatus.PAUSED -> "En pause"
    }
}

fun ConnectorPermission.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        ConnectorPermission.READ_ONLY -> "Solo lectura"
        ConnectorPermission.APPROVAL_REQUIRED -> "Requiere aprobación"
        ConnectorPermission.DISABLED -> "Desactivado"
    }
    AppLanguage.EN -> when (this) {
        ConnectorPermission.READ_ONLY -> "Read-only"
        ConnectorPermission.APPROVAL_REQUIRED -> "Approval required"
        ConnectorPermission.DISABLED -> "Disabled"
    }
    AppLanguage.PT -> when (this) {
        ConnectorPermission.READ_ONLY -> "Somente leitura"
        ConnectorPermission.APPROVAL_REQUIRED -> "Requer aprovação"
        ConnectorPermission.DISABLED -> "Desativado"
    }
    AppLanguage.FR -> when (this) {
        ConnectorPermission.READ_ONLY -> "Lecture seule"
        ConnectorPermission.APPROVAL_REQUIRED -> "Approbation requise"
        ConnectorPermission.DISABLED -> "Désactivé"
    }
}

fun EffortLevel.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        EffortLevel.FAST -> "Rápido"
        EffortLevel.BALANCED -> "Equilibrado"
        EffortLevel.DEEP -> "Profundo"
    }
    AppLanguage.EN -> when (this) {
        EffortLevel.FAST -> "Fast"
        EffortLevel.BALANCED -> "Balanced"
        EffortLevel.DEEP -> "Deep"
    }
    AppLanguage.PT -> when (this) {
        EffortLevel.FAST -> "Rápido"
        EffortLevel.BALANCED -> "Equilibrado"
        EffortLevel.DEEP -> "Profundo"
    }
    AppLanguage.FR -> when (this) {
        EffortLevel.FAST -> "Rapide"
        EffortLevel.BALANCED -> "Équilibré"
        EffortLevel.DEEP -> "Approfondi"
    }
}

fun ProjectPageStatus.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        ProjectPageStatus.ACTIVE -> "Activo"
        ProjectPageStatus.IN_PROGRESS -> "En progreso"
        ProjectPageStatus.COMPLETED -> "Completado"
        ProjectPageStatus.ARCHIVED -> "Archivado"
    }
    AppLanguage.EN -> when (this) {
        ProjectPageStatus.ACTIVE -> "Active"
        ProjectPageStatus.IN_PROGRESS -> "In progress"
        ProjectPageStatus.COMPLETED -> "Completed"
        ProjectPageStatus.ARCHIVED -> "Archived"
    }
    AppLanguage.PT -> when (this) {
        ProjectPageStatus.ACTIVE -> "Ativo"
        ProjectPageStatus.IN_PROGRESS -> "Em progresso"
        ProjectPageStatus.COMPLETED -> "Concluído"
        ProjectPageStatus.ARCHIVED -> "Arquivado"
    }
    AppLanguage.FR -> when (this) {
        ProjectPageStatus.ACTIVE -> "Actif"
        ProjectPageStatus.IN_PROGRESS -> "En cours"
        ProjectPageStatus.COMPLETED -> "Terminé"
        ProjectPageStatus.ARCHIVED -> "Archivé"
    }
}

fun EnocNavDestination.displayLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.ES -> when (this) {
        EnocNavDestination.CHAT -> "Chat"
        EnocNavDestination.PROJECTS -> "Proyectos"
        EnocNavDestination.LIBRARY -> "Biblioteca Viva"
        EnocNavDestination.TASKS -> "Tareas"
        EnocNavDestination.MEMORY -> "Memoria y Habilidades"
        EnocNavDestination.PANEL -> "Panel y Ajustes"
    }
    AppLanguage.EN -> when (this) {
        EnocNavDestination.CHAT -> "Chat"
        EnocNavDestination.PROJECTS -> "Projects"
        EnocNavDestination.LIBRARY -> "Living Library"
        EnocNavDestination.TASKS -> "Tasks"
        EnocNavDestination.MEMORY -> "Memory & Skills"
        EnocNavDestination.PANEL -> "Panel & Settings"
    }
    AppLanguage.PT -> when (this) {
        EnocNavDestination.CHAT -> "Chat"
        EnocNavDestination.PROJECTS -> "Projetos"
        EnocNavDestination.LIBRARY -> "Biblioteca Viva"
        EnocNavDestination.TASKS -> "Tarefas"
        EnocNavDestination.MEMORY -> "Memória e Habilidades"
        EnocNavDestination.PANEL -> "Painel e Ajustes"
    }
    AppLanguage.FR -> when (this) {
        EnocNavDestination.CHAT -> "Chat"
        EnocNavDestination.PROJECTS -> "Projets"
        EnocNavDestination.LIBRARY -> "Bibliothèque Vivante"
        EnocNavDestination.TASKS -> "Tâches"
        EnocNavDestination.MEMORY -> "Mémoire et Compétences"
        EnocNavDestination.PANEL -> "Tableau et Paramètres"
    }
}

/**
 * Extra localized UI labels for tabs, chips, dialogs, and drawer controls so every
 * visible section respects the currently selected AppLanguage (ES / EN / PT / FR).
 */
data class ExtraUiLabels(
    val allLabel: String,
    val addShort: String,
    val newShort: String,
    val editLabel: String,
    val downloadLabel: String,
    val downloadShort: String,
    val updateLabel: String,
    val importLabel: String,
    val uploadingLabel: String,
    val copyLabel: String,
    val copiedMsg: String,
    val activeLabel: String,
    val inactiveLabel: String,
    val lockedReadOnlyBadge: String,
    val editingUnlockedBadge: String,
    val memorySubtitle: String,
    val localWikipediaTab: String,
    val skillsTab: String,
    val webSearchDefaultTitle: String,
    val webSearchDefaultDesc: String,
    val aboutMePlaceholder: String,
    val responseStylePlaceholder: String,
    val memoryTitleField: String,
    val memoryContentField: String,
    val commandTriggerField: String,
    val commandLabelField: String,
    val commandInstructionField: String,
    val emptyCommandsTitle: String,
    val emptyCommandsSubtitle: String,
    val wikiSearchTitle: String,
    val wikiSearchDesc: String,
    val wikiStatusDisabled: String,
    val wikiStatusActiveOffline: String,
    val wikiStatusStandbyOnline: String,
    val wikiStatusReadyDownload: String,
    val wikiStatusNoPacks: String,
    val wikiArticlesOnDevice: String,
    val wikiDownloading: String,
    val wikiCustomTopicTitle: String,
    val wikiCustomTopicPlaceholder: String,
    val wikiPacksHeader: String,
    val wikiExploreHeader: String,
    val wikiClearDb: String,
    val wikiSearchPlaceholder: String,
    val wikiReadyToDownloadSuffix: String,
    val wikiArticlesSuffix: String,
    val wikiDeletePackDesc: String,
    val wikiUpdateTopicDesc: String,
    val wikiDeleteTopicDesc: String,
    val wikiTapToInspectHint: String,
    val memoryTapToInspectHint: String,
    val todayTab: String,
    val triadTab: String,
    val studioTab: String,
    val settingsShort: String,
    val connectShort: String,
    val tasksSubtitle: String,
    val projectsSubtitle: String,
    val docTitleField: String,
    val docContentField: String,
    val drawerSearchChats: String,
    val drawerSearchPlaceholder: String,
    val drawerArchivedChats: String,
    val drawerViewRecent: String,
    val drawerArchivedEmpty: String,
    val drawerPinned: String,
    val drawerChats: String,
    val drawerNoResultsPrefix: String,
    val drawerStartChatHint: String,
)

fun extraLabelsFor(lang: AppLanguage): ExtraUiLabels = when (lang) {
    AppLanguage.ES -> ExtraUiLabels(
        allLabel = "Todos",
        addShort = "Añadir",
        newShort = "Nuevo",
        editLabel = "Editar",
        downloadLabel = "Descargar",
        downloadShort = "Bajar",
        updateLabel = "Actualizar",
        importLabel = "Importar",
        uploadingLabel = "Subiendo…",
        copyLabel = "Copiar",
        copiedMsg = "Texto copiado",
        activeLabel = "Activo",
        inactiveLabel = "Pausado",
        lockedReadOnlyBadge = "Guardado · Bloqueado para evitar cambios accidentales",
        editingUnlockedBadge = "Modo edición activo",
        memorySubtitle = "Preferencias · Comandos / · Conocimiento local",
        localWikipediaTab = "Wikipedia Local",
        skillsTab = "Habilidades",
        webSearchDefaultTitle = "Búsqueda web activa por defecto",
        webSearchDefaultDesc = "Enoc consultará información en vivo de forma predeterminada al abrir un chat.",
        aboutMePlaceholder = "Ej.: Soy investigador, prefiero respuestas claras en español con rigor en fuentes…",
        responseStylePlaceholder = "Ej.: Estructura con encabezados breves, tono natural y señala siempre qué falta comprobar…",
        memoryTitleField = "Título breve",
        memoryContentField = "¿Qué debe recordar Enoc?",
        commandTriggerField = "Comando (ej.: /sintesis)",
        commandLabelField = "Nombre descriptivo",
        commandInstructionField = "Indicación que modifica la respuesta de Enoc",
        emptyCommandsTitle = "Comandos personalizados /",
        emptyCommandsSubtitle = "Crea comandos como /resumir, /auditar o /traducir para modificar cómo responde Enoc en el chat.",
        wikiSearchTitle = "Búsqueda de Enoc en Wikipedia Local",
        wikiSearchDesc = "Se activa automáticamente cuando estás sin conexión y se desactiva al volver a estar online.",
        wikiStatusDisabled = "Desactivada manualmente",
        wikiStatusActiveOffline = "ACTIVA automáticamente (sin conexión)",
        wikiStatusStandbyOnline = "En espera · Online",
        wikiStatusReadyDownload = "Lista para descargar",
        wikiStatusNoPacks = "Sin paquetes aún",
        wikiArticlesOnDevice = "artículos en el dispositivo",
        wikiDownloading = "Descargando artículos de Wikipedia…",
        wikiCustomTopicTitle = "Descargar paquete por tema específico",
        wikiCustomTopicPlaceholder = "Ej.: Historia, Medicina, Ciencia…",
        wikiPacksHeader = "Paquetes de enciclopedia",
        wikiExploreHeader = "Explorar Wikipedia Local",
        wikiClearDb = "Vaciar base",
        wikiSearchPlaceholder = "Buscar temas descargados sin conexión…",
        wikiReadyToDownloadSuffix = "artículos listos para descargar",
        wikiArticlesSuffix = "artículos",
        wikiDeletePackDesc = "Eliminar paquete",
        wikiUpdateTopicDesc = "Actualizar tema",
        wikiDeleteTopicDesc = "Eliminar tema",
        wikiTapToInspectHint = "Toca cualquier tema para inspeccionar su contenido completo.",
        memoryTapToInspectHint = "Toca cualquier recuerdo para ver su contenido completo.",
        todayTab = "Hoy",
        triadTab = "Tríada",
        studioTab = "Estudio",
        settingsShort = "Ajustes",
        connectShort = "Conectar",
        tasksSubtitle = "Motor Persistente · Gobernanza Sentinel",
        projectsSubtitle = "Espacio personal · Enoc pide permiso antes de actuar",
        docTitleField = "Título del documento",
        docContentField = "Texto fuente (solo lectura para Enoc)",
        drawerSearchChats = "Buscar chats",
        drawerSearchPlaceholder = "Buscar conversaciones…",
        drawerArchivedChats = "Chats Archivados",
        drawerViewRecent = "Ver recientes",
        drawerArchivedEmpty = "No tienes chats archivados. Usa el menú (⋮) en cualquier conversación para archivarla.",
        drawerPinned = "Fijados",
        drawerChats = "Conversaciones",
        drawerNoResultsPrefix = "Sin resultados para",
        drawerStartChatHint = "Inicia una conversación con Enoc usando «Nuevo chat».",
    )

    AppLanguage.EN -> ExtraUiLabels(
        allLabel = "All",
        addShort = "Add",
        newShort = "New",
        editLabel = "Edit",
        downloadLabel = "Download",
        downloadShort = "Get",
        updateLabel = "Update",
        importLabel = "Import",
        uploadingLabel = "Uploading…",
        copyLabel = "Copy",
        copiedMsg = "Copied to clipboard",
        activeLabel = "Active",
        inactiveLabel = "Paused",
        lockedReadOnlyBadge = "Saved · Locked to prevent accidental edits",
        editingUnlockedBadge = "Edit mode active",
        memorySubtitle = "Preferences · Slash commands · Local knowledge",
        localWikipediaTab = "Local Wikipedia",
        skillsTab = "Skills",
        webSearchDefaultTitle = "Web search enabled by default",
        webSearchDefaultDesc = "Enoc will consult live information by default when opening a chat.",
        aboutMePlaceholder = "E.g. I am a researcher and prefer clear answers with rigorous source citations…",
        responseStylePlaceholder = "E.g. Use short headings, natural tone, and always flag what needs verification…",
        memoryTitleField = "Short title",
        memoryContentField = "What should Enoc remember?",
        commandTriggerField = "Command (e.g. /summary)",
        commandLabelField = "Descriptive name",
        commandInstructionField = "Instruction that guides Enoc's reply",
        emptyCommandsTitle = "Custom / commands",
        emptyCommandsSubtitle = "Create commands like /summary, /audit, or /translate to change how Enoc responds.",
        wikiSearchTitle = "Enoc Local Wikipedia Search",
        wikiSearchDesc = "Automatically activates offline and goes on standby when back online.",
        wikiStatusDisabled = "Manually disabled",
        wikiStatusActiveOffline = "ACTIVE automatically (offline)",
        wikiStatusStandbyOnline = "Standby · Online",
        wikiStatusReadyDownload = "Ready to download",
        wikiStatusNoPacks = "No packs yet",
        wikiArticlesOnDevice = "articles on device",
        wikiDownloading = "Downloading Wikipedia articles…",
        wikiCustomTopicTitle = "Download pack by specific topic",
        wikiCustomTopicPlaceholder = "E.g. History, Medicine, Science…",
        wikiPacksHeader = "Encyclopedia packs",
        wikiExploreHeader = "Browse Local Wikipedia",
        wikiClearDb = "Clear database",
        wikiSearchPlaceholder = "Search downloaded topics offline…",
        wikiReadyToDownloadSuffix = "articles ready to download",
        wikiArticlesSuffix = "articles",
        wikiDeletePackDesc = "Delete pack",
        wikiUpdateTopicDesc = "Update topic",
        wikiDeleteTopicDesc = "Delete topic",
        wikiTapToInspectHint = "Tap any topic to inspect its full content.",
        memoryTapToInspectHint = "Tap any memory to inspect its full content.",
        todayTab = "Today",
        triadTab = "Triad",
        studioTab = "Studio",
        settingsShort = "Settings",
        connectShort = "Connect",
        tasksSubtitle = "Persistent Engine · Sentinel Governance",
        projectsSubtitle = "Personal workspace · Enoc asks permission before acting",
        docTitleField = "Document title",
        docContentField = "Source text (read-only for Enoc)",
        drawerSearchChats = "Search chats",
        drawerSearchPlaceholder = "Search conversations…",
        drawerArchivedChats = "Archived Chats",
        drawerViewRecent = "View recent",
        drawerArchivedEmpty = "No archived chats yet. Use the (⋮) menu on any conversation to archive it.",
        drawerPinned = "Pinned",
        drawerChats = "Conversations",
        drawerNoResultsPrefix = "No results for",
        drawerStartChatHint = "Start a conversation with Enoc using “New chat”.",
    )

    AppLanguage.PT -> ExtraUiLabels(
        allLabel = "Todos",
        addShort = "Adicionar",
        newShort = "Novo",
        editLabel = "Editar",
        downloadLabel = "Baixar",
        downloadShort = "Baixar",
        updateLabel = "Atualizar",
        importLabel = "Importar",
        uploadingLabel = "Enviando…",
        copyLabel = "Copiar",
        copiedMsg = "Texto copiado",
        activeLabel = "Ativo",
        inactiveLabel = "Pausado",
        lockedReadOnlyBadge = "Salvo · Bloqueado contra alterações acidentais",
        editingUnlockedBadge = "Modo de edição ativo",
        memorySubtitle = "Preferências · Comandos / · Conhecimento local",
        localWikipediaTab = "Wikipédia Local",
        skillsTab = "Habilidades",
        webSearchDefaultTitle = "Busca web ativa por padrão",
        webSearchDefaultDesc = "O Enoc consultará informações ao vivo por padrão ao abrir um chat.",
        aboutMePlaceholder = "Ex.: Sou pesquisador e prefiro respostas claras com rigor nas fontes…",
        responseStylePlaceholder = "Ex.: Estruture com títulos curtos, tom natural e indique o que falta verificar…",
        memoryTitleField = "Título curto",
        memoryContentField = "O que o Enoc deve lembrar?",
        commandTriggerField = "Comando (ex.: /resumo)",
        commandLabelField = "Nome descritivo",
        commandInstructionField = "Instrução que modifica a resposta do Enoc",
        emptyCommandsTitle = "Comandos personalizados /",
        emptyCommandsSubtitle = "Crie comandos como /resumir, /auditar ou /traduzir para mudar o estilo do Enoc.",
        wikiSearchTitle = "Busca do Enoc na Wikipédia Local",
        wikiSearchDesc = "Ativa-se automaticamente sem conexão e fica em espera quando online.",
        wikiStatusDisabled = "Desativada manualmente",
        wikiStatusActiveOffline = "ATIVA automaticamente (offline)",
        wikiStatusStandbyOnline = "Em espera · Online",
        wikiStatusReadyDownload = "Pronta para baixar",
        wikiStatusNoPacks = "Sem pacotes ainda",
        wikiArticlesOnDevice = "artigos no dispositivo",
        wikiDownloading = "Baixando artigos da Wikipédia…",
        wikiCustomTopicTitle = "Baixar pacote por tema específico",
        wikiCustomTopicPlaceholder = "Ex.: História, Medicina, Ciência…",
        wikiPacksHeader = "Pacotes de enciclopédia",
        wikiExploreHeader = "Explorar Wikipédia Local",
        wikiClearDb = "Limpar base",
        wikiSearchPlaceholder = "Buscar temas baixados offline…",
        wikiReadyToDownloadSuffix = "artigos prontos para baixar",
        wikiArticlesSuffix = "artigos",
        wikiDeletePackDesc = "Excluir pacote",
        wikiUpdateTopicDesc = "Atualizar tema",
        wikiDeleteTopicDesc = "Excluir tema",
        wikiTapToInspectHint = "Toque em qualquer tema para inspecionar o conteúdo completo.",
        memoryTapToInspectHint = "Toque em qualquer memória para ver o conteúdo completo.",
        todayTab = "Hoje",
        triadTab = "Tríade",
        studioTab = "Estúdio",
        settingsShort = "Ajustes",
        connectShort = "Conectar",
        tasksSubtitle = "Motor Persistente · Governança Sentinel",
        projectsSubtitle = "Espaço pessoal · O Enoc pede permissão antes de agir",
        docTitleField = "Título do documento",
        docContentField = "Texto fonte (somente leitura para o Enoc)",
        drawerSearchChats = "Buscar chats",
        drawerSearchPlaceholder = "Buscar conversas…",
        drawerArchivedChats = "Chats Arquivados",
        drawerViewRecent = "Ver recentes",
        drawerArchivedEmpty = "Nenhum chat arquivado. Use o menu (⋮) em qualquer conversa para arquivá-la.",
        drawerPinned = "Fixados",
        drawerChats = "Conversas",
        drawerNoResultsPrefix = "Sem resultados para",
        drawerStartChatHint = "Inicie uma conversa com o Enoc usando «Novo chat».",
    )

    AppLanguage.FR -> ExtraUiLabels(
        allLabel = "Tous",
        addShort = "Ajouter",
        newShort = "Nouveau",
        editLabel = "Modifier",
        downloadLabel = "Télécharger",
        downloadShort = "Obtenir",
        updateLabel = "Mettre à jour",
        importLabel = "Importer",
        uploadingLabel = "Envoi…",
        copyLabel = "Copier",
        copiedMsg = "Texte copié",
        activeLabel = "Actif",
        inactiveLabel = "En pause",
        lockedReadOnlyBadge = "Enregistré · Verrouillé contre les modifications accidentelles",
        editingUnlockedBadge = "Mode édition actif",
        memorySubtitle = "Préférences · Commandes / · Savoir local",
        localWikipediaTab = "Wikipédia Local",
        skillsTab = "Compétences",
        webSearchDefaultTitle = "Recherche web active par défaut",
        webSearchDefaultDesc = "Enoc consultera les informations en direct par défaut à l'ouverture d'un chat.",
        aboutMePlaceholder = "Ex. : Je suis chercheur et je préfère des réponses claires avec des sources vérifiées…",
        responseStylePlaceholder = "Ex. : Utilise des titres courts, un ton naturel et signale ce qu'il reste à vérifier…",
        memoryTitleField = "Titre court",
        memoryContentField = "Que doit retenir Enoc ?",
        commandTriggerField = "Commande (ex. : /synthese)",
        commandLabelField = "Nom descriptif",
        commandInstructionField = "Instruction guidant la réponse d'Enoc",
        emptyCommandsTitle = "Commandes personnalisées /",
        emptyCommandsSubtitle = "Créez des commandes comme /resumer, /auditer ou /traduire pour adapter Enoc.",
        wikiSearchTitle = "Recherche d'Enoc dans Wikipédia Local",
        wikiSearchDesc = "S'active automatiquement hors ligne et se met en veille en ligne.",
        wikiStatusDisabled = "Désactivée manuellement",
        wikiStatusActiveOffline = "ACTIVE automatiquement (hors ligne)",
        wikiStatusStandbyOnline = "En veille · En ligne",
        wikiStatusReadyDownload = "Prête à télécharger",
        wikiStatusNoPacks = "Aucun pack",
        wikiArticlesOnDevice = "articles sur l'appareil",
        wikiDownloading = "Téléchargement des articles Wikipédia…",
        wikiCustomTopicTitle = "Télécharger un pack par thème",
        wikiCustomTopicPlaceholder = "Ex. : Histoire, Médecine, Science…",
        wikiPacksHeader = "Packs d'encyclopédie",
        wikiExploreHeader = "Explorer Wikipédia Local",
        wikiClearDb = "Vider la base",
        wikiSearchPlaceholder = "Rechercher des thèmes hors ligne…",
        wikiReadyToDownloadSuffix = "articles prêts à télécharger",
        wikiArticlesSuffix = "articles",
        wikiDeletePackDesc = "Supprimer le pack",
        wikiUpdateTopicDesc = "Mettre à jour le thème",
        wikiDeleteTopicDesc = "Supprimer le thème",
        wikiTapToInspectHint = "Appuyez sur un thème pour lire son contenu complet.",
        memoryTapToInspectHint = "Appuyez sur un souvenir pour voir son contenu complet.",
        todayTab = "Aujourd'hui",
        triadTab = "Triade",
        studioTab = "Studio",
        settingsShort = "Réglages",
        connectShort = "Connecter",
        tasksSubtitle = "Moteur Persistant · Gouvernance Sentinel",
        projectsSubtitle = "Espace personnel · Enoc demande la permission avant d'agir",
        docTitleField = "Titre du document",
        docContentField = "Texte source (lecture seule pour Enoc)",
        drawerSearchChats = "Rechercher des chats",
        drawerSearchPlaceholder = "Rechercher des conversations…",
        drawerArchivedChats = "Chats Archivés",
        drawerViewRecent = "Voir récents",
        drawerArchivedEmpty = "Aucun chat archivé. Utilisez le menu (⋮) sur une conversation pour l'archiver.",
        drawerPinned = "Épinglés",
        drawerChats = "Conversations",
        drawerNoResultsPrefix = "Aucun résultat pour",
        drawerStartChatHint = "Démarrez une conversation avec Enoc via « Nouveau chat ».",
    )
}
