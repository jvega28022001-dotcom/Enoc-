package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import com.example.core.LocalPreferences
import com.example.data.McpHubState
import com.example.data.McpServerConfig
import com.example.data.McpToolInfo
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
import com.example.ui.theme.EmeraldVerified
import com.example.viewmodel.EnocViewModel
import java.util.Locale

@Composable
fun EnocAdvancedLabSection(
    viewModel: EnocViewModel,
    localPrefs: LocalPreferences,
) {
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val offlineState by viewModel.offlineModelsState.collectAsStateWithLifecycle()
    val evalReport by viewModel.lastEvalReport.collectAsStateWithLifecycle()
    val compareOutcome by viewModel.lastComparisonOutcome.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshOfflineModels()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Laboratorio Abierto · $0",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )

        // 1. Escudo de Privacidad PII (Presidio-lite)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = EmeraldVerified,
                        modifier = Modifier.size(24.dp),
                    )
                    Column {
                        Text("Escudo de Privacidad PII", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Enmascara correos, claves, tarjetas y documentos antes de consultar IAs en la nube.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = localPrefs.piiShieldEnabled,
                    onCheckedChange = { viewModel.setPiiShieldEnabled(it) },
                    modifier = Modifier.testTag("pii_shield_toggle"),
                )
            }
        }

        // 2. Servidor Propio (Ollama / vLLM / LM Studio) & SearXNG Privado
        SelfHostedServerCard(
            localPrefs = localPrefs,
            onSaveLlm = { url, model, key -> viewModel.saveCustomLlmConfig(url, model, key) },
            onSaveSearxng = { url -> viewModel.saveCustomSearxngUrl(url) },
        )

        // 3. MCP Hub (HTTPS JSON-RPC 2.0 + Live Official Registry Search)
        McpHubCard(
            viewModel = viewModel,
            mcpState = mcpState,
        )

        // 4. Modelos Abiertos Offline (LiteRT-LM / sherpa-onnx)
        OfflineModelsCard(
            viewModel = viewModel,
            ramGb = offlineState.deviceRamGb,
            freeGb = offlineState.freeStorageGb,
            downloadedIds = offlineState.downloadedIds,
            downloadingId = offlineState.downloadingId,
            progress = offlineState.downloadProgress,
            statusMsg = offlineState.statusMessage,
        )

        // 5. Evaluador / Comparador & Validador JSON
        EvaluatorAndJsonCard(
            viewModel = viewModel,
            evalSummary = evalReport?.let {
                "Puntaje: ${it.overallScore}/100 · ${it.verdictEs}\n" +
                    "Cobertura ${it.coverageScore} · Fidelidad ${it.groundednessScore} · Claridad ${it.clarityScore} · Seguridad ${it.safetyScore}" +
                    if (it.findingsEs.isNotEmpty()) "\n• " + it.findingsEs.joinToString("\n• ") else ""
            },
            compareSummary = compareOutcome?.let {
                "Ganador: ${it.winnerLabel}\nA: ${it.reportA.overallScore}/100 (${it.reportA.verdictEs})\nB: ${it.reportB.overallScore}/100 (${it.reportB.verdictEs})"
            },
        )
    }
}

