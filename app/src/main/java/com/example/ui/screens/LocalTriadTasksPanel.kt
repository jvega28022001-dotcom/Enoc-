package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LocalTriadQueueState
import com.example.data.LocalTriadTask
import com.example.data.LocalTriadTaskStatus
import com.example.i18n.AppLanguage
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.MetallicBadge
import com.example.viewmodel.EnocViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LocalTriadTasksPanel(
    viewModel: EnocViewModel,
    currentLanguage: AppLanguage,
) {
    val context = LocalContext.current
    val queue by viewModel.localTriadQueueState.collectAsStateWithLifecycle()
    val wikiState by viewModel.localWikiState.collectAsStateWithLifecycle()

    var titleInput by remember { mutableStateOf("") }
    var instructionInput by remember { mutableStateOf("") }
    var useProjects by remember { mutableStateOf(true) }
    var useLibrary by remember { mutableStateOf(true) }
    var useWikipedia by remember { mutableStateOf(true) }
    var useInstructions by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        viewModel.refreshLocalTriadQueue()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshLocalTriadQueue()
    }

    val pending = queue.pendingTasks
    val completed = queue.completedTasks

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "triad_hero_card") {
            LocalTriadHeroCard(
                queue = queue,
                wikiArticlesCount = wikiState.totalArticles,
                onToggleAutoRun = { viewModel.toggleLocalTriadAutoRun(it) },
                onToggleNotify = { viewModel.toggleLocalTriadNotify(it) },
                onRunAllPending = { viewModel.runAllPendingLocalTriadTasks(currentLanguage) },
                onRefresh = { viewModel.refreshLocalTriadQueue(showToast = true) },
            )
        }

        item(key = "triad_composer_card") {
            LocalTriadTaskComposerCard(
                title = titleInput,
                instruction = instructionInput,
                useProjects = useProjects,
                useLibrary = useLibrary,
                useWikipedia = useWikipedia,
                useInstructions = useInstructions,
                isRunning = queue.isRunningNow,
                onTitleChange = { titleInput = it },
                onInstructionChange = { instructionInput = it },
                onToggleProjects = { useProjects = !useProjects },
                onToggleLibrary = { useLibrary = !useLibrary },
                onToggleWikipedia = { useWikipedia = !useWikipedia },
                onToggleInstructions = { useInstructions = !useInstructions },
                onQueueTask = {
                    val safeInstr = instructionInput.trim()
                    val safeTitle = titleInput.trim()
                    if (safeTitle.isBlank() && safeInstr.isBlank()) return@LocalTriadTaskComposerCard
                    viewModel.addLocalTriadTask(
                        title = safeTitle,
                        instruction = safeInstr,
                        useProjects = useProjects,
                        useLibrary = useLibrary,
                        useWikipedia = useWikipedia,
                        useInstructions = useInstructions,
                        runImmediatelyInApp = false,
                        language = currentLanguage,
                    )
                    titleInput = ""
                    instructionInput = ""
                },
                onRunNowTask = {
                    val safeInstr = instructionInput.trim()
                    val safeTitle = titleInput.trim()
                    if (safeTitle.isBlank() && safeInstr.isBlank()) return@LocalTriadTaskComposerCard
                    viewModel.addLocalTriadTask(
                        title = safeTitle,
                        instruction = safeInstr,
                        useProjects = useProjects,
                        useLibrary = useLibrary,
                        useWikipedia = useWikipedia,
                        useInstructions = useInstructions,
                        runImmediatelyInApp = true,
                        language = currentLanguage,
                    )
                    titleInput = ""
                    instructionInput = ""
                },
            )
        }

        item(key = "triad_pending_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Pendientes (${pending.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (pending.isEmpty()) {
            item(key = "triad_pending_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No hay tareas pendientes en la cola local. Escribe una arriba y la Tríada 3×3 la ejecutará incluso sin conexión.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(pending, key = { "triad_pending_${it.id}" }) { task ->
                LocalTriadPendingCard(
                    task = task,
                    onRunNow = { viewModel.runLocalTriadTaskNow(task, currentLanguage) },
                    onTogglePause = {
                        if (task.isPaused || task.status == LocalTriadTaskStatus.PAUSED) {
                            viewModel.resumeLocalTriadTask(task.id)
                        } else {
                            viewModel.pauseLocalTriadTask(task.id)
                        }
                    },
                    onDelete = { viewModel.deleteLocalTriadTask(task.id) },
                )
            }
        }

        item(key = "triad_completed_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckBox,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Realizadas (${completed.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (completed.isEmpty()) {
            item(key = "triad_completed_empty") {
                EnocEmptyState(
                    icon = Icons.Outlined.Hub,
                    title = "Sin tareas realizadas aún",
                    subtitle = "Cuando la Tríada 3×3 complete una tarea (en app o en rondas automáticas offline), aparecerá aquí marcada como Realizada con citas y puentes cruzados.",
                )
            }
        } else {
            items(completed, key = { "triad_done_${it.id}" }) { task ->
                LocalTriadCompletedCard(
                    task = task,
                    onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(task.title, task.resultMarkdown))
                        viewModel.showMessage("Informe copiado al portapapeles")
                    },
                    onExportPdf = { viewModel.exportLocalTriadResultAsPdf(task) },
                    onExportDocx = { viewModel.exportLocalTriadResultAsDocx(task) },
                    onSaveMemory = { viewModel.saveLocalTriadResultToMemory(task) },
                    onSaveProject = { viewModel.saveLocalTriadResultToProject(task) },
                    onRerun = { viewModel.rerunLocalTriadTask(task.id, currentLanguage) },
                    onDelete = { viewModel.deleteLocalTriadTask(task.id) },
                )
            }
        }
    }
}

