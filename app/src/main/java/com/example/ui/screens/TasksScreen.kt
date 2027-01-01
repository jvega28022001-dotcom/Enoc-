package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.TaskExecutionHeader
import com.example.data.ApiConnector
import com.example.data.AuditLog
import com.example.data.ConnectorPermission
import com.example.data.PersistentTask
import com.example.data.TaskPriority
import com.example.data.TaskRecurrence
import com.example.data.TaskStatus
import com.example.data.TaskType
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.extraLabelsFor
import com.example.ui.components.AgenticApiCatalogSection
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
import com.example.ui.components.NotionIntegrationCard
import com.example.ui.components.ZoteroIntegrationCard
import com.example.ui.theme.EnocMotionTokens
import com.example.viewmodel.EnocViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
    notificationsEnabled: Boolean,
    initialSubTab: Int? = null,
    onConsumeInitialSubTab: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
    val context = LocalContext.current

    val tasksUi by viewModel.tasksState.collectAsStateWithLifecycle()
    val connectorsUi by viewModel.connectorsState.collectAsStateWithLifecycle()
    val auditUi by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val runningTaskIds by viewModel.runningTaskIds.collectAsStateWithLifecycle()
    val testingConnectorIds by viewModel.testingConnectorIds.collectAsStateWithLifecycle()
    val driveState by viewModel.driveState.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPreferences.collectAsStateWithLifecycle()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val apiCatalogState by viewModel.apiCatalogState.collectAsStateWithLifecycle()
    val localTriadState by viewModel.localTriadQueueState.collectAsStateWithLifecycle()
    val notionState by viewModel.notionState.collectAsStateWithLifecycle()
    val zoteroState by viewModel.zoteroState.collectAsStateWithLifecycle()

    val tasks = (tasksUi as? UiState.Success)?.data.orEmpty()
    val connectors = (connectorsUi as? UiState.Success)?.data.orEmpty()
    val logs = (auditUi as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    LaunchedEffect(initialSubTab) {
        if (initialSubTab != null && initialSubTab in 0..6) {
            selectedTab = initialSubTab
            onConsumeInitialSubTab()
        }
    }
    var showNewTaskDialog by remember { mutableStateOf(false) }
    var showNewConnectorDialog by remember { mutableStateOf(false) }
    var showApiCatalog by remember { mutableStateOf(false) }
    var showHybridDialog by remember { mutableStateOf(false) }
    var showDriveConfigDialog by remember { mutableStateOf(false) }

    LaunchedEffect(tasks, currentLanguage) {
        if (tasks.isNotEmpty()) {
            viewModel.syncPendingTaskSchedules(tasks, currentLanguage)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.tasksTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = extra.tasksSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (selectedTab == 0) {
                        Button(
                            onClick = { showNewTaskDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("new_task_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.newTask)
                        }
                    } else if (selectedTab == 3) {
                        Button(
                            onClick = { showNewConnectorDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("new_connector_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.newConnector)
                        }
                    } else if (selectedTab == 5) {
                        Button(
                            onClick = { showDriveConfigDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("drive_header_config_button"),
                        ) {
                            Icon(Icons.Outlined.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (localPrefs.driveBridgeConfig.isConfigured) extra.settingsShort else extra.connectShort)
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
                        text = { Text("${strings.tabTasks} (${tasks.size})", maxLines = 1) },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            val waitingCount = tasks.count { it.status == TaskStatus.AWAITING_APPROVAL.name }
                            val label = if (waitingCount > 0) "${extra.todayTab} ($waitingCount!)" else extra.todayTab
                            Text(label, maxLines = 1)
                        },
                        modifier = Modifier.testTag("tab_today_inbox"),
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = {
                            val pendingCount = localTriadState.pendingTasks.size
                            val doneCount = localTriadState.completedTasks.size
                            Text("${extra.triadTab} ($pendingCount/$doneCount)", maxLines = 1)
                        },
                        modifier = Modifier.testTag("tab_local_triad_tasks"),
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("${strings.tabConnectors} (${connectors.size})", maxLines = 1) },
                    )
                    Tab(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        text = { Text("${strings.tabAudit} (${logs.size})", maxLines = 1) },
                    )
                    Tab(
                        selected = selectedTab == 5,
                        onClick = { selectedTab = 5 },
                        text = {
                            val badge = if (driveState.files.isNotEmpty()) " (${driveState.files.size})" else ""
                            Text("Drive$badge", maxLines = 1)
                        },
                        modifier = Modifier.testTag("tab_google_drive"),
                    )
                    Tab(
                        selected = selectedTab == 6,
                        onClick = { selectedTab = 6 },
                        text = { Text(extra.studioTab, maxLines = 1) },
                        modifier = Modifier.testTag("tab_stickman_studio"),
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
            label = "tasks_tab_motion",
            modifier = Modifier.weight(1f),
        ) { tab ->
            when (tab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "hybrid_status_banner") {
                            HybridExecutionBanner(
                                onOpenGuide = { showHybridDialog = true },
                            )
                        }
                        if (tasks.isEmpty()) {
                            item(key = "tasks_empty_state") {
                                EnocEmptyState(
                                    icon = Icons.Outlined.TaskAlt,
                                    title = strings.emptyTasksTitle,
                                    subtitle = strings.emptyTasksSubtitle,
                                )
                            }
                        } else {
                            items(tasks, key = { it.id }) { task ->
                                PersistentTaskCard(
                                    task = task,
                                    isRunning = task.id in runningTaskIds,
                                    onRunNow = {
                                        viewModel.runTaskNow(context, task, currentLanguage, notificationsEnabled)
                                    },
                                    onApprove = {
                                        viewModel.approveSentinelTask(context, task, currentLanguage, notificationsEnabled)
                                    },
                                    onDeny = { viewModel.denySentinelTask(task) },
                                    onDelete = { viewModel.deleteTask(task.id) },
                                )
                            }
                        }
                    }
                }

                1 -> {
                    TodayInboxPanel(
                        viewModel = viewModel,
                        cloudTasks = tasks,
                        runningTaskIds = runningTaskIds,
                        currentLanguage = currentLanguage,
                        notificationsEnabled = notificationsEnabled,
                        onOpenTriadTab = { selectedTab = 2 },
                    )
                }

                2 -> {
                    LocalTriadTasksPanel(
                        viewModel = viewModel,
                        currentLanguage = currentLanguage,
                    )
                }

                3 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "notion_integration_card") {
                            NotionIntegrationCard(
                                state = notionState,
                                onSaveAndConnect = { viewModel.connectNotion(it) },
                                onDisconnect = { viewModel.disconnectNotion() },
                                onChangePermission = { viewModel.setNotionPermission(it) },
                                onSearch = { viewModel.searchNotion(it) },
                                onReadPage = { viewModel.readNotionPage(it) },
                                onCreatePage = { parent, title, lines, asTodos ->
                                    viewModel.createNotionPage(parent, title, lines, asTodos)
                                },
                                onAppendBlocks = { page, lines, asTodos ->
                                    viewModel.appendNotionBlocks(page, lines, asTodos)
                                },
                                onArchivePage = { viewModel.archiveNotionPage(it) },
                            )
                        }
                        item(key = "zotero_integration_card") {
                            ZoteroIntegrationCard(
                                state = zoteroState,
                                onSaveAndConnect = { uid, key -> viewModel.connectZotero(uid, key) },
                                onDisconnect = { viewModel.disconnectZotero() },
                                onChangePermission = { viewModel.setZoteroPermission(it) },
                                onSearch = { viewModel.searchZotero(it) },
                                onExport = { viewModel.exportZotero(it) },
                                onAddCardToLibrary = { viewModel.importZoteroItemAsCard(it) },
                                onNotify = { viewModel.showMessage(it) },
                            )
                        }
                        item(key = "agentic_api_catalog_toggle") {
                            OutlinedButton(
                                onClick = { showApiCatalog = !showApiCatalog },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("toggle_agentic_api_catalog_button"),
                            ) {
                                Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (showApiCatalog) "Ocultar catálogo APIs & MCP"
                                    else "Explorar catálogo APIs Agénticas & MCP (${apiCatalogState.entries.size})"
                                )
                            }
                        }
                        if (showApiCatalog) {
                            item(key = "agentic_api_catalog_panel") {
                                AgenticApiCatalogSection(
                                    catalogState = apiCatalogState,
                                    existingConnectors = connectors,
                                    onSync = { viewModel.syncAgenticApiCatalog() },
                                    onAddConnector = { entry -> viewModel.addCatalogApiConnector(entry) },
                                )
                            }
                        }
                        if (connectors.isEmpty()) {
                            item(key = "connectors_empty_state") {
                                EnocEmptyState(
                                    icon = Icons.Outlined.Api,
                                    title = "Conectores API en tiempo real",
                                    subtitle = "Conecta endpoints HTTPS con permisos granulares (Solo lectura / Aprobación Sentinel) o añade uno desde el catálogo superior.",
                                )
                            }
                        } else {
                            items(connectors, key = { it.id }) { connector ->
                                ApiConnectorCard(
                                    connector = connector,
                                    isTesting = connector.id in testingConnectorIds,
                                    onTest = { viewModel.testConnector(connector) },
                                    onDelete = { viewModel.deleteConnector(connector.id) },
                                )
                            }
                        }
                    }
                }

                4 -> {
                    if (logs.isEmpty()) {
                        EnocEmptyState(
                            icon = Icons.Outlined.Shield,
                            title = "Registro Sentinel vacío",
                            subtitle = "Aquí quedará auditada cada consulta IA, búsqueda web, lectura de Biblioteca, ejecución de tarea y aprobación humana.",
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(logs, key = { it.id }) { log ->
                                AuditLogRow(log)
                            }
                        }
                    }
                }

                5 -> {
                    DriveWorkspaceTabContent(
                        viewModel = viewModel,
                        driveState = driveState,
                        driveConfig = localPrefs.driveBridgeConfig,
                        artifacts = artifacts,
                        showConfigDialog = showDriveConfigDialog,
                        onOpenConfigDialog = { showDriveConfigDialog = true },
                        onDismissConfigDialog = { showDriveConfigDialog = false },
                    )
                }

                else -> {
                    StickmanStudioTab(viewModel = viewModel)
                }
            }
        }
    }

    if (showNewTaskDialog) {
        CreateTaskDialog(
            onDismiss = { showNewTaskDialog = false },
            onCreate = { title, instr, type, rec, prio, reqApproval, delayMins ->
                viewModel.createPersistentTask(title, instr, type, rec, prio, reqApproval, delayMins)
                showNewTaskDialog = false
            },
        )
    }

    if (showNewConnectorDialog) {
        CreateConnectorDialog(
            onDismiss = { showNewConnectorDialog = false },
            onCreate = { name, url, method, perm ->
                viewModel.addConnector(name, url, method, perm)
                showNewConnectorDialog = false
            },
        )
    }

    if (showHybridDialog) {
        HybridCloudSetupDialog(
            userId = viewModel.authUserId,
            onDismiss = { showHybridDialog = false },
        )
    }
}

