package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ArtifactGenerator
import com.example.core.DocumentExtractor
import com.example.core.ProjectMediaStore
import com.example.data.EnocProjectActionType
import com.example.data.ProjectActionProposal
import com.example.data.ProjectCoverTheme
import com.example.data.ProjectIconType
import com.example.data.ProjectPage
import com.example.data.ProjectPageStatus
import com.example.i18n.AppLanguage
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ProjectPageDetailView(
    page: ProjectPage,
    allPages: List<ProjectPage>,
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
    isPlanningAction: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var titleText by remember(page.id) { mutableStateOf(page.title) }
    var contentText by remember(page.id) { mutableStateOf(page.content) }
    var statusState by remember(page.id) { mutableStateOf(ProjectPageStatus.fromRaw(page.status)) }
    var progressFloat by remember(page.id) { mutableFloatStateOf(page.progressPercent.toFloat()) }
    var isPreviewMode by remember(page.id) { mutableStateOf(false) }
    var enocInstruction by remember(page.id) { mutableStateOf("") }

    var showCoverDialog by remember { mutableStateOf(false) }
    var showCreateSubpageDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    // Keep editor synced when Enoc edits the page after user approves!
    LaunchedEffect(page.title, page.content, page.status, page.progressPercent) {
        titleText = page.title
        contentText = page.content
        statusState = ProjectPageStatus.fromRaw(page.status)
        progressFloat = page.progressPercent.toFloat()
    }

    val hasUnsavedChanges = titleText != page.title ||
        contentText != page.content ||
        statusState.name != page.status ||
        progressFloat.toLong() != page.progressPercent

    BackHandler {
        viewModel.navigateUpInProjects()
    }

    val breadcrumbs = remember(page.id, allPages) {
        val chain = mutableListOf<ProjectPage>()
        var cursor: ProjectPage? = page
        var guard = 0
        while (cursor != null && guard < 8) {
            chain.add(cursor)
            val parentId = cursor.parentId
            cursor = if (parentId.isBlank()) null else allPages.firstOrNull { it.id == parentId }
            guard++
        }
        chain.reversed()
    }
    val subpages = remember(page.id, allPages) {
        allPages.filter { it.parentId == page.id }
    }
    val attachments = remember(page.attachmentsJson) {
        ProjectMediaStore.parseAttachments(page.attachmentsJson)
    }
    val coverBitmap = remember(page.coverImagePath) {
        ProjectMediaStore.loadBitmapOrNull(page.coverImagePath, maxSize = 1200)
    }

    // Zero-permission Photo Picker for custom cover
    val coverPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setProjectCoverFromUri(page, uri)
        }
    }

    // Zero-permission Photo Picker for page image attachments
    val attachImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachUserFileDirect(page, uri)
        }
    }

    // SAF OpenDocument for PDF, ZIP, Word, TXT, MD, CSV, JSON
    val attachDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachUserFileDirect(page, uri)
        }
    }

    // SAF OpenDocument for File Transcription via Enoc (gated by Aceptar / Denegar!)
    val transcribeFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val extracted = DocumentExtractor.extractChatAttachment(context, uri)
                extracted.onSuccess { chatAtt ->
                    val text = chatAtt.extractedText.ifBlank {
                        "Archivo seleccionado: ${chatAtt.fileName} (${chatAtt.mimeType})"
                    }
                    viewModel.requestEnocProjectAction(
                        instruction = "Transcribe y estructura la información del archivo '${chatAtt.fileName}' dentro de la página '${page.title}'.",
                        currentPage = page,
                        language = currentLanguage,
                        attachedSourceText = text.take(8000),
                    )
                }.onFailure { err ->
                    viewModel.showMessage(err.localizedMessage ?: "No se pudo leer el archivo para transcribir")
                }
            }
        }
    }

    // Zero-permission system voice dictation
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                viewModel.appendVoiceTranscriptionDirect(page, spoken)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Breadcrumb & Actions Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { viewModel.navigateUpInProjects() },
                    modifier = Modifier.testTag("project_detail_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                    )
                }

                Text(
                    text = breadcrumbs.joinToString(" › ") { it.title },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (hasUnsavedChanges) {
                    TextButton(
                        onClick = {
                            viewModel.updateProjectPageDirect(
                                pageId = page.id,
                                title = titleText.trim().ifBlank { page.title },
                                content = contentText,
                                status = statusState,
                                progressPercent = progressFloat.toLong(),
                            )
                        },
                        modifier = Modifier.testTag("project_save_button"),
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Guardar", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Guardar", fontWeight = FontWeight.Bold)
                    }
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("project_more_menu_button"),
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Opciones de página")
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (page.pinned) "Desfijar página" else "Fijar arriba") },
                            leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.updateProjectPageDirect(pageId = page.id, pinned = !page.pinned, silent = true)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicar página") },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.duplicateProjectPageDirect(page)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Eliminar página") },
                            leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.proposeProjectActionDirectly(
                                    ProjectActionProposal(
                                        actionType = EnocProjectActionType.DELETE_PAGE,
                                        summaryTitle = "Eliminar «${page.title}»",
                                        humanExplanation = buildString {
                                            val nested = allPages.count { it.parentId == page.id }
                                            append("Se eliminará esta página")
                                            if (nested > 0) append(" junto con $nested subpágina(s)")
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

        // Scrollable Notion-style Canvas
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // Cover Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap.asImageBitmap(),
                        contentDescription = "Portada del proyecto",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                )
                            ),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(projectCoverBrush(ProjectCoverTheme.fromRaw(page.coverTheme))),
                    )
                }

                Surface(
                    onClick = { showCoverDialog = true },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .testTag("change_cover_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = "Cambiar portada",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Portada",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Editable Title
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text("Título de la página") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    leadingIcon = {
                        Icon(
                            imageVector = projectIconVector(ProjectIconType.fromRaw(page.iconName)),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_title_field"),
                )

                // Status & Progress Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProjectPageStatus.entries.forEach { st ->
                        FilterChip(
                            selected = statusState == st,
                            onClick = {
                                statusState = st
                                viewModel.updateProjectPageDirect(pageId = page.id, status = st, silent = true)
                            },
                            label = { Text(st.labelEs) },
                        )
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Progreso del proyecto",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${progressFloat.toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Slider(
                        value = progressFloat,
                        onValueChange = { progressFloat = it },
                        onValueChangeFinished = {
                            viewModel.updateProjectPageDirect(
                                pageId = page.id,
                                progressPercent = progressFloat.toLong(),
                                silent = true,
                            )
                        },
                        valueRange = 0f..100f,
                        steps = 9,
                    )
                }

                // Quick Block & Transcription Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Dicta información para transcribir en «${page.title}»")
                            }
                            runCatching { speechLauncher.launch(intent) }.onFailure {
                                viewModel.showMessage("El dictado de voz del sistema no está disponible en este dispositivo.")
                            }
                        },
                        label = { Text("Dictar voz") },
                        leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("project_voice_dictate_chip"),
                    )
                    AssistChip(
                        onClick = { transcribeFilePicker.launch(arrayOf("*/*")) },
                        label = { Text("Transcribir archivo") },
                        leadingIcon = { Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("project_transcribe_file_chip"),
                    )
                    AssistChip(
                        onClick = { contentText = (contentText.trimEnd() + "\n\n## Nueva sección\n").trimStart() },
                        label = { Text("Título") },
                        leadingIcon = { Icon(Icons.Filled.Title, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    AssistChip(
                        onClick = { contentText = (contentText.trimEnd() + "\n- [ ] Nueva tarea").trimStart() },
                        label = { Text("Checklist") },
                        leadingIcon = { Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    AssistChip(
                        onClick = { contentText = (contentText.trimEnd() + "\n> Nota destacada: ").trimStart() },
                        label = { Text("Cita") },
                        leadingIcon = { Icon(Icons.Filled.FormatQuote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    AssistChip(
                        onClick = { isPreviewMode = !isPreviewMode },
                        label = { Text(if (isPreviewMode) "Editar" else "Lectura") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isPreviewMode) Icons.Filled.Edit else Icons.Filled.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }

                // Page Body Editor / Preview
                if (isPreviewMode) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = contentText.ifBlank { "Esta página aún no tiene contenido. Toca «Editar» o pide a Enoc que redacte por ti." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = contentText,
                        onValueChange = { contentText = it },
                        label = { Text("Contenido, bloques y transcripciones") },
                        placeholder = { Text("Escribe libremente, usa dictado por voz o indica a Enoc qué crear o editar…") },
                        minLines = 7,
                        maxLines = 20,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("project_content_editor"),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Subpages Hierarchy
                ProjectSubpagesSection(
                    subpages = subpages,
                    allPages = allPages,
                    onOpenSubpage = { viewModel.openProjectPage(it) },
                    onCreateSubpage = { showCreateSubpageDialog = true },
                    onRequestDeleteSubpage = { child ->
                        val grandCount = allPages.count { it.parentId == child.id }
                        viewModel.proposeProjectActionDirectly(
                            ProjectActionProposal(
                                actionType = EnocProjectActionType.DELETE_PAGE,
                                summaryTitle = "Eliminar subpágina «${child.title}»",
                                humanExplanation = buildString {
                                    append("Se eliminará la subpágina «${child.title}»")
                                    if (grandCount > 0) append(" junto con $grandCount subpágina(s) anidadas")
                                    append(" y sus archivos locales asociados.")
                                },
                                originalInstruction = "Eliminar subpágina ${child.title}",
                                targetPageId = child.id,
                                targetPageTitle = child.title,
                            )
                        )
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Attachments Vault
                ProjectAttachmentsSection(
                    attachments = attachments,
                    onAttachImage = {
                        attachImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onAttachFile = { attachDocPicker.launch(arrayOf("*/*")) },
                    onAskEnocGenerate = { format ->
                        viewModel.proposeProjectActionDirectly(
                            ProjectActionProposal(
                                actionType = EnocProjectActionType.ATTACH_GENERATED_FILE,
                                summaryTitle = "Elaborar y adjuntar $format en «${page.title}»",
                                humanExplanation = "Enoc elaborará un archivo $format basado en esta página y lo adjuntará automáticamente aquí.",
                                originalInstruction = "Elabora un $format completo de la página ${page.title} y adjúntalo aquí",
                                targetPageId = page.id,
                                targetPageTitle = page.title,
                                proposedTitle = page.title,
                                proposedContent = contentText.ifBlank { "Resumen estructurado del proyecto ${page.title}" },
                                artifactFormat = format,
                                imagePrompt = "Ilustración editorial profesional para el proyecto ${page.title} en estética negro carbón, gris pizarra y blanco minimalista",
                            )
                        )
                    },
                    onOpenAttachment = { meta ->
                        val ok = ArtifactGenerator.openArtifact(context, ProjectMediaStore.toGeneratedArtifact(meta))
                        if (!ok) viewModel.showMessage("No se encontró una app para abrir ${meta.fileName}")
                    },
                    onShareAttachment = { meta ->
                        ArtifactGenerator.shareArtifact(context, ProjectMediaStore.toGeneratedArtifact(meta))
                    },
                    onTranscribeAttachment = { meta ->
                        viewModel.requestEnocProjectAction(
                            instruction = "Transcribe y organiza en la página '${page.title}' la información extraída de '${meta.fileName}'.",
                            currentPage = page,
                            language = currentLanguage,
                            attachedSourceText = meta.extractedPreview,
                        )
                    },
                    onRemoveAttachment = { meta ->
                        viewModel.removeProjectAttachment(page, meta.id)
                    },
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Bottom Sticky "Ordenar a Enoc" Bar (always requests Aceptar / Denegar permission!)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Enoc Administrador",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                OutlinedTextField(
                    value = enocInstruction,
                    onValueChange = { enocInstruction = it },
                    placeholder = {
                        Text(
                            text = "Pide a Enoc editar, crear subpágina, duplicar, generar PDF/ZIP…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("project_detail_enoc_input"),
                )
                Surface(
                    onClick = {
                        val cmd = enocInstruction.trim()
                        if (cmd.isNotBlank() && !isPlanningAction) {
                            enocInstruction = ""
                            viewModel.requestEnocProjectAction(
                                instruction = cmd,
                                currentPage = page.copy(title = titleText, content = contentText),
                                language = currentLanguage,
                            )
                        }
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("project_detail_enoc_send"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isPlanningAction) {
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
        }
    }

    if (showCoverDialog) {
        ProjectCoverPickerDialog(
            currentTheme = ProjectCoverTheme.fromRaw(page.coverTheme),
            onDismiss = { showCoverDialog = false },
            onSelectTheme = { theme ->
                viewModel.updateProjectPageDirect(
                    pageId = page.id,
                    coverTheme = theme,
                    coverImagePath = "",
                )
            },
            onPickPhotoFromGallery = {
                coverPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onAskEnocGenerateCover = { prompt ->
                viewModel.proposeProjectActionDirectly(
                    ProjectActionProposal(
                        actionType = EnocProjectActionType.UPDATE_COVER,
                        summaryTitle = "Generar portada IA para «${page.title}»",
                        humanExplanation = "Enoc generará una portada personalizada con IA y la aplicará a esta página.",
                        originalInstruction = "Generar portada IA: $prompt",
                        targetPageId = page.id,
                        targetPageTitle = page.title,
                        proposedCoverTheme = ProjectCoverTheme.CUSTOM_IMAGE,
                        imagePrompt = prompt,
                    )
                )
            },
        )
    }

    if (showCreateSubpageDialog) {
        CreateProjectPageDialog(
            parentTitle = page.title,
            onDismiss = { showCreateSubpageDialog = false },
            onCreate = { newTitle, icon, cover, content, tags ->
                showCreateSubpageDialog = false
                viewModel.createProjectPageDirect(
                    parentId = page.id,
                    title = newTitle,
                    iconType = icon,
                    coverTheme = cover,
                    content = content,
                    tags = tags,
                )
            },
        )
    }
}