@Composable
private fun LocalTriadHeroCard(
    queue: LocalTriadQueueState,
    wikiArticlesCount: Int,
    onToggleAutoRun: (Boolean) -> Unit,
    onToggleNotify: (Boolean) -> Unit,
    onRunAllPending: () -> Unit,
    onRefresh: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Triad3x3Diagram(
                    primaryColor = MaterialTheme.colorScheme.primary,
                    secondaryColor = MaterialTheme.colorScheme.secondary,
                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(64.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Tríada de órganos 100% locales",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "3 órganos × 3 micro-nodos · Sin red · Sin API",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    val lastLabel = if (queue.lastRoundAtMs > 0L) {
                        val suffix = if (queue.lastRoundProcessedCount > 0) " (${queue.lastRoundProcessedCount} tarea/s)" else ""
                        "Última ronda: ${fmt.format(Date(queue.lastRoundAtMs))}$suffix"
                    } else {
                        "Listo para rondas automáticas"
                    }
                    Text(
                        text = lastLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("triad_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Actualizar cola local",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetallicBadge(text = "Proyectos: ${queue.sharedProjectsCount}", accentGold = true)
                MetallicBadge(text = "Biblioteca: ${queue.sharedLibraryCount}", accentGold = false)
                MetallicBadge(text = "Wiki: $wikiArticlesCount", accentGold = false)
                MetallicBadge(text = "Memoria/Instr.: ${queue.sharedInstructionsCount}", accentGold = true)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Rondas offline 24/7 (cada 15 min)",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "WorkManager sin Internet · cumple políticas de Google Play",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = queue.autoRunEnabled,
                    onCheckedChange = onToggleAutoRun,
                    modifier = Modifier.testTag("triad_autorun_switch"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Notificar al marcar como Realizada",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Switch(
                    checked = queue.notifyOnComplete,
                    onCheckedChange = onToggleNotify,
                    modifier = Modifier.testTag("triad_notify_switch"),
                )
            }

            if (queue.pendingTasks.isNotEmpty()) {
                OutlinedButton(
                    onClick = onRunAllPending,
                    enabled = !queue.isRunningNow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("triad_run_all_pending_button"),
                ) {
                    if (queue.isRunningNow) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Procesando cola local…")
                    } else {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ejecutar pendientes ahora (${queue.pendingTasks.size})")
                    }
                }
            }
        }
    }
}

