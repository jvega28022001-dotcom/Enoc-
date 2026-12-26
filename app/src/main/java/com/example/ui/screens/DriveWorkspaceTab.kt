package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DocumentExtractor
import com.example.core.DriveBridgeConfig
import com.example.core.GeneratedArtifact
import com.example.data.DriveFileItem
import com.example.data.DriveWorkspaceUiState
import com.example.data.EnocDriveBridgeClient
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.MetallicBadge
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DriveWorkspaceTabContent(
    viewModel: EnocViewModel,
    driveState: DriveWorkspaceUiState,
    driveConfig: DriveBridgeConfig,
    artifacts: List<GeneratedArtifact>,
    showConfigDialog: Boolean,
    onOpenConfigDialog: () -> Unit,
    onDismissConfigDialog: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSection by remember { mutableStateOf("Todas") }
    var showNewSectionDialog by remember { mutableStateOf(false) }
    var showWriteNoteDialog by remember { mutableStateOf(false) }
    var moveTargetFile by remember { mutableStateOf<DriveFileItem?>(null) }
    var previewFileTitle by remember { mutableStateOf<String?>(null) }
    var previewFileBody by remember { mutableStateOf<String?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }

    LaunchedEffect(driveConfig.isConfigured) {
        if (driveConfig.isConfigured && driveState.files.isEmpty() && !driveState.isBusy) {
            viewModel.refreshDriveFiles()
        }
    }

    val allSections = remember(driveState.sections) {
        listOf("Todas") + (EnocDriveBridgeClient.DEFAULT_SECTIONS + driveState.sections)
            .distinct()
            .sorted()
    }

    val filteredFiles = remember(driveState.files, selectedSection) {
        if (selectedSection == "Todas") driveState.files
        else driveState.files.filter { it.section.equals(selectedSection, ignoreCase = true) }
    }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "No se pudo abrir el enlace de Drive", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "drive_status_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    0.9.dp,
                    if (driveConfig.isConfigured) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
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
                            text = "Google Drive · Base Operativa",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        MetallicBadge(
                            text = if (driveConfig.isConfigured) "Conectado" else "Sin configurar",
                            icon = if (driveConfig.isConfigured) Icons.Outlined.CloudDone else Icons.Outlined.CloudQueue,
                            accentGold = driveConfig.isConfigured,
                        )
                    }
                    Text(
                        text = "Puente permanente gratuito vía Google Apps Script (sin caducidad de 7 días). Enoc solo organiza archivos dentro de /Enoc Workspace usando tus 15 GB gratis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (driveState.isBusy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    driveState.errorMessage?.let { err ->
                        Text(
                            text = "Error: $err",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (driveState.lastSyncedAtMs > 0L) {
                        val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                        Text(
                            text = "Última sincronización: ${fmt.format(Date(driveState.lastSyncedAtMs))} · ${driveState.files.size} archivos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenConfigDialog,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("configure_drive_bridge_button"),
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (driveConfig.isConfigured) "Configurar" else "Conectar Drive", maxLines = 1)
                        }
                        if (driveConfig.isConfigured) {
                            OutlinedButton(
                                onClick = { viewModel.refreshDriveFiles() },
                                enabled = !driveState.isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("refresh_drive_files_button"),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Actualizar", maxLines = 1)
                            }
                        }
                    }
                    if (driveConfig.isConfigured) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showNewSectionDialog = true },
                                enabled = !driveState.isBusy,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Nueva sección")
                            }
                            OutlinedButton(
                                onClick = { showWriteNoteDialog = true },
                                enabled = !driveState.isBusy,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Escribir doc")
                            }
                            if (artifacts.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.uploadAllArtifactsToDrive() },
                                    enabled = !driveState.isBusy,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Respaldar (${artifacts.size})")
                                }
                            }
                            if (driveState.rootFolderUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { openUrl(driveState.rootFolderUrl) },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Abrir Drive")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (driveConfig.isConfigured) {
            item(key = "drive_sections_filter") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allSections.forEach { sec ->
                        FilterChip(
                            selected = selectedSection == sec,
                            onClick = { selectedSection = sec },
                            label = { Text(sec, maxLines = 1) },
                        )
                    }
                }
            }

            if (filteredFiles.isEmpty()) {
                item(key = "drive_empty_files") {
                    EnocEmptyState(
                        icon = Icons.Outlined.CloudQueue,
                        title = if (driveState.isBusy) "Consultando Google Drive..." else "Sin archivos en esta sección",
                        subtitle = "Los PDFs, documentos Markdown, ZIPs, imágenes y reportes de tareas 24/7 aparecerán aquí automáticamente.",
                    )
                }
            } else {
                items(filteredFiles, key = { it.id }) { item ->
                    DriveFileCard(
                        item = item,
                        onPreview = {
                            previewFileTitle = item.name
                            previewFileBody = null
                            isLoadingPreview = true
                            scope.launch {
                                val res = viewModel.readDriveFilePreview(item.id)
                                previewFileBody = res.getOrElse {
                                    "No se pudo leer el archivo: ${it.localizedMessage ?: "error"}"
                                }
                                isLoadingPreview = false
                            }
                        },
                        onOpen = { if (item.url.isNotBlank()) openUrl(item.url) },
                        onMove = { moveTargetFile = item },
                        onDelete = { viewModel.trashDriveFile(item) },
                    )
                }
            }
        } else {
            item(key = "drive_unconfigured_state") {
                EnocEmptyState(
                    icon = Icons.Outlined.CloudQueue,
                    title = "Activa tu nube personal gratis",
                    subtitle = "Pega el script de cloud-worker/enoc_drive_bridge.gs en script.google.com, define tu ENOC_BRIDGE_TOKEN y conecta la URL /exec arriba.",
                )
            }
        }
    }

    if (showConfigDialog) {
        DriveBridgeConfigDialog(
            currentConfig = driveConfig,
            onDismiss = onDismissConfigDialog,
            onSaveAndConnect = { url, token, syncArt, syncTasks ->
                viewModel.saveAndConnectDriveBridge(url, token, syncArt, syncTasks)
                onDismissConfigDialog()
            },
            onDisconnect = {
                viewModel.disconnectDriveBridge()
                onDismissConfigDialog()
            },
        )
    }

    if (showNewSectionDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewSectionDialog = false },
            title = { Text("Nueva sección en Drive", color = MaterialTheme.colorScheme.primary) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la carpeta (ej. Finanzas)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.createDriveSection(name.trim())
                        showNewSectionDialog = false
                    },
                ) { Text("Crear") }
            },
            dismissButton = {
                TextButton(onClick = { showNewSectionDialog = false }) { Text("Cancelar") }
            },
        )
    }

    if (showWriteNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var section by remember { mutableStateOf("Documentos") }
        AlertDialog(
            onDismissRequest = { showWriteNoteDialog = false },
            title = { Text("Escribir documento en Drive", color = MaterialTheme.colorScheme.primary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Título del archivo (.md)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        allSections.filter { it != "Todas" }.forEach { sec ->
                            FilterChip(
                                selected = section == sec,
                                onClick = { section = sec },
                                label = { Text(sec) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Contenido Markdown") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank() && body.isNotBlank(),
                    onClick = {
                        viewModel.writeNoteToDrive(section, title.trim(), body)
                        showWriteNoteDialog = false
                    },
                ) { Text("Guardar en Drive") }
            },
            dismissButton = {
                TextButton(onClick = { showWriteNoteDialog = false }) { Text("Cancelar") }
            },
        )
    }

    moveTargetFile?.let { file ->
        var targetSec by remember { mutableStateOf(file.section) }
        AlertDialog(
            onDismissRequest = { moveTargetFile = null },
            title = { Text("Mover \"${file.name}\"", color = MaterialTheme.colorScheme.primary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Elige la sección destino dentro de Enoc Workspace:", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        allSections.filter { it != "Todas" }.forEach { sec ->
                            FilterChip(
                                selected = targetSec == sec,
                                onClick = { targetSec = sec },
                                label = { Text(sec) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.moveDriveFile(file, targetSec)
                    moveTargetFile = null
                }) { Text("Mover") }
            },
            dismissButton = {
                TextButton(onClick = { moveTargetFile = null }) { Text("Cancelar") }
            },
        )
    }

    previewFileTitle?.let { title ->
        AlertDialog(
            onDismissRequest = {
                previewFileTitle = null
                previewFileBody = null
            },
            title = { Text(title, color = MaterialTheme.colorScheme.primary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (isLoadingPreview) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Leyendo desde Google Drive...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        FormattedAiText(text = previewFileBody.orEmpty())
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    previewFileTitle = null
                    previewFileBody = null
                }) { Text("Cerrar") }
            },
        )
    }
}

@Composable
private fun DriveFileCard(
    item: DriveFileItem,
    onPreview: () -> Unit,
    onOpen: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${DocumentExtractor.formatBytes(item.sizeBytes)} · ${if (item.updatedAtMs > 0) fmt.format(Date(item.updatedAtMs)) else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MetallicBadge(text = item.section, accentGold = true)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPreview) {
                    Icon(Icons.Outlined.Visibility, contentDescription = "Leer archivo", tint = MaterialTheme.colorScheme.secondary)
                }
                IconButton(onClick = onOpen) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = "Abrir en Drive", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onMove) {
                    Icon(Icons.Outlined.DriveFileMove, contentDescription = "Mover a otra sección", tint = MaterialTheme.colorScheme.secondary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Enviar a papelera", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun DriveBridgeConfigDialog(
    currentConfig: DriveBridgeConfig,
    onDismiss: () -> Unit,
    onSaveAndConnect: (String, String, Boolean, Boolean) -> Unit,
    onDisconnect: () -> Unit,
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(currentConfig.bridgeUrl) }
    var token by remember { mutableStateOf(currentConfig.bridgeToken) }
    var syncArtifacts by remember { mutableStateOf(currentConfig.autoSyncArtifacts) }
    var syncTasks by remember { mutableStateOf(currentConfig.autoSyncTasks) }

    val copySecretNames = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("GitHub Secrets Drive", "ENOC_DRIVE_BRIDGE_URL\nENOC_DRIVE_BRIDGE_TOKEN"))
        Toast.makeText(context, "Nombres de GitHub Secrets copiados", Toast.LENGTH_SHORT).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conectar Google Drive (Gratis)", color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "1. Abre script.google.com → Nuevo proyecto y pega cloud-worker/enoc_drive_bridge.gs.\n" +
                        "2. En Configuración → Propiedades de secuencia de comandos, crea ENOC_BRIDGE_TOKEN con una clave privada.\n" +
                        "3. Implementa como Aplicación web (Ejecutar como: Yo · Acceso: Cualquier usuario) y pega la URL /exec abajo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL Web App (/exec)") },
                    placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_bridge_url_input"),
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("ENOC_BRIDGE_TOKEN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_bridge_token_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-guardar PDFs, Docs, ZIPs e imágenes", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = syncArtifacts, onCheckedChange = { syncArtifacts = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-guardar reportes de tareas 24/7", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = syncTasks, onCheckedChange = { syncTasks = it })
                }
                TextButton(
                    onClick = copySecretNames,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copiar nombres para GitHub Secrets (Opción B)", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = url.trim().startsWith("https://script.google.com/") && token.isNotBlank(),
                onClick = { onSaveAndConnect(url.trim(), token.trim(), syncArtifacts, syncTasks) },
                modifier = Modifier.testTag("save_drive_bridge_button"),
            ) {
                Text("Conectar y crear secciones")
            }
        },
        dismissButton = {
            Row {
                if (currentConfig.isConfigured) {
                    TextButton(onClick = onDisconnect) {
                        Text("Desconectar", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
    )
}
