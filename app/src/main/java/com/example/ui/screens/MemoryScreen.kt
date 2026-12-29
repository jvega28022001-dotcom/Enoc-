package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CustomCommand
import com.example.data.LocalWikiArticle
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
import com.example.ui.theme.EnocMotionTokens
import com.example.viewmodel.EnocViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
) {
    val strings = LocalAppStrings.current
    val memoriesUi by viewModel.memoriesState.collectAsStateWithLifecycle()
    val commandsUi by viewModel.commandsState.collectAsStateWithLifecycle()
    val settings by viewModel.userSettings.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPreferences.collectAsStateWithLifecycle()
    val wikiState by viewModel.localWikiState.collectAsStateWithLifecycle()
    val skillsState by viewModel.skillsState.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()

    val memories = (memoriesUi as? UiState.Success)?.data.orEmpty()
    val commands = (commandsUi as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var showAddCommandDialog by remember { mutableStateOf(false) }
    var showImportSkillDialog by remember { mutableStateOf(false) }

    // Editable custom instruction fields synced from Firestore settings
    var aboutMe by remember { mutableStateOf(settings.aboutMe) }
    var responseStyle by remember { mutableStateOf(settings.responseStyle) }
    var epistemologicalMode by remember { mutableStateOf(settings.epistemologicalMode) }
    var webSearchDefault by remember { mutableStateOf(settings.webSearchDefault) }

    LaunchedEffect(settings.updatedAt, settings.aboutMe, settings.responseStyle, settings.epistemologicalMode, settings.webSearchDefault) {
        aboutMe = settings.aboutMe
        responseStyle = settings.responseStyle
        epistemologicalMode = settings.epistemologicalMode
        webSearchDefault = settings.webSearchDefault
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = strings.memoryTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Preferencias · Comandos / · LightRAG",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    when (selectedTab) {
                        0 -> Button(
                            onClick = { showAddMemoryDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("add_memory_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Añadir", maxLines = 1)
                        }
                        1 -> Button(
                            onClick = { showAddCommandDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("add_command_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nuevo", maxLines = 1)
                        }
                        3 -> Button(
                            onClick = {
                                if (wikiState.downloadedPacks.isEmpty()) {
                                    viewModel.downloadAllWikipediaPacks(currentLanguage)
                                } else {
                                    viewModel.updateAllWikipediaPacks(currentLanguage)
                                }
                            },
                            enabled = !wikiState.isDownloading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("wiki_header_action_button"),
                        ) {
                            Icon(
                                imageVector = if (wikiState.downloadedPacks.isEmpty()) Icons.Outlined.CloudDownload else Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (wikiState.downloadedPacks.isEmpty()) "Descargar" else "Actualizar")
                        }
                        4 -> Button(
                            onClick = { showImportSkillDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("skills_header_import_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Importar")
                        }
                    }
                }

                SecondaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("${strings.tabMemories} (${memories.size})", maxLines = 1) },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${strings.tabCommands} (${commands.size})", maxLines = 1) },
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text(strings.tabInstructions, maxLines = 1) },
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = {
                            val badge = if (wikiState.totalArticles > 0) " (${wikiState.totalArticles})" else ""
                            Text("Wikipedia Local$badge", maxLines = 1)
                        },
                        modifier = Modifier.testTag("tab_local_wikipedia"),
                    )
                    Tab(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        text = {
                            val badge = if (skillsState.installedSkills.isNotEmpty()) " (${skillsState.installedSkills.size})" else ""
                            Text("Skills Hub$badge", maxLines = 1)
                        },
                        modifier = Modifier.testTag("tab_skills_hub"),
                    )
                }
            }
        }
        GoldSilverDivider()

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                EnocMotionTokens.tabTransition(targetState, initialState)
            },
            label = "memory_tab_motion",
            modifier = Modifier.weight(1f),
        ) { tab ->
            when (tab) {
            0 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "lightrag_scores_card") {
                        LightRagAndScoresCard(viewModel = viewModel)
                    }
                    if (memories.isEmpty()) {
                        item(key = "empty_memories_state") {
                            EnocEmptyState(
                                icon = Icons.Outlined.Psychology,
                                title = strings.emptyMemoryTitle,
                                subtitle = strings.emptyMemorySubtitle,
                            )
                        }
                    } else {
                        items(memories, key = { it.id }) { mem ->
                            MemoryCard(
                                item = mem,
                                onToggle = { viewModel.toggleMemory(mem) },
                                onDelete = { viewModel.deleteMemory(mem.id) },
                            )
                        }
                    }
                }
            }

            1 -> {
                if (commands.isEmpty()) {
                    EnocEmptyState(
                        icon = Icons.Outlined.Terminal,
                        title = "Comandos personalizados /",
                        subtitle = "Crea comandos como /resumir, /auditar o /traducir para modificar instantáneamente cómo responde Enoc en el chat.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(commands, key = { it.id }) { cmd ->
                            CommandCard(
                                command = cmd,
                                onToggle = { viewModel.toggleCommand(cmd) },
                                onDelete = { viewModel.deleteCommand(cmd.id) },
                            )
                        }
                    }
                }
            }

            2 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    OutlinedTextField(
                        value = aboutMe,
                        onValueChange = { aboutMe = it },
                        label = { Text(strings.aboutMeLabel) },
                        placeholder = { Text("Ej.: Soy investigador, prefiero respuestas claras en español con rigor en fuentes...") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("about_me_input"),
                    )

                    OutlinedTextField(
                        value = responseStyle,
                        onValueChange = { responseStyle = it },
                        label = { Text(strings.responseStyleLabel) },
                        placeholder = { Text("Ej.: Estructura con encabezados breves, tono natural como ChatGPT y señala siempre qué falta comprobar...") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("response_style_input"),
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.epistemologicalLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = strings.epistemologicalDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(
                                    checked = epistemologicalMode,
                                    onCheckedChange = { epistemologicalMode = it },
                                )
                            }
                            GoldSilverDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Búsqueda web activa por defecto",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "Enoc consultará información en vivo de forma predeterminada al abrir un chat.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(
                                    checked = webSearchDefault,
                                    onCheckedChange = { webSearchDefault = it },
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            viewModel.savePersonalization(
                                aboutMe = aboutMe,
                                responseStyle = responseStyle,
                                epistemologicalMode = epistemologicalMode,
                                webSearchDefault = webSearchDefault,
                                languageCode = currentLanguage.code,
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_personalization_button"),
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.saveChanges)
                    }
                }
            }

            3 -> {
                WikipediaLocalTabContent(
                    viewModel = viewModel,
                    currentLanguage = currentLanguage,
                    localWikiEnabled = localPrefs.localWikipediaEnabled,
                    isOnline = networkStatus.isOnline,
                )
            }

            else -> {
                SkillsHubTabContent(
                    viewModel = viewModel,
                    skillsState = skillsState,
                    isOnline = networkStatus.isOnline,
                    showImportDialog = showImportSkillDialog,
                    onDismissImportDialog = { showImportSkillDialog = false },
                    onOpenImportDialog = { showImportSkillDialog = true },
                )
            }
        }
        }
    }

    if (showAddMemoryDialog) {
        AddMemoryDialog(
            onDismiss = { showAddMemoryDialog = false },
            onSave = { title, content, cat ->
                viewModel.addMemory(title, content, cat)
                showAddMemoryDialog = false
            },
        )
    }

    if (showAddCommandDialog) {
        AddCommandDialog(
            onDismiss = { showAddCommandDialog = false },
            onSave = { trigger, label, instruction ->
                viewModel.addCommand(trigger, label, instruction)
                showAddCommandDialog = false
            },
        )
    }
}

