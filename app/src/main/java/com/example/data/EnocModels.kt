package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class EffortLevel {
    FAST,
    BALANCED,
    DEEP;

    companion object {
        fun fromRaw(raw: String?): EffortLevel =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class MemoryCategory {
    PREFERENCE,
    GOAL,
    PROJECT,
    STYLE,
    FACT;

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: PREFERENCE
    }
}

enum class LibraryCategory {
    DOCUMENT,
    RESEARCH,
    NOTES,
    REFERENCE,
    DATASET;

    companion object {
        fun fromRaw(raw: String?): LibraryCategory =
            entries.firstOrNull { it.name == raw } ?: DOCUMENT
    }
}

enum class TaskType {
    ONE_TIME,
    RECURRING,
    MONITOR,
    GOAL;

    companion object {
        fun fromRaw(raw: String?): TaskType =
            entries.firstOrNull { it.name == raw } ?: ONE_TIME
    }
}

enum class TaskRecurrence {
    NONE,
    DAILY,
    WEEKLY;

    companion object {
        fun fromRaw(raw: String?): TaskRecurrence =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class TaskPriority {
    HIGH,
    MEDIUM,
    LOW;

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskStatus {
    PENDING,
    RUNNING,
    AWAITING_APPROVAL,
    COMPLETED,
    PAUSED;

    companion object {
        fun fromRaw(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ConnectorPermission {
    READ_ONLY,
    APPROVAL_REQUIRED,
    DISABLED;

    companion object {
        fun fromRaw(raw: String?): ConnectorPermission =
            entries.firstOrNull { it.name == raw } ?: READ_ONLY
    }
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "settings",
    val userId: String = "",
    val aboutMe: String = "",
    val responseStyle: String = "Responde con tono natural, claro, estructurado y preciso como un asistente experto. Distingue hechos verificados de inferencias cuando sea útil.",
    val epistemologicalMode: Boolean = false,
    val webSearchDefault: Boolean = true,
    val preferredLanguage: String = "ES",
    val totalWebSearches: Long = 0L,
    val totalLibraryQueries: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Nueva conversación",
    val preview: String = "",
    val pinned: Boolean = false,
    val messageCount: Long = 0L,
    val effortLevel: String = EffortLevel.BALANCED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val content: String = "",
    val usedWebSearch: Boolean = false,
    val modelUsed: String = "",
    val latencyMs: Long = 0L,
    val citedSources: List<String> = emptyList(),
    val commandUsed: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = MemoryCategory.PREFERENCE.name,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CustomCommand(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trigger: String = "",
    val label: String = "",
    val instruction: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LibraryDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fileName: String = "",
    val mimeType: String = "text/plain",
    val category: String = LibraryCategory.DOCUMENT.name,
    val content: String = "",
    val wordCount: Long = 0L,
    val readOnly: Boolean = true,
    val enabledForAi: Boolean = true,
    val version: Long = 1L,
    val queryCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PersistentTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val instruction: String = "",
    val taskType: String = TaskType.ONE_TIME.name,
    val recurrence: String = TaskRecurrence.NONE.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.PENDING.name,
    val requiresApproval: Boolean = false,
    val scheduledAtMillis: Long = 0L,
    val progressPercent: Long = 0L,
    val lastResult: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ApiConnector(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val endpointUrl: String = "",
    val method: String = "GET",
    val permissionMode: String = ConnectorPermission.READ_ONLY.name,
    val lastStatus: String = "Sin probar",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actionType: String = "CHAT",
    val summary: String = "",
    val status: String = "COMPLETED",
    val latencyMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class ProjectPageStatus(val labelEs: String) {
    ACTIVE("Activo"),
    IN_PROGRESS("En progreso"),
    COMPLETED("Completado"),
    ARCHIVED("Archivado");

    companion object {
        fun fromRaw(raw: String?): ProjectPageStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class ProjectCoverTheme(val labelEs: String) {
    OBSIDIAN_GOLD("Oro Antiguo"),
    ROYAL_SILVER("Plata Antigua"),
    EMERALD_INK("Esmeralda"),
    CRIMSON_BRONZE("Bronce Carmesí"),
    MIDNIGHT_SLATE("Pizarra Nocturna"),
    CUSTOM_IMAGE("Imagen Propia");

    companion object {
        fun fromRaw(raw: String?): ProjectCoverTheme =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OBSIDIAN_GOLD
    }
}

enum class ProjectIconType(val labelEs: String) {
    FOLDER("Proyecto"),
    BOOK("Investigación"),
    ROCKET("Lanzamiento"),
    LIGHTBULB("Ideas"),
    CODE("Desarrollo"),
    DOCUMENT("Documento"),
    STAR("Destacado"),
    ARCHIVE("Archivo"),
    MIC("Transcripción"),
    TARGET("Meta");

    companion object {
        fun fromRaw(raw: String?): ProjectIconType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FOLDER
    }
}

@Keep
@IgnoreExtraProperties
data class ProjectPage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val parentId: String = "",
    val title: String = "",
    val iconName: String = ProjectIconType.FOLDER.name,
    val coverTheme: String = ProjectCoverTheme.OBSIDIAN_GOLD.name,
    val coverImagePath: String = "",
    val status: String = ProjectPageStatus.ACTIVE.name,
    val progressPercent: Long = 0L,
    val tags: List<String> = emptyList(),
    val content: String = "",
    val pinned: Boolean = false,
    val attachmentsJson: String = "[]",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class EnocProjectActionType(val labelEs: String, val isDestructive: Boolean = false) {
    CREATE_PAGE("Crear página / subpágina"),
    EDIT_PAGE("Editar página"),
    APPEND_TRANSCRIPTION("Transcribir en página"),
    DUPLICATE_PAGE("Duplicar página"),
    DELETE_PAGE("Eliminar página", isDestructive = true),
    UPDATE_COVER("Cambiar / generar portada"),
    ATTACH_GENERATED_FILE("Elaborar y adjuntar archivo"),
    ATTACH_USER_FILE("Adjuntar archivo a página"),
}

data class ProjectActionProposal(
    val id: String = java.util.UUID.randomUUID().toString(),
    val actionType: EnocProjectActionType,
    val summaryTitle: String,
    val humanExplanation: String,
    val originalInstruction: String,
    val targetPageId: String = "",
    val targetPageTitle: String = "",
    val parentPageId: String = "",
    val proposedTitle: String = "",
    val proposedContent: String = "",
    val proposedIcon: ProjectIconType = ProjectIconType.FOLDER,
    val proposedCoverTheme: ProjectCoverTheme = ProjectCoverTheme.OBSIDIAN_GOLD,
    val proposedStatus: ProjectPageStatus = ProjectPageStatus.ACTIVE,
    val proposedProgress: Long = 0L,
    val proposedTags: List<String> = emptyList(),
    val artifactFormat: String = "", // PDF, DOCUMENT, ZIP, IMAGE
    val imagePrompt: String = "",
    val pendingUserAttachmentUri: String = "",
    val pendingCoverImageUri: String = "",
    val includeSubpagesOnDelete: Boolean = true,
)

