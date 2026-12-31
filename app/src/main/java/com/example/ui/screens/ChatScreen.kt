package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Article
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
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ArtifactGenerator
import com.example.core.DocumentExtractor
import com.example.core.GeneratedArtifact
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.CustomCommand
import com.example.data.EnocSkillsStore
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
    isImeVisible: Boolean = false,
    onOpenDrawer: () -> Unit = {},
    archivedChatIds: Set<String> = emptySet(),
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
    val projectsUi by viewModel.projectPagesState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val skillsState by viewModel.skillsState.collectAsStateWithLifecycle()

    val conversations = (convsUi as? UiState.Success)?.data.orEmpty()
    val messages = (messagesUi as? UiState.Success)?.data.orEmpty()
    val activeCommands = (commandsUi as? UiState.Success)?.data.orEmpty().filter { it.active }
    val activeSkillCommands = remember(skillsState.installedSkills) {
        skillsState.installedSkills.filter { it.active }.map { EnocSkillsStore.toCustomCommand(it) }
    }
    val enabledLibraryCount = (libraryUi as? UiState.Success)?.data.orEmpty().count { it.enabledForAi }
    val projectPagesCount = (projectsUi as? UiState.Success)?.data.orEmpty().size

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
                id = "builtin_deep_research",
                trigger = "/deep",
                label = "Deep Research en tiempo real",
                instruction = "Investiga a fondo en múltiples fuentes abiertas gratuitas, lee páginas en vivo y redacta un dossier citado.",
            ),
            CustomCommand(
                id = "builtin_imagen",
                trigger = "/imagen",
                label = "Generar o editar imagen IA",
                instruction = "Crea una imagen (si adjuntas una foto, la edita).",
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

    val allCommands = remember(activeCommands, activeSkillCommands, builtInArtifactCommands) {
        builtInArtifactCommands + activeSkillCommands + activeCommands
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
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Minimalist Copilot 365 Top Header
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.65.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.size(48.dp),
                        ) {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier.testTag("open_menu_drawer_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "Abrir menú",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        EnocEmblem(size = 28.dp)
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (enabledLibraryCount > 0) {
                                    "$enabledLibraryCount docs activos"
                                } else {
                                    "Multi-IA · Asistente"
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
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    thickness = 0.6.dp,
                )
            }
        }

        // Offline Banner (signals 3-Node Local Triad covering Proyectos, Biblioteca Viva & Wikipedia Local)
        val offlineWikiCount = if (localPrefs.localWikipediaEnabled) localWikiState.totalArticles else 0
        val offlineTriadReady = !networkStatus.isOnline && (projectPagesCount > 0 || enabledLibraryCount > 0 || offlineWikiCount > 0)
        AnimatedVisibility(visible = !networkStatus.isOnline) {
            Surface(
                color = if (offlineTriadReady) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (offlineTriadReady) {
                        "Sin conexión · Tríada Local ACTIVA ($projectPagesCount proy · $enabledLibraryCount bib · $offlineWikiCount wiki)."
                    } else {
                        "Sin conexión Wi-Fi ni datos móviles. Guarda páginas en Proyectos, Biblioteca o descarga Wikipedia Local."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (offlineTriadReady) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // Conversation Canvas (Copilot 365 editorial reading flow)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (messages.isEmpty() && !chatUi.isGenerating) {
                CopilotWelcomeCanvas(
                    onPromptPicked = { prompt ->
                        inputText = prompt
                        viewModel.sendChatMessage(prompt, currentLanguage)
                        inputText = ""
                    },
                    onOpenAttachCreate = { showAttachCreateSheet = true },
                    enabledLibraryCount = enabledLibraryCount,
                    isImeVisible = isImeVisible,
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                        val msgKey = msg.id.ifBlank { msg.hashCode().toString() }
                        val isVoiceActive = voiceState.activeMessageId == msgKey && (voiceState.isLoading || voiceState.isPlaying)
                        CopilotMessageItem(
                            message = msg,
                            isSpeaking = isVoiceActive,
                            isVoiceLoading = voiceState.activeMessageId == msgKey && voiceState.isLoading,
                            onToggleSpeak = {
                                viewModel.toggleSpeakMessage(msgKey, msg.content, currentLanguage)
                            },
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
                            onExportDocx = { viewModel.exportMessageAsDocx(msg) },
                            onExportPptx = { viewModel.exportMessageAsPptx(msg) },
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
                                onSaveToDrive = if (localPrefs.driveBridgeConfig.isConfigured) {
                                    { viewModel.uploadArtifactToDrive(artifact) }
                                } else null,
                            )
                        }
                    }

                    if (chatUi.isGenerating) {
                        item(key = "streaming_bubble") {
                            CopilotStreamingItem(
                                streamingText = chatUi.streamingText,
                                thinkingLabel = if (chatUi.isGeneratingImage) {
                                    "Sintetizando imagen IA con Enoc..."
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
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(
                        text = strings.commandsHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = cmd.trigger,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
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
                ChatCreationMode.DEEP_RESEARCH -> Icons.Outlined.Language to "Modo Deep Research gratuito (Tiempo real)"
                ChatCreationMode.IMAGE -> Icons.Outlined.AutoAwesome to "Modo Crear / Editar Imagen IA"
                ChatCreationMode.PDF -> Icons.Outlined.PictureAsPdf to "Modo Elaborar PDF Editorial"
                ChatCreationMode.DOCUMENT -> Icons.Outlined.Description to "Modo Elaborar Documento (.md)"
                ChatCreationMode.PPTX -> Icons.Outlined.Slideshow to "Modo Elaborar Presentación (.pptx)"
                ChatCreationMode.ZIP -> Icons.Outlined.FolderZip to "Modo Elaborar Paquete ZIP"
                ChatCreationMode.CHAT -> Icons.Outlined.AutoAwesome to ""
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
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
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = modeTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setCreationMode(ChatCreationMode.CHAT) },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = strings.close,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Attachment extraction feedback pill
        AnimatedVisibility(visible = isAttachingFile) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 1.8.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Procesando y limpiando archivo adjunto…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        // Copilot 365 Quick Control Strip above the floating composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CopilotControlPill(
                label = if (chatUi.webSearchEnabled) strings.webSearchOn else strings.webSearchOff,
                selected = chatUi.webSearchEnabled,
                icon = Icons.Outlined.Language,
                onClick = { viewModel.toggleWebSearch() },
                testTag = "web_search_toggle",
            )

            CopilotControlPill(
                label = "Deep Research",
                selected = chatUi.creationMode == ChatCreationMode.DEEP_RESEARCH,
                icon = Icons.Outlined.AutoAwesome,
                onClick = {
                    val next = if (chatUi.creationMode == ChatCreationMode.DEEP_RESEARCH) {
                        ChatCreationMode.CHAT
                    } else {
                        ChatCreationMode.DEEP_RESEARCH
                    }
                    viewModel.setCreationMode(next)
                },
                testTag = "deep_research_toggle",
            )

            listOf(
                EffortLevel.FAST to strings.effortFast,
                EffortLevel.BALANCED to strings.effortBalanced,
                EffortLevel.DEEP to strings.effortDeep,
            ).forEach { (level, label) ->
                CopilotControlPill(
                    label = label,
                    selected = chatUi.effortLevel == level,
                    icon = null,
                    onClick = { viewModel.setEffortLevel(level) },
                    testTag = "effort_${level.name.lowercase()}",
                )
            }

            if (allArtifacts.isNotEmpty()) {
                CopilotControlPill(
                    label = "Archivos (${allArtifacts.size})",
                    selected = showArtifactsSheet,
                    icon = Icons.Outlined.FolderZip,
                    onClick = { showArtifactsSheet = true },
                    testTag = "artifacts_drawer_chip",
                )
            }
        }

        // Unified Floating Copilot 365 Composer Card
        val dynamicPlaceholder = when (chatUi.creationMode) {
            ChatCreationMode.DEEP_RESEARCH -> "Tema para Deep Research en tiempo real…"
            ChatCreationMode.IMAGE -> "Describe la imagen a crear o editar…"
            ChatCreationMode.PDF -> "Describe el informe PDF a elaborar…"
            ChatCreationMode.DOCUMENT -> "Describe el documento a redactar…"
            ChatCreationMode.PPTX -> "Describe la presentación (.pptx) a crear…"
            ChatCreationMode.ZIP -> "Describe el paquete ZIP a construir…"
            ChatCreationMode.CHAT -> strings.chatPlaceholder
        }
        val canSend = (inputText.isNotBlank() || chatUi.attachments.isNotEmpty()) && !chatUi.isGenerating

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = 2.dp,
                    bottom = if (isImeVisible) 4.dp else 10.dp,
                ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it
                        if (!it.startsWith("/")) showCommandPicker = false
                    },
                    placeholder = {
                        Text(
                            text = dynamicPlaceholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .testTag("chat_input_field"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = { showAttachCreateSheet = true },
                            modifier = Modifier.testTag("attach_create_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = "Adjuntar archivo o crear artefacto",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(
                            onClick = { showCommandPicker = !showCommandPicker },
                            modifier = Modifier.testTag("command_palette_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Terminal,
                                contentDescription = strings.commandsHint,
                                tint = if (showCommandPicker) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        if (chatUi.attachments.isNotEmpty()) {
                            Text(
                                text = "${chatUi.attachments.size} adjunto(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }

                    // Crisp Copilot Send Action (Soft white circle with charcoal icon when active)
                    Surface(
                        shape = CircleShape,
                        color = if (canSend) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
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
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.background
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    },
                                    modifier = Modifier.size(19.dp),
                                )
                            }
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
                    color = MaterialTheme.colorScheme.onSurface,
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
                conversations = conversations.filterNot { it.id in archivedChatIds },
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
private fun CopilotControlPill(
    label: String,
    selected: Boolean,
    icon: ImageVector?,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (selected) 0.9.dp else 0.6.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
    }
}

private data class CopilotSuggestion(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val prompt: String,
)

@Composable
private fun CopilotWelcomeCanvas(
    onPromptPicked: (String) -> Unit,
    onOpenAttachCreate: () -> Unit,
    enabledLibraryCount: Int,
    isImeVisible: Boolean = false,
) {
    val strings = LocalAppStrings.current
    val suggestions = remember {
        listOf(
            CopilotSuggestion(
                icon = Icons.Outlined.Movie,
                title = "Crear video",
                subtitle = "MP4 + HTML5 en el chat",
                prompt = "/video Explica en 25 segundos qué es la disciplina diaria con estilo Vox",
            ),
            CopilotSuggestion(
                icon = Icons.Outlined.VolumeUp,
                title = "Voz / Audio",
                subtitle = "Narración .m4a directa",
                prompt = "/voz Bienvenido a Enoc. Hoy organizaremos tus proyectos, tareas y recursos paso a paso.",
            ),
            CopilotSuggestion(
                icon = Icons.Outlined.MusicNote,
                title = "Música .m4a",
                subtitle = "Pista instrumental local",
                prompt = "/musica Música lo-fi tranquila y cálida para concentrarse al estudiar",
            ),
            CopilotSuggestion(
                icon = Icons.Outlined.Schedule,
                title = "Tarea offline",
                subtitle = "Cola Tríada Local 3×3",
                prompt = "Programa una tarea para la Tríada offline: resumir mis notas clave de Proyectos",
            ),
            CopilotSuggestion(
                icon = Icons.Outlined.PictureAsPdf,
                title = "Informe PDF",
                subtitle = "Compilar documento editorial",
                prompt = "/pdf Elabora un informe ejecutivo sobre productividad y gestión del conocimiento",
            ),
            CopilotSuggestion(
                icon = Icons.Outlined.FolderZip,
                title = "Paquete ZIP",
                subtitle = "Plantilla multiarchivo",
                prompt = "/zip Crea una plantilla de proyecto de investigación con README, guía y checklist",
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = 20.dp,
                vertical = if (isImeVisible) 10.dp else 20.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (isImeVisible) Arrangement.Top else Arrangement.Center,
    ) {
        EnocEmblem(size = if (isImeVisible) 40.dp else 56.dp)
        Spacer(Modifier.height(if (isImeVisible) 8.dp else 14.dp))
        Text(
            text = strings.emptyChatTitle,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(if (isImeVisible) 4.dp else 6.dp))
        Text(
            text = strings.emptyChatSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 380.dp),
        )
        Spacer(Modifier.height(if (isImeVisible) 10.dp else 14.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                onClick = onOpenAttachCreate,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (enabledLibraryCount > 0) {
                MetallicBadge(
                    text = "$enabledLibraryCount ${strings.libraryActiveBadge}",
                    icon = Icons.Outlined.MenuBook,
                    accentGold = false,
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        // Copilot 365 2x2 Suggestion Grid
        Column(
            modifier = Modifier.widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            suggestions.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            onClick = { onPromptPicked(item.prompt) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CopilotMessageItem(
    message: ChatMessage,
    isSpeaking: Boolean,
    isVoiceLoading: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onRemember: () -> Unit,
    onExportPdf: () -> Unit,
    onExportDoc: () -> Unit,
    onExportDocx: () -> Unit,
    onExportPptx: () -> Unit,
    onExportZip: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val isUser = message.role == "USER"

    if (isUser) {
        // Right-aligned compact charcoal-gray user bubble
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.widthIn(max = 520.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!message.commandUsed.isNullOrBlank()) {
                        MetallicBadge(text = message.commandUsed, accentGold = false)
                    }
                    FormattedAiText(
                        text = message.content,
                        textColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    } else {
        // Full-width left-aligned Copilot 365 editorial reading response (no outer box clutter)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                EnocEmblem(size = 20.dp)
                Text(
                    text = "ENOC",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (message.usedWebSearch) {
                    MetallicBadge(
                        text = "Web",
                        icon = Icons.Outlined.Language,
                        accentGold = false,
                    )
                }
                if (!message.commandUsed.isNullOrBlank()) {
                    MetallicBadge(text = message.commandUsed, accentGold = false)
                }
                if (message.modelUsed.isNotBlank()) {
                    Text(
                        text = message.modelUsed.removePrefix("gemini-"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (message.latencyMs > 0L) {
                    Text(
                        text = "${message.latencyMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    )
                }
            }

            FormattedAiText(
                text = message.content,
                textColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f),
            )

            if (message.citedSources.isNotEmpty()) {
                CitedSourcesStrip(
                    title = strings.sourcesLabel,
                    sources = message.citedSources,
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CopilotInlineAction(
                    icon = if (isSpeaking) Icons.Outlined.Stop else Icons.Outlined.VolumeUp,
                    label = when {
                        isVoiceLoading -> "Voz…"
                        isSpeaking -> "Detener"
                        else -> "Escuchar"
                    },
                    onClick = onToggleSpeak,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.ContentCopy,
                    label = strings.copyAction,
                    onClick = onCopy,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.BookmarkAdd,
                    label = strings.rememberAction,
                    onClick = onRemember,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.PictureAsPdf,
                    label = "PDF",
                    onClick = onExportPdf,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.Description,
                    label = "Doc",
                    onClick = onExportDoc,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.Article,
                    label = "DOCX",
                    onClick = onExportDocx,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.Slideshow,
                    label = "PPTX",
                    onClick = onExportPptx,
                )
                CopilotInlineAction(
                    icon = Icons.Outlined.FolderZip,
                    label = "ZIP",
                    onClick = onExportZip,
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                thickness = 0.5.dp,
            )
        }
    }
}

@Composable
private fun CopilotInlineAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CopilotStreamingItem(
    streamingText: String,
    thinkingLabel: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.8.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = if (streamingText.isBlank()) thinkingLabel else "ENOC · escribiendo…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (streamingText.isNotBlank()) {
            FormattedAiText(
                text = streamingText,
                textColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f),
            )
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
                color = MaterialTheme.colorScheme.onSurface,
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
                            MaterialTheme.colorScheme.surfaceContainerHighest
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onTogglePin(conv) }) {
                                Icon(
                                    imageVector = if (conv.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = "Pin",
                                    tint = if (conv.pinned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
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