@Composable
private fun HybridExecutionBanner(
    onOpenGuide: () -> Unit,
) {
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Ejecución Híbrida 24/7",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                MetallicBadge(text = "A + B", accentGold = true)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                MetallicBadge(
                    text = "Opción A · Teléfono (Activa)",
                    icon = Icons.Outlined.PhoneAndroid,
                    accentGold = false,
                )
                MetallicBadge(
                    text = "Opción B · GitHub Actions",
                    icon = Icons.Outlined.CloudQueue,
                    accentGold = true,
                )
            }
            Text(
                text = "Con internet y la app cerrada se ejecuta primero en el teléfono (Opción A). Si estás sin conexión o apagado, GitHub Actions toma el relevo tras 15 min de gracia.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onOpenGuide,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_hybrid_cloud_guide_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudQueue,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Configurar respaldo en la nube (Gratis)")
            }
        }
    }
}

@Composable
private fun HybridCloudSetupDialog(
    userId: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val copyToClipboard = { label: String, value: String ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copiado", Toast.LENGTH_SHORT).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Respaldo Nube · GitHub Actions",
                color = MaterialTheme.colorScheme.primary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Los archivos del worker ya están incluidos en tu proyecto (.github/workflows/enoc-cloud-tasks.yml y cloud-worker/enoc_cloud_worker.mjs).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "1. Sube este proyecto a un repositorio privado de GitHub (plan gratis: 2,000 min/mes; este worker consume ~720 min/mes).\n" +
                        "2. En Firebase Console → Configuración → Cuentas de servicio, genera una clave privada JSON.\n" +
                        "3. En GitHub → Settings → Secrets and variables → Actions, agrega:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "FIREBASE_SERVICE_ACCOUNT_JSON (obligatorio)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Pega el contenido completo del JSON de tu cuenta de servicio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ENOC_TARGET_USER_ID (obligatorio)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = userId.ifBlank { "Inicia sesión primero" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (userId.isNotBlank()) copyToClipboard("ENOC_TARGET_USER_ID", userId)
                            },
                            modifier = Modifier.testTag("copy_enoc_uid_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copiar UID",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
                Text(
                    text = "Opcionales para mayor velocidad sin límites de cola: GEMINI_API_KEY, GROQ_API_KEY, OPENROUTER_API_KEY.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Nota: GitHub revisa cada ~30 min y da 15 min de ventaja al teléfono. Las tareas con aprobación Sentinel nunca se ejecutan solas.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_hybrid_dialog_button"),
            ) {
                Text("Entendido")
            }
        },
    )
}

