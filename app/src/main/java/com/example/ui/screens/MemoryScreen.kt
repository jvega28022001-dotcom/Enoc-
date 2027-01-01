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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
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
import com.example.i18n.displayLabel
import com.example.i18n.extraLabelsFor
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
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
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
    var inspectedMemory by remember { mutableStateOf<MemoryItem?>(null) }

    // Editable custom instruction fields synced from Firestore settings.
    // Once saved instructions exist, lock them from editing until the user explicitly taps "Edit".
    val hasSavedInstructions = settings.aboutMe.isNotBlank() || settings.responseStyle.isNotBlank()
    var isEditingInstructions by remember { mutableStateOf(!hasSavedInstructions) }
    var aboutMe by remember { mutableStateOf(settings.aboutMe) }
    var responseStyle by remember { mutableStateOf(settings.responseStyle) }
    var epistemologicalMode by remember { mutableStateOf(settings.epistemologicalMode) }
    var webSearchDefault by remember { mutableStateOf(settings.webSearchDefault) }

    LaunchedEffect(settings.updatedAt, settings.aboutMe, settings.responseStyle, settings.epistemologicalMode, settings.webSearchDefault) {
        if (!isEditingInstructions) {
            aboutMe = settings.aboutMe
            responseStyle = settings.responseStyle
            epistemologicalMode = settings.epistemologicalMode
            webSearchDefault = settings.webSearchDefault
            if (settings.aboutMe.isNotBlank() || settings.responseStyle.isNotBlank()) {
                isEditingInstructions = false
            }
        }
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
                            text = extra.memorySubtitle,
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
                            Text(extra.addShort, maxLines = 1)
                        }
                        1 -> Button(
                            onClick = { showAddCommandDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("add_command_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(extra.newShort, maxLines = 1)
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
                            Text(if (wikiState.downloadedPacks.isEmpty()) extra.downloadLabel else extra.updateLabel)
                        }
                        4 -> Button(
                            onClick = { showImportSkillDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("skills_header_import_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(extra.importLabel)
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
                            Text("${extra.localWikipediaTab}$badge", maxLines = 1)
                        },
                        modifier = Modifier.testTag("tab_local_wikipedia"),
                    )
                    Tab(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        text = {
                            val badge = if (skillsState.installedSkills.isNotEmpty()) " (${skillsState.installedSkills.size})" else ""
                            Text("${extra.skillsTab}$badge", maxLines = 1)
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
                        item(key = "memories_inspect_hint") {
                            Text(
                                text = extra.memoryTapToInspectHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                        items(memories, key = { it.id }) { mem ->
                            MemoryCard(
                                item = mem,
                                currentLanguage = currentLanguage,
                                onInspect = { inspectedMemory = mem },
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
                        title = extra.emptyCommandsTitle,
                        subtitle = extra.emptyCommandsSubtitle,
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
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MetallicBadge(
                        text = if (isEditingInstructions) extra.editingUnlockedBadge else extra.lockedReadOnlyBadge,
                        icon = if (isEditingInstructions) Icons.Outlined.Edit else Icons.Outlined.Lock,
                        accentGold = !isEditingInstructions,
                    )

                    OutlinedTextField(
                        value = aboutMe,
                        onValueChange = { if (isEditingInstructions) aboutMe = it },
                        readOnly = !isEditingInstructions,
                        label = { Text(strings.aboutMeLabel) },
                        placeholder = { Text(extra.aboutMePlaceholder) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("about_me_input"),
                    )

                    OutlinedTextField(
                        value = responseStyle,
                        onValueChange = { if (isEditingInstructions) responseStyle = it },
                        readOnly = !isEditingInstructions,
                        label = { Text(strings.responseStyleLabel) },
                        placeholder = { Text(extra.responseStylePlaceholder) },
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
                                    enabled = isEditingInstructions,
                                    onCheckedChange = { if (isEditingInstructions) epistemologicalMode = it },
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
                                        text = extra.webSearchDefaultTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = extra.webSearchDefaultDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(
                                    checked = webSearchDefault,
                                    enabled = isEditingInstructions,
                                    onCheckedChange = { if (isEditingInstructions) webSearchDefault = it },
                                )
                            }
                        }
                    }

                    if (!isEditingInstructions) {
                        Button(
                            onClick = { isEditingInstructions = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("edit_personalization_button"),
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(extra.editLabel)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (hasSavedInstructions) {
                                OutlinedButton(
                                    onClick = {
                                        aboutMe = settings.aboutMe
                                        responseStyle = settings.responseStyle
                                        epistemologicalMode = settings.epistemologicalMode
                                        webSearchDefault = settings.webSearchDefault
                                        isEditingInstructions = false
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("cancel_personalization_button"),
                                ) {
                                    Text(strings.cancel)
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
                                    isEditingInstructions = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("save_personalization_button"),
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.saveChanges, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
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
            currentLanguage = currentLanguage,
            onDismiss = { showAddMemoryDialog = false },
            onSave = { title, content, cat ->
                viewModel.addMemory(title, content, cat)
                showAddMemoryDialog = false
            },
        )
    }

    if (showAddCommandDialog) {
        AddCommandDialog(
            currentLanguage = currentLanguage,
            onDismiss = { showAddCommandDialog = false },
            onSave = { trigger, label, instruction ->
                viewModel.addCommand(trigger, label, instruction)
                showAddCommandDialog = false
            },
        )
    }

    inspectedMemory?.let { mem ->
        MemoryInspectionDialog(
            item = mem,
            currentLanguage = currentLanguage,
            onCopy = { viewModel.showMessage(extra.copiedMsg) },
            onDismiss = { inspectedMemory = null },
        )
    }
}

@Composable
private fun MemoryCard(
    item: MemoryItem,
    currentLanguage: AppLanguage,
    onInspect: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val categoryLabel = remember(item.category, currentLanguage) {
        MemoryCategory.fromRaw(item.category).displayLabel(currentLanguage)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.75.dp,
            if (item.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("memory_item_${item.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                MetallicBadge(text = categoryLabel, accentGold = true)
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
    }
}

@Composable
private fun MemoryInspectionDialog(
    item: MemoryItem,
    currentLanguage: AppLanguage,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
    val clipboard = LocalClipboardManager.current
    val categoryLabel = remember(item.category, currentLanguage) {
        MemoryCategory.fromRaw(item.category).displayLabel(currentLanguage)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetallicBadge(text = categoryLabel, accentGold = true)
                    MetallicBadge(text = if (item.active) extra.activeLabel else extra.inactiveLabel)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString("${item.title}\n\n${item.content}"))
                    onCopy()
                },
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(extra.copyLabel)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(strings.close)
            }
        },
    )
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
    currentLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String, MemoryCategory) -> Unit,
) {
    val strings = LocalAppStrings.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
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
                    label = { Text(extra.memoryTitleField) },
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
                            label = { Text(cat.displayLabel(currentLanguage)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(extra.memoryContentField) },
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
    currentLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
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
                    label = { Text(extra.commandTriggerField) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(extra.commandLabelField) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text(extra.commandInstructionField) },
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
    val strings = LocalAppStrings.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
    val clipboard = LocalClipboardManager.current
    val wikiState by viewModel.localWikiState.collectAsStateWithLifecycle()
    val curatedPacks = remember { viewModel.localWikiStore.curatedPacks }

    var customTopic by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<LocalWikiArticle>>(emptyList()) }
    var inspectedArticle by remember { mutableStateOf<LocalWikiArticle?>(null) }

    LaunchedEffect(searchQuery, wikiState.totalArticles) {
        searchResults = if (wikiState.totalArticles > 0) {
            viewModel.searchLocalWikipediaArticles(searchQuery, limit = 15)
        } else {
            emptyList()
        }
    }

    val isCurrentlyActiveOffline = !isOnline && localWikiEnabled && wikiState.totalArticles > 0
    val autoModeLabel = when {
        !localWikiEnabled -> extra.wikiStatusDisabled
        isCurrentlyActiveOffline -> extra.wikiStatusActiveOffline
        isOnline && wikiState.totalArticles > 0 -> extra.wikiStatusStandbyOnline
        isOnline -> extra.wikiStatusReadyDownload
        else -> extra.wikiStatusNoPacks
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
                                text = extra.wikiSearchTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = extra.wikiSearchDesc,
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

                    MetallicBadge(
                        text = autoModeLabel,
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        accentGold = isCurrentlyActiveOffline || localWikiEnabled,
                    )

                    Text(
                        text = "${wikiState.totalArticles} ${extra.wikiArticlesOnDevice} · ${formatWikiBytes(wikiState.dbSizeBytes)}",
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
                                text = wikiState.progressLabel.ifBlank { extra.wikiDownloading },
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
                            Text(extra.downloadLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                            Text(extra.updateLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                        text = extra.wikiCustomTopicTitle,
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
                            placeholder = { Text(extra.wikiCustomTopicPlaceholder) },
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
                            Text(extra.downloadShort)
                        }
                    }
                }
            }
        }

        item(key = "wiki_packs_header") {
            Text(
                text = "${extra.wikiPacksHeader} (${wikiState.downloadedPacks.size})",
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
                        Text(
                            text = spec.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (installed != null) {
                            IconButton(onClick = { viewModel.deleteWikipediaPack(installed.packId) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = extra.wikiDeletePackDesc,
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
                                "${installed.articleCount} ${extra.wikiArticlesSuffix} (${installed.lang}) · ${dateFormatter.format(Date(installed.updatedAtMs))}"
                            } else {
                                "${spec.topicsEs.size} ${extra.wikiReadyToDownloadSuffix}"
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
                            Text(if (installed != null) extra.updateLabel else extra.downloadLabel)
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
                                "${pack.articleCount} ${extra.wikiArticlesSuffix} (${pack.lang}) · ${dateFormatter.format(Date(pack.updatedAtMs))}",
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
                            Icon(Icons.Outlined.Refresh, contentDescription = extra.wikiUpdateTopicDesc)
                        }
                        IconButton(onClick = { viewModel.deleteWikipediaPack(pack.packId) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = extra.wikiDeleteTopicDesc,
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
                            text = extra.wikiExploreHeader,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = { viewModel.clearAllWikipedia() }) {
                            Text(extra.wikiClearDb, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(extra.wikiSearchPlaceholder) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = extra.wikiTapToInspectHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Title-only list for downloaded topics; full content opens in an inspection dialog on tap.
            items(searchResults, key = { "art_${it.id}" }) { article ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { inspectedArticle = article }
                        .testTag("wiki_article_${article.id}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        MetallicBadge(text = article.lang)
                    }
                }
            }
        }
    }

    inspectedArticle?.let { article ->
        val fullBody = article.body.ifBlank { article.summary }
        AlertDialog(
            onDismissRequest = { inspectedArticle = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    MetallicBadge(text = article.lang, accentGold = true)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = fullBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (article.url.isNotBlank()) {
                        Text(
                            text = article.url,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString("${article.title}\n\n$fullBody"))
                        viewModel.showMessage(extra.copiedMsg)
                    },
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(extra.copyLabel)
                }
            },
            confirmButton = {
                Button(onClick = { inspectedArticle = null }) {
                    Text(strings.close)
                }
            },
        )
    }
}

private fun formatWikiBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
