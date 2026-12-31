package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.NotionItemSummary
import com.example.data.NotionPermissionLevel
import com.example.data.NotionUiState
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.EmeraldVerified

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotionIntegrationCard(
    state: NotionUiState,
    onSaveAndConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onChangePermission: (NotionPermissionLevel) -> Unit,
    onSearch: (String) -> Unit,
    onReadPage: (NotionItemSummary) -> Unit,
    onCreatePage: (parent: NotionItemSummary, title: String, lines: List<String>, asTodos: Boolean) -> Unit,
    onAppendBlocks: (page: NotionItemSummary, lines: List<String>, asTodos: Boolean) -> Unit,
    onArchivePage: (NotionItemSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showTokenEditor by remember(state.isConfigured) { mutableStateOf(!state.isConfigured) }

    var actionParent by remember { mutableStateOf<NotionItemSummary?>(null) }
    var actionModeAppend by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftBody by remember { mutableStateOf("") }
    var draftAsTodos by remember { mutableStateOf(false) }
    var archiveCandidate by remember { mutableStateOf<NotionItemSummary?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.8.dp,
            if (state.isConfigured) EmeraldVerified.copy(alpha = 0.55f) else AntiqueGold.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("notion_integration_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = if (state.isConfigured) EmeraldVerified else AntiqueGold,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Notion · Conector Directo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (state.isConfigured) EmeraldVerified else AntiqueGold,
                        )
                        Text(
                            text = if (state.isConfigured) {
                                "${state.workspaceName.ifBlank { "Conectado" }} · ${state.botName}"
                            } else {
                                "Sin configurar · Token cifrado en Android Keystore"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                MetallicBadge(
                    text = if (state.isConfigured) state.permissionLevel.labelEs else "Off",
                    accentGold = state.isConfigured,
                )
            }

            if (showTokenEditor) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it.trim() },
                    label = { Text("Token de integración interna (ntn_... o secret_...)") },
                    placeholder = { Text("Pega tu token desde notion.so/profile/integrations") },
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showToken) "Ocultar token" else "Mostrar token",
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notion_token_input"),
                )
                Text(
                    text = "Comparte las páginas o bases de datos de Notion con tu integración para que Enoc pueda verlas. El token se guarda cifrado en tu dispositivo.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (tokenInput.isNotBlank()) {
                                onSaveAndConnect(tokenInput)
                                tokenInput = ""
                                showTokenEditor = false
                            }
                        },
                        enabled = !state.isBusy && tokenInput.length >= 10,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notion_connect_button"),
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Conectar Notion", maxLines = 1)
                    }
                    if (state.isConfigured) {
                        TextButton(onClick = { showTokenEditor = false }) { Text("Cancelar") }
                    }
                }
            } else {
                // Permission selector (granularity explicitly requested by user)
                Text(
                    text = "Permisos concedidos a Enoc:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AntiqueGold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotionPermissionLevel.entries.forEach { level ->
                        val selected = state.permissionLevel == level
                        FilterChip(
                            selected = selected,
                            onClick = { onChangePermission(level) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(level.labelEs, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                                selectedLabelColor = AntiqueGold,
                                selectedLeadingIconColor = AntiqueGold,
                            ),
                            modifier = Modifier.testTag("notion_perm_${level.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = state.permissionLevel.summaryEs,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Search bar + Refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Buscar en Notion") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notion_search_input"),
                    )
                    Button(
                        onClick = { onSearch(searchQuery) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("notion_search_button"),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = "Buscar", modifier = Modifier.size(18.dp))
                    }
                }

                // Connection management row
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showTokenEditor = true },
                        modifier = Modifier.weight(1f),
                    ) { Text("Cambiar token", maxLines = 1) }
                    OutlinedButton(
                        onClick = onDisconnect,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f),
                    ) { Text("Desconectar", maxLines = 1) }
                }
            }

            if (state.isBusy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AntiqueGold)
                    Text("Consultando Notion…", style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                }
            }
            state.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Results list
            if (state.items.isNotEmpty()) {
                Text(
                    text = "Resultados (${state.items.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AntiqueGold,
                )
                state.items.take(12).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = AntiqueGold)
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = if (item.objectType == "database") "DB" else "Página",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onReadPage(item) },
                                    enabled = !state.isBusy && item.objectType == "page",
                                ) { Text("Leer", style = MaterialTheme.typography.labelSmall) }
                                if (state.permissionLevel.canEdit) {
                                    if (item.objectType == "page") {
                                        OutlinedButton(
                                            onClick = {
                                                actionParent = item
                                                actionModeAppend = true
                                                draftTitle = ""
                                                draftBody = ""
                                                draftAsTodos = false
                                            },
                                            enabled = !state.isBusy,
                                        ) { Text("Añadir texto", style = MaterialTheme.typography.labelSmall) }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            actionParent = item
                                            actionModeAppend = false
                                            draftTitle = ""
                                            draftBody = ""
                                            draftAsTodos = false
                                        },
                                        enabled = !state.isBusy,
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(2.dp))
                                        Text("Nueva página", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (state.permissionLevel.canDeleteOrAdmin && item.objectType == "page") {
                                    OutlinedButton(
                                        onClick = { archiveCandidate = item },
                                        enabled = !state.isBusy,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(2.dp))
                                        Text("Archivar", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.selectedPageText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.6.dp, AntiqueGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Contenido: ${state.selectedPageTitle}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = AntiqueGold,
                        )
                        Text(
                            text = state.selectedPageText.take(2400),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }

    // Create page or append blocks dialog
    actionParent?.let { parent ->
        AlertDialog(
            onDismissRequest = { actionParent = null },
            title = {
                Text(if (actionModeAppend) "Añadir a ${parent.title}" else "Nueva página en ${parent.title}")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!actionModeAppend) {
                        OutlinedTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it.take(180) },
                            label = { Text("Título") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = draftBody,
                        onValueChange = { draftBody = it.take(3000) },
                        label = { Text("Contenido (una línea por bloque)") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Crear como tareas (checkbox)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = draftAsTodos, onCheckedChange = { draftAsTodos = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val lines = draftBody.lines().map { it.trim() }.filter { it.isNotBlank() }
                        if (actionModeAppend) {
                            onAppendBlocks(parent, lines, draftAsTodos)
                        } else {
                            onCreatePage(parent, draftTitle, lines, draftAsTodos)
                        }
                        actionParent = null
                    },
                    enabled = if (actionModeAppend) draftBody.isNotBlank() else draftTitle.isNotBlank(),
                ) { Text("Guardar en Notion") }
            },
            dismissButton = {
                TextButton(onClick = { actionParent = null }) { Text("Cancelar") }
            },
        )
    }

    // Archive confirmation dialog (extra safety even in FULL_ACCESS)
    archiveCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { archiveCandidate = null },
            title = { Text("¿Archivar página en Notion?") },
            text = { Text("Se archivará '${target.title}'. Podrás restaurarla desde la papelera de Notion.") },
            confirmButton = {
                Button(
                    onClick = {
                        onArchivePage(target)
                        archiveCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Sí, archivar") }
            },
            dismissButton = {
                TextButton(onClick = { archiveCandidate = null }) { Text("Cancelar") }
            },
        )
    }
}