@Composable
private fun Triad3x3Diagram(
    primaryColor: Color,
    secondaryColor: Color,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.30f
        val organRadius = size.minDimension * 0.165f
        val innerR = organRadius * 0.48f

        val centers = List(3) { i ->
            val angle = Math.toRadians((-90 + i * 120).toDouble())
            Offset(
                x = cx + (outerR * cos(angle)).toFloat(),
                y = cy + (outerR * sin(angle)).toFloat(),
            )
        }

        // Outer triangle connecting the 3 local organs
        for (i in 0 until 3) {
            drawLine(
                color = primaryColor.copy(alpha = 0.65f),
                start = centers[i],
                end = centers[(i + 1) % 3],
                strokeWidth = 2.2f,
            )
        }

        // Each organ holds 3 interconnected micro-nodes
        centers.forEach { center ->
            drawCircle(
                color = surfaceColor,
                radius = organRadius,
                center = center,
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.85f),
                radius = organRadius,
                center = center,
                style = Stroke(width = 1.8f),
            )
            val micros = List(3) { j ->
                val a = Math.toRadians((-90 + j * 120).toDouble())
                Offset(
                    x = center.x + (innerR * cos(a)).toFloat(),
                    y = center.y + (innerR * sin(a)).toFloat(),
                )
            }
            for (j in 0 until 3) {
                drawLine(
                    color = secondaryColor.copy(alpha = 0.7f),
                    start = micros[j],
                    end = micros[(j + 1) % 3],
                    strokeWidth = 1.1f,
                )
            }
            micros.forEach { m ->
                drawCircle(
                    color = primaryColor,
                    radius = organRadius * 0.17f,
                    center = m,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalTriadTaskComposerCard(
    title: String,
    instruction: String,
    useProjects: Boolean,
    useLibrary: Boolean,
    useWikipedia: Boolean,
    useInstructions: Boolean,
    isRunning: Boolean,
    onTitleChange: (String) -> Unit,
    onInstructionChange: (String) -> Unit,
    onToggleProjects: () -> Unit,
    onToggleLibrary: () -> Unit,
    onToggleWikipedia: () -> Unit,
    onToggleInstructions: () -> Unit,
    onQueueTask: () -> Unit,
    onRunNowTask: () -> Unit,
) {
    val hasText = title.isNotBlank() || instruction.isNotBlank()
    val hasSource = useProjects || useLibrary || useWikipedia || useInstructions
    val canQueue = hasText && hasSource
    val canRunNow = hasText && hasSource && !isRunning
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        selectedLabelColor = MaterialTheme.colorScheme.primary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
    )
    val selectedBorder = FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = true,
        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
        selectedBorderWidth = 1.dp,
    )
    val unselectedBorder = FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = false,
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Nueva tarea para la Tríada Local",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                label = { Text("Título breve") },
                placeholder = { Text("Ej. Cruzar notas de energía solar y física") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("triad_task_title_input"),
            )
            OutlinedTextField(
                value = instruction,
                onValueChange = onInstructionChange,
                label = { Text("Qué debe investigar, enlazar o resumir") },
                placeholder = { Text("Describe la tarea usando tus fuentes locales…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("triad_task_instruction_input"),
            )
            Text(
                text = "Fuentes locales activas:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = useProjects,
                    onClick = onToggleProjects,
                    label = { Text("Proyectos", maxLines = 1) },
                    leadingIcon = if (useProjects) {
                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    colors = chipColors,
                    border = if (useProjects) selectedBorder else unselectedBorder,
                    modifier = Modifier.testTag("triad_chip_projects"),
                )
                FilterChip(
                    selected = useLibrary,
                    onClick = onToggleLibrary,
                    label = { Text("Biblioteca Viva", maxLines = 1) },
                    leadingIcon = if (useLibrary) {
                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    colors = chipColors,
                    border = if (useLibrary) selectedBorder else unselectedBorder,
                    modifier = Modifier.testTag("triad_chip_library"),
                )
                FilterChip(
                    selected = useWikipedia,
                    onClick = onToggleWikipedia,
                    label = { Text("Wikipedia", maxLines = 1) },
                    leadingIcon = if (useWikipedia) {
                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    colors = chipColors,
                    border = if (useWikipedia) selectedBorder else unselectedBorder,
                    modifier = Modifier.testTag("triad_chip_wikipedia"),
                )
                FilterChip(
                    selected = useInstructions,
                    onClick = onToggleInstructions,
                    label = { Text("Instrucciones", maxLines = 1) },
                    leadingIcon = if (useInstructions) {
                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    colors = chipColors,
                    border = if (useInstructions) selectedBorder else unselectedBorder,
                    modifier = Modifier.testTag("triad_chip_instructions"),
                )
            }
            if (!canRunNow) {
                val hint = when {
                    !hasText -> "Escribe un título o una instrucción arriba para activar los botones."
                    !hasSource -> "Activa al menos una fuente local (Proyectos, Biblioteca, Wikipedia o Instrucciones)."
                    else -> "Hay una tarea ejecutándose; puedes encolar esta tarea para la próxima ronda."
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!hasSource && hasText) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onQueueTask,
                    enabled = canQueue,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("triad_queue_task_button"),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Encolar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onRunNowTask,
                    enabled = canRunNow,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("triad_run_now_task_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Crear y ejecutar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun LocalTriadPendingCard(
    task: LocalTriadTask,
    onRunNow: () -> Unit,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    val isPausedState = task.isPaused || task.status == LocalTriadTaskStatus.PAUSED
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            if (isPausedState) 1.dp else 0.75.dp,
            if (isPausedState) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = "Tarea pendiente",
                    tint = if (isPausedState) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MetallicBadge(
                    text = when {
                        isPausedState -> "Pausada"
                        task.status == LocalTriadTaskStatus.RUNNING -> "Procesando"
                        else -> "En cola"
                    },
                    accentGold = isPausedState || task.status == LocalTriadTaskStatus.RUNNING,
                )
            }
            if (task.instruction != task.title) {
                Text(
                    text = task.instruction,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isPausedState && task.pausedReason.isNotBlank()) {
                Text(
                    text = task.pausedReason,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            SourceBadgesRow(task)
            Text(
                text = "Origen: ${task.creatorOrigin} · Zona: ${task.scheduleZoneId}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Creada: ${fmt.format(Date(task.createdAtMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onTogglePause,
                        enabled = task.status != LocalTriadTaskStatus.RUNNING,
                        modifier = Modifier.testTag("triad_pause_resume_${task.id}"),
                    ) {
                        Text(if (isPausedState) "Reanudar" else "Pausar", maxLines = 1)
                    }
                    TextButton(
                        onClick = onRunNow,
                        enabled = task.status != LocalTriadTaskStatus.RUNNING,
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Ejecutar", maxLines = 1)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Eliminar tarea local",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalTriadCompletedCard(
    task: LocalTriadTask,
    onCopy: () -> Unit,
    onExportPdf: () -> Unit,
    onExportDocx: () -> Unit,
    onSaveMemory: () -> Unit,
    onSaveProject: () -> Unit,
    onRerun: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember(task.id) { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckBox,
                    contentDescription = "Tarea realizada",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MetallicBadge(text = "${task.totalHits} citas · ${task.latencyMs}ms", accentGold = true)
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (task.executedBy.isNotBlank()) {
                    MetallicBadge(text = task.executedBy, accentGold = false)
                }
                if (task.completedAtMs > 0L) {
                    Text(
                        text = fmt.format(Date(task.completedAtMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }

            if (task.crossLinksSummary.isNotBlank()) {
                Text(
                    text = "Conexiones: ${task.crossLinksSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            SourceBadgesRow(task)

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    FormattedAiText(
                        text = task.resultMarkdown,
                        textColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (expanded) "Ocultar" else "Ver informe")
                }
                TextButton(onClick = onExportPdf) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                TextButton(onClick = onExportDocx) {
                    Icon(Icons.Outlined.Article, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("DOCX")
                }
                TextButton(onClick = onSaveMemory) {
                    Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Memoria")
                }
                TextButton(onClick = onSaveProject) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Proyecto")
                }
                TextButton(onClick = onCopy) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copiar")
                }
                TextButton(onClick = onRerun) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Repetir")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Eliminar tarea realizada",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceBadgesRow(task: LocalTriadTask) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (task.useProjects) MetallicBadge(text = "Proyectos", accentGold = false)
        if (task.useLibrary) MetallicBadge(text = "Biblioteca", accentGold = false)
        if (task.useWikipedia) MetallicBadge(text = "Wiki", accentGold = false)
        if (task.useInstructions) MetallicBadge(text = "Instrucciones", accentGold = true)
    }
}
