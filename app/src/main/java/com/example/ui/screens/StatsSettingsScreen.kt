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
import com.example.data.SphereExecutionSnapshot
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.GoldSilverDivider
import com.example.ui.components.MetallicBadge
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

        // Multi-IA & Multi-Source Web Search Orchestrator Status Dashboard (read-only)
        OrchestratorStatusCard(lastSphere = lastSphere)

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
private fun DualSphereArchitectureDiagram(
    onlineCount: Int,
    localCount: Int,
    searchCount: Int,
    lastSphere: SphereExecutionSnapshot,
) {
    val gold = AntiqueGold
    val silver = AntiqueSilver
    val surfaceDeep = MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surfaceDeep,
        border = BorderStroke(0.65.dp, silver.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cy = h * 0.50f

                    // Left Sphere: 3-Node 100% Local Triad (Triangle mesh)
                    val localCenter = Offset(w * 0.19f, cy)
                    val localR = minOf(w * 0.135f, h * 0.34f)
                    drawCircle(
                        color = silver.copy(alpha = 0.08f),
                        radius = localR + 8f,
                        center = localCenter,
                    )
                    drawCircle(
                        color = silver.copy(alpha = 0.72f),
                        radius = localR + 8f,
                        center = localCenter,
                        style = Stroke(width = 1.6f),
                    )
                    val triAngles = listOf(-90.0, 30.0, 150.0)
                    val triPoints = triAngles.map { deg ->
                        val rad = deg * PI / 180.0
                        Offset(
                            x = localCenter.x + (localR * 0.68f * cos(rad)).toFloat(),
                            y = localCenter.y + (localR * 0.68f * sin(rad)).toFloat(),
                        )
                    }
                    for (i in triPoints.indices) {
                        val a = triPoints[i]
                        val b = triPoints[(i + 1) % triPoints.size]
                        drawLine(silver.copy(alpha = 0.8f), a, b, strokeWidth = 1.6f)
                    }
                    triPoints.forEach { pt ->
                        drawCircle(color = surfaceDeep, radius = 7.5f, center = pt)
                        drawCircle(color = silver, radius = 7.5f, center = pt, style = Stroke(width = 1.6f))
                        drawCircle(color = gold.copy(alpha = 0.9f), radius = 2.6f, center = pt)
                    }

                    // Right Sphere: Interconnected Free Online AI Mesh + Rotation Ring
                    val onlineCenter = Offset(w * 0.62f, cy)
                    val onlineR = minOf(w * 0.19f, h * 0.42f)
                    drawCircle(
                        color = gold.copy(alpha = 0.06f),
                        radius = onlineR + 10f,
                        center = onlineCenter,
                    )
                    drawCircle(
                        color = gold.copy(alpha = 0.45f),
                        radius = onlineR + 10f,
                        center = onlineCenter,
                        style = Stroke(width = 1.3f),
                    )
                    drawCircle(
                        color = gold.copy(alpha = 0.82f),
                        radius = onlineR,
                        center = onlineCenter,
                        style = Stroke(width = 1.6f),
                    )
                    val nodeCount = onlineCount.coerceIn(5, 9)
                    val meshPoints = (0 until nodeCount).map { i ->
                        val rad = (-90.0 + i * (360.0 / nodeCount)) * PI / 180.0
                        Offset(
                            x = onlineCenter.x + (onlineR * 0.78f * cos(rad)).toFloat(),
                            y = onlineCenter.y + (onlineR * 0.78f * sin(rad)).toFloat(),
                        )
                    }
                    // Full mesh lines (Interacción)
                    for (i in meshPoints.indices) {
                        for (j in i + 1 until meshPoints.size) {
                            drawLine(
                                color = gold.copy(alpha = 0.24f),
                                start = meshPoints[i],
                                end = meshPoints[j],
                                strokeWidth = 1.0f,
                            )
                        }
                    }
                    meshPoints.forEach { pt ->
                        drawCircle(color = surfaceDeep, radius = 5.5f, center = pt)
                        drawCircle(color = gold, radius = 5.5f, center = pt, style = Stroke(width = 1.4f))
                    }

                    // Bidirectional arrow: Local Triad <-> Online Sphere (Intercambio)
                    val arrowStartX = localCenter.x + localR + 14f
                    val arrowEndX = onlineCenter.x - onlineR - 16f
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(silver, gold)),
                        start = Offset(arrowStartX, cy),
                        end = Offset(arrowEndX, cy),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(silver, Offset(arrowStartX, cy), Offset(arrowStartX + 7f, cy - 5f), strokeWidth = 1.8f)
                    drawLine(silver, Offset(arrowStartX, cy), Offset(arrowStartX + 7f, cy + 5f), strokeWidth = 1.8f)
                    drawLine(gold, Offset(arrowEndX, cy), Offset(arrowEndX - 7f, cy - 5f), strokeWidth = 1.8f)
                    drawLine(gold, Offset(arrowEndX, cy), Offset(arrowEndX - 7f, cy + 5f), strokeWidth = 1.8f)

                    // Far right Research / Web Search exchange block <-> Online Sphere
                    val resLeft = w * 0.87f
                    val resWidth = w * 0.115f
                    val resTop = cy - onlineR * 0.65f
                    drawRoundRect(
                        color = silver.copy(alpha = 0.10f),
                        topLeft = Offset(resLeft, resTop),
                        size = Size(resWidth, onlineR * 1.3f),
                        cornerRadius = CornerRadius(12f, 12f),
                    )
                    drawRoundRect(
                        color = silver.copy(alpha = 0.7f),
                        topLeft = Offset(resLeft, resTop),
                        size = Size(resWidth, onlineR * 1.3f),
                        cornerRadius = CornerRadius(12f, 12f),
                        style = Stroke(width = 1.3f),
                    )
                    val resArrowStart = onlineCenter.x + onlineR + 15f
                    val resArrowEnd = resLeft - 6f
                    drawLine(gold.copy(alpha = 0.85f), Offset(resArrowStart, cy), Offset(resArrowEnd, cy), strokeWidth = 1.8f)
                    drawLine(gold, Offset(resArrowStart, cy), Offset(resArrowStart + 6f, cy - 4.5f), strokeWidth = 1.6f)
                    drawLine(gold, Offset(resArrowStart, cy), Offset(resArrowStart + 6f, cy + 4.5f), strokeWidth = 1.6f)
                    drawLine(silver, Offset(resArrowEnd, cy), Offset(resArrowEnd - 6f, cy - 4.5f), strokeWidth = 1.6f)
                    drawLine(silver, Offset(resArrowEnd, cy), Offset(resArrowEnd - 6f, cy + 4.5f), strokeWidth = 1.6f)
                }

                // Crisp edge labels inside the far-right research node
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .width(42.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "$searchCount",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = silver,
                    )
                    Text(
                        text = "Web",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Tríada Local ($localCount)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = silver,
                )
                Text(
                    text = "⇄ Intercambio",
                    style = MaterialTheme.typography.labelSmall,
                    color = gold,
                )
                Text(
                    text = "Esfera Online ($onlineCount)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = gold,
                )
                Text(
                    text = "Deep Web",
                    style = MaterialTheme.typography.labelSmall,
                    color = silver,
                )
            }

            if (lastSphere.timestampMs > 0L) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val nodesDesc = if (lastSphere.offlineOnly) {
                        "Ejecución 100% local · ${lastSphere.localTriadHits} fragmentos (${lastSphere.localTriadCrossLinks} vínculos)"
                    } else {
                        val onlineTxt = lastSphere.onlineNodesUsed.joinToString(" + ").ifBlank { "Rotación" }
                        "Última interacción: ${lastSphere.modeLabel} · Online: $onlineTxt · Local: ${lastSphere.localTriadHits} frag · Web: ${lastSphere.webSourcesCount}"
                    }
                    Text(
                        text = nodesDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OrchestratorStatusCard(lastSphere: SphereExecutionSnapshot) {
    val aiProviders = SecretKeyResolver.allAiProviderStatuses()
    val localNodes = SecretKeyResolver.allLocalTriadStatuses()
    val searchProviders = SecretKeyResolver.allSearchProviderStatuses()
    val dormantCount = SecretKeyResolver.dormantKeyProviderCount()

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
                        text = "Esfera Multi-IA y Tríada Local",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${aiProviders.size} online · ${localNodes.size} locales · ${searchProviders.size} fuentes web",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MetallicBadge(text = "Sin claves", accentGold = true)
            }

            DualSphereArchitectureDiagram(
                onlineCount = aiProviders.size,
                localCount = localNodes.size,
                searchCount = searchProviders.size,
                lastSphere = lastSphere,
            )

            Text(
                text = "IAs Gratuitas Online (malla + rotación)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            aiProviders.forEach { item ->
                ProviderStatusRow(item)
            }

            GoldSilverDivider()

            Text(
                text = "Tríada 100% Local (Offline + Intercambio)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            localNodes.forEach { item ->
                ProviderStatusRow(item)
            }
            Text(
                text = "Revisa Proyectos, Biblioteca Viva y Wikipedia Local sin red. (Análisis/síntesis ligera en dispositivo, sin descargar LLM pesado.)",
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
                    text = "*Gemini 3.6 Flash rota automáticamente si está habilitado en tu proyecto. $dormantCount motores que requieren clave API están omitidos por ahora y reservados para futuras actualizaciones.",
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