@Composable
private fun SelfHostedServerCard(
    localPrefs: LocalPreferences,
    onSaveLlm: (String, String, String) -> Unit,
    onSaveSearxng: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var llmUrl by remember(localPrefs.customLlmUrl) { mutableStateOf(localPrefs.customLlmUrl) }
    var llmModel by remember(localPrefs.customLlmModel) { mutableStateOf(localPrefs.customLlmModel) }
    var llmKey by remember(localPrefs.customLlmApiKey) { mutableStateOf(localPrefs.customLlmApiKey) }
    var searxUrl by remember(localPrefs.customSearxngUrl) { mutableStateOf(localPrefs.customSearxngUrl) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Servidor Propio · SearXNG", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (localPrefs.customLlmModel.isNotBlank()) "Activo: ${localPrefs.customLlmModel}"
                            else "Conecta Ollama, vLLM, LM Studio o SearXNG privado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("toggle_custom_server_card"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Contraer servidor propio" else "Expandir servidor propio",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = llmUrl,
                        onValueChange = { llmUrl = it },
                        label = { Text("URL OpenAI-compatible (Ollama/vLLM)") },
                        placeholder = { Text("http://192.168.1.10:11434 o https://...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_llm_url_input"),
                    )
                    OutlinedTextField(
                        value = llmModel,
                        onValueChange = { llmModel = it },
                        label = { Text("Nombre del modelo") },
                        placeholder = { Text("qwen3:4b / llama3.2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_llm_model_input"),
                    )
                    OutlinedTextField(
                        value = llmKey,
                        onValueChange = { llmKey = it },
                        label = { Text("API Key opcional") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_llm_key_input"),
                    )
                    Button(
                        onClick = { onSaveLlm(llmUrl, llmModel, llmKey) },
                        modifier = Modifier.fillMaxWidth().testTag("save_custom_llm_btn"),
                    ) {
                        Text("Guardar servidor LLM")
                    }
                    GoldSilverDivider()
                    OutlinedTextField(
                        value = searxUrl,
                        onValueChange = { searxUrl = it },
                        label = { Text("URL SearXNG privada opcional") },
                        placeholder = { Text("https://tu-searxng.ejemplo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_searxng_url_input"),
                    )
                    OutlinedButton(
                        onClick = { onSaveSearxng(searxUrl) },
                        modifier = Modifier.fillMaxWidth().testTag("save_custom_searxng_btn"),
                    ) {
                        Text("Guardar SearXNG")
                    }
                }
            }
        }
    }
}

private data class McpRegistryStrings(
    val subtitle: String,
    val registryHeader: String,
    val searchPlaceholder: String,
    val searchBtn: String,
    val remoteOnlyChip: String,
    val addOneTap: String,
    val addedBadge: String,
    val localOnlyBadge: String,
    val copyRepoDesc: String,
    val emptyHint: String,
    val noMatches: String,
    val manualHeader: String,
    val testBtn: String,
    val runToolBtn: String,
    val toolDialogTitle: String,
    val toolArgsLabel: String,
    val sendSentinelBtn: String,
    val cancelBtn: String,
    val repoCopiedMsg: String,
)

