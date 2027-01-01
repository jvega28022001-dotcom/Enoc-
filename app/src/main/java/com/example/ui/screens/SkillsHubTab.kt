package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BundledEnocSkills
import com.example.data.EnocSkill
import com.example.data.OssuCurriculumCatalog
import com.example.data.RemoteSkillEntry
import com.example.data.SkillsHubState
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.MetallicBadge
import com.example.ui.components.ossuRoadmapItems
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SkillsHubTabContent(
    viewModel: EnocViewModel,
    skillsState: SkillsHubState,
    isOnline: Boolean,
    showImportDialog: Boolean,
    onDismissImportDialog: () -> Unit,
    onOpenImportDialog: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val ossuProgress by viewModel.ossuProgressState.collectAsStateWithLifecycle()
    val harnessState by viewModel.harnessState.collectAsStateWithLifecycle()

    // SAF Document Picker for native Doc → Skill (agentskills.io)
    val docToSkillLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.convertDocumentToSkill(uri)
        }
    }

    var sectionIndex by remember { mutableIntStateOf(0) } // 0=Instaladas, 1=Enoc ES (Offline), 2=Muse Hub (Online), 3=Ruta OSSU
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todas") }
    var selectedOssuStage by remember { mutableStateOf("Todas") }

    var previewLocalSkill by remember { mutableStateOf<EnocSkill?>(null) }
    var previewRemoteEntry by remember { mutableStateOf<RemoteSkillEntry?>(null) }
    var previewRemoteMarkdown by remember { mutableStateOf<String?>(null) }
    var isLoadingRemotePreview by remember { mutableStateOf(false) }

    val installedIds = remember(skillsState.installedSkills) {
        skillsState.installedSkills.map { it.id }.toSet()
    }

    // Automatically load Muse Hub catalog when opening the Online tab for the first time.
    LaunchedEffect(sectionIndex, isOnline) {
        if (sectionIndex == 2 && isOnline && skillsState.remoteCatalog.isEmpty() && !skillsState.isLoadingCatalog) {
            viewModel.refreshSkillsCatalog()
        }
    }

    val categories = remember(sectionIndex, skillsState.installedSkills, skillsState.remoteCatalog) {
        val raw = when (sectionIndex) {
            0 -> skillsState.installedSkills.map { it.category }
            1 -> BundledEnocSkills.all.map { it.category }
            2 -> skillsState.remoteCatalog.map { it.category }
            else -> emptyList()
        }
        listOf("Todas") + raw.filter { it.isNotBlank() }.distinct().sorted().take(14)
    }

    LaunchedEffect(categories) {
        if (selectedCategory !in categories) selectedCategory = "Todas"
    }

    val q = searchQuery.trim().lowercase(Locale.ROOT)
    val filteredInstalled = remember(skillsState.installedSkills, q, selectedCategory) {
        skillsState.installedSkills.filter { s ->
            (selectedCategory == "Todas" || s.category == selectedCategory) &&
                (q.isBlank() || s.name.lowercase().contains(q) || s.trigger.lowercase().contains(q) ||
                    s.description.lowercase().contains(q) || s.category.lowercase().contains(q))
        }
    }
    val filteredBundled = remember(q, selectedCategory) {
        BundledEnocSkills.all.filter { s ->
            (selectedCategory == "Todas" || s.category == selectedCategory) &&
                (q.isBlank() || s.name.lowercase().contains(q) || s.trigger.lowercase().contains(q) ||
                    s.description.lowercase().contains(q) || s.category.lowercase().contains(q))
        }
    }
    val filteredRemote = remember(skillsState.remoteCatalog, q, selectedCategory) {
        skillsState.remoteCatalog.asSequence()
            .filter { e ->
                (selectedCategory == "Todas" || e.category == selectedCategory) &&
                    (q.isBlank() || e.name.lowercase().contains(q) ||
                        e.description.lowercase().contains(q) || e.category.lowercase().contains(q))
            }
            .take(80)
            .toList()
    }

    val copyTrigger = { trigger: String ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Enoc Skill Trigger", trigger))
        Toast.makeText(context, "Comando $trigger copiado", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Hybrid Header Card
        item(key = "skills_hub_header") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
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
                            text = "Enoc Skills Hub (Híbrido)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        MetallicBadge(text = "MIT · Apache-2.0", accentGold = true)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetallicBadge(
                            text = "Instaladas: ${skillsState.installedSkills.size}",
                            icon = Icons.Outlined.DownloadDone,
                            accentGold = false,
                        )
                        MetallicBadge(
                            text = "Offline ES: ${BundledEnocSkills.all.size}",
                            icon = Icons.Outlined.AutoAwesome,
                            accentGold = true,
                        )
                        MetallicBadge(
                            text = "Muse Hub: ${skillsState.remoteCatalog.size}",
                            icon = Icons.Outlined.CloudQueue,
                            accentGold = false,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Playbooks SKILL.md de solo texto (sin ejecución de código externo). Escribe / en Chat para activarlas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.refreshSkillsCatalog() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_muse_hub_button"),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (skillsState.isLoadingCatalog) "Sincronizando..." else "Muse Hub", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshAnthropicSkillsCatalog() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_anthropic_skills_button"),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Anthropic", maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.refreshAdkRecipesCatalog() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_adk_recipes_button"),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ADK Recipes", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshAwesomeLlmSkillsCatalog() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_awesome_llm_button"),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Awesome LLM", maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.refreshDeerFlowSkillsCatalog() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_deerflow_button"),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("DeerFlow", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshContentSkillsCatalog() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_contentskills_button"),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ContentSkills", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.refreshExplainerVideoCatalog() },
                        enabled = !skillsState.isLoadingCatalog && isOnline,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_explainer_video_button"),
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Explainer Video · 100+ estilos (MIT)", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.refreshAudiovisualSkillsCatalog() },
                        enabled = !skillsState.isLoadingCatalog && isOnline,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_audiovisual_skills_button"),
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Comfy · Vídeo · Canva · HyperFrames", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.refreshEccSkillsCatalog() },
                        enabled = !skillsState.isLoadingCatalog && isOnline,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_ecc_skills_button"),
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ECC · Investigación y aprendizaje (MIT)", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.installHistoricalResearchSkills() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("install_historical_skills_button"),
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Activar 12 skills de Inv. Histórica (offline)", maxLines = 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                docToSkillLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "text/plain",
                                        "text/markdown",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("doc_to_skill_button"),
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Doc → Skill", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshPromptsChatPersonas() },
                            enabled = !skillsState.isLoadingCatalog && isOnline,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_prompts_chat_button"),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Personas CC0", maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onOpenImportDialog,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_skill_md_button"),
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importar SKILL.md", maxLines = 1)
                    }
                    if (skillsState.isLoadingCatalog) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (skillsState.catalogLastUpdatedMs > 0L) {
                        val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                        Text(
                            text = "${skillsState.catalogSourceSummary} · act. ${fmt.format(Date(skillsState.catalogLastUpdatedMs))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    skillsState.catalogError?.let { err ->
                        Text(
                            text = "Aviso catálogo online: $err",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        // Harness2 Recursive Auto-Improvement Card
        item(key = "harness2_status_card") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    0.7.dp,
                    if (harnessState.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Harness2 · Auto-Mejora",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            MetallicBadge(
                                text = "${harnessState.lessons.size} lecciones",
                                accentGold = harnessState.enabled,
                            )
                        }
                        Text(
                            text = "Propose → Probe → Compose · ${harnessState.totalOptimizations} optimizaciones locales",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.resetHarnessLessons() },
                        modifier = Modifier.testTag("harness2_reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Reiniciar lecciones Harness2",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Switch(
                        checked = harnessState.enabled,
                        onCheckedChange = { viewModel.toggleHarnessEnabled(it) },
                        modifier = Modifier.testTag("harness2_toggle_switch"),
                    )
                }
            }
        }

        // Section Selector
        item(key = "skills_section_chips") {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = sectionIndex == 0,
                    onClick = { sectionIndex = 0 },
                    label = { Text("Instaladas (${skillsState.installedSkills.size})") },
                    modifier = Modifier.testTag("skills_filter_installed"),
                )
                FilterChip(
                    selected = sectionIndex == 1,
                    onClick = { sectionIndex = 1 },
                    label = { Text("Enoc ES · Offline (${BundledEnocSkills.all.size})") },
                    modifier = Modifier.testTag("skills_filter_bundled"),
                )
                FilterChip(
                    selected = sectionIndex == 2,
                    onClick = { sectionIndex = 2 },
                    label = {
                        val count = if (skillsState.remoteCatalog.isNotEmpty()) " (${skillsState.remoteCatalog.size})" else ""
                        Text("Muse Hub · Online$count")
                    },
                    modifier = Modifier.testTag("skills_filter_remote"),
                )
                FilterChip(
                    selected = sectionIndex == 3,
                    onClick = { sectionIndex = 3 },
                    label = {
                        Text("Ruta OSSU (${ossuProgress.completedCount}/${OssuCurriculumCatalog.courses.size})")
                    },
                    modifier = Modifier.testTag("skills_filter_ossu"),
                )
            }
        }

        // Search + Category filter
        item(key = "skills_search_box") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (sectionIndex == 3) "Buscar curso OSSU, universidad o tema..."
                            else "Buscar skill por nombre, /comando o tema..."
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skills_search_input"),
                )
                if (sectionIndex != 3 && categories.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, maxLines = 1) },
                            )
                        }
                    }
                }
            }
        }

        // Content List
        when (sectionIndex) {
            0 -> {
                if (filteredInstalled.isEmpty()) {
                    item(key = "empty_installed_skills") {
                        EnocEmptyState(
                            icon = Icons.Outlined.AutoAwesome,
                            title = "Sin skills instaladas que coincidan",
                            subtitle = "Explora \"Enoc ES · Offline\" o \"Muse Hub · Online\" para instalar habilidades con un toque.",
                        )
                    }
                } else {
                    items(filteredInstalled, key = { it.id }) { skill ->
                        InstalledSkillCard(
                            skill = skill,
                            onToggle = { viewModel.toggleInstalledSkill(skill.id) },
                            onPreview = { previewLocalSkill = skill },
                            onCopyTrigger = { copyTrigger(skill.trigger) },
                            onDelete = { viewModel.deleteInstalledSkill(skill.id) },
                        )
                    }
                }
            }

            1 -> {
                items(filteredBundled, key = { it.id }) { skill ->
                    val alreadyInstalled = skill.id in installedIds
                    BundledSkillCard(
                        skill = skill,
                        isInstalled = alreadyInstalled,
                        onPreview = { previewLocalSkill = skill },
                        onInstall = { viewModel.installBundledSkill(skill) },
                    )
                }
            }

            2 -> {
                if (skillsState.remoteCatalog.isEmpty()) {
                    item(key = "empty_remote_catalog") {
                        EnocEmptyState(
                            icon = Icons.Outlined.CloudDownload,
                            title = if (skillsState.isLoadingCatalog) "Cargando catálogo Muse Hub..." else "Catálogo Muse Hub en línea",
                            subtitle = if (isOnline) {
                                "Pulsa \"Muse Hub\" arriba para consultar gratis el índice público de awesome-muse-skills (MIT) desde GitHub."
                            } else {
                                "Sin conexión a internet. Mientras tanto usa las ${BundledEnocSkills.all.size} skills integradas en \"Enoc ES · Offline\"."
                            },
                        )
                    }
                } else if (filteredRemote.isEmpty()) {
                    item(key = "no_remote_matches") {
                        EnocEmptyState(
                            icon = Icons.Outlined.Search,
                            title = "Sin resultados en Muse Hub",
                            subtitle = "Prueba otra palabra clave (muchas skills comunitarias están en inglés, p. ej. \"research\", \"writing\", \"sql\", \"summary\").",
                        )
                    }
                } else {
                    item(key = "remote_cap_note") {
                        Text(
                            text = "Mostrando ${filteredRemote.size} coincidencias (Muse Hub, Anthropic, ADK Recipes, Awesome LLM, DeerFlow y ContentSkills · solo texto).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(filteredRemote, key = { it.id }) { entry ->
                        val isInstalled = when {
                            entry.sourceCollection == "anthropics/skills" || entry.id.startsWith("anthropic_") -> entry.id in installedIds
                            entry.sourceCollection == "google/adk-recipes" || entry.id.startsWith("adk_") -> entry.id in installedIds
                            entry.sourceCollection == "Shubhamsaboo/awesome-llm-apps" || entry.id.startsWith("awllm_") -> entry.id in installedIds
                            entry.sourceCollection == "bytedance/deer-flow" || entry.id.startsWith("deerflow_") -> entry.id in installedIds
                            entry.sourceCollection == "blotato/contentskills" || entry.id.startsWith("cskill_") -> entry.id in installedIds
                            entry.sourceCollection == "kaomei/explainer-video" || entry.id.startsWith("explv_") -> entry.id in installedIds
                            entry.sourceCollection == "Comfy-Org/comfy-skills" || entry.id.startsWith("comfy_") -> entry.id in installedIds
                            entry.sourceCollection == "iamaanahmad/agents-video-editing-skills" || entry.id.startsWith("vedit_") -> entry.id in installedIds
                            entry.sourceCollection == "canva-sdks/canva-skills" || entry.id.startsWith("canva_") -> entry.id in installedIds
                            entry.sourceCollection == "heygen-com/hyperframes" || entry.id.startsWith("hframe_") -> entry.id in installedIds
                            entry.sourceCollection == "affaan-m/ECC" || entry.id.startsWith("ecc_") -> entry.id in installedIds
                            else -> "muse_${entry.id}" in installedIds
                        }
                        val isInstalling = skillsState.installingSkillId == entry.id
                        RemoteSkillCard(
                            entry = entry,
                            isInstalled = isInstalled,
                            isInstalling = isInstalling,
                            onPreview = {
                                previewRemoteEntry = entry
                                previewRemoteMarkdown = null
                                isLoadingRemotePreview = true
                                scope.launch {
                                    val res = viewModel.fetchRemoteSkillPreview(entry)
                                    previewRemoteMarkdown = res.getOrElse {
                                        "No se pudo descargar SKILL.md: ${it.localizedMessage ?: "error de red"}"
                                    }
                                    isLoadingRemotePreview = false
                                }
                            },
                            onInstall = { viewModel.installRemoteSkill(entry) },
                        )
                    }
                }
            }

            else -> {
                ossuRoadmapItems(
                    progress = ossuProgress,
                    selectedStage = selectedOssuStage,
                    searchQuery = searchQuery,
                    onSelectStage = { selectedOssuStage = it },
                    onToggleCompleted = { viewModel.toggleOssuCourseCompleted(it) },
                    onResetProgress = { viewModel.resetOssuProgress() },
                    onInstallOssuTutor = {
                        BundledEnocSkills.all.firstOrNull { it.id == "enoc_ossu_tutor" }?.let {
                            viewModel.installBundledSkill(it)
                        }
                    },
                    isTutorInstalled = "enoc_ossu_tutor" in installedIds,
                )
            }
        }
    }

    // Local / Bundled Preview Dialog
    previewLocalSkill?.let { skill ->
        AlertDialog(
            onDismissRequest = { previewLocalSkill = null },
            title = {
                Text(
                    text = "${skill.name} (${skill.trigger})",
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetallicBadge(text = skill.source.labelEs, accentGold = true)
                        MetallicBadge(text = skill.category, accentGold = false)
                        if (skill.license.isNotBlank()) {
                            MetallicBadge(text = skill.license, accentGold = false)
                        }
                        if (skill.compatibility.isNotBlank()) {
                            MetallicBadge(text = skill.compatibility.take(24), accentGold = false)
                        }
                        if (skill.allowedTools.isNotBlank()) {
                            MetallicBadge(text = "Tools: ${skill.allowedTools.take(22)}", accentGold = false)
                        }
                    }
                    Text(
                        text = skill.attribution,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FormattedAiText(
                            text = skill.markdownBody,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (skill.id !in installedIds) {
                        viewModel.installBundledSkill(skill)
                    } else {
                        copyTrigger(skill.trigger)
                    }
                    previewLocalSkill = null
                }) {
                    Text(if (skill.id !in installedIds) "Instalar" else "Copiar ${skill.trigger}")
                }
            },
            dismissButton = {
                TextButton(onClick = { previewLocalSkill = null }) { Text("Cerrar") }
            },
        )
    }

    // Remote SKILL.md Preview Dialog
    previewRemoteEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                previewRemoteEntry = null
                previewRemoteMarkdown = null
            },
            title = { Text(entry.name, color = MaterialTheme.colorScheme.primary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val badgeLabel = when {
                        entry.sourceCollection == "anthropics/skills" || entry.id.startsWith("anthropic_") -> "Anthropic · agentskills.io"
                        entry.sourceCollection == "google/adk-recipes" || entry.id.startsWith("adk_") -> "ADK Recipes · Apache-2.0"
                        entry.sourceCollection == "Shubhamsaboo/awesome-llm-apps" || entry.id.startsWith("awllm_") -> "Awesome LLM · Apache-2.0"
                        entry.sourceCollection == "bytedance/deer-flow" || entry.id.startsWith("deerflow_") -> "DeerFlow · MIT"
                        entry.sourceCollection == "blotato/contentskills" || entry.id.startsWith("cskill_") -> "ContentSkills · MIT"
                        entry.sourceCollection == "kaomei/explainer-video" || entry.id.startsWith("explv_") -> "Explainer · MIT"
                        entry.sourceCollection == "Comfy-Org/comfy-skills" || entry.id.startsWith("comfy_") -> "Comfy · MIT"
                        entry.sourceCollection == "iamaanahmad/agents-video-editing-skills" || entry.id.startsWith("vedit_") -> "Video Editing"
                        entry.sourceCollection == "canva-sdks/canva-skills" || entry.id.startsWith("canva_") -> "Canva Skills"
                        entry.sourceCollection == "heygen-com/hyperframes" || entry.id.startsWith("hframe_") -> "HyperFrames · Apache-2.0"
                        entry.sourceCollection == "affaan-m/ECC" || entry.id.startsWith("ecc_") -> "ECC · MIT"
                        else -> "Muse Hub · MIT"
                    }
                    val sourceText = when {
                        entry.sourceCollection == "anthropics/skills" || entry.id.startsWith("anthropic_") ->
                            "Fuente: anthropics/skills · ${entry.repoPath} (solo lectura textual)."
                        entry.sourceCollection == "google/adk-recipes" || entry.id.startsWith("adk_") ->
                            "Fuente: google/adk-recipes · ${entry.repoPath} (Apache-2.0 · solo lectura textual)."
                        entry.sourceCollection == "Shubhamsaboo/awesome-llm-apps" || entry.id.startsWith("awllm_") ->
                            "Fuente: Shubhamsaboo/awesome-llm-apps · ${entry.repoPath} (Apache-2.0 · solo lectura textual)."
                        entry.sourceCollection == "bytedance/deer-flow" || entry.id.startsWith("deerflow_") ->
                            "Fuente: bytedance/deer-flow · ${entry.repoPath} (MIT · solo lectura textual)."
                        entry.sourceCollection == "blotato/contentskills" || entry.id.startsWith("cskill_") ->
                            "Fuente: blotato/contentskills · ${entry.repoPath} (MIT · solo lectura textual)."
                        entry.sourceCollection == "kaomei/explainer-video" || entry.id.startsWith("explv_") ->
                            "Fuente: kaomei/explainer-video · ${entry.repoPath} (MIT · solo lectura textual)."
                        entry.sourceCollection == "Comfy-Org/comfy-skills" || entry.id.startsWith("comfy_") ->
                            "Fuente: Comfy-Org/comfy-skills · ${entry.repoPath} (MIT · solo lectura textual)."
                        entry.sourceCollection == "iamaanahmad/agents-video-editing-skills" || entry.id.startsWith("vedit_") ->
                            "Fuente: iamaanahmad/agents-video-editing-skills · ${entry.repoPath} (solo lectura textual)."
                        entry.sourceCollection == "canva-sdks/canva-skills" || entry.id.startsWith("canva_") ->
                            "Fuente: canva-sdks/canva-skills · ${entry.repoPath} (solo lectura textual)."
                        entry.sourceCollection == "heygen-com/hyperframes" || entry.id.startsWith("hframe_") ->
                            "Fuente: heygen-com/hyperframes · ${entry.repoPath} (Apache-2.0 · solo lectura textual)."
                        entry.sourceCollection == "affaan-m/ECC" || entry.id.startsWith("ecc_") ->
                            "Fuente: affaan-m/ECC · ${entry.repoPath} (MIT · solo lectura textual)."
                        else ->
                            "Fuente: aicodedecode/awesome-muse-skills · ${entry.repoPath} (solo lectura textual)."
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetallicBadge(text = badgeLabel, accentGold = true)
                        MetallicBadge(text = entry.category, accentGold = false)
                    }
                    Text(
                        text = sourceText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    if (isLoadingRemotePreview) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Cargando SKILL.md desde GitHub...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            FormattedAiText(
                                text = previewRemoteMarkdown.orEmpty(),
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                val validLoaded = previewRemoteMarkdown?.takeIf { !it.startsWith("No se pudo descargar") }
                Button(
                    enabled = !isLoadingRemotePreview,
                    onClick = {
                        viewModel.installRemoteSkill(entry, validLoaded)
                        previewRemoteEntry = null
                        previewRemoteMarkdown = null
                    },
                ) {
                    Text("Instalar en Enoc")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    previewRemoteEntry = null
                    previewRemoteMarkdown = null
                }) { Text("Cerrar") }
            },
        )
    }

    // Custom SKILL.md Import Dialog
    if (showImportDialog) {
        ImportSkillDialog(
            onDismiss = onDismissImportDialog,
            onImport = { name, trigger, md ->
                viewModel.importCustomSkillMarkdown(md, name, trigger)
                onDismissImportDialog()
            },
        )
    }
}

