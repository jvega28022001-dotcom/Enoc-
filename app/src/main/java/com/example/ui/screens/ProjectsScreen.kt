package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ProjectMediaStore
import com.example.data.EnocProjectActionType
import com.example.data.ProjectActionProposal
import com.example.data.ProjectCoverTheme
import com.example.data.ProjectIconType
import com.example.data.ProjectPage
import com.example.data.ProjectPageStatus
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.displayLabel
import com.example.i18n.extraLabelsFor
import com.example.viewmodel.EnocViewModel

@Composable
fun ProjectsScreen(
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
) {
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
    val pagesState by viewModel.projectPagesState.collectAsStateWithLifecycle()
    val activePageId by viewModel.activeProjectPageId.collectAsStateWithLifecycle()
    val isPlanning by viewModel.isPlanningProjectAction.collectAsStateWithLifecycle()

    val allPages = (pagesState as? UiState.Success)?.data.orEmpty()
    val activePage = remember(activePageId, allPages) {
        activePageId?.let { id -> allPages.firstOrNull { it.id == id } }
    }

    if (activePage != null) {
        ProjectPageDetailView(
            page = activePage,
            allPages = allPages,
            viewModel = viewModel,
            currentLanguage = currentLanguage,
            isPlanningAction = isPlanning,
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf<ProjectPageStatus?>(null) }
    var enocCommand by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filteredPages = remember(allPages, searchQuery, selectedStatus) {
        val q = searchQuery.trim().lowercase()
        val baseList = if (q.isBlank()) {
            allPages.filter { it.parentId.isBlank() || allPages.none { p -> p.id == it.parentId } }
        } else {
            allPages.filter { page ->
                page.title.lowercase().contains(q) ||
                    page.content.lowercase().contains(q) ||
                    page.tags.any { it.lowercase().contains(q) }
            }
        }
        val statusFiltered = if (selectedStatus == null) {
            baseList
        } else {
            baseList.filter { it.status == selectedStatus?.name }
        }
        statusFiltered.sortedWith(compareByDescending<ProjectPage> { it.pinned }.thenBy { it.title.lowercase() })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Editorial Workspace Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = com.example.core.EnocNavDestination.PROJECTS.displayLabel(currentLanguage),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = extra.projectsSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Button(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("projects_new_page_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Nueva página", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Nueva")
            }
        }

        // Enoc Command Hub (Always opens Sentinel Aceptar / Denegar before doing anything)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = enocCommand,
                        onValueChange = { enocCommand = it },
                        placeholder = {
                            Text(
                                text = "Indica a Enoc crear, editar, duplicar, transcribir o eliminar…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Ordenar a Enoc",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("projects_enoc_command_input"),
                    )
                    Surface(
                        onClick = {
                            val cmd = enocCommand.trim()
                            if (cmd.isNotBlank() && !isPlanning) {
                                enocCommand = ""
                                viewModel.requestEnocProjectAction(
                                    instruction = cmd,
                                    currentPage = null,
                                    language = currentLanguage,
                                )
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("projects_enoc_command_send"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isPlanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Enviar orden a Enoc",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "Crear proyecto nuevo" to "Crea una nueva página de proyecto bien estructurada con objetivos e hitos",
                        "Página de transcripciones" to "Crea una página llamada Notas y Transcripciones lista para dictados",
                        "Plan semanal" to "Crea una página de Plan Semanal con lista de tareas prioritarias",
                    ).forEach { (chipLabel, prompt) ->
                        AssistChip(
                            onClick = {
                                if (!isPlanning) {
                                    viewModel.requestEnocProjectAction(
                                        instruction = prompt,
                                        currentPage = null,
                                        language = currentLanguage,
                                    )
                                }
                            },
                            label = { Text(chipLabel) },
                        )
                    }
                }
            }
        }

        // Instant Search & Status Filter
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar páginas, subpáginas o etiquetas…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Buscar") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("projects_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedStatus == null,
                onClick = { selectedStatus = null },
                label = { Text("Todos (${allPages.size})") },
            )
            ProjectPageStatus.entries.forEach { st ->
                FilterChip(
                    selected = selectedStatus == st,
                    onClick = { selectedStatus = if (selectedStatus == st) null else st },
                    label = { Text(st.labelEs) },
                )
            }
        }

        // Workspace List
        when (pagesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = (pagesState as UiState.Error).message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            is UiState.Success -> {
                if (filteredPages.isEmpty()) {
                    ProjectsEmptyState(
                        hasAnyPages = allPages.isNotEmpty(),
                        onCreateFirst = { showCreateDialog = true },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(filteredPages, key = { it.id }) { page ->
                            val subCount = allPages.count { it.parentId == page.id }
                            val attCount = ProjectMediaStore.parseAttachments(page.attachmentsJson).size
                            ProjectWorkspaceCard(
                                page = page,
                                subpageCount = subCount,
                                attachmentCount = attCount,
                                onClick = { viewModel.openProjectPage(page.id) },
                                onRequestDelete = {
                                    viewModel.proposeProjectActionDirectly(
                                        ProjectActionProposal(
                                            actionType = EnocProjectActionType.DELETE_PAGE,
                                            summaryTitle = "Eliminar «${page.title}»",
                                            humanExplanation = buildString {
                                                append("Se eliminará la página «${page.title}»")
                                                if (subCount > 0) append(" junto con $subCount subpágina(s)")
                                                append(" y sus archivos locales asociados.")
                                            },
                                            originalInstruction = "Eliminar página ${page.title}",
                                            targetPageId = page.id,
                                            targetPageTitle = page.title,
                                        )
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectPageDialog(
            parentTitle = null,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, icon, cover, content, tags ->
                showCreateDialog = false
                viewModel.createProjectPageDirect(
                    parentId = "",
                    title = title,
                    iconType = icon,
                    coverTheme = cover,
                    content = content,
                    tags = tags,
                )
            },
        )
    }
}

@Composable
private fun ProjectWorkspaceCard(
    page: ProjectPage,
    subpageCount: Int,
    attachmentCount: Int,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val status = ProjectPageStatus.fromRaw(page.status)
    val statusColor = projectStatusColor(status)
    val coverBitmap = remember(page.coverImagePath) {
        ProjectMediaStore.loadBitmapOrNull(page.coverImagePath, maxSize = 600)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("project_page_card_${page.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cover Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(projectCoverBrush(ProjectCoverTheme.fromRaw(page.coverTheme))),
                    )
                }

                if (page.pinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Fijado",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = projectIconVector(ProjectIconType.fromRaw(page.iconName)),
                        contentDescription = page.title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = status.labelEs,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (page.content.isNotBlank()) {
                    Text(
                        text = page.content.replace(Regex("[#>*`\\-]+"), " ").trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                LinearProgressIndicator(
                    progress = { (page.progressPercent.coerceIn(0L, 100L) / 100f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${page.progressPercent}% completado",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Filled.AccountTree,
                            contentDescription = "Subpáginas",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "$subpageCount sub",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachFile,
                            contentDescription = "Archivos",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "$attachmentCount archivos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.testTag("delete_project_page_button_${page.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Solicitar eliminar página",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsEmptyState(
    hasAnyPages: Boolean,
    onCreateFirst: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.FolderSpecial,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = if (hasAnyPages) "Sin coincidencias en tu búsqueda" else "Tu espacio de Proyectos está listo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (hasAnyPages) {
                    "Prueba con otro término o limpia el filtro de estado."
                } else {
                    "Crea páginas y subpáginas simples sin configuraciones complejas, adjunta portadas, imágenes, PDFs o ZIPs, transcribe voz o archivos, y deja que Enoc lo administre siempre bajo tu permiso Aceptar / Denegar."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasAnyPages) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onCreateFirst,
                    modifier = Modifier.testTag("projects_empty_create_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Crear primera página")
                }
            }
        }
    }
}