private fun mcpStringsFor(lang: AppLanguage): McpRegistryStrings = when (lang) {
    AppLanguage.EN -> McpRegistryStrings(
        subtitle = "JSON-RPC 2.0 HTTPS client + live Official MCP Registry",
        registryHeader = "Official MCP Registry (live)",
        searchPlaceholder = "Search e.g. fetch, time, docs, notion…",
        searchBtn = "Search",
        remoteOnlyChip = "HTTPS ready (1-tap)",
        addOneTap = "Add",
        addedBadge = "Added",
        localOnlyBadge = "PC/Docker only",
        copyRepoDesc = "Copy repository URL",
        emptyHint = "Tap Search to browse verified servers from registry.modelcontextprotocol.io and add HTTPS remotes with one tap.",
        noMatches = "No servers matched. Try disabling the HTTPS filter or another term.",
        manualHeader = "Or add a custom HTTPS endpoint",
        testBtn = "Test",
        runToolBtn = "Run",
        toolDialogTitle = "Run MCP tool (Sentinel)",
        toolArgsLabel = "JSON arguments",
        sendSentinelBtn = "Approve in Sentinel",
        cancelBtn = "Cancel",
        repoCopiedMsg = "Repository URL copied",
    )
    AppLanguage.PT -> McpRegistryStrings(
        subtitle = "Cliente JSON-RPC 2.0 HTTPS + Registro Oficial MCP ao vivo",
        registryHeader = "Registro Oficial MCP (ao vivo)",
        searchPlaceholder = "Buscar ex.: fetch, time, docs, notion…",
        searchBtn = "Buscar",
        remoteOnlyChip = "HTTPS prontos (1 toque)",
        addOneTap = "Adicionar",
        addedBadge = "Adicionado",
        localOnlyBadge = "Só PC/Docker",
        copyRepoDesc = "Copiar URL do repositório",
        emptyHint = "Toque em Buscar para explorar servidores do registry.modelcontextprotocol.io e adicionar endpoints HTTPS com um toque.",
        noMatches = "Nenhum servidor encontrado. Tente outro termo ou desative o filtro HTTPS.",
        manualHeader = "Ou adicionar endpoint HTTPS manual",
        testBtn = "Testar",
        runToolBtn = "Executar",
        toolDialogTitle = "Executar ferramenta MCP (Sentinel)",
        toolArgsLabel = "Argumentos JSON",
        sendSentinelBtn = "Aprovar no Sentinel",
        cancelBtn = "Cancelar",
        repoCopiedMsg = "URL do repositório copiada",
    )
    AppLanguage.FR -> McpRegistryStrings(
        subtitle = "Client JSON-RPC 2.0 HTTPS + Registre Officiel MCP en direct",
        registryHeader = "Registre Officiel MCP (en direct)",
        searchPlaceholder = "Chercher ex. : fetch, time, docs, notion…",
        searchBtn = "Chercher",
        remoteOnlyChip = "HTTPS prêts (1 clic)",
        addOneTap = "Ajouter",
        addedBadge = "Ajouté",
        localOnlyBadge = "PC/Docker seul",
        copyRepoDesc = "Copier l'URL du dépôt",
        emptyHint = "Appuyez sur Chercher pour parcourir registry.modelcontextprotocol.io et ajouter les serveurs HTTPS en un clic.",
        noMatches = "Aucun serveur trouvé. Essayez un autre terme ou retirez le filtre HTTPS.",
        manualHeader = "Ou ajouter un endpoint HTTPS manuel",
        testBtn = "Tester",
        runToolBtn = "Lancer",
        toolDialogTitle = "Exécuter l'outil MCP (Sentinel)",
        toolArgsLabel = "Arguments JSON",
        sendSentinelBtn = "Approuver via Sentinel",
        cancelBtn = "Annuler",
        repoCopiedMsg = "URL du dépôt copiée",
    )
    AppLanguage.ES -> McpRegistryStrings(
        subtitle = "Cliente JSON-RPC 2.0 HTTPS + Registro Oficial MCP en vivo",
        registryHeader = "Registro Oficial MCP (en vivo)",
        searchPlaceholder = "Buscar ej.: fetch, time, docs, notion…",
        searchBtn = "Buscar",
        remoteOnlyChip = "HTTPS listos (1 toque)",
        addOneTap = "Añadir",
        addedBadge = "Añadido",
        localOnlyBadge = "Solo PC/Docker",
        copyRepoDesc = "Copiar URL del repositorio",
        emptyHint = "Pulsa Buscar para explorar servidores verificados de registry.modelcontextprotocol.io y añadir remotos HTTPS con un toque.",
        noMatches = "Sin resultados. Prueba otro término o desactiva el filtro HTTPS.",
        manualHeader = "O añadir endpoint HTTPS manual",
        testBtn = "Probar",
        runToolBtn = "Ejecutar",
        toolDialogTitle = "Ejecutar herramienta MCP (Sentinel)",
        toolArgsLabel = "Argumentos JSON",
        sendSentinelBtn = "Aprobar en Sentinel",
        cancelBtn = "Cancelar",
        repoCopiedMsg = "URL del repositorio copiada",
    )
}