@Composable
private fun InstalledSkillCard(
    skill: EnocSkill,
    onToggle: () -> Unit,
    onPreview: () -> Unit,
    onCopyTrigger: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.8.dp,
            if (skill.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = skill.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = skill.trigger,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Switch(checked = skill.active, onCheckedChange = { onToggle() })
            }
            Text(
                text = skill.description,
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
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MetallicBadge(text = skill.category, accentGold = false)
                    MetallicBadge(text = skill.source.labelEs, accentGold = skill.active)
                    if (skill.license.isNotBlank()) {
                        MetallicBadge(text = skill.license, accentGold = false)
                    }
                    if (skill.compatibility.isNotBlank()) {
                        MetallicBadge(text = skill.compatibility.take(20), accentGold = false)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPreview) {
                        Icon(Icons.Outlined.Visibility, contentDescription = "Ver SKILL.md", tint = MaterialTheme.colorScheme.secondary)
                    }
                    IconButton(onClick = onCopyTrigger) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copiar comando", tint = MaterialTheme.colorScheme.secondary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Desinstalar skill", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun BundledSkillCard(
    skill: EnocSkill,
    isInstalled: Boolean,
    onPreview: () -> Unit,
    onInstall: () -> Unit,
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(skill.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(skill.trigger, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                MetallicBadge(text = skill.category, accentGold = false)
            }
            Text(
                text = skill.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPreview,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver")
                }
                Button(
                    onClick = onInstall,
                    enabled = !isInstalled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isInstalled) Icons.Outlined.CheckCircle else Icons.Outlined.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isInstalled) "Instalada" else "Instalar")
                }
            }
        }
    }
}

