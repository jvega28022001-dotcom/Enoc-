package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ArtifactGenerator
import com.example.core.DocumentExtractor
import com.example.core.GeneratedArtifact
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.CustomCommand
import com.example.data.EffortLevel
import com.example.data.MemoryCategory
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.AttachAndCreateSheet
import com.example.ui.components.AttachmentsPreviewStrip
import com.example.ui.components.CitedSourcesStrip
import com.example.ui.components.EnocEmblem
import com.example.ui.components.FormattedAiText
import com.example.ui.components.GeneratedArtifactCard
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
import com.example.ui.components.NetworkStatusBadge
import com.example.viewmodel.ChatCreationMode
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val chatUi by viewModel.chatUiState.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPreferences.collectAsStateWithLifecycle()
    val localWikiState by viewModel.localWikiState.collectAsStateWithLifecycle()
    val allArtifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val convsUi by viewModel.conversationsState.collectAsStateWithLifecycle()
    val messagesUi by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val commandsUi by viewModel.commandsState.collectAsStateWithLifecycle()
    val libraryUi by viewModel.libraryState.collectAsStateWithLifecycle()

    val conversations = (convsUi as? UiState.Success)?.data.orEmpty()
    val messages = (messagesUi as? UiState.Success)?.data.orEmpty()
    val activeCommands = (commandsUi as? UiState.Success)?.data.orEmpty().filter { it.active }
    val enabledLibraryCount = (libraryUi as? UiState.Success)?.data.orEmpty().count { it.enabledForAi }

    val conversationArtifacts = remember(allArtifacts, chatUi.activeConversationId) {
        val convId = chatUi.activeConversationId
        if (convId.isNullOrBlank()) {
            allArtifacts.take(3)
        } else {
            allArtifacts.filter { it.conversationId == convId }
        }
    }

    var inputText by remember { mutableStateOf("") }
    var isAttachingFile by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAttachCreateSheet by remember { mutableStateOf(false) }
    var showArtifactsSheet by remember { mutableStateOf(false) }
    var showCommandPicker by remember { mutableStateOf(false) }
    var pendingSaveArtifact by remember { mutableStateOf<GeneratedArtifact?>(null) }

    val listState = rememberLazyListState()

    // Zero-permission Photo Picker for images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isAttachingFile = true
                try {
                    val res = DocumentExtractor.extractChatAttachment(context, uri)
                    res.onSuccess { att ->
                        viewModel.addAttachment(att)
                        viewModel.showMessage("Imagen adjuntada: ${att.fileName}")
                    }.onFailure { viewModel.showMessage(it.localizedMessage ?: "No se pudo cargar la imagen") }
                } finally {
                    isAttachingFile = false
                }
            }
        }
    }

    // Zero-permission Android SAF OpenDocument for PDF, Word, Excel, ZIP, TXT, CSV, JSON, code, etc.
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isAttachingFile = true
                try {
                    val res = DocumentExtractor.extractChatAttachment(context, uri)
                    res.onSuccess { att ->
                        viewModel.addAttachment(att)
                        viewModel.showMessage("Adjuntado: ${att.fileName}")
                    }.onFailure { err ->
                        viewModel.showMessage(err.localizedMessage ?: "No se pudo leer el archivo")
                    }
                } finally {
                    isAttachingFile = false
                }
            }
        }
    }

    // Zero-permission Android SAF CreateDocument for saving PNG, PDF, MD, HTML, TXT, ZIP
    val saveArtifactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val target = pendingSaveArtifact
        pendingSaveArtifact = null
        if (destUri != null && target != null) {
            scope.launch {
                val res = ArtifactGenerator.exportToUserUri(context, target, destUri)
                if (res.isSuccess) {
                    viewModel.showMessage("Guardado en el dispositivo: ${target.fileName}")
                } else {
                    viewModel.showMessage(res.exceptionOrNull()?.localizedMessage ?: "No se pudo guardar el archivo")
                }
            }
        }
    }

    // Combine user custom commands + built-in artifact slash commands
    val builtInArtifactCommands = remember {
        listOf(
            CustomCommand(
                id = "builtin_imagen",
                trigger = "/imagen",
                label = "Generar o editar imagen IA",
                instruction = "Crea una imagen con Gemini (si adjuntas una foto, la edita).",
            ),
            CustomCommand(
                id = "builtin_pdf",
                trigger = "/pdf",
                label = "Elaborar informe PDF",
                instruction = "Redacta y compila un archivo PDF multipágina listo para guardar o compartir.",
            ),
            CustomCommand(
                id = "builtin_doc",
                trigger = "/doc",
                label = "Elaborar documento Markdown",
                instruction = "Genera un documento estructurado descargable (.md).",
            ),
            CustomCommand(
                id = "builtin_zip",
                trigger = "/zip",
                label = "Elaborar paquete ZIP multiarchivo",
                instruction = "Crea varios archivos completos empaquetados en un archivo .zip.",
            ),
        )
    }

    val allCommands = remember(activeCommands, builtInArtifactCommands) {
        builtInArtifactCommands + activeCommands
    }

    val filteredCommands = remember(inputText, allCommands, showCommandPicker) {
        when {
            inputText.startsWith("/") -> {
                val q = inputText.substringBefore(" ").lowercase()
                allCommands.filter { it.trigger.lowercase().startsWith(q) }
            }
            showCommandPicker -> allCommands
            else -> emptyList()
        }
    }

    LaunchedEffect(messages.size, chatUi.streamingText.length, conversationArtifacts.size) {
        val total = messages.size +
            (if (chatUi.isGenerating) 1 else 0) +
            (if (conversationArtifacts.isNotEmpty() && chatUi.activeConversationId != null) conversationArtifacts.size else 0)
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier.testTag("chat_history_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = strings.conversationsTitle,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        EnocEmblem(size = 32.dp)
                        Column {
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (enabledLibraryCount > 0) {
                                    "$enabledLibraryCount docs activos"
                                } else {
                                    "Multi-IA"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NetworkStatusBadge(status = networkStatus)
                        IconButton(
                            onClick = {
                                viewModel.startNewChat()
                                inputText = ""
                            },
                            modifier = Modifier.testTag("new_chat_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = strings.newChat,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Quick Control Strip: Web Search + Effort Levels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = chatUi.webSearchEnabled,
                        onClick = { viewModel.toggleWebSearch() },
                        label = {
                            Text(
                                text = if (chatUi.webSearchEnabled) strings.webSearchOn else strings.webSearchOff,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("web_search_toggle"),
                    )

                    listOf(
                        EffortLevel.FAST to strings.effortFast,
                        EffortLevel.BALANCED to strings.effortBalanced,
                        EffortLevel.DEEP to strings.effortDeep,
                    ).forEach { (level, label) ->
                        FilterChip(
                            selected = chatUi.effortLevel == level,
                            onClick = { viewModel.setEffortLevel(level) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("effort_${level.name.lowercase()}"),
                        )
                    }

                    if (allArtifacts.isNotEmpty()) {
                        FilterChip(
                            selected = showArtifactsSheet,
                            onClick = { showArtifactsSheet = true },
                            label = {
                                Text(
                                    text = "Archivos (${allArtifacts.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.FolderZip,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("artifacts_drawer_chip"),
                        )
                    }
                }
                GoldSilverDivider()
            }
        }

        // Offline Banner (automatically signals Wikipedia Local when active offline)
        val offlineWikiReady = !networkStatus.isOnline && localPrefs.localWikipediaEnabled && localWikiState.totalArticles > 0
        AnimatedVisibility(visible = !networkStatus.isOnline) {
            Surface(
                color = if (offlineWikiReady) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (offlineWikiReady) {
                        "Sin conexión · Wikipedia Local ACTIVA automáticamente (${localWikiState.totalArticles} artículos disponibles en el chat)."
                    } else {
                        "Sin conexión Wi-Fi ni datos móviles. Puedes leer tu historial en caché o activar/descargar Wikipedia Local en Memoria → Wikipedia."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (offlineWikiReady) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        // Conversation Messages & Generated Artifacts Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (messages.isEmpty() && !chatUi.isGenerating) {
                ChatWelcomeCanvas(
                    onPromptPicked = { prompt ->
                        inputText = prompt
                        viewModel.sendChatMessage(prompt, currentLanguage)
                        inputText = ""
                    },
                    onOpenAttachCreate = { showAttachCreateSheet = true },
                    enabledLibraryCount = enabledLibraryCount,
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                        ChatMessageBubble(
                            message = msg,
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.content))
                                viewModel.showMessage("Copiado al portapapeles")
                            },
                            onRemember = {
                                val title = msg.content.replace("\n", " ").take(48)
                                viewModel.addMemory(
                                    title = title.ifBlank { "Nota de chat" },
                                    content = msg.content.take(1000),
                                    category = MemoryCategory.FACT,
                                )
                            },
                            onExportPdf = { viewModel.exportMessageAsPdf(msg) },
                            onExportDoc = { viewModel.exportMessageAsDocument(msg, "md") },
                            onExportZip = { viewModel.exportMessageAsZip(msg) },
                        )
                    }

                    if (chatUi.activeConversationId != null && conversationArtifacts.isNotEmpty()) {
                        items(conversationArtifacts, key = { "art_${it.id}" }) { artifact ->
                            GeneratedArtifactCard(
                                artifact = artifact,
                                onOpen = {
                                    if (!ArtifactGenerator.openArtifact(context, artifact)) {
                                        viewModel.showMessage("No se encontró visor para ${artifact.fileName}")
                                    }
                                },
                                onSave = {
                                    pendingSaveArtifact = artifact
                                    saveArtifactLauncher.launch(artifact.fileName)
                                },
                                onShare = {
                                    ArtifactGenerator.shareArtifact(context, artifact)
                                },
                            )
                        }
                    }

                    if (chatUi.isGenerating) {
                        item(key = "streaming_bubble") {
                            StreamingAssistantBubble(
                                streamingText = chatUi.streamingText,
                                thinkingLabel = if (chatUi.isGeneratingImage) {
                                    "Sintetizando imagen IA con Enoc (Multi-Motor)..."
                                } else {
                                    strings.thinkingStatus
                                },
                            )
                        }
                    }
                }
            }
        }

        // Error Banner with 1-tap Retry (preserves attached PDF/ZIP/Images)
        AnimatedVisibility(visible = chatUi.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = chatUi.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chatUi.canRetryLast && !chatUi.isGenerating) {
                            TextButton(
                                onClick = { viewModel.retryLastFailedMessage(currentLanguage) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("retry_last_message_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Reintentar",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Reintentar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                        TextButton(
                            onClick = { viewModel.dismissError() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = strings.close,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        // Slash Command Palette Popup
        AnimatedVisibility(visible = filteredCommands.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(
                        text = strings.commandsHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                    filteredCommands.take(6).forEach { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    inputText = "${cmd.trigger} "
                                    showCommandPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = cmd.trigger,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cmd.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = cmd.instruction,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Creation Mode Pill (Imagen IA / PDF / Documento / ZIP)
        AnimatedVisibility(visible = chatUi.creationMode != ChatCreationMode.CHAT) {
            val (modeIcon, modeTitle) = when (chatUi.creationMode) {
                ChatCreationMode.IMAGE -> Icons.Outlined.AutoAwesome to "Modo Crear / Editar Imagen IA"
                ChatCreationMode.PDF -> Icons.Outlined.PictureAsPdf to "Modo Elaborar PDF Editorial"
                ChatCreationMode.DOCUMENT -> Icons.Outlined.Description to "Modo Elaborar Documento (.md)"
                ChatCreationMode.ZIP -> Icons.Outlined.FolderZip to "Modo Elaborar Paquete ZIP"
                ChatCreationMode.CHAT -> Icons.Outlined.AutoAwesome to ""
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = modeTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setCreationMode(ChatCreationMode.CHAT) },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = strings.close,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Attachment extraction feedback pill
        AnimatedVisibility(visible = isAttachingFile) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Procesando y limpiando archivo adjunto…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Multi-File Attachments Preview Strip (Images, PDFs, ZIPs, Word/Excel, Code, Text)
        AnimatedVisibility(visible = chatUi.attachments.isNotEmpty()) {
            AttachmentsPreviewStrip(
                attachments = chatUi.attachments,
                onRemove = { viewModel.removeAttachment(it) },
                onSaveToLibrary = { viewModel.saveAttachmentToLibrary(it) },
            )
        }

        // Composer Input Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = { showAttachCreateSheet = true },
                    modifier = Modifier.testTag("attach_create_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = "Adjuntar archivo o crear artefacto",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                IconButton(
                    onClick = { showCommandPicker = !showCommandPicker },
                    modifier = Modifier.testTag("command_palette_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = strings.commandsHint,
                        tint = if (showCommandPicker) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    )
                }

                val dynamicPlaceholder = when (chatUi.creationMode) {
                    ChatCreationMode.IMAGE -> "Describe la imagen a crear o editar..."
                    ChatCreationMode.PDF -> "Describe el informe PDF a elaborar..."
                    ChatCreationMode.DOCUMENT -> "Describe el documento a redactar..."
                    ChatCreationMode.ZIP -> "Describe el paquete ZIP a construir..."
                    ChatCreationMode.CHAT -> strings.chatPlaceholder
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it
                        if (!it.startsWith("/")) showCommandPicker = false
                    },
                    placeholder = {
                        Text(
                            text = dynamicPlaceholder,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                )

                val canSend = (inputText.isNotBlank() || chatUi.attachments.isNotEmpty()) && !chatUi.isGenerating
                Surface(
                    shape = CircleShape,
                    color = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_message_button"),
                    onClick = {
                        if (canSend) {
                            val toSend = inputText
                            inputText = ""
                            showCommandPicker = false
                            viewModel.sendChatMessage(toSend, currentLanguage)
                        }
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (chatUi.isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAttachCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachCreateSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            AttachAndCreateSheet(
                onPickImage = {
                    showAttachCreateSheet = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPickDocument = {
                    showAttachCreateSheet = false
                    filePickerLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "text/*",
                            "application/json",
                            "application/xml",
                            "application/msword",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                            "*/*",
                        )
                    )
                },
                onPickZip = {
                    showAttachCreateSheet = false
                    filePickerLauncher.launch(
                        arrayOf(
                            "application/zip",
                            "application/x-zip-compressed",
                            "*/*",
                        )
                    )
                },
                onCreateImageMode = {
                    showAttachCreateSheet = false
                    viewModel.setCreationMode(ChatCreationMode.IMAGE)
                },
                onCreatePdfMode = {
                    showAttachCreateSheet = false
                    viewModel.setCreationMode(ChatCreationMode.PDF)
                },
                onCreateDocumentMode = {
                    showAttachCreateSheet = false
                    viewModel.setCreationMode(ChatCreationMode.DOCUMENT)
                },
                onCreateZipMode = {
                    showAttachCreateSheet = false
                    viewModel.setCreationMode(ChatCreationMode.ZIP)
                },
            )
        }
    }

    if (showArtifactsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showArtifactsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Archivos creados por Enoc (${allArtifacts.size})",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                GoldSilverDivider()
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(allArtifacts, key = { "sheet_art_${it.id}" }) { artifact ->
                        GeneratedArtifactCard(
                            artifact = artifact,
                            onOpen = {
                                if (!ArtifactGenerator.openArtifact(context, artifact)) {
                                    viewModel.showMessage("No se encontró visor para ${artifact.fileName}")
                                }
                            },
                            onSave = {
                                pendingSaveArtifact = artifact
                                saveArtifactLauncher.launch(artifact.fileName)
                            },
                            onShare = {
                                ArtifactGenerator.shareArtifact(context, artifact)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            ConversationHistorySheet(
                conversations = conversations,
                activeId = chatUi.activeConversationId,
                onSelect = { convId ->
                    viewModel.selectConversation(convId)
                    showHistorySheet = false
                },
                onNewChat = {
                    viewModel.startNewChat()
                    showHistorySheet = false
                },
                onTogglePin = { viewModel.togglePinConversation(it) },
                onDelete = { viewModel.deleteConversation(it.id) },
            )
        }
    }
}

@Composable
private fun ChatWelcomeCanvas(
    onPromptPicked: (String) -> Unit,
    onOpenAttachCreate: () -> Unit,
    enabledLibraryCount: Int,
) {
    val strings = LocalAppStrings.current
    val quickPrompts = listOf(
        "/investigar Tendencias clave de IA agentiva en 2026 con fuentes verificables",
        "/pdf Elabora un informe ejecutivo sobre productividad y gestión del conocimiento",
        "/zip Crea una plantilla de proyecto de investigación con README, guía y checklist",
        "/imagen Ilustración editorial elegante en oro antiguo y plata sobre biblioteca futurista",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EnocEmblem(size = 68.dp)
        Spacer(Modifier.height(12.dp))
        Text(
            text = strings.emptyChatTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = strings.emptyChatSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary),
                onClick = onOpenAttachCreate,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Adjuntar PDF/ZIP/Img · Crear archivos",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            if (enabledLibraryCount > 0) {
                MetallicBadge(
                    text = "$enabledLibraryCount ${strings.libraryActiveBadge}",
                    icon = Icons.Outlined.MenuBook,
                    accentGold = true,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(
            modifier = Modifier.widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickPrompts.forEach { suggestion ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    onClick = { onPromptPicked(suggestion) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onRemember: () -> Unit,
    onExportPdf: () -> Unit,
    onExportDoc: () -> Unit,
    onExportZip: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val isUser = message.role == "USER"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                0.75.dp,
                if (isUser) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            ),
            modifier = Modifier.widthIn(max = 560.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "ENOC",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (message.usedWebSearch) {
                            MetallicBadge(
                                text = "Web",
                                icon = Icons.Outlined.Language,
                                accentGold = false,
                            )
                        }
                        if (!message.commandUsed.isNullOrBlank()) {
                            MetallicBadge(text = message.commandUsed, accentGold = true)
                        }
                        if (message.modelUsed.isNotBlank()) {
                            Text(
                                text = message.modelUsed.removePrefix("gemini-"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        if (message.latencyMs > 0L) {
                            Text(
                                text = "${message.latencyMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (!message.commandUsed.isNullOrBlank()) {
                    MetallicBadge(text = message.commandUsed, accentGold = true)
                }

                FormattedAiText(
                    text = message.content,
                    textColor = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )

                if (!isUser && message.citedSources.isNotEmpty()) {
                    CitedSourcesStrip(
                        title = strings.sourcesLabel,
                        sources = message.citedSources,
                    )
                }

                if (!isUser) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onCopy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = strings.copyAction,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.copyAction,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        TextButton(
                            onClick = onRemember,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkAdd,
                                contentDescription = strings.rememberAction,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.rememberAction,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        TextButton(
                            onClick = onExportPdf,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = "Exportar PDF",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        TextButton(
                            onClick = onExportDoc,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = "Exportar Documento",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Doc",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        TextButton(
                            onClick = onExportZip,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderZip,
                                contentDescription = "Exportar ZIP",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "ZIP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    streamingText: String,
    thinkingLabel: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.widthIn(max = 560.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = if (streamingText.isBlank()) thinkingLabel else "ENOC · streaming",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (streamingText.isNotBlank()) {
                FormattedAiText(text = streamingText)
            }
        }
    }
}

@Composable
private fun ConversationHistorySheet(
    conversations: List<Conversation>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onNewChat: () -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.conversationsTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = onNewChat) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.newChat)
            }
        }
        Spacer(Modifier.height(8.dp))
        GoldSilverDivider()
        Spacer(Modifier.height(8.dp))

        if (conversations.isEmpty()) {
            Text(
                text = "Aún no tienes conversaciones guardadas en la nube.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(conversations, key = { it.id }) { conv ->
                    val selected = conv.id == activeId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        onClick = { onSelect(conv.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conv.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (conv.preview.isNotBlank()) {
                                    Text(
                                        text = conv.preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${conv.messageCount} msgs · ${conv.effortLevel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            IconButton(onClick = { onTogglePin(conv) }) {
                                Icon(
                                    imageVector = if (conv.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = "Pin",
                                    tint = if (conv.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDelete(conv) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = strings.delete,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