@Composable
private fun McpHubCard(
    viewModel: EnocViewModel,
    mcpState: McpHubState,
) {
    val lang = LocalAppLanguage.current
    val labels = remember(lang) { mcpStringsFor(lang) }
    val clipboard = LocalClipboardManager.current

    val servers = mcpState.servers
    val isBusy = mcpState.isBusy

    var expanded by remember { mutableStateOf(false) }
    var showManualForm by remember { mutableStateOf(false) }
    var registryQuery by remember { mutableStateOf(mcpState.registryQuery) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var expandedServerId by remember { mutableStateOf<String?>(null) }
    var toolDialogTarget by remember { mutableStateOf<Pair<McpServerConfig, McpToolInfo>?>(null) }
    var toolArgsInput by remember { mutableStateOf("{}") }

    val configuredUrls = remember(servers) {
        servers.map { it.endpointUrl.trim().lowercase() }.toSet()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Column {
                        Text("MCP Hub (${servers.size})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = labels.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("toggle_mcp_hub_card"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Contraer MCP Hub" else "Expandir MCP Hub",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // ---- Live Official MCP Registry Search & 1-Tap Quick-Add ----
                    Text(
                        text = labels.registryHeader,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = registryQuery,
                            onValueChange = { registryQuery = it },
                            placeholder = { Text(labels.searchPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("mcp_registry_search_input"),
                        )
                        Button(
                            onClick = { viewModel.searchMcpRegistry(registryQuery, mcpState.registryRemoteOnly) },
                            enabled = !mcpState.isSearchingRegistry,
                            modifier = Modifier.testTag("mcp_registry_search_btn"),
                        ) {
                            if (mcpState.isSearchingRegistry) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(labels.searchBtn, maxLines = 1)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = mcpState.registryRemoteOnly,
                            onClick = { viewModel.setMcpRegistryRemoteOnly(!mcpState.registryRemoteOnly) },
                            label = { Text(labels.remoteOnlyChip, maxLines = 1) },
                            modifier = Modifier.testTag("mcp_registry_remote_filter"),
                        )
                    }

                    if (!mcpState.registryError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = mcpState.registryError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    } else if (!mcpState.hasSearchedRegistry) {
                        Text(
                            text = labels.emptyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (!mcpState.isSearchingRegistry && mcpState.registryResults.isEmpty()) {
                        Text(
                            text = labels.noMatches,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            mcpState.registryResults.take(20).forEach { item ->
                                val alreadyAdded = item.remoteUrl.isNotBlank() &&
                                    configuredUrls.contains(item.remoteUrl.trim().lowercase())
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        0.6.dp,
                                        if (item.isRemoteConnectable) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                        else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            when {
                                                alreadyAdded -> {
                                                    MetallicBadge(
                                                        text = labels.addedBadge,
                                                        icon = Icons.Outlined.CheckCircle,
                                                        accentGold = true,
                                                    )
                                                }
                                                item.isRemoteConnectable -> {
                                                    Button(
                                                        onClick = { viewModel.quickAddMcpFromRegistry(item) },
                                                        enabled = !isBusy,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.testTag("mcp_quick_add_${item.id.take(24)}"),
                                                    ) {
                                                        Icon(
                                                            Icons.Outlined.AddCircleOutline,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(labels.addOneTap, maxLines = 1)
                                                    }
                                                }
                                                else -> {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        MetallicBadge(text = labels.localOnlyBadge, accentGold = false)
                                                        if (item.repositoryUrl.isNotBlank()) {
                                                            IconButton(
                                                                onClick = {
                                                                    clipboard.setText(AnnotatedString(item.repositoryUrl))
                                                                    viewModel.showMessage(labels.repoCopiedMsg)
                                                                },
                                                            ) {
                                                                Icon(
                                                                    Icons.Outlined.ContentCopy,
                                                                    contentDescription = labels.copyRepoDesc,
                                                                    modifier = Modifier.size(16.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (item.description.isNotBlank()) {
                                            Text(
                                                text = item.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (item.isRemoteConnectable) {
                                            Text(
                                                text = "${item.remoteType.uppercase()} · ${item.remoteUrl}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldVerified,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---- Connected MCP Servers List + Tool Execution ----
                    if (servers.isNotEmpty()) {
                        GoldSilverDivider()
                        servers.forEach { srv ->
                            val showTools = expandedServerId == srv.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = {
                                    expandedServerId = if (showTools) null else srv.id
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                srv.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${srv.lastStatus} · ${srv.discoveredTools.size} herramientas",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            onClick = { viewModel.discoverMcpTools(srv.id) },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("mcp_discover_${srv.id}"),
                                        ) {
                                            Text(labels.testBtn)
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteMcpServer(srv.id) },
                                            modifier = Modifier.testTag("mcp_delete_${srv.id}"),
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar servidor MCP")
                                        }
                                    }
                                    AnimatedVisibility(visible = showTools && srv.discoveredTools.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            srv.discoveredTools.forEach { tool ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                                        Text(
                                                            text = tool.name,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (tool.description.isNotBlank()) {
                                                            Text(
                                                                text = tool.description,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            toolArgsInput = "{}"
                                                            toolDialogTarget = srv to tool
                                                        },
                                                        modifier = Modifier.testTag("mcp_run_${tool.name.take(20)}"),
                                                    ) {
                                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(labels.runToolBtn, maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---- Manual HTTPS Endpoint Form (collapsible) ----
                    GoldSilverDivider()
                    TextButton(
                        onClick = { showManualForm = !showManualForm },
                        modifier = Modifier.fillMaxWidth().testTag("mcp_toggle_manual_form"),
                    ) {
                        Text(labels.manualHeader)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showManualForm) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    AnimatedVisibility(visible = showManualForm) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Nombre servidor MCP") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("mcp_name_input"),
                            )
                            OutlinedTextField(
                                value = url,
                                onValueChange = { url = it },
                                label = { Text("Endpoint HTTPS o localhost") },
                                placeholder = { Text("https://tu-mcp.ejemplo/mcp") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("mcp_url_input"),
                            )
                            OutlinedTextField(
                                value = token,
                                onValueChange = { token = it },
                                label = { Text("Bearer token opcional") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("mcp_token_input"),
                            )
                            Button(
                                onClick = {
                                    if (name.isNotBlank() && url.isNotBlank()) {
                                        viewModel.addMcpServer(name, url, token)
                                        name = ""
                                        url = ""
                                        token = ""
                                    }
                                },
                                enabled = !isBusy && name.isNotBlank() && url.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().testTag("mcp_add_server_btn"),
                            ) {
                                Text("Añadir servidor MCP")
                            }
                        }
                    }
                }
            }
        }
    }

    toolDialogTarget?.let { (srv, tool) ->
        AlertDialog(
            onDismissRequest = { toolDialogTarget = null },
            title = { Text("${labels.toolDialogTitle}: ${tool.name}", color = MaterialTheme.colorScheme.primary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tool.description.isNotBlank()) {
                        Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedTextField(
                        value = toolArgsInput,
                        onValueChange = { toolArgsInput = it },
                        label = { Text(labels.toolArgsLabel) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("mcp_tool_args_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.requestMcpToolApproval(
                            serverId = srv.id,
                            serverName = srv.name,
                            toolName = tool.name,
                            argsJson = toolArgsInput,
                        )
                        toolDialogTarget = null
                    },
                    modifier = Modifier.testTag("mcp_tool_send_sentinel_btn"),
                ) {
                    Text(labels.sendSentinelBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { toolDialogTarget = null }) {
                    Text(labels.cancelBtn)
                }
            },
        )
    }
}

@Composable
private fun OfflineModelsCard(
    viewModel: EnocViewModel,
    ramGb: Float,
    freeGb: Float,
    downloadedIds: Set<String>,
    downloadingId: String?,
    progress: Float,
    statusMsg: String?,
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Modelos Abiertos Offline", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "RAM: ${"%.1f".format(Locale.US, ramGb)} GB · Libre: ${"%.1f".format(Locale.US, freeGb)} GB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("toggle_offline_models_card"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Contraer modelos offline" else "Expandir modelos offline",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Los pesos se descargan fuera del APK (LiteRT-LM / sherpa-onnx). Gemma requiere aceptar su licencia manualmente en Hugging Face.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!statusMsg.isNullOrBlank()) {
                        Text(statusMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    viewModel.offlineModelManager.catalog.forEach { spec ->
                        val isDownloaded = spec.id in downloadedIds
                        val isDownloading = downloadingId == spec.id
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
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text("${spec.name} (${spec.approxSizeMb} MB)", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = "${spec.kind.labelEs} · ${spec.license} · Mín ${spec.minRamGb} GB RAM",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isDownloaded) {
                                        IconButton(
                                            onClick = { viewModel.deleteOfflineModel(spec) },
                                            modifier = Modifier.testTag("offline_model_del_${spec.id}"),
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar modelo")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { viewModel.downloadOfflineModel(spec) },
                                            enabled = downloadingId == null,
                                            modifier = Modifier.testTag("offline_model_dl_${spec.id}"),
                                        ) {
                                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Bajar")
                                        }
                                    }
                                }
                                Text(spec.summaryEs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (isDownloading) {
                                    LinearProgressIndicator(
                                        progress = { progress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvaluatorAndJsonCard(
    viewModel: EnocViewModel,
    evalSummary: String?,
    compareSummary: String?,
) {
    var expanded by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var answerA by remember { mutableStateOf("") }
    var answerB by remember { mutableStateOf("") }
    var refContext by remember { mutableStateOf("") }
    var expectJson by remember { mutableStateOf(false) }
    var jsonResultMsg by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Column {
                        Text("Evaluador · Comparador · JSON", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Audita respuestas (RAGAS/promptfoo-lite) o repara JSON",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("toggle_evaluator_card"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Contraer evaluador" else "Expandir evaluador",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        label = { Text("Pregunta / Prompt") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("eval_question_input"),
                    )
                    OutlinedTextField(
                        value = answerA,
                        onValueChange = { answerA = it },
                        label = { Text("Respuesta A (o JSON a validar)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("eval_answer_a_input"),
                    )
                    OutlinedTextField(
                        value = answerB,
                        onValueChange = { answerB = it },
                        label = { Text("Respuesta B opcional (Comparar A vs B)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("eval_answer_b_input"),
                    )
                    OutlinedTextField(
                        value = refContext,
                        onValueChange = { refContext = it },
                        label = { Text("Contexto/Fuente de referencia opcional") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("eval_ref_input"),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = expectJson,
                            onCheckedChange = { expectJson = it },
                            modifier = Modifier.testTag("eval_expect_json_chk"),
                        )
                        Text("Exigir JSON válido", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (answerB.isNotBlank()) {
                                    viewModel.compareChatAnswers(question, answerA, answerB, refContext)
                                } else {
                                    viewModel.evaluateChatAnswer(question, answerA, refContext, expectJson)
                                }
                            },
                            enabled = answerA.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("eval_run_btn"),
                        ) {
                            Text(if (answerB.isNotBlank()) "Comparar A/B" else "Evaluar")
                        }
                        OutlinedButton(
                            onClick = { jsonResultMsg = viewModel.validateJsonSnippet(answerA) },
                            enabled = answerA.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("eval_validate_json_btn"),
                        ) {
                            Text("Validar JSON")
                        }
                    }
                    val shown = compareSummary ?: evalSummary ?: jsonResultMsg
                    if (!shown.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = shown,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LightRagAndScoresCard(viewModel: EnocViewModel) {
    val graph by viewModel.lightRagSnapshot.collectAsStateWithLifecycle()
    val harness by viewModel.harnessState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (graph.topNodes.isEmpty()) {
            viewModel.refreshLightRagGraph(silent = true)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    MetallicBadge(
                        text = "LightRAG Local",
                        icon = Icons.Outlined.Memory,
                        accentGold = true,
                    )
                    Text(
                        text = "${graph.topNodes.size} nodos · ${graph.crossSourceBridges} puentes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.refreshLightRagGraph(silent = false) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("refresh_lightrag_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Actualizar grafo LightRAG",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Actualizar", maxLines = 1)
                }
            }

            if (graph.topNodes.isNotEmpty()) {
                val preview = graph.topNodes.take(6).joinToString(" · ") { it.concept }
                Text(
                    text = "Ejes: $preview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "Sin documentos locales aún. Guarda contenido en Proyectos, Biblioteca o Wikipedia Local y pulsa Actualizar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (harness.organScores.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Harness2 · Mejores modelos observados",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                harness.organScores.take(3).forEach { s ->
                    Text(
                        text = "• ${s.category}: ${s.modelId} (${(s.successRate * 100).toInt()}%, ${s.avgLatencyMs}ms)",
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
