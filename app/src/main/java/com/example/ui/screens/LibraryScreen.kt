package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LibraryCategory
import com.example.data.LibraryDocument
import com.example.data.UiState
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.displayLabel
import com.example.i18n.extraLabelsFor
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
import com.example.ui.components.ResearchRigourCard
import com.example.viewmodel.EnocViewModel

@Composable
fun LibraryScreen(
    viewModel: EnocViewModel,
) {
    val strings = LocalAppStrings.current
    val currentLanguage = LocalAppLanguage.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }

    val libraryUi by viewModel.libraryState.collectAsStateWithLifecycle()
    val uploadState by viewModel.libraryUploadState.collectAsStateWithLifecycle()
    val rigourBusy by viewModel.rigourBusy.collectAsStateWithLifecycle()
    val primaryHits by viewModel.primarySourceHits.collectAsStateWithLifecycle()
    val iiifSummary by viewModel.iiifSummary.collectAsStateWithLifecycle()
    val oaiRecords by viewModel.oaiRecords.collectAsStateWithLifecycle()
    val lastDoiResult by viewModel.lastDoiResult.collectAsStateWithLifecycle()
    val provenanceCards by viewModel.provenanceCards.collectAsStateWithLifecycle()
    val claimEntries by viewModel.claimEntries.collectAsStateWithLifecycle()
    val rigourStatus by viewModel.rigourStatus.collectAsStateWithLifecycle()
    val docs = (libraryUi as? UiState.Success)?.data.orEmpty()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<LibraryCategory?>(null) }
    var showCreateNoteDialog by remember { mutableStateOf(false) }
    var inspectingDoc by remember { mutableStateOf<LibraryDocument?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadLibraryFile(uri)
        }
    }

    val filteredDocs = remember(docs, searchQuery, selectedCategory) {
        docs.filter { doc ->
            val catOk = selectedCategory == null || doc.category == selectedCategory!!.name
            val qOk = searchQuery.isBlank() ||
                doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.content.contains(searchQuery, ignoreCase = true) ||
                doc.fileName.contains(searchQuery, ignoreCase = true)
            catOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = strings.libraryTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.librarySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "text/*",
                                    "application/json",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "*/*",
                                )
                            )
                        },
                        enabled = !uploadState.isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_library_file_button"),
                    ) {
                        if (uploadState.isUploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(extra.uploadingLabel, maxLines = 1)
                        } else {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.uploadDocument, maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { showCreateNoteDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_library_note_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.createNoteDoc, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("${extra.allLabel} (${docs.size})") },
                    )
                    LibraryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.displayLabel(currentLanguage)) },
                        )
                    }
                }
            }
        }
        GoldSilverDivider()

        // Live upload progress banner (persists even if switching tabs)
        AnimatedVisibility(visible = uploadState.isUploading) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("library_upload_progress"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = uploadState.fileName.ifBlank { "Procesando documento…" },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = uploadState.stage.ifBlank { "Leyendo archivo…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }

        // Persistent upload error banner
        AnimatedVisibility(visible = uploadState.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("library_upload_error"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = uploadState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.dismissLibraryUploadError() }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = strings.close,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Surface Firestore list error instead of showing empty state silently
        val listError = (libraryUi as? UiState.Error)?.message
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "research_rigour_card") {
                ResearchRigourCard(
                    isBusy = rigourBusy,
                    primaryHits = primaryHits,
                    iiifSummary = iiifSummary,
                    oaiRecords = oaiRecords,
                    lastDoiResult = lastDoiResult,
                    provenanceCards = provenanceCards,
                    claims = claimEntries,
                    statusMessage = rigourStatus,
                    onSearchPrimaryArchives = { viewModel.searchPrimaryArchives(it) },
                    onInspectIiif = { viewModel.inspectIiifManifest(it) },
                    onQueryOaiPmh = { viewModel.queryOaiPmh(it) },
                    onVerifyDoi = { viewModel.verifyDoi(it) },
                    onSavePrimaryHitAsCard = { viewModel.savePrimaryHitAsCard(it) },
                    onSaveDoiAsCard = { viewModel.saveDoiAsCard(it) },
                    onDeleteCard = { viewModel.deleteProvenanceCard(it) },
                    onAddClaim = { c, s, l -> viewModel.addClaimEvidence(c, s, l) },
                    onCycleClaimStatus = { viewModel.cycleClaimStatus(it) },
                    onDeleteClaim = { viewModel.deleteClaimEvidence(it) },
                    onNotify = { viewModel.showMessage(it) },
                )
            }
            if (listError != null && docs.isEmpty()) {
                item(key = "library_error") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = listError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else if (filteredDocs.isEmpty()) {
                item(key = "library_empty") {
                    EnocEmptyState(
                        icon = Icons.Outlined.MenuBook,
                        title = strings.emptyLibraryTitle,
                        subtitle = strings.emptyLibrarySubtitle,
                    )
                }
            } else {
                items(filteredDocs, key = { it.id }) { doc ->
                    LibraryDocCard(
                        doc = doc,
                        onInspect = { inspectingDoc = doc },
                        onToggleAi = { viewModel.toggleLibraryDocForAi(doc) },
                        onDelete = { viewModel.deleteLibraryDoc(doc.id) },
                    )
                }
            }
        }
    }

    if (showCreateNoteDialog) {
        CreateLibraryNoteDialog(
            onDismiss = { showCreateNoteDialog = false },
            onSave = { title, category, content ->
                val words = content.trim().split(Regex("\\s+")).count { it.isNotBlank() }.toLong()
                viewModel.addLibraryDocument(
                    title = title,
                    fileName = "${title.lowercase().replace(" ", "_").take(40)}.md",
                    mimeType = "text/markdown",
                    category = category,
                    content = content,
                    wordCount = words,
                    readOnly = true,
                )
                showCreateNoteDialog = false
            },
        )
    }

    inspectingDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { inspectingDoc = null },
            title = {
                Column {
                    Text(doc.title, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "${doc.fileName} · v${doc.version} · ${doc.wordCount} palabras",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = doc.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingDoc = null }) {
                    Text(strings.close)
                }
            },
        )
    }
}

@Composable
private fun LibraryDocCard(
    doc: LibraryDocument,
    onInspect: () -> Unit,
    onToggleAi: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.8.dp,
            if (doc.enabledForAi) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        onClick = onInspect,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${doc.fileName} · ${doc.wordCount} palabras · ${doc.queryCount} citas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Text(
                text = doc.content.replace("\n", " "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val lang = LocalAppLanguage.current
                    val localizedCategory = runCatching {
                        LibraryCategory.valueOf(doc.category).displayLabel(lang)
                    }.getOrDefault(doc.category)
                    MetallicBadge(text = localizedCategory, accentGold = false)
                    if (doc.readOnly) {
                        MetallicBadge(
                            text = strings.readOnlySeal,
                            icon = Icons.Outlined.Lock,
                            accentGold = true,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.consultableByAi,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = doc.enabledForAi,
                        onCheckedChange = { onToggleAi() },
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateLibraryNoteDialog(
    onDismiss: () -> Unit,
    onSave: (String, LibraryCategory, String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val currentLanguage = com.example.i18n.LocalAppLanguage.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(LibraryCategory.REFERENCE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createNoteDoc, color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(extra.docTitleField) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LibraryCategory.entries.forEach { cat ->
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
                    label = { Text(extra.docContentField) },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), category, content.trim()) },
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
