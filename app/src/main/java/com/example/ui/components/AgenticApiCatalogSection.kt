package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgenticApiCatalogState
import com.example.data.AgenticApiCategory
import com.example.data.AgenticApiEntry
import com.example.data.ApiConnector
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.EmeraldVerified
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Searchable catalog card for Agentic AI APIs, Models, and MCP Servers
 * inspired by `cporter202/agentic-ai-apis` (read-only GitHub sync + offline curated picks).
 */
@Composable
fun AgenticApiCatalogSection(
    catalogState: AgenticApiCatalogState,
    existingConnectors: List<ApiConnector>,
    onSync: () -> Unit,
    onAddConnector: (AgenticApiEntry) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AgenticApiCategory?>(null) }
    var onlyFreeNoKey by remember { mutableStateOf(false) }

    val existingUrls = remember(existingConnectors) {
        existingConnectors.map { it.endpointUrl.trimEnd('/') }.toSet()
    }
    val q = searchQuery.trim().lowercase(Locale.ROOT)
    val filtered = remember(catalogState.entries, q, selectedCategory, onlyFreeNoKey) {
        catalogState.entries.filter { entry ->
            (selectedCategory == null || entry.category == selectedCategory) &&
                (!onlyFreeNoKey || !entry.requiresApiKey) &&
                (q.isBlank() || entry.name.lowercase().contains(q) ||
                    entry.descriptionEs.lowercase().contains(q) ||
                    entry.endpointUrl.lowercase().contains(q))
        }.take(60)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.85.dp, AntiqueGold.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agentic_api_catalog_section"),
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
                    Icon(Icons.Outlined.Hub, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "Catálogo APIs Agénticas & MCP",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AntiqueGold,
                        )
                        Text(
                            text = catalogState.repoSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSync,
                    enabled = !catalogState.isSyncing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("sync_agentic_apis_button"),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (catalogState.isSyncing) "..." else "Sync", maxLines = 1)
                }
            }

            if (catalogState.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AntiqueGold)
            }

            catalogState.syncError?.let { err ->
                Text(
                    text = "Aviso sync GitHub: $err",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (catalogState.lastSyncedMs > 0L) {
                val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                Text(
                    text = "Última sincronización: ${fmt.format(Date(catalogState.lastSyncedMs))} · ${catalogState.entries.size} entradas locales",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(15.dp))
                Text(
                    text = "Solo HTTPS de lectura segura. Las APIs con clave propia se agregan bajo aprobación Sentinel.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar API, modelo o servidor MCP...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agentic_api_search_input"),
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("Todas", maxLines = 1) },
                )
                AgenticApiCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.labelEs, maxLines = 1) },
                    )
                }
                FilterChip(
                    selected = onlyFreeNoKey,
                    onClick = { onlyFreeNoKey = !onlyFreeNoKey },
                    label = { Text("Sin clave", maxLines = 1) },
                )
            }

            filtered.forEach { entry ->
                val alreadyAdded = entry.endpointUrl.trimEnd('/') in existingUrls
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        0.65.dp,
                        if (alreadyAdded) EmeraldVerified.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            MetallicBadge(text = entry.category.labelEs, accentGold = true)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MetallicBadge(
                                text = if (entry.requiresApiKey) "API Key propia" else "Gratis · Sin clave",
                                accentGold = !entry.requiresApiKey,
                            )
                            MetallicBadge(text = entry.sourceLabel, accentGold = false)
                        }
                        Text(
                            text = entry.descriptionEs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = entry.endpointUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Button(
                            onClick = { onAddConnector(entry) },
                            enabled = !alreadyAdded,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_catalog_api_${entry.id}"),
                        ) {
                            Icon(
                                imageVector = if (alreadyAdded) Icons.Outlined.CheckCircle else Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (alreadyAdded) "Ya conectado" else "Conectar en 1 toque")
                        }
                    }
                }
            }
        }
    }
}
