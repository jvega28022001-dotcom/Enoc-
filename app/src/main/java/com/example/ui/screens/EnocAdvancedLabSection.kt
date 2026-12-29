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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LocalPreferences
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

        // 3. MCP Hub (HTTPS JSON-RPC 2.0)
        McpHubCard(
            viewModel = viewModel,
            servers = mcpState.servers,
            isBusy = mcpState.isBusy,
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

@Composable
private fun McpHubCard(
    viewModel: EnocViewModel,
    servers: List<com.example.data.McpServerConfig>,
    isBusy: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }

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
                            text = "Cliente JSON-RPC 2.0 HTTPS + catálogo awesome-mcp-servers",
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

                    servers.forEach { srv ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(srv.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    Text("Probar")
                                }
                                IconButton(
                                    onClick = { viewModel.deleteMcpServer(srv.id) },
                                    modifier = Modifier.testTag("mcp_delete_${srv.id}"),
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar servidor MCP")
                                }
                            }
                        }
                    }

                    GoldSilverDivider()
                    Text("Catálogo curado (solo referencia)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    viewModel.mcpStore.curatedCatalog.forEach { ref ->
                        Text(
                            text = "• ${ref.name} (${ref.license}): ${ref.summaryEs}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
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
