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
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ZoteroItemSummary
import com.example.data.ZoteroPermissionLevel
import com.example.data.ZoteroUiState
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.EmeraldVerified

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoteroIntegrationCard(
    state: ZoteroUiState,
    onSaveAndConnect: (userId: String, apiKey: String) -> Unit,
    onDisconnect: () -> Unit,
    onChangePermission: (ZoteroPermissionLevel) -> Unit,
    onSearch: (String) -> Unit,
    onExport: (String) -> Unit,
    onAddCardToLibrary: (ZoteroItemSummary) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var userIdInput by remember(state.userId) { mutableStateOf(state.userId) }
    var apiKeyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showEditor by remember(state.isConfigured) { mutableStateOf(!state.isConfigured) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.8.dp,
            if (state.isConfigured) EmeraldVerified.copy(alpha = 0.55f) else AntiqueGold.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("zotero_integration_card"),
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
                        imageVector = Icons.Outlined.Book,
                        contentDescription = null,
                        tint = if (state.isConfigured) EmeraldVerified else AntiqueGold,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Zotero · Bibliografía Web API v3",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (state.isConfigured) EmeraldVerified else AntiqueGold,
                        )
                        Text(
                            text = if (state.isConfigured) {
                                "${state.username.ifBlank { "Usuario ${state.userId}" }} · ${state.items.size} ref."
                            } else {
                                "Clave cifrada en Android Keystore · Solo leer por defecto"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (state.isConfigured) {
                    TextButton(
                        onClick = { showEditor = !showEditor },
                        modifier = Modifier.testTag("zotero_toggle_editor_button"),
                    ) {
                        Text(if (showEditor) "Ocultar" else "Clave")
                    }
                }
            }

            // Permission selector
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZoteroPermissionLevel.entries.forEach { level ->
                    val selected = state.permissionLevel == level
                    FilterChip(
                        selected = selected,
                        onClick = { onChangePermission(level) },
                        label = { Text(level.labelEs) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("zotero_perm_${level.name.lowercase()}"),
                    )
                }
            }
            Text(
                text = state.permissionLevel.summaryEs,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (showEditor) {
                OutlinedTextField(
                    value = userIdInput,
                    onValueChange = { userIdInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Zotero User ID numérico") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zotero_user_id_input"),
                )
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Zotero API Key privada") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showKey) "Ocultar clave" else "Mostrar clave",
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zotero_api_key_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveAndConnect(userIdInput, apiKeyInput)
                            apiKeyInput = ""
                        },
                        enabled = !state.isBusy && userIdInput.isNotBlank() && apiKeyInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zotero_connect_button"),
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Conectar")
                    }
                    if (state.isConfigured) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("zotero_disconnect_button"),
                        ) {
                            Text("Desconectar")
                        }
                    }
                }
            }

            if (state.isConfigured) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar en Zotero…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { onSearch(searchQuery) },
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("zotero_search_button"),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = "Buscar en Zotero", modifier = Modifier.size(18.dp))
                    }
                }

                if (state.items.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExport("BIBTEX") },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("zotero_export_bibtex"),
                        ) { Text("BibTeX") }
                        OutlinedButton(
                            onClick = { onExport("RIS") },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("zotero_export_ris"),
                        ) { Text("RIS") }
                        OutlinedButton(
                            onClick = { onExport("CSL") },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("zotero_export_csl"),
                        ) { Text("CSL JSON") }
                    }
                }

                state.items.take(6).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOfNotNull(
                                        item.creators.takeIf { it.isNotBlank() },
                                        item.date.takeIf { it.isNotBlank() },
                                        item.doi.takeIf { it.isNotBlank() }?.let { "DOI: $it" },
                                    ).joinToString(" · ").ifBlank { item.itemType },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { onAddCardToLibrary(item) },
                                modifier = Modifier.testTag("zotero_import_card_${item.key}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Guardar ficha Dublin Core en Biblioteca",
                                    tint = AntiqueGold,
                                )
                            }
                        }
                    }
                }

                if (state.exportedText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Exportación ${state.exportedFormat}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AntiqueGold,
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(state.exportedText))
                                        onNotify("Exportación ${state.exportedFormat} copiada")
                                    }
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copiar exportación")
                                }
                            }
                            Text(
                                text = state.exportedText.take(650),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 10,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            state.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (msg.startsWith("Error")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
