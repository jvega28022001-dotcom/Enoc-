package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.BiometricAvailability
import com.example.core.BiometricHelper
import com.example.core.LocalPreferences
import com.example.core.NotificationHelper
import com.example.core.ProviderKeyStatus
import com.example.core.SecretKeyResolver
import com.example.core.TriadOrchestrationMode
import androidx.compose.runtime.LaunchedEffect
import com.example.core.EvidenceClass
import com.example.data.SphereExecutionSnapshot
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
import com.example.ui.components.NestedTriadSphereDiagram
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.AntiqueSilver
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GrayMuted
import com.example.ui.theme.GrayPrimary
import com.example.ui.theme.GraySecondary
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.EnocStats
import com.example.viewmodel.EnocViewModel
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StatsSettingsScreen(
    viewModel: EnocViewModel,
    userEmail: String,
    userDisplayName: String,
    localPrefs: LocalPreferences,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val lastSphere by viewModel.lastSphereSnapshot.collectAsStateWithLifecycle()
    val diagnostics by viewModel.lastDiagnostics.collectAsStateWithLifecycle()
    val acceptanceSuite by viewModel.lastAcceptanceSuite.collectAsStateWithLifecycle()
    val memContradictions by viewModel.memoryContradictions.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshDiagnosticsAndAcceptance()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSetNotificationsEnabled(true)
            NotificationHelper.showNotification(
                context = context,
                channelId = NotificationHelper.CHANNEL_TASKS,
                notificationId = 9001,
                title = "Enoc · Notificaciones activadas",
                body = "Recibirás alertas en tiempo real de tus tareas persistentes y aprobaciones Sentinel.",
            )
            viewModel.showMessage("Notificaciones activadas")
        } else {
            onSetNotificationsEnabled(false)
            viewModel.showMessage("Permiso de notificaciones denegado")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Section 1: Detailed Statistics Panel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = strings.statsTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Telemetría real sincronizada en la nube",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            if (stats.avgLatencyMs > 0L) {
                MetallicBadge(
                    text = "${stats.avgLatencyMs}ms",
                    icon = Icons.Outlined.Speed,
                    accentGold = true,
                )
            }
        }

        // 2x3 KPI Grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(strings.kpiConversations, stats.totalConversations.toString(), true, Modifier.weight(1f))
                KpiCard(strings.kpiMessages, stats.totalMessages.toString(), false, Modifier.weight(1f))
                KpiCard(strings.kpiWebSearches, stats.totalWebSearches.toString(), true, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(strings.kpiLibraryDocs, stats.totalLibraryDocs.toString(), false, Modifier.weight(1f))
                KpiCard(strings.kpiTasksDone, stats.completedTasks.toString(), true, Modifier.weight(1f))
                KpiCard(strings.kpiMemories, stats.activeMemories.toString(), false, Modifier.weight(1f))
            }
        }

        // 7-Day Activity Canvas Bar Chart
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.activity7Days,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SevenDayActivityChart(buckets = stats.last7DaysCounts)
            }
        }

        // Usage Distribution Canvas Donut Chart
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.usageDistribution,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                CapabilityDonutCard(stats = stats)
            }
        }

        // Multi-IA Nested Triad-of-Triads & Multi-Source Web Search Orchestrator Dashboard
        OrchestratorStatusCard(
            lastSphere = lastSphere,
            selectedMode = localPrefs.triadOrchestrationMode,
            onSelectMode = { mode -> viewModel.setTriadOrchestrationMode(mode) },
        )

        GoldSilverDivider()

        // Section 2: Settings, Security, Theme & Multi-Language
        Text(
            text = strings.settingsTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        // Theme Mode (Auto / Dark / Light)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(strings.themeModeLabel, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.AUTO to strings.themeAuto,
                        ThemeMode.DARK to strings.themeDark,
                        ThemeMode.LIGHT to strings.themeLight,
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = localPrefs.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                        )
                    }
                }

                GoldSilverDivider()

                // Multi-Language Switcher
                Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = localPrefs.language == lang,
                            onClick = { onSetLanguage(lang) },
                            label = { Text(lang.displayName) },
                            modifier = Modifier.testTag("lang_${lang.code.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Biometric & Push Notifications Security Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Biometric Authentication Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column {
                            Text(strings.biometricLockLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = strings.biometricLockDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = localPrefs.biometricLockEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                when (BiometricHelper.checkAvailability(context)) {
                                    BiometricAvailability.AVAILABLE -> {
                                        BiometricHelper.authenticate(
                                            context = context,
                                            title = strings.biometricLockLabel,
                                            subtitle = strings.biometricLockDesc,
                                            onSuccess = {
                                                onSetBiometricEnabled(true)
                                                viewModel.showMessage("Autenticación biométrica activada")
                                            },
                                            onError = { err ->
                                                viewModel.showMessage(err)
                                            },
                                        )
                                    }
                                    BiometricAvailability.NONE_ENROLLED -> {
                                        viewModel.showMessage("Configura una huella, rostro o PIN en los ajustes de Android primero.")
                                    }
                                    BiometricAvailability.UNAVAILABLE -> {
                                        viewModel.showMessage("Biometría no disponible en este dispositivo.")
                                    }
                                }
                            } else {
                                onSetBiometricEnabled(false)
                                viewModel.showMessage("Bloqueo biométrico desactivado")
                            }
                        },
                        modifier = Modifier.testTag("biometric_toggle"),
                    )
                }

                GoldSilverDivider()

                // Push Notifications Toggle + Live Test Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column {
                            Text(strings.notificationsLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = strings.notificationsDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = localPrefs.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !NotificationHelper.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSetNotificationsEnabled(enable)
                            }
                        },
                        modifier = Modifier.testTag("notifications_toggle"),
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val sent = NotificationHelper.showNotification(
                                context = context,
                                channelId = NotificationHelper.CHANNEL_SENTINEL,
                                notificationId = System.currentTimeMillis().toInt(),
                                title = "Enoc · Alerta en Tiempo Real",
                                body = "Sistema Sentinel y motor de tareas persistentes activos sin cuotas.",
                            )
                            viewModel.showMessage(if (sent) "Notificación enviada" else "Habilita el permiso de notificaciones")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_notification_button"),
                ) {
                    Text(strings.testNotification)
                }
            }
        }

        GoldSilverDivider()

        // Section 2B: Enoc v30.0 Open AI Lab ($0, Privacy Shield, Custom Server, MCP Hub, Offline Models & Evaluator)
        EnocAdvancedLabSection(
            viewModel = viewModel,
            localPrefs = localPrefs,
        )

        GoldSilverDivider()

        // Account Card & Sign Out
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "Usuario Enoc" },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = userEmail.ifBlank { "Sincronización en la nube activa" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.signOutLabel)
                }
            }
        }

        // Verified Technical Identity Card (honest questionnaire)
        diagnostics?.let { report ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("technical_identity_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Identidad técnica verificada",
                        style = MaterialTheme.typography.titleMedium,
                        color = AntiqueGold,
                    )
                    Text(
                        text = report.summaryNoteEs,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    report.items.forEach { item ->
                        val badgeColor = when (item.evidenceClass) {
                            EvidenceClass.VERIFIED -> EmeraldVerified
                            EvidenceClass.CONFIGURED -> AntiqueGold
                            EvidenceClass.INFERRED -> AntiqueSilver
                            EvidenceClass.UNKNOWN -> GrayMuted
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${item.category} · ${item.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = item.evidenceClass.labelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                )
                            }
                            Text(
                                text = item.value,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Offline Acceptance Suite + Memory Contradiction Alerts Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, EmeraldVerified.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("acceptance_suite_card"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pruebas de aceptación",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldVerified,
                    )
                    OutlinedButton(
                        onClick = { viewModel.refreshDiagnosticsAndAcceptance() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("run_acceptance_suite_button"),
                    ) {
                        Text("Ejecutar")
                    }
                }
                acceptanceSuite?.let { suite ->
                    Text(
                        text = suite.summaryEs,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (suite.passedCount == suite.totalCount) EmeraldVerified else AntiqueGold,
                    )
                    suite.checks.forEach { chk ->
                        Text(
                            text = "${if (chk.passed) "✓" else "⚠"} ${chk.title}: ${chk.detailEs}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (memContradictions.isNotEmpty()) {
                    Text(
                        text = "Alertas en tu memoria (${memContradictions.size}): ${memContradictions.first().reasonEs}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AntiqueGold,
                    )
                }
            }
        }

        Text(
            text = "Enoc v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp, bottom = 12.dp)
                .testTag("app_version_label"),
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    accentGold: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = if (accentGold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SevenDayActivityChart(buckets: List<Pair<String, Int>>) {
    val safeBuckets = if (buckets.isEmpty()) {
        listOf("L" to 0, "M" to 0, "X" to 0, "J" to 0, "V" to 0, "S" to 0, "D" to 0)
    } else buckets
    val maxVal = (safeBuckets.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
        ) {
            val count = safeBuckets.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.44f).coerceAtMost(38f)

            // Subtle antique silver horizontal guidelines
            for (i in 1..3) {
                val y = size.height * (i / 4f)
                drawLine(
                    color = gridColor.copy(alpha = 0.4f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
            }

            safeBuckets.forEachIndexed { idx, (_, value) ->
                val ratio = value.toFloat() / maxVal.toFloat()
                val barHeight = (size.height * 0.85f * ratio).coerceAtLeast(if (value > 0) 14f else 6f)
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                val top = size.height - barHeight
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (value > 0) {
                            listOf(GrayPrimary, GraySecondary, SlateBorder)
                        } else {
                            listOf(GrayMuted.copy(alpha = 0.25f), GrayMuted.copy(alpha = 0.12f))
                        },
                        startY = top,
                        endY = size.height,
                    ),
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10f, 10f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            safeBuckets.forEach { (day, count) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CapabilityDonutCard(stats: EnocStats) {
    val slices = listOf(
        Triple("Chat IA", stats.chatActions.coerceAtLeast(0), GrayPrimary),
        Triple("Búsqueda Web", stats.webActions.coerceAtLeast(0), GraySecondary),
        Triple("Biblioteca", stats.libraryActions.coerceAtLeast(0), EmeraldVerified),
        Triple("Tareas / Sentinel", stats.taskActions.coerceAtLeast(0), SlateBorder),
    )
    val total = slices.sumOf { it.second }
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            modifier = Modifier.size(112.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 16.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                if (total > 0) {
                    var start = -90f
                    slices.forEach { (_, count, color) ->
                        if (count > 0) {
                            val sweep = (count.toFloat() / total.toFloat()) * 360f
                            drawArc(
                                color = color,
                                startAngle = start,
                                sweepAngle = (sweep - 2f).coerceAtLeast(2f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Butt),
                            )
                            start += sweep
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = total.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "eventos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            slices.forEach { (label, count, color) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = color,
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape),
                        ) {}
                        Text(label, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun OrchestratorStatusCard(
    lastSphere: SphereExecutionSnapshot,
    selectedMode: TriadOrchestrationMode,
    onSelectMode: (TriadOrchestrationMode) -> Unit,
) {
    val aiProviders = SecretKeyResolver.allAiProviderStatuses()
    val localNodes = SecretKeyResolver.allLocalTriadStatuses()
    val searchProviders = SecretKeyResolver.allSearchProviderStatuses()
    val dormantCount = SecretKeyResolver.dormantKeyProviderCount()
    val onlineMicroTotal = aiProviders.size * 3
    val localMicroTotal = localNodes.size * 3

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("orchestrator_status_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Esfera de Órganos Triádicos",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${aiProviders.size}×3 online ($onlineMicroTotal) · ${localNodes.size}×3 locales ($localMicroTotal) · ${searchProviders.size} web",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MetallicBadge(text = "Sin claves", accentGold = true)
            }

            NestedTriadSphereDiagram(
                onlineOrgans = aiProviders,
                localOrgans = localNodes,
                searchCount = searchProviders.size,
                lastSphere = lastSphere,
                selectedMode = selectedMode,
                onSelectMode = onSelectMode,
            )

            Text(
                text = "Órganos IA Gratuitos Online (${aiProviders.size}×3 = $onlineMicroTotal nodos)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            aiProviders.forEach { item ->
                ProviderStatusRow(item)
            }

            GoldSilverDivider()

            Text(
                text = "Esfera 100% Local (${localNodes.size}×3 = $localMicroTotal micro-nodos)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            localNodes.forEach { item ->
                ProviderStatusRow(item)
            }
            Text(
                text = "Cada órgano local agrupa 3 micro-nodos especializados sin red ni clave API. En modo Online intercambia dossier con los órganos online; en modo Offline opera de forma autónoma sobre Proyectos, Biblioteca Viva y Wikipedia Local.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            GoldSilverDivider()

            Text(
                text = "Módulos Web y Deep Research (sin clave)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            searchProviders.forEach { item ->
                ProviderStatusRow(item)
            }

            if (dormantCount > 0) {
                Text(
                    text = "*Gemini 3.6 Flash rota automáticamente si está habilitado en tu proyecto. Cada órgano online ejecuta pases A/B/C sobre el mismo modelo y se degrada suavemente si la cuota gratuita está ocupada. $dormantCount motores que requieren clave API siguen reservados.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun ProviderStatusRow(item: ProviderKeyStatus) {
    val statusColor = when (item.category) {
        "LOCAL" -> AntiqueSilver
        else -> EmeraldVerified
    }
    val statusLabel = when {
        item.category == "LOCAL" -> "100% Local"
        item.roleLabel.isNotBlank() -> item.roleLabel
        item.keyless -> "Activo · Sin clave"
        else -> "Activo · API"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = statusColor,
                modifier = Modifier.size(8.dp),
            ) {}
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
        )
    }
}