@Composable
private fun PersistentTaskCard(
    task: PersistentTask,
    isRunning: Boolean,
    onRunNow: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var expandedResult by remember { mutableStateOf(false) }
    val awaitingApproval = task.status == TaskStatus.AWAITING_APPROVAL.name
    val isTerminalDone = task.taskType == TaskType.ONE_TIME.name && task.status == TaskStatus.COMPLETED.name

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.9.dp,
            if (awaitingApproval) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = task.instruction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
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

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetallicBadge(text = task.status, accentGold = awaitingApproval || task.status == "COMPLETED")
                val executorBadge = remember(task.lastResult) {
                    TaskExecutionHeader.extractExecutorBadge(task.lastResult)
                }
                if (executorBadge != null) {
                    MetallicBadge(
                        text = executorBadge.first,
                        icon = if (executorBadge.second) Icons.Outlined.CloudQueue else Icons.Outlined.PhoneAndroid,
                        accentGold = executorBadge.second,
                    )
                }
                MetallicBadge(text = task.taskType, icon = Icons.Outlined.Schedule, accentGold = false)
                if (task.recurrence != TaskRecurrence.NONE.name) {
                    MetallicBadge(text = task.recurrence, accentGold = false)
                }
                MetallicBadge(text = "P:${task.priority}", accentGold = task.priority == "HIGH")
            }

            if (task.progressPercent > 0L) {
                LinearProgressIndicator(
                    progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (awaitingApproval) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GppGood,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = strings.sentinelWaiting,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onApprove,
                                enabled = !isRunning,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(strings.approveAction)
                            }
                            OutlinedButton(
                                onClick = onDeny,
                                enabled = !isRunning,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(strings.denyAction)
                            }
                        }
                    }
                }
            } else if (!isTerminalDone) {
                Button(
                    onClick = onRunNow,
                    enabled = !isRunning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.thinkingStatus)
                    } else {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.runNow)
                    }
                }
            }

            if (task.lastResult.isNotBlank()) {
                TextButton(
                    onClick = { expandedResult = !expandedResult },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (expandedResult) "Ocultar resultado de Enoc" else "Ver último resultado de Enoc",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                AnimatedVisibility(visible = expandedResult) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FormattedAiText(
                            text = remember(task.lastResult) {
                                TaskExecutionHeader.stripTechnicalTimestamp(task.lastResult)
                            },
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiConnectorCard(
    connector: ApiConnector,
    isTesting: Boolean,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(connector.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${connector.method} · ${connector.endpointUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MetallicBadge(text = connector.permissionMode, icon = Icons.Outlined.Shield, accentGold = true)
                Text(
                    text = connector.lastStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            OutlinedButton(
                onClick = onTest,
                enabled = !isTesting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(strings.testConnector)
                }
            }
        }
    }
}

@Composable
private fun AuditLogRow(log: AuditLog) {
    val formatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    val dateStr = log.createdAt?.toDate()?.let { formatter.format(it) } ?: formatter.format(Date())

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetallicBadge(text = log.actionType, accentGold = log.actionType == "SENTINEL_APPROVAL")
                    MetallicBadge(text = log.status, accentGold = false)
                }
                Text(
                    text = log.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (log.latencyMs > 0L) {
                    Text("${log.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun CreateTaskDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, TaskType, TaskRecurrence, TaskPriority, Boolean, Long) -> Unit,
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("") }
    var taskType by remember { mutableStateOf(TaskType.RECURRING) }
    var recurrence by remember { mutableStateOf(TaskRecurrence.DAILY) }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var requiresApproval by remember { mutableStateOf(true) }
    var delayMinutesText by remember { mutableStateOf("15") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.newTask, color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título de la tarea") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("Instrucción para Enoc") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TaskType.entries.forEach { t ->
                        FilterChip(
                            selected = taskType == t,
                            onClick = { taskType = t },
                            label = { Text(t.name) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TaskRecurrence.entries.forEach { r ->
                        FilterChip(
                            selected = recurrence == r,
                            onClick = { recurrence = r },
                            label = { Text(r.name) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = delayMinutesText,
                    onValueChange = { delayMinutesText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Notificación en (minutos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Requerir aprobación Sentinel", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = requiresApproval, onCheckedChange = { requiresApproval = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = delayMinutesText.toLongOrNull() ?: 15L
                    onCreate(title.trim(), instruction.trim(), taskType, recurrence, priority, requiresApproval, mins)
                },
                enabled = title.isNotBlank() && instruction.isNotBlank(),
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
private fun CreateConnectorDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, ConnectorPermission) -> Unit,
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("https://") }
    var method by remember { mutableStateOf("GET") }
    var permission by remember { mutableStateOf(ConnectorPermission.READ_ONLY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.newConnector, color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del servicio") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("URL HTTPS del endpoint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("GET", "POST").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ConnectorPermission.entries.forEach { p ->
                        FilterChip(
                            selected = permission == p,
                            onClick = { permission = p },
                            label = { Text(p.name) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), endpoint.trim(), method, permission) },
                enabled = name.isNotBlank() && endpoint.trim().startsWith("https://"),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
