package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.core.ProviderKeyStatus
import com.example.core.TriadOrchestrationMode
import com.example.data.AdkRunTrace
import com.example.data.OrganExecutionTrace
import com.example.data.SphereExecutionSnapshot
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.AntiqueSilver
import com.example.ui.theme.EmeraldVerified
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class OrganHitTarget(
    val provider: ProviderKeyStatus,
    val center: Offset,
    val radius: Float,
    val isLocal: Boolean,
)

/**
 * Interactive rotating Dual-Sphere Nested Triad ("Órganos IA") architecture diagram
 * matching Enoc's hand-drawn blueprint:
 *
 *   [Módulos Web & Deep Research]
 *                 ↕
 *   (Esfera Online · 9 Órganos × 3 nodos = 27)  [all-to-all mesh + rotation]
 *                 ↕ Interacción Online ⇄ Local (Offline: solo Local)
 *   (Esfera 100% Local · 3 Órganos × 3 nodos = 9)
 *                 ↕
 *   [Respuestas y generaciones]
 */
@Composable
fun NestedTriadSphereDiagram(
    onlineOrgans: List<ProviderKeyStatus>,
    localOrgans: List<ProviderKeyStatus>,
    searchCount: Int,
    lastSphere: SphereExecutionSnapshot,
    selectedMode: TriadOrchestrationMode,
    onSelectMode: (TriadOrchestrationMode) -> Unit,
) {
    val gold = AntiqueGold
    val silver = AntiqueSilver
    val surfaceDeep = MaterialTheme.colorScheme.surfaceContainerLowest
    val isOfflineLast = lastSphere.offlineOnly

    var isRotating by remember { mutableStateOf(true) }
    var showAdkTrace by remember { mutableStateOf(false) }
    var selectedOrgan by remember { mutableStateOf<ProviderKeyStatus?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val activeTraceById = remember(lastSphere) {
        lastSphere.organsActive.associateBy { it.organId }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "triad_sphere_rotation")
    val ringRotationDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 48_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "online_ring_rot",
    )
    val microRotationDeg by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "micro_triad_rot",
    )
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bridge_pulse",
    )

    val effectiveRingDeg = if (isRotating) ringRotationDeg else 0f
    val effectiveMicroDeg = if (isRotating) microRotationDeg else 0f
    val onlineTotalNodes = onlineOrgans.size * 3
    val localTotalNodes = localOrgans.size * 3

    // Helper computing exact organ positions for both rendering and tap hit-testing
    fun computeTargets(width: Float, height: Float, rotDeg: Float): List<OrganHitTarget> {
        if (width <= 0f || height <= 0f) return emptyList()
        val cx = width * 0.50f
        val onlineCenter = Offset(cx, height * 0.355f)
        val onlineSphereR = minOf(width * 0.405f, height * 0.285f)
        val onlineOrbitR = onlineSphereR * 0.72f
        val onlineOrganR = (onlineSphereR * 0.20f).coerceIn(18f, 30f)

        val localCenter = Offset(cx, height * 0.805f)
        val localSphereR = minOf(width * 0.275f, height * 0.165f)
        val localOrbitR = localSphereR * 0.54f
        val localOrganR = (localSphereR * 0.30f).coerceIn(20f, 31f)

        val result = mutableListOf<OrganHitTarget>()
        val nOnline = onlineOrgans.size.coerceAtLeast(1)
        onlineOrgans.forEachIndexed { idx, provider ->
            val deg = -90.0 + idx * (360.0 / nOnline) + rotDeg
            val rad = deg * PI / 180.0
            result += OrganHitTarget(
                provider = provider,
                center = Offset(
                    x = onlineCenter.x + (onlineOrbitR * cos(rad)).toFloat(),
                    y = onlineCenter.y + (onlineOrbitR * sin(rad)).toFloat(),
                ),
                radius = onlineOrganR,
                isLocal = false,
            )
        }
        val localAngles = listOf(-90.0, 30.0, 150.0)
        localOrgans.take(3).forEachIndexed { idx, provider ->
            val rad = (localAngles[idx] + rotDeg * 0.18) * PI / 180.0
            result += OrganHitTarget(
                provider = provider,
                center = Offset(
                    x = localCenter.x + (localOrbitR * cos(rad)).toFloat(),
                    y = localCenter.y + (localOrbitR * sin(rad)).toFloat(),
                ),
                radius = localOrganR,
                isLocal = true,
            )
        }
        return result
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = surfaceDeep,
        border = BorderStroke(0.75.dp, silver.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nested_triad_sphere_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row + Play/Pause rotation control (48.dp touch target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Esfera de Órganos Triádicos",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = gold,
                    )
                    Text(
                        text = "${onlineOrgans.size}×3 online ($onlineTotalNodes) · ${localOrgans.size}×3 locales ($localTotalNodes) · Toca un órgano",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { isRotating = !isRotating },
                    modifier = Modifier.testTag("toggle_sphere_rotation_button"),
                ) {
                    Icon(
                        imageVector = if (isRotating) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (isRotating) "Pausar rotación" else "Reanudar rotación",
                        tint = gold,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Top Pill: Módulos Web y Deep Research
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = silver.copy(alpha = 0.09f),
                border = BorderStroke(0.65.dp, silver.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = "Módulos web y Deep Research",
                        tint = silver,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Módulos Web y Deep Research ($searchCount fuentes sin clave)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Main Interactive Stacked Dual-Sphere Canvas (exact match to user's Image 3)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(344.dp)
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(onlineOrgans, localOrgans, effectiveRingDeg) {
                        detectTapGestures { tapOffset ->
                            val targets = computeTargets(
                                width = canvasSize.width.toFloat(),
                                height = canvasSize.height.toFloat(),
                                rotDeg = effectiveRingDeg,
                            )
                            val hit = targets.minByOrNull { target ->
                                hypot(tapOffset.x - target.center.x, tapOffset.y - target.center.y)
                            }?.takeIf { target ->
                                hypot(tapOffset.x - target.center.x, tapOffset.y - target.center.y) <= target.radius * 1.45f
                            }
                            selectedOrgan = if (hit?.provider?.id == selectedOrgan?.id) null else hit?.provider
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = w * 0.50f

                    val onlineCenter = Offset(cx, h * 0.355f)
                    val onlineSphereR = minOf(w * 0.405f, h * 0.285f)
                    val localCenter = Offset(cx, h * 0.805f)
                    val localSphereR = minOf(w * 0.275f, h * 0.165f)

                    val targets = computeTargets(w, h, effectiveRingDeg)
                    val onlineTargets = targets.filter { !it.isLocal }
                    val localTargets = targets.filter { it.isLocal }

                    // 1. Top bidirectional arrow: Web/Deep Research <-> Online Sphere
                    val topStartY = 2f
                    val topEndY = onlineCenter.y - onlineSphereR - 14f
                    drawVerticalBiArrow(
                        x = cx,
                        topY = topStartY,
                        bottomY = topEndY,
                        colorTop = silver.copy(alpha = 0.7f * pulsePhase + 0.2f),
                        colorBottom = gold.copy(alpha = 0.7f * pulsePhase + 0.2f),
                    )

                    // 2. Outer Online Sphere Aura + Rotation Rings
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(gold.copy(alpha = 0.10f), Color.Transparent),
                            center = onlineCenter,
                            radius = onlineSphereR + 26f,
                        ),
                        radius = onlineSphereR + 26f,
                        center = onlineCenter,
                    )
                    drawCircle(
                        color = gold.copy(alpha = 0.30f),
                        radius = onlineSphereR + 10f,
                        center = onlineCenter,
                        style = Stroke(width = 1.2f),
                    )
                    drawCircle(
                        color = gold.copy(alpha = if (isOfflineLast) 0.34f else 0.78f),
                        radius = onlineSphereR,
                        center = onlineCenter,
                        style = Stroke(width = 1.7f),
                    )
                    // Subtle arc indicating continuous rotation around the upper sphere
                    drawArc(
                        color = gold.copy(alpha = if (isOfflineLast) 0.25f else 0.85f),
                        startAngle = effectiveRingDeg - 40f,
                        sweepAngle = 58f,
                        useCenter = false,
                        topLeft = Offset(onlineCenter.x - onlineSphereR - 10f, onlineCenter.y - onlineSphereR - 10f),
                        size = androidx.compose.ui.geometry.Size(
                            (onlineSphereR + 10f) * 2f,
                            (onlineSphereR + 10f) * 2f,
                        ),
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round),
                    )

                    // 3. Full All-to-All Star Mesh (Interacción) across all online organs
                    for (i in onlineTargets.indices) {
                        for (j in i + 1 until onlineTargets.size) {
                            val a = onlineTargets[i]
                            val b = onlineTargets[j]
                            val bothActive = !isOfflineLast &&
                                activeTraceById.containsKey(a.provider.id) &&
                                activeTraceById.containsKey(b.provider.id)
                            drawLine(
                                color = when {
                                    bothActive -> gold.copy(alpha = 0.65f * pulsePhase + 0.2f)
                                    isOfflineLast -> silver.copy(alpha = 0.12f)
                                    else -> gold.copy(alpha = 0.22f)
                                },
                                start = a.center,
                                end = b.center,
                                strokeWidth = if (bothActive) 2.2f else 0.95f,
                            )
                        }
                    }

                    // 4. Online Organs (each renders a miniature 3-node identical-model Triad!)
                    onlineTargets.forEach { target ->
                        val trace = activeTraceById[target.provider.id]
                        val isSelected = selectedOrgan?.id == target.provider.id
                        drawOrganWithNestedTriad(
                            center = target.center,
                            radius = target.radius,
                            ringColor = if (isOfflineLast) silver.copy(alpha = 0.42f) else gold,
                            coreColor = if (trace != null && !isOfflineLast) EmeraldVerified else gold,
                            surfaceBg = surfaceDeep,
                            microRotDeg = effectiveMicroDeg,
                            passesCompleted = trace?.passesCompleted ?: 0,
                            isActive = trace != null && !isOfflineLast,
                            isSelected = isSelected,
                            pulse = pulsePhase,
                        )
                    }

                    // 5. Center Bidirectional Arrow: Online Sphere <-> Local 3×3 Sphere
                    val midTopY = onlineCenter.y + onlineSphereR + 14f
                    val midBottomY = localCenter.y - localSphereR - 12f
                    val bridgeAlpha = if (isOfflineLast) 0.22f else (0.6f * pulsePhase + 0.35f)
                    drawVerticalBiArrow(
                        x = cx,
                        topY = midTopY,
                        bottomY = midBottomY,
                        colorTop = gold.copy(alpha = bridgeAlpha),
                        colorBottom = silver.copy(alpha = bridgeAlpha),
                    )

                    // 6. Lower 100% Local Sphere (3 Local Organs × 3 micro-nodes = 9)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(silver.copy(alpha = if (isOfflineLast) 0.18f else 0.10f), Color.Transparent),
                            center = localCenter,
                            radius = localSphereR + 22f,
                        ),
                        radius = localSphereR + 22f,
                        center = localCenter,
                    )
                    drawCircle(
                        color = silver.copy(alpha = if (isOfflineLast) 0.95f else 0.72f),
                        radius = localSphereR,
                        center = localCenter,
                        style = Stroke(width = if (isOfflineLast) 2.2f else 1.6f),
                    )
                    // Triangle mesh connecting the 3 Local Organs
                    for (i in localTargets.indices) {
                        val a = localTargets[i]
                        val b = localTargets[(i + 1) % localTargets.size]
                        drawLine(
                            color = silver.copy(alpha = if (isOfflineLast) 0.92f else 0.58f),
                            start = a.center,
                            end = b.center,
                            strokeWidth = if (isOfflineLast) 2.0f else 1.4f,
                        )
                    }
                    // Each Local Organ renders its own miniature 3-node triad triangle!
                    localTargets.forEach { target ->
                        val trace = activeTraceById[target.provider.id]
                        val isSelected = selectedOrgan?.id == target.provider.id
                        drawOrganWithNestedTriad(
                            center = target.center,
                            radius = target.radius,
                            ringColor = silver,
                            coreColor = if (isOfflineLast) EmeraldVerified else gold,
                            surfaceBg = surfaceDeep,
                            microRotDeg = -effectiveMicroDeg * 0.75f,
                            passesCompleted = trace?.passesCompleted ?: 3,
                            isActive = lastSphere.timestampMs > 0L,
                            isSelected = isSelected,
                            pulse = pulsePhase,
                        )
                    }

                    // 7. Bottom bidirectional arrow: Local/Dual Sphere <-> Respuestas y generaciones
                    drawVerticalBiArrow(
                        x = cx,
                        topY = localCenter.y + localSphereR + 4f,
                        bottomY = h - 2f,
                        colorTop = silver.copy(alpha = 0.75f),
                        colorBottom = gold.copy(alpha = 0.75f),
                    )
                }

                // Subtle floating sphere labels positioned cleanly
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = surfaceDeep.copy(alpha = 0.88f),
                    border = BorderStroke(0.5.dp, gold.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 18.dp, start = 4.dp),
                ) {
                    Text(
                        text = "Online ×3\n(${onlineOrgans.size} órganos)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = gold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = surfaceDeep.copy(alpha = 0.90f),
                    border = BorderStroke(0.5.dp, if (isOfflineLast) EmeraldVerified.copy(alpha = 0.6f) else silver.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 66.dp, end = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = if (isOfflineLast) Icons.Outlined.Shield else Icons.Outlined.SwapVert,
                            contentDescription = "Interacción entre esferas",
                            tint = if (isOfflineLast) EmeraldVerified else gold,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = if (isOfflineLast) "Solo Local" else "Interacción",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOfflineLast) EmeraldVerified else gold,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = surfaceDeep.copy(alpha = 0.88f),
                    border = BorderStroke(0.5.dp, silver.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 18.dp, start = 4.dp),
                ) {
                    Text(
                        text = "100% Local\n(3×3 nodos)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = silver,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            // Bottom Pill: Respuestas y generaciones
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = gold.copy(alpha = 0.08f),
                border = BorderStroke(0.65.dp, gold.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "Respuestas y generaciones",
                        tint = gold,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Respuestas y generaciones · Chat · PDF · Docs · ZIP · Imagen · Voz",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Interactive Organ Inspector (appears when tapping any organ on the canvas)
            AnimatedVisibility(visible = selectedOrgan != null) {
                selectedOrgan?.let { organ ->
                    OrganInspectorPanel(
                        organ = organ,
                        trace = activeTraceById[organ.id],
                        isOfflineLast = isOfflineLast,
                        onDismiss = { selectedOrgan = null },
                    )
                }
            }

            // Triad Orchestration Mode selector (FAST / BALANCED / FULL_TRIAD)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Modo de orquestación triádica (Online)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TriadOrchestrationMode.entries.forEach { mode ->
                        val active = mode == selectedMode
                        FilterChip(
                            selected = active,
                            onClick = { onSelectMode(mode) },
                            label = {
                                Text(
                                    text = mode.shortLabelEs,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = gold.copy(alpha = 0.18f),
                                selectedLabelColor = gold,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = silver.copy(alpha = 0.35f),
                                selectedBorderColor = gold,
                            ),
                            modifier = Modifier.testTag("triad_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = selectedMode.descriptionEs,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                )
            }

            // Live telemetry from last execution
            if (lastSphere.timestampMs > 0L) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val nodesDesc = if (lastSphere.offlineOnly) {
                        "Última ejecución: 100% Local (${lastSphere.totalLocalMicroNodes} micro-nodos) · ${lastSphere.localTriadHits} frag · ${lastSphere.localTriadCrossLinks} vínculos"
                    } else {
                        val onlineTxt = lastSphere.organsActive
                            .filterNot { it.organId.startsWith("local_") }
                            .joinToString(" + ") { "${it.label}(${it.passesCompleted}/3)" }
                            .ifBlank { lastSphere.onlineNodesUsed.joinToString(" + ").ifBlank { "Rotación" } }
                        "Última: ${lastSphere.orchestrationMode} · Online: $onlineTxt (${lastSphere.totalOnlineMicroNodes} nodos) · Local: ${lastSphere.totalLocalMicroNodes} micro-nodos (${lastSphere.localTriadHits} frag) · Web: ${lastSphere.webSourcesCount}"
                    }
                    Text(
                        text = nodesDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }

                // ADK Dev-UI Workflow Trace Drawer
                lastSphere.adkTrace?.let { trace ->
                    AdkTraceCard(
                        trace = trace,
                        expanded = showAdkTrace,
                        onToggle = { showAdkTrace = !showAdkTrace },
                    )
                }
            }
        }
    }
}

@Composable
private fun AdkTraceCard(
    trace: AdkRunTrace,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.65.dp, AntiqueGold.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("adk_trace_card"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountTree,
                        contentDescription = null,
                        tint = AntiqueGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Column {
                        Text(
                            text = "Traza ADK · ${trace.pattern.labelEs}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = AntiqueGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${trace.steps.size} pasos · ${trace.totalDurationMs} ms · ${trace.pattern.code}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.testTag("toggle_adk_trace_button"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Ocultar traza ADK" else "Ver traza ADK",
                        tint = AntiqueGold,
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = trace.routeReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    trace.steps.forEach { step ->
                        val statusColor = when (step.status) {
                            "REVISADO", "OK" -> EmeraldVerified
                            "FALLBACK" -> AntiqueGold
                            else -> AntiqueSilver
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = statusColor.copy(alpha = 0.2f),
                                ) {
                                    Text(
                                        text = step.stepOrder.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${step.agentName} · ${step.role}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${step.durationMs} ms",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor,
                                        )
                                    }
                                    Text(
                                        text = "${step.status} · ${step.detail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

private fun DrawScope.drawVerticalBiArrow(
    x: Float,
    topY: Float,
    bottomY: Float,
    colorTop: Color,
    colorBottom: Color,
) {
    if (bottomY <= topY + 6f) return
    drawLine(
        brush = Brush.verticalGradient(listOf(colorTop, colorBottom)),
        start = Offset(x, topY),
        end = Offset(x, bottomY),
        strokeWidth = 2.0f,
        cap = StrokeCap.Round,
    )
    drawLine(colorTop, Offset(x, topY), Offset(x - 5.5f, topY + 7f), strokeWidth = 1.7f, cap = StrokeCap.Round)
    drawLine(colorTop, Offset(x, topY), Offset(x + 5.5f, topY + 7f), strokeWidth = 1.7f, cap = StrokeCap.Round)
    drawLine(colorBottom, Offset(x, bottomY), Offset(x - 5.5f, bottomY - 7f), strokeWidth = 1.7f, cap = StrokeCap.Round)
    drawLine(colorBottom, Offset(x, bottomY), Offset(x + 5.5f, bottomY - 7f), strokeWidth = 1.7f, cap = StrokeCap.Round)
}

/**
 * Draws an individual IA Organ ring containing an interconnected triangle of 3 identical-specialty nodes.
 */
private fun DrawScope.drawOrganWithNestedTriad(
    center: Offset,
    radius: Float,
    ringColor: Color,
    coreColor: Color,
    surfaceBg: Color,
    microRotDeg: Float,
    passesCompleted: Int,
    isActive: Boolean,
    isSelected: Boolean,
    pulse: Float,
) {
    if (isSelected) {
        drawCircle(
            color = ringColor.copy(alpha = 0.25f),
            radius = radius + 6f,
            center = center,
        )
    }
    if (isActive) {
        drawCircle(
            color = coreColor.copy(alpha = 0.14f * pulse + 0.08f),
            radius = radius + 2.5f,
            center = center,
        )
    }
    drawCircle(color = surfaceBg, radius = radius, center = center)
    drawCircle(
        color = if (isSelected) ringColor else ringColor.copy(alpha = if (isActive) 0.95f else 0.72f),
        radius = radius,
        center = center,
        style = Stroke(width = if (isSelected) 2.2f else if (isActive) 1.75f else 1.25f),
    )

    // Nested 3-node identical triad triangle inside this Organ
    val innerR = radius * 0.50f
    val triPts = listOf(-90.0, 30.0, 150.0).map { baseDeg ->
        val rad = (baseDeg + microRotDeg) * PI / 180.0
        Offset(
            x = center.x + (innerR * cos(rad)).toFloat(),
            y = center.y + (innerR * sin(rad)).toFloat(),
        )
    }
    for (i in 0..2) {
        drawLine(
            color = ringColor.copy(alpha = if (isActive) 0.85f else 0.48f),
            start = triPts[i],
            end = triPts[(i + 1) % 3],
            strokeWidth = 1.0f,
        )
    }
    val dotR = (radius * 0.17f).coerceIn(3.2f, 5.2f)
    triPts.forEachIndexed { idx, pt ->
        val lit = idx < passesCompleted || (passesCompleted == 0 && isActive)
        drawCircle(
            color = if (lit) coreColor else ringColor.copy(alpha = 0.55f),
            radius = dotR,
            center = pt,
        )
    }
}

@Composable
private fun OrganInspectorPanel(
    organ: ProviderKeyStatus,
    trace: OrganExecutionTrace?,
    isOfflineLast: Boolean,
    onDismiss: () -> Unit,
) {
    val isLocal = organ.category == "LOCAL"
    val accent = if (isLocal) AntiqueSilver else AntiqueGold
    val statusText = when {
        isLocal -> "100% Local · 3 micro-nodos"
        trace != null && !isOfflineLast -> "Activo · ${trace.passesCompleted}/${trace.totalSlots} pases"
        isOfflineLast -> "En espera (modo Offline)"
        else -> "Listo en rotación · ×3"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("organ_inspector_panel"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = organ.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${organ.roleLabel} · $statusText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cerrar inspector de órgano",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            organ.triadSlots.forEachIndexed { idx, slot ->
                val lit = isLocal || (trace != null && !isOfflineLast && idx < trace.passesCompleted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (lit) EmeraldVerified.copy(alpha = 0.22f) else accent.copy(alpha = 0.14f),
                        border = BorderStroke(0.6.dp, if (lit) EmeraldVerified else accent.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = slot.code,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (lit) EmeraldVerified else accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = slot.role,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = slot.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
