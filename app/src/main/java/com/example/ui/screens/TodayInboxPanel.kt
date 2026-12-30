package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.TaskExecutionHeader
import com.example.data.LocalTriadTask
import com.example.data.MemoryConsolidationReport
import com.example.data.PersistentTask
import com.example.data.TaskStatus
import com.example.i18n.AppLanguage
import com.example.ui.components.EnocEmptyState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.MetallicBadge
import com.example.viewmodel.EnocViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TodayInboxPanel(
    viewModel: EnocViewModel,
    cloudTasks: List<PersistentTask>,
    runningTaskIds: Set<String>,
    currentLanguage: AppLanguage,
    notificationsEnabled: Boolean,
    onOpenTriadTab: () -> Unit,
) {
    val context = LocalContext.current
    val queue by viewModel.localTriadQueueState.collectAsStateWithLifecycle()
    val liveConsolidation by viewModel.lastMemoryConsolidation.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshLocalTriadQueue()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshLocalTriadQueue()
    }

    val startOfTodayMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val dateHeader = remember {
        SimpleDateFormat("EEE, d MMM", Locale.forLanguageTag("es")).format(Date())
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val awaitingApproval = remember(cloudTasks) {
        cloudTasks.filter { it.status == TaskStatus.AWAITING_APPROVAL.name }
    }
    val workingCloud = remember(cloudTasks) {
        cloudTasks.filter {
            it.status != TaskStatus.AWAITING_APPROVAL.name && it.status != TaskStatus.COMPLETED.name
        }
    }
    val completedCloudToday = remember(cloudTasks, startOfTodayMs) {
        cloudTasks.filter { task ->
            val ts = (task.updatedAt ?: task.createdAt)?.toDate()?.time ?: 0L
            task.status == TaskStatus.COMPLETED.name && (ts >= startOfTodayMs || ts == 0L)
        }
    }
    val pausedLocal = queue.pausedTasks
    val workingLocal = remember(queue.pendingTasks) {
        queue.pendingTasks.filter { !it.isPaused && it.status != com.example.data.LocalTriadTaskStatus.PAUSED }
    }
    val completedLocalToday = remember(queue.completedTasks, startOfTodayMs) {
        queue.completedTasks.filter {
            val doneAt = if (it.completedAtMs > 0L) it.completedAtMs else it.createdAtMs
            doneAt >= startOfTodayMs
        }
    }

    val totalNeedsYou = awaitingApproval.size + pausedLocal.size
    val totalWorking = workingCloud.size + workingLocal.size
    val totalDoneToday = completedCloudToday.size + completedLocalToday.size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Unified "Hoy" status hero card (Alma / Herdr pattern)
        item(key = "today_hero_summary") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Today,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Column {
                                Text(
                                    text = "Hoy · Bandeja Unificada",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = dateHeader,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshLocalTriadQueue(showToast = true) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("today_refresh_button"),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Actualizar bandeja", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync", maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TodayMetricPill(
                            label = "Por aprobar",
                            count = totalNeedsYou,
                            highlighted = totalNeedsYou > 0,
                            modifier = Modifier.weight(1f),
                        )
                        TodayMetricPill(
                            label = "En cola",
                            count = totalWorking,
                            highlighted = false,
                            modifier = Modifier.weight(1f),
                        )
                        TodayMetricPill(
                            label = "Hoy listas",
                            count = totalDoneToday,
                            highlighted = totalDoneToday > 0,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Progressive agent-memory + sleep-time consolidation card
        item(key = "today_agent_memory_card") {
            AgentMemoryConsolidationCard(
                summaryText = liveConsolidation?.summaryEs ?: queue.lastConsolidationSummary,
                executedAtMs = liveConsolidation?.executedAtMs ?: queue.lastConsolidationAtMs,
                report = liveConsolidation,
                projectsCount = queue.sharedProjectsCount,
                libraryCount = queue.sharedLibraryCount,
                instructionsCount = queue.sharedInstructionsCount,
                onConsolidateNow = { viewModel.runMemoryConsolidationNow() },
                onOpenTriad = onOpenTriadTab,
            )
        }

        // Section 1: Needs You (One-tap Sentinel approval + Paused local routines)
        item(key = "section_needs_you_header") {
            TodaySectionHeader(
                title = "Requiere tu aprobación",
                count = totalNeedsYou,
                accentGold = totalNeedsYou > 0,
            )
        }
        if (totalNeedsYou == 0) {
            item(key = "needs_you_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GppGood,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Todo al día: no hay aprobaciones Sentinel ni tareas pausadas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(awaitingApproval, key = { "approve_${it.id}" }) { task ->
                val isRunning = task.id in runningTaskIds
                TodayApprovalCard(
                    task = task,
                    isRunning = isRunning,
                    onApprove = {
                        viewModel.approveSentinelTask(context, task, currentLanguage, notificationsEnabled)
                    },
                    onDeny = { viewModel.denySentinelTask(task) },
                )
            }
            items(pausedLocal, key = { "paused_local_${it.id}" }) { paused ->
                TodayPausedLocalCard(
                    task = paused,
                    onResume = { viewModel.resumeLocalTriadTask(paused.id) },
                    onDelete = { viewModel.deleteLocalTriadTask(paused.id) },
                )
            }
        }

        // Section 2: Working / Queued (Cloud + Local Triad)
        item(key = "section_working_header") {
            TodaySectionHeader(
                title = "Trabajando y en cola",
                count = totalWorking,
                accentGold = false,
            )
        }
        if (totalWorking == 0) {
            item(key = "working_empty") {
                EnocEmptyState(
                    icon = Icons.Outlined.Schedule,
                    title = "Sin tareas en curso",
                    subtitle = "Crea una tarea en «Tareas» o programa trabajo 100% offline en «Tríada».",
                )
            }
        } else {
            items(workingLocal, key = { "local_q_${it.id}" }) { localTask ->
                TodayLocalQueuedCard(
                    task = localTask,
                    isBusy = queue.isRunningNow,
                    onRunNow = { viewModel.runLocalTriadTaskNow(localTask, currentLanguage) },
                )
            }
            items(workingCloud, key = { "cloud_q_${it.id}" }) { cloudTask ->
                TodayCloudQueuedCard(
                    task = cloudTask,
                    isRunning = cloudTask.id in runningTaskIds,
                    onRunNow = {
                        viewModel.runTaskNow(context, cloudTask, currentLanguage, notificationsEnabled)
                    },
                )
            }
        }

        // Section 3: Settled Today (Cloud + Local Triad)
        item(key = "section_done_today_header") {
            TodaySectionHeader(
                title = "Finalizadas hoy",
                count = totalDoneToday,
                accentGold = totalDoneToday > 0,
            )
        }
        if (totalDoneToday == 0) {
            item(key = "done_today_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TaskAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Aún no se han completado tareas hoy. Las rondas locales corren cada 15 min.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(completedLocalToday, key = { "local_done_${it.id}" }) { doneTask ->
                TodayLocalDoneCard(
                    task = doneTask,
                    timeText = timeFmt.format(Date(if (doneTask.completedAtMs > 0L) doneTask.completedAtMs else doneTask.createdAtMs)),
                    onExportPdf = { viewModel.exportLocalTriadResultAsPdf(doneTask) },
                    onOpenTriad = onOpenTriadTab,
                )
            }
            items(completedCloudToday, key = { "cloud_done_${it.id}" }) { doneCloud ->
                TodayCloudDoneCard(
                    task = doneCloud,
                    timeText = (doneCloud.updatedAt ?: doneCloud.createdAt)?.toDate()?.let { timeFmt.format(it) }.orEmpty(),
                )
            }
        }

        item(key = "today_bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TodayMetricPill(
    label: String,
    count: Int,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            0.7.dp,
            if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AgentMemoryConsolidationCard(
    summaryText: String,
    executedAtMs: Long,
    report: MemoryConsolidationReport?,
    projectsCount: Int,
    libraryCount: Int,
    instructionsCount: Int,
    onConsolidateNow: () -> Unit,
    onOpenTriad: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "agent-memory · L0/L1 & Sleep-Time",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MetallicBadge(text = "MIT", accentGold = true)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetallicBadge(text = "Proyectos: $projectsCount", accentGold = false)
                MetallicBadge(text = "Biblioteca: $libraryCount", accentGold = false)
                MetallicBadge(text = "Memoria/Inst.: $instructionsCount", accentGold = false)
            }
            Text(
                text = summaryText.ifBlank {
                    "La consolidación de solo lectura revisa recuerdos duplicados y temas clave en cada ronda de 15 min sin borrar datos."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (report != null && report.topThemes.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    report.topThemes.forEach { theme ->
                        MetallicBadge(text = "#$theme", accentGold = false)
                    }
                }
            }
            if (executedAtMs > 0L) {
                Text(
                    text = "Última revisión: ${fmt.format(Date(executedAtMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConsolidateNow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_consolidate_memory_button"),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Consolidar memoria", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenTriad,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("today_open_triad_button"),
                ) {
                    Text("Ver Tríada", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TodaySectionHeader(
    title: String,
    count: Int,
    accentGold: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (accentGold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        MetallicBadge(text = count.toString(), accentGold = accentGold)
    }
}

@Composable
private fun TodayApprovalCard(
    task: PersistentTask,
    isRunning: Boolean,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                MetallicBadge(text = "Sentinel · 1 toque", accentGold = true)
            }
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = task.instruction,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onApprove,
                    enabled = !isRunning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_approve_${task.id}"),
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Aprobar", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onDeny,
                    enabled = !isRunning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_deny_${task.id}"),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rechazar", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TodayPausedLocalCard(
    task: LocalTriadTask,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetallicBadge(text = "Pausada · Revisión", accentGold = true)
                MetallicBadge(text = task.scheduleZoneId, accentGold = false)
            }
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (task.pausedReason.isNotBlank()) {
                Text(
                    text = task.pausedReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = "Origen: ${task.creatorOrigin}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_resume_local_${task.id}"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reanudar", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_delete_paused_${task.id}"),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Descartar", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TodayLocalQueuedCard(
    task: LocalTriadTask,
    isBusy: Boolean,
    onRunNow: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetallicBadge(text = "Tríada Local", accentGold = true)
                    MetallicBadge(text = task.status.labelEs, accentGold = false)
                }
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onRunNow,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("today_run_local_${task.id}"),
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ejecutar", maxLines = 1)
            }
        }
    }
}

@Composable
private fun TodayCloudQueuedCard(
    task: PersistentTask,
    isRunning: Boolean,
    onRunNow: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetallicBadge(text = "Nube", accentGold = false)
                    MetallicBadge(text = task.status, accentGold = false)
                }
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onRunNow,
                enabled = !isRunning,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("today_run_cloud_${task.id}"),
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ejecutar", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TodayLocalDoneCard(
    task: LocalTriadTask,
    timeText: String,
    onExportPdf: () -> Unit,
    onOpenTriad: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetallicBadge(text = "Tríada · Lista", accentGold = true)
                    if (timeText.isNotBlank()) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                Text(
                    text = "${task.totalHits} citas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (task.organTraceSummary.isNotBlank()) {
                Text(
                    text = task.organTraceSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(if (expanded) "Ocultar informe" else "Ver informe")
                }
                TextButton(
                    onClick = onExportPdf,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.testTag("today_pdf_${task.id}"),
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                TextButton(
                    onClick = onOpenTriad,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Abrir en Tríada")
                }
            }
            AnimatedVisibility(visible = expanded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FormattedAiText(
                        text = task.resultMarkdown,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayCloudDoneCard(
    task: PersistentTask,
    timeText: String,
) {
    var expanded by remember { mutableStateOf(false) }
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
                MetallicBadge(text = "Nube · Lista", accentGold = false)
                if (timeText.isNotBlank()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (task.lastResult.isNotBlank()) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 0.dp),
                ) {
                    Text(if (expanded) "Ocultar resultado" else "Ver resultado")
                }
                AnimatedVisibility(visible = expanded) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FormattedAiText(
                            text = remember(task.lastResult) {
                                TaskExecutionHeader.stripTechnicalTimestamp(task.lastResult)
                            },
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}