@Composable
private fun MemoryCard(
    item: MemoryItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.75.dp,
            if (item.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    MetallicBadge(text = item.category, accentGold = true)
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Switch(checked = item.active, onCheckedChange = { onToggle() })
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CommandCard(
    command: CustomCommand,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.75.dp,
            if (command.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    MetallicBadge(text = command.trigger, accentGold = true)
                    Text(
                        text = command.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Switch(checked = command.active, onCheckedChange = { onToggle() })
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = command.instruction,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, MemoryCategory) -> Unit,
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MemoryCategory.PREFERENCE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addMemory, color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título breve") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("¿Qué debe recordar Enoc?") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), content.trim(), category) },
                enabled = title.isNotBlank() && content.isNotBlank(),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun AddCommandDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var trigger by remember { mutableStateOf("/") }
    var label by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addCommand, color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { trigger = it },
                    label = { Text("Comando (ej.: /sintesis)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nombre descriptivo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("Indicación que modifica la respuesta de Enoc") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trigger.trim(), label.trim(), instruction.trim()) },
                enabled = trigger.trim().length >= 2 && label.isNotBlank() && instruction.isNotBlank(),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun WikipediaLocalTabContent(
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
    localWikiEnabled: Boolean,
    isOnline: Boolean,
) {
    val wikiState by viewModel.localWikiState.collectAsStateWithLifecycle()
    val curatedPacks = remember { viewModel.localWikiStore.curatedPacks }

    var customTopic by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<LocalWikiArticle>>(emptyList()) }
    var expandedArticleId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(searchQuery, wikiState.totalArticles) {
        searchResults = if (wikiState.totalArticles > 0) {
            viewModel.searchLocalWikipediaArticles(searchQuery, limit = 10)
        } else {
            emptyList()
        }
    }

    val isCurrentlyActiveOffline = !isOnline && localWikiEnabled && wikiState.totalArticles > 0
    val autoModeLabel = when {
        !localWikiEnabled -> "Desactivada manualmente"
        isCurrentlyActiveOffline -> "ACTIVA automáticamente (Modo sin conexión)"
        isOnline && wikiState.totalArticles > 0 -> "En espera · Desactivada automáticamente (estás Online)"
        isOnline -> "Lista para descargar · Se activará solo cuando estés Offline"
        else -> "Sin paquetes aún · Descarga cuando tengas internet"
    }

    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "wiki_status_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isCurrentlyActiveOffline) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    1.dp,
                    if (isCurrentlyActiveOffline) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Búsqueda de Enoc en Wikipedia Local",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Se activa automáticamente cuando estás sin conexión y se desactiva automáticamente al volver a estar online.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = localWikiEnabled,
                            onCheckedChange = { viewModel.setLocalWikipediaEnabled(it) },
                            modifier = Modifier.testTag("local_wikipedia_switch"),
                        )
                    }

                    GoldSilverDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MetallicBadge(
                            text = autoModeLabel,
                            icon = Icons.Outlined.MenuBook,
                            accentGold = isCurrentlyActiveOffline || localWikiEnabled,
                        )
                    }

                    Text(
                        text = "${wikiState.totalArticles} artículos en el dispositivo · ${formatWikiBytes(wikiState.dbSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    AnimatedVisibility(visible = wikiState.isDownloading) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { wikiState.progressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = wikiState.progressLabel.ifBlank { "Descargando artículos de Wikipedia..." },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    wikiState.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { viewModel.downloadAllWikipediaPacks(currentLanguage) },
                            enabled = !wikiState.isDownloading,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Descargar", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { viewModel.updateAllWikipediaPacks(currentLanguage) },
                            enabled = !wikiState.isDownloading && wikiState.downloadedPacks.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Actualizar", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item(key = "wiki_custom_topic") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Descargar paquete por tema específico",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = customTopic,
                            onValueChange = { customTopic = it },
                            placeholder = { Text("Ej.: Inteligencia artificial, Anime, Medicina…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val t = customTopic.trim()
                                if (t.isNotBlank()) {
                                    customTopic = ""
                                    viewModel.downloadCustomWikipediaTopic(t, currentLanguage)
                                }
                            },
                            enabled = !wikiState.isDownloading && customTopic.trim().length >= 2,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Bajar")
                        }
                    }
                }
            }
        }

        item(key = "wiki_packs_header") {
            Text(
                text = "Paquetes de enciclopedia (${wikiState.downloadedPacks.size} descargados)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }

        items(curatedPacks, key = { "curated_${it.packId}" }) { spec ->
            val installed = wikiState.downloadedPacks.firstOrNull { it.packId == spec.packId }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    0.75.dp,
                    if (installed != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (installed != null) {
                            IconButton(onClick = { viewModel.deleteWikipediaPack(installed.packId) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Eliminar paquete",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (installed != null) {
                                "${installed.articleCount} artículos (${installed.lang}) · ${dateFormatter.format(Date(installed.updatedAtMs))}"
                            } else {
                                "${spec.topicsEs.size} artículos listos para descargar"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.downloadWikipediaPack(spec.packId, currentLanguage) },
                            enabled = !wikiState.isDownloading,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = if (installed != null) Icons.Outlined.Refresh else Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (installed != null) "Actualizar" else "Descargar")
                        }
                    }
                }
            }
        }

        val customDownloaded = wikiState.downloadedPacks.filter { it.isCustomTopic }
        if (customDownloaded.isNotEmpty()) {
            items(customDownloaded, key = { "custom_${it.packId}" }) { pack ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pack.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${pack.articleCount} artículos (${pack.lang}) · ${dateFormatter.format(Date(pack.updatedAtMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                val topic = pack.title.removePrefix("Tema: ").trim()
                                viewModel.downloadCustomWikipediaTopic(topic, currentLanguage)
                            },
                            enabled = !wikiState.isDownloading,
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Actualizar tema")
                        }
                        IconButton(onClick = { viewModel.deleteWikipediaPack(pack.packId) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Eliminar tema",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        if (wikiState.totalArticles > 0) {
            item(key = "wiki_local_search") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Explorar Wikipedia Local",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = { viewModel.clearAllWikipedia() }) {
                            Text("Vaciar base", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar artículos descargados sin conexión…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            items(searchResults, key = { "art_${it.id}" }) { article ->
                val expanded = expandedArticleId == article.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedArticleId = if (expanded) null else article.id
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = article.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            MetallicBadge(text = article.lang)
                        }
                        Text(
                            text = if (expanded) article.body else article.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (expanded && article.url.isNotBlank()) {
                            Text(
                                text = article.url,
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

private fun formatWikiBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
