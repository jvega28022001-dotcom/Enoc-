package com.example.viewmodel

import android.content.Context
import android.net.Uri
import com.example.core.ArtifactGenerator
import com.example.core.ProjectAttachmentMeta
import com.example.core.ProjectMediaStore
import com.example.data.EnocAiService
import com.example.data.EnocProjectActionType
import com.example.data.EnocRepository
import com.example.data.MemoryItem
import com.example.data.ProjectActionProposal
import com.example.data.ProjectCoverTheme
import com.example.data.ProjectPage
import com.example.data.UserSettings
import com.example.i18n.AppLanguage
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ProjectExecutionOutcome(
    val summaryMessage: String,
    val navigateToPageId: String? = null,
    val clearedDeletedPage: Boolean = false,
)

/**
 * Executes an explicitly user-approved ProjectActionProposal on Firestore + local offline media vault.
 * Never invoked unless the user taps "Aceptar" in the Sentinel Permission Dialog.
 */
object ProjectActionExecutor {

    suspend fun execute(
        context: Context,
        userId: String,
        proposal: ProjectActionProposal,
        allPages: List<ProjectPage>,
        repository: EnocRepository,
        aiService: EnocAiService,
        language: AppLanguage,
        settings: UserSettings,
        activeMemories: List<MemoryItem>,
    ): Result<ProjectExecutionOutcome> = runCatching {
        val target = allPages.firstOrNull { it.id == proposal.targetPageId }

        when (proposal.actionType) {
            EnocProjectActionType.CREATE_PAGE -> {
                val newId = repository.createProjectPage(
                    userId = userId,
                    parentId = proposal.parentPageId,
                    title = proposal.proposedTitle,
                    iconType = proposal.proposedIcon,
                    coverTheme = proposal.proposedCoverTheme,
                    status = proposal.proposedStatus,
                    progressPercent = proposal.proposedProgress,
                    tags = proposal.proposedTags,
                    content = proposal.proposedContent,
                ).getOrThrow()
                val label = if (proposal.parentPageId.isNotBlank()) "Subpágina creada" else "Página creada"
                ProjectExecutionOutcome(
                    summaryMessage = "$label por Enoc: ${proposal.proposedTitle}",
                    navigateToPageId = newId,
                )
            }

            EnocProjectActionType.EDIT_PAGE -> {
                val page = target ?: throw IllegalStateException("No se encontró la página objetivo para editar.")
                repository.updateProjectPage(
                    userId = userId,
                    pageId = page.id,
                    title = proposal.proposedTitle.ifBlank { page.title },
                    iconType = proposal.proposedIcon,
                    status = proposal.proposedStatus,
                    progressPercent = proposal.proposedProgress,
                    tags = proposal.proposedTags.ifEmpty { page.tags },
                    content = proposal.proposedContent.ifBlank { page.content },
                ).getOrThrow()
                ProjectExecutionOutcome(
                    summaryMessage = "Página actualizada por Enoc: ${proposal.proposedTitle.ifBlank { page.title }}",
                    navigateToPageId = page.id,
                )
            }

            EnocProjectActionType.APPEND_TRANSCRIPTION -> {
                val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                val block = "\n\n---\n### Transcripción ($stamp)\n${proposal.proposedContent}"
                if (target != null) {
                    val merged = (target.content.trimEnd() + block).trim()
                    repository.updateProjectPage(
                        userId = userId,
                        pageId = target.id,
                        content = merged,
                    ).getOrThrow()
                    ProjectExecutionOutcome(
                        summaryMessage = "Transcripción añadida a \"${target.title}\"",
                        navigateToPageId = target.id,
                    )
                } else {
                    val newId = repository.createProjectPage(
                        userId = userId,
                        parentId = proposal.parentPageId,
                        title = proposal.proposedTitle.ifBlank { "Transcripción ($stamp)" },
                        iconType = proposal.proposedIcon,
                        coverTheme = proposal.proposedCoverTheme,
                        content = block.trimStart('-', '\n'),
                        tags = (proposal.proposedTags + "transcripcion").distinct().take(10),
                    ).getOrThrow()
                    ProjectExecutionOutcome(
                        summaryMessage = "Nueva página con transcripción creada por Enoc",
                        navigateToPageId = newId,
                    )
                }
            }

            EnocProjectActionType.DUPLICATE_PAGE -> {
                val page = target ?: throw IllegalStateException("No se encontró la página a duplicar.")
                val copiedAttachments = ProjectMediaStore.duplicateAttachments(
                    context = context,
                    originals = ProjectMediaStore.parseAttachments(page.attachmentsJson),
                )
                val copiedCover = ProjectMediaStore.duplicateCover(context, page.coverImagePath)
                val copyTitle = proposal.proposedTitle.ifBlank { "${page.title} (Copia)" }
                val newId = repository.createProjectPage(
                    userId = userId,
                    parentId = page.parentId,
                    title = copyTitle,
                    iconType = com.example.data.ProjectIconType.fromRaw(page.iconName),
                    coverTheme = ProjectCoverTheme.fromRaw(page.coverTheme),
                    coverImagePath = copiedCover,
                    status = com.example.data.ProjectPageStatus.fromRaw(page.status),
                    progressPercent = page.progressPercent,
                    tags = page.tags,
                    content = page.content,
                    pinned = false,
                    attachmentsJson = ProjectMediaStore.serializeAttachments(copiedAttachments),
                ).getOrThrow()
                ProjectExecutionOutcome(
                    summaryMessage = "Página duplicada por Enoc: $copyTitle",
                    navigateToPageId = newId,
                )
            }

            EnocProjectActionType.DELETE_PAGE -> {
                val page = target ?: throw IllegalStateException("No se encontró la página a eliminar.")
                val toDelete = collectPageTree(page, allPages)
                toDelete.forEach { item ->
                    val atts = ProjectMediaStore.parseAttachments(item.attachmentsJson)
                    ProjectMediaStore.deleteLocalFiles(item.coverImagePath, atts)
                    repository.deleteProjectPage(userId, item.id).getOrThrow()
                }
                val extraCount = (toDelete.size - 1).coerceAtLeast(0)
                val extraSuffix = if (extraCount > 0) " y $extraCount subpágina(s)" else ""
                ProjectExecutionOutcome(
                    summaryMessage = "Enoc eliminó \"${page.title}\"$extraSuffix",
                    navigateToPageId = page.parentId.takeIf { it.isNotBlank() && allPages.any { p -> p.id == it } },
                    clearedDeletedPage = true,
                )
            }

            EnocProjectActionType.UPDATE_COVER -> {
                val page = target ?: throw IllegalStateException("Abre o indica la página cuya portada deseas cambiar.")
                if (proposal.pendingCoverImageUri.isNotBlank()) {
                    val savedPath = ProjectMediaStore.saveCoverFromUri(context, Uri.parse(proposal.pendingCoverImageUri)).getOrThrow()
                    repository.updateProjectPage(
                        userId = userId,
                        pageId = page.id,
                        coverTheme = ProjectCoverTheme.CUSTOM_IMAGE,
                        coverImagePath = savedPath,
                    ).getOrThrow()
                    ProjectExecutionOutcome("Portada personalizada aplicada a \"${page.title}\"", page.id)
                } else if (proposal.proposedCoverTheme == ProjectCoverTheme.CUSTOM_IMAGE && proposal.imagePrompt.isNotBlank()) {
                    val imgRes = aiService.generateImage(proposal.imagePrompt)
                    val savedPath = ProjectMediaStore.saveCoverBitmap(context, imgRes.bitmap).getOrThrow()
                    repository.updateProjectPage(
                        userId = userId,
                        pageId = page.id,
                        coverTheme = ProjectCoverTheme.CUSTOM_IMAGE,
                        coverImagePath = savedPath,
                    ).getOrThrow()
                    ProjectExecutionOutcome("Portada IA generada y aplicada a \"${page.title}\"", page.id)
                } else {
                    repository.updateProjectPage(
                        userId = userId,
                        pageId = page.id,
                        coverTheme = proposal.proposedCoverTheme,
                        coverImagePath = "",
                    ).getOrThrow()
                    ProjectExecutionOutcome("Tema de portada actualizado a ${proposal.proposedCoverTheme.labelEs}", page.id)
                }
            }

            EnocProjectActionType.ATTACH_USER_FILE -> {
                val page = target ?: throw IllegalStateException("Indica una página de destino para adjuntar el archivo.")
                val uriStr = proposal.pendingUserAttachmentUri
                require(uriStr.isNotBlank()) { "No se proporcionó ningún archivo para adjuntar." }
                val meta = ProjectMediaStore.importAttachmentFromUri(context, Uri.parse(uriStr)).getOrThrow()
                val existing = ProjectMediaStore.parseAttachments(page.attachmentsJson)
                val updated = listOf(meta) + existing
                repository.updateProjectPage(
                    userId = userId,
                    pageId = page.id,
                    attachmentsJson = ProjectMediaStore.serializeAttachments(updated),
                ).getOrThrow()
                ProjectExecutionOutcome("Archivo \"${meta.fileName}\" adjuntado a \"${page.title}\"", page.id)
            }

            EnocProjectActionType.ATTACH_GENERATED_FILE -> {
                val page = target ?: run {
                    val newId = repository.createProjectPage(
                        userId = userId,
                        parentId = proposal.parentPageId,
                        title = proposal.proposedTitle.ifBlank { "Proyecto Enoc" },
                        iconType = proposal.proposedIcon,
                        coverTheme = proposal.proposedCoverTheme,
                        content = proposal.proposedContent,
                    ).getOrThrow()
                    ProjectPage(
                        id = newId,
                        userId = userId,
                        title = proposal.proposedTitle.ifBlank { "Proyecto Enoc" },
                        content = proposal.proposedContent,
                    )
                }

                val format = proposal.artifactFormat.uppercase(Locale.ROOT).ifBlank { "PDF" }
                val bodyForArtifact = proposal.proposedContent.ifBlank { page.content }.ifBlank { proposal.originalInstruction }

                val newMeta: ProjectAttachmentMeta = when (format) {
                    "IMAGE" -> {
                        val imgRes = aiService.generateImage(
                            promptText = proposal.imagePrompt.ifBlank { proposal.originalInstruction }
                        )
                        val artifact = ArtifactGenerator.saveGeneratedImage(
                            context = context,
                            conversationId = "project_${page.id}",
                            title = proposal.proposedTitle.ifBlank { page.title },
                            bitmap = imgRes.bitmap,
                        )
                        ProjectMediaStore.fromGeneratedArtifact(artifact, "Imagen generada por Enoc")
                    }
                    "ZIP" -> {
                        val spec = aiService.generateZipBundleFiles(
                            promptText = "${proposal.originalInstruction}\n\nContexto de la página \"${page.title}\":\n${page.content.take(4000)}",
                            attachments = emptyList(),
                            language = language,
                            settings = settings,
                            activeMemories = activeMemories,
                        )
                        val byteEntries = spec.files.map { (name, text) ->
                            name to text.toByteArray(StandardCharsets.UTF_8)
                        }
                        val artifact = ArtifactGenerator.createZipFromFiles(
                            context = context,
                            conversationId = "project_${page.id}",
                            title = spec.bundleTitle,
                            files = byteEntries,
                        )
                        ProjectMediaStore.fromGeneratedArtifact(artifact, spec.summary)
                    }
                    "DOCUMENT" -> {
                        val artifact = ArtifactGenerator.createDocument(
                            context = context,
                            conversationId = "project_${page.id}",
                            title = proposal.proposedTitle.ifBlank { page.title },
                            bodyText = bodyForArtifact,
                            extension = "md",
                            sources = listOf("Proyecto Enoc: ${page.title}"),
                        )
                        ProjectMediaStore.fromGeneratedArtifact(artifact, bodyForArtifact.take(400))
                    }
                    else -> {
                        val artifact = ArtifactGenerator.createPdf(
                            context = context,
                            conversationId = "project_${page.id}",
                            title = proposal.proposedTitle.ifBlank { page.title },
                            bodyText = bodyForArtifact,
                            sources = listOf("Proyecto Enoc: ${page.title}"),
                        )
                        ProjectMediaStore.fromGeneratedArtifact(artifact, bodyForArtifact.take(400))
                    }
                }

                val existing = ProjectMediaStore.parseAttachments(page.attachmentsJson)
                val updated = listOf(newMeta) + existing
                repository.updateProjectPage(
                    userId = userId,
                    pageId = page.id,
                    attachmentsJson = ProjectMediaStore.serializeAttachments(updated),
                ).getOrThrow()

                ProjectExecutionOutcome(
                    summaryMessage = "Archivo ${newMeta.fileName} elaborado y adjuntado a \"${page.title}\"",
                    navigateToPageId = page.id,
                )
            }
        }
    }

    fun collectPageTree(root: ProjectPage, allPages: List<ProjectPage>): List<ProjectPage> {
        val result = mutableListOf<ProjectPage>()
        val visited = mutableSetOf<String>()
        fun dfs(node: ProjectPage) {
            if (!visited.add(node.id)) return
            result.add(node)
            allPages.filter { it.parentId == node.id }.forEach { dfs(it) }
        }
        dfs(root)
        return result
    }
}