@Composable
private fun RemoteSkillCard(
    entry: RemoteSkillEntry,
    isInstalled: Boolean,
    isInstalling: Boolean,
    onPreview: () -> Unit,
    onInstall: () -> Unit,
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                MetallicBadge(text = entry.category, accentGold = true)
            }
            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPreview,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Leer .md")
                }
                Button(
                    onClick = onInstall,
                    enabled = !isInstalled && !isInstalling,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (isInstalling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (isInstalled) Icons.Outlined.CheckCircle else Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isInstalled) "Instalada" else "Instalar")
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportSkillDialog(
    onDismiss: () -> Unit,
    onImport: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("") }
    var markdown by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importar SKILL.md", color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Pega cualquier playbook SKILL.md (p. ej. copiado de awesome-muse-skills o escrito por ti). Se guarda localmente solo como texto seguro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre (opcional si ya viene en YAML)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { trigger = it },
                    label = { Text("Comando / opcional (ej. /mi-skill)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = markdown,
                    onValueChange = { markdown = it },
                    label = { Text("Contenido SKILL.md") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_skill_markdown_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(name.trim(), trigger.trim(), markdown.trim()) },
                enabled = markdown.trim().length >= 20,
                modifier = Modifier.testTag("confirm_import_skill_button"),
            ) {
                Text("Guardar Skill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
