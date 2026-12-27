package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ArtifactGenerator
import com.example.core.ArtifactKind
import com.example.core.GeneratedArtifact
import com.example.core.NetworkMonitor
import com.example.ui.components.MetallicBadge
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.AntiqueSilver
import com.example.ui.theme.EmeraldVerified
import com.example.video.StickmanPose
import com.example.video.StickmanProject
import com.example.video.StickmanProp
import com.example.video.StickmanRenderer
import com.example.video.StickmanScene
import com.example.video.StickmanStyle
import com.example.video.StickmanVideoExporter
import com.example.video.VideoAspectRatio
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun StickmanStudioTab(
    viewModel: EnocViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPreferences.collectAsStateWithLifecycle()
    val savedVideos = remember(artifacts) {
        artifacts.filter { it.kind == ArtifactKind.VIDEO && File(it.filePath).exists() }
    }

    var rawScript by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(StickmanStyle.B9_WHITEBOARD) }
    var selectedRatio by remember { mutableStateOf(VideoAspectRatio.PORTRAIT_9_16) }
    var targetDurationSec by remember { mutableStateOf(30) }
    var includeVoiceover by remember { mutableStateOf(true) }
    var includeSfx by remember { mutableStateOf(true) }

    var project by remember { mutableStateOf<StickmanProject?>(null) }
    var isPlanning by remember { mutableStateOf(false) }
    var isRendering by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    var isPreviewPlaying by remember { mutableStateOf(true) }
    var previewTimeSec by remember { mutableFloatStateOf(0f) }
    var editingScene by remember { mutableStateOf<StickmanScene?>(null) }
    var playerFile by remember { mutableStateOf<File?>(null) }
    var pendingSafSource by remember { mutableStateOf<File?>(null) }

    val safSaveVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri: Uri? ->
        val src = pendingSafSource
        pendingSafSource = null
        if (uri != null && src != null && src.exists()) {
            scope.launch {
                val res = StickmanVideoExporter.copyFileToUri(context, src, uri)
                res.onSuccess { viewModel.showMessage("Video MP4 guardado en tu teléfono") }
                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "No se pudo guardar el video") }
            }
        }
    }

    // Smooth real-time Canvas preview loop (~24 fps)
    LaunchedEffect(project, isPreviewPlaying) {
        val proj = project ?: return@LaunchedEffect
        if (!isPreviewPlaying) return@LaunchedEffect
        val maxLoop = proj.totalDurationSec.coerceAtLeast(1f)
        while (true) {
            delay(42L)
            previewTimeSec = (previewTimeSec + 0.042f) % maxLoop
        }
    }

    fun triggerSaveToGallery(mp4File: File, title: String) {
        scope.launch {
            val res = StickmanVideoExporter.saveVideoToGallery(context, mp4File, title)
            res.onSuccess { uriStr ->
                if (uriStr != null) {
                    project = project?.copy(savedGalleryUri = uriStr)
                    viewModel.showMessage("Video guardado en Galería → Movies/Enoc")
                } else {
                    pendingSafSource = mp4File
                    safSaveVideoLauncher.launch(mp4File.name)
                }
            }.onFailure { err ->
                viewModel.showMessage(err.localizedMessage ?: "Error al guardar en Galería")
            }
        }
    }

    fun triggerRender(previewOnly20s: Boolean) {
        val current = project ?: return
        if (isRendering) return
        scope.launch {
            isRendering = true
            errorText = null
            progress = 0.02f
            statusText = if (previewOnly20s) "Renderizando vista previa de 20 s…" else "Renderizando video MP4 completo…"
            val res = StickmanVideoExporter.exportToMp4(
                context = context,
                project = current,
                previewOnly20s = previewOnly20s,
                onProgress = { p, msg ->
                    progress = p
                    statusText = msg
                },
            )
            res.onSuccess { mp4File ->
                val artifact = ArtifactGenerator.registerExistingFile(
                    context = context,
                    title = if (previewOnly20s) "${current.title} (Preview 20s)" else current.title,
                    file = mp4File,
                    mimeType = "video/mp4",
                    kind = ArtifactKind.VIDEO,
                )
                viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = !previewOnly20s)
                project = if (previewOnly20s) {
                    current.copy(renderedPreviewPath = mp4File.absolutePath)
                } else {
                    current.copy(renderedMp4Path = mp4File.absolutePath, isPreviewApproved = true)
                }
                viewModel.showMessage(
                    if (previewOnly20s) "Vista previa de 20 s lista para revisar" else "¡Video MP4 completo listo!"
                )
            }.onFailure { err ->
                errorText = err.localizedMessage ?: "Error exportando MP4"
            }
            isRendering = false
        }
    }

    fun triggerExportHybridZip() {
        val current = project ?: return
        if (isRendering) return
        scope.launch {
            isRendering = true
            errorText = null
            statusText = "Empaquetando storyboard.json, SRT y prompts Flujo A…"
            progress = 0.5f
            val res = StickmanVideoExporter.exportHybridBundleZip(context, current)
            res.onSuccess { zipFile ->
                val artifact = ArtifactGenerator.registerExistingFile(
                    context = context,
                    title = "${current.title} (Paquete Híbrido)",
                    file = zipFile,
                    mimeType = "application/zip",
                    kind = ArtifactKind.ZIP,
                )
                viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = true)
                project = current.copy(exportedZipPath = zipFile.absolutePath)
                viewModel.showMessage("Paquete Híbrido ZIP creado y listo")
            }.onFailure { err ->
                errorText = err.localizedMessage ?: "No se pudo crear el paquete ZIP"
            }
            isRendering = false
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("stickman_studio_tab"),
    ) {
        // Hero Header Card
        item(key = "studio_hero") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = "Stickman Video Director",
                                tint = AntiqueGold,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Estudio Video Híbrido",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                            )
                        }
                        MetallicBadge(text = "$0 API", accentGold = true)
                    }
                    Text(
                        text = "Convierte una idea o guion en videos stickman MP4 (con vista previa de 20 s, voz TTS local y subtítulos), guárdalos en tu teléfono o exporta el paquete híbrido (storyboard.json + .srt + prompts Flujo A).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Step 1: Script & Style Configuration
        item(key = "studio_composer") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.65.dp, AntiqueSilver.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "1. Idea o guion",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = rawScript,
                        onValueChange = { rawScript = it },
                        placeholder = { Text("Ej: Cómo ahorrar tiempo organizando tus tareas con IA en 3 pasos…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stickman_script_input"),
                    )

                    if (rawScript.isBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    rawScript = "La regla de los 2 minutos para vencer la procrastinación. Si una tarea toma menos de dos minutos, hazla ahora. Así liberas tu mente y ganas impulso inmediato."
                                },
                                label = { Text("Ejemplo: Hábitos", style = MaterialTheme.typography.labelSmall) },
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    rawScript = "¿Por qué el cielo es azul? La luz del sol trae todos los colores. Al entrar en la atmósfera, el aire dispersa mucho más la luz azul que el resto."
                                },
                                label = { Text("Ejemplo: Ciencia", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Text(
                        text = "Estilo visual (100% código puro)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AntiqueSilver,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StickmanStyle.entries.forEach { st ->
                            val selected = st == selectedStyle
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedStyle = st
                                    project = project?.copy(style = st)
                                },
                                label = {
                                    Text("${st.code} · ${st.labelEs}", style = MaterialTheme.typography.labelSmall)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGold.copy(alpha = 0.2f),
                                    selectedLabelColor = AntiqueGold,
                                ),
                                modifier = Modifier.testTag("stickman_style_${st.code.lowercase()}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = ratio == selectedRatio,
                                onClick = {
                                    selectedRatio = ratio
                                    project = project?.copy(aspectRatio = ratio)
                                },
                                label = { Text(ratio.labelEs, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        listOf(20, 30, 60).forEach { dur ->
                            FilterChip(
                                selected = targetDurationSec == dur,
                                onClick = { targetDurationSec = dur },
                                label = { Text("${dur}s", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Voz en off (TTS nativo offline)", style = MaterialTheme.typography.bodySmall)
                            Text("Sin clave API ni consumo de datos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = includeVoiceover,
                            onCheckedChange = {
                                includeVoiceover = it
                                project = project?.copy(includeVoiceover = it)
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Efectos SFX por escena", style = MaterialTheme.typography.bodySmall)
                            Text("Pop, whoosh y ding al cambiar de escena", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = includeSfx,
                            onCheckedChange = {
                                includeSfx = it
                                project = project?.copy(includeSfx = it)
                            },
                        )
                    }

                    Button(
                        onClick = {
                            if (rawScript.isBlank()) {
                                viewModel.showMessage("Escribe una idea o guion primero")
                                return@Button
                            }
                            scope.launch {
                                isPlanning = true
                                errorText = null
                                val online = NetworkMonitor.currentStatus(context).isOnline
                                val planned = viewModel.planStickmanProject(
                                    rawInput = rawScript,
                                    style = selectedStyle,
                                    aspectRatio = selectedRatio,
                                    targetDurationSec = targetDurationSec,
                                    includeVoiceover = includeVoiceover,
                                    includeSfx = includeSfx,
                                    isOnline = online,
                                )
                                project = planned
                                previewTimeSec = 0f
                                isPreviewPlaying = true
                                isPlanning = false
                                viewModel.showMessage("Guion listo (${planned.scenes.size} escenas · ${planned.modelUsed})")
                            }
                        },
                        enabled = !isPlanning && !isRendering,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stickman_plan_button"),
                    ) {
                        if (isPlanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Creando storyboard…")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generar guion y vista previa")
                        }
                    }
                }
            }
        }

        // Rendering Progress / Error Banner
        if (isRendering || errorText != null) {
            item(key = "studio_status") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.65.dp, if (errorText != null) MaterialTheme.colorScheme.error else AntiqueGold),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isRendering) {
                            Text(statusText, style = MaterialTheme.typography.bodySmall, color = AntiqueGold)
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        }
                        errorText?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Step 2: Live 20s Preview Gate + Controls
        project?.let { proj ->
            item(key = "studio_preview") {
                val (activeScene, localProg) = remember(proj, previewTimeSec) {
                    resolveSceneAtTime(proj.scenes, previewTimeSec)
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.55f)),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "2. Vista previa · ${proj.title}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AntiqueGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${proj.scenes.size} escenas · ${"%.0f".format(Locale.US, proj.totalDurationSec)} s · ${proj.style.code} ${proj.style.labelEs}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { isPreviewPlaying = !isPreviewPlaying },
                                modifier = Modifier.testTag("stickman_preview_toggle"),
                            ) {
                                Icon(
                                    imageVector = if (isPreviewPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (isPreviewPlaying) "Pausar vista previa" else "Reproducir vista previa",
                                    tint = AntiqueGold,
                                )
                            }
                        }

                        // Real-time procedural Canvas preview
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(if (proj.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 9f / 12f else 16f / 9f)
                                .clip(RoundedCornerShape(14.dp)),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width.toInt().coerceAtLeast(100)
                                val h = size.height.toInt().coerceAtLeast(100)
                                drawIntoCanvas { composeCanvas ->
                                    StickmanRenderer.renderFrame(
                                        canvas = composeCanvas.nativeCanvas,
                                        width = w,
                                        height = h,
                                        style = proj.style,
                                        scene = activeScene,
                                        localProgress = localProg,
                                        globalTimeSec = previewTimeSec,
                                        sceneCount = proj.scenes.size,
                                    )
                                }
                            }
                        }

                        // Scene Jump Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            proj.scenes.forEachIndexed { idx, s ->
                                val isCur = s.index == activeScene.index
                                FilterChip(
                                    selected = isCur,
                                    onClick = {
                                        previewTimeSec = proj.scenes.take(idx).sumOf { it.durationSec.toDouble() }.toFloat()
                                    },
                                    label = { Text("E${idx + 1}", style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }

                        // Approve & Export Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { triggerRender(previewOnly20s = true) },
                                enabled = !isRendering,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stickman_render_preview_btn"),
                            ) {
                                Text("Preview MP4 20s", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { triggerRender(previewOnly20s = false) },
                                enabled = !isRendering,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (proj.isPreviewApproved) EmeraldVerified else AntiqueGold,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stickman_render_full_btn"),
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Aprobar MP4", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        OutlinedButton(
                            onClick = { triggerExportHybridZip() },
                            enabled = !isRendering,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stickman_export_zip_btn"),
                        ) {
                            Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar Paquete Híbrido ZIP (JSON + SRT + Flujo A)")
                        }
                    }
                }
            }

            // Step 3: Download / Play / Share / Drive Actions for Generated MP4
            val latestMp4Path = proj.renderedMp4Path.ifBlank { proj.renderedPreviewPath }
            if (latestMp4Path.isNotBlank() && File(latestMp4Path).exists()) {
                item(key = "studio_ready_actions") {
                    val mp4 = File(latestMp4Path)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(0.9.dp, EmeraldVerified.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stickman_video_ready_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "3. Video listo (${"%.1f".format(Locale.US, mp4.length() / (1024f * 1024f))} MB)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = EmeraldVerified,
                            )
                            Text(
                                text = mp4.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { playerFile = mp4 },
                                    modifier = Modifier.testTag("stickman_watch_btn"),
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ver aquí")
                                }
                                OutlinedButton(
                                    onClick = { triggerSaveToGallery(mp4, proj.title) },
                                    modifier = Modifier.testTag("stickman_save_gallery_btn"),
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Guardar en Galería")
                                }
                                OutlinedButton(
                                    onClick = { StickmanVideoExporter.openVideoExternally(context, mp4) },
                                ) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Abrir")
                                }
                                OutlinedButton(
                                    onClick = { StickmanVideoExporter.shareVideo(context, mp4) },
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Compartir")
                                }
                                if (localPrefs.driveBridgeConfig.isConfigured) {
                                    OutlinedButton(
                                        onClick = {
                                            val art = artifacts.firstOrNull { it.filePath == mp4.absolutePath }
                                            if (art != null) viewModel.uploadArtifactToDrive(art)
                                        },
                                    ) {
                                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Drive")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Editable Scene Cards
            item(key = "scenes_header") {
                Text(
                    text = "Escenas del storyboard (toca el lápiz para ajustar)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AntiqueSilver,
                )
            }
            items(proj.scenes, key = { it.id }) { scene ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.55.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "E${scene.index + 1} · ${scene.headline} (${"%.0f".format(Locale.US, scene.durationSec)}s)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                            )
                            Text(
                                text = scene.narration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Pose: ${scene.pose.labelEs} · Objeto: ${scene.prop.labelEs} · SFX: ${scene.sfxCue}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { editingScene = scene }) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Editar escena ${scene.index + 1}",
                                tint = AntiqueSilver,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Saved Videos Library on Device
        if (savedVideos.isNotEmpty()) {
            item(key = "saved_videos_header") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Videos guardados en Enoc (${savedVideos.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AntiqueGold,
                )
            }
            items(savedVideos, key = { it.id }) { art ->
                SavedVideoRow(
                    artifact = art,
                    driveConfigured = localPrefs.driveBridgeConfig.isConfigured,
                    onWatch = { playerFile = File(art.filePath) },
                    onSaveGallery = { triggerSaveToGallery(File(art.filePath), art.title) },
                    onShare = { StickmanVideoExporter.shareVideo(context, File(art.filePath)) },
                    onUploadDrive = { viewModel.uploadArtifactToDrive(art) },
                )
            }
        }
    }

    // Scene Editor Dialog
    editingScene?.let { scene ->
        EditSceneDialog(
            scene = scene,
            onDismiss = { editingScene = null },
            onSave = { updated ->
                project = project?.let { p ->
                    p.copy(scenes = p.scenes.map { if (it.id == updated.id) updated else it })
                }
                editingScene = null
            },
        )
    }

    // In-App MP4 Video Player Dialog
    playerFile?.let { file ->
        VideoPlayerDialog(
            file = file,
            onDismiss = { playerFile = null },
            onSaveGallery = { triggerSaveToGallery(file, file.nameWithoutExtension) },
            onOpenExternal = { StickmanVideoExporter.openVideoExternally(context, file) },
        )
    }
}

private fun resolveSceneAtTime(scenes: List<StickmanScene>, timeSec: Float): Pair<StickmanScene, Float> {
    if (scenes.isEmpty()) {
        return StickmanScene(
            index = 0,
            durationSec = 5f,
            headline = "Enoc",
            narration = "",
            caption = "",
            pose = StickmanPose.IDLE,
            prop = StickmanProp.LIGHTBULB,
        ) to 0f
    }
    var acc = 0f
    scenes.forEach { scene ->
        val end = acc + scene.durationSec.coerceAtLeast(1f)
        if (timeSec <= end) {
            val local = ((timeSec - acc) / scene.durationSec.coerceAtLeast(1f)).coerceIn(0f, 1f)
            return scene to local
        }
        acc = end
    }
    return scenes.last() to 1f
}

@Composable
private fun SavedVideoRow(
    artifact: GeneratedArtifact,
    driveConfigured: Boolean,
    onWatch: () -> Unit,
    onSaveGallery: () -> Unit,
    onShare: () -> Unit,
    onUploadDrive: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.55.dp, AntiqueSilver.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Movie, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artifact.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${"%.1f".format(Locale.US, artifact.sizeBytes / (1024f * 1024f))} MB · MP4",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onWatch) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = "Ver video", tint = AntiqueGold, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onSaveGallery) {
                Icon(Icons.Outlined.Download, contentDescription = "Guardar en Galería", tint = AntiqueSilver, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Outlined.Share, contentDescription = "Compartir video", tint = AntiqueSilver, modifier = Modifier.size(19.dp))
            }
            if (driveConfigured) {
                IconButton(onClick = onUploadDrive) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = "Subir a Google Drive", tint = AntiqueGold, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

@Composable
private fun EditSceneDialog(
    scene: StickmanScene,
    onDismiss: () -> Unit,
    onSave: (StickmanScene) -> Unit,
) {
    var headline by remember { mutableStateOf(scene.headline) }
    var narration by remember { mutableStateOf(scene.narration) }
    var pose by remember { mutableStateOf(scene.pose) }
    var prop by remember { mutableStateOf(scene.prop) }
    var durationSec by remember { mutableStateOf(scene.durationSec.toInt().coerceIn(3, 12)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar escena ${scene.index + 1}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = headline,
                    onValueChange = { headline = it.take(46) },
                    label = { Text("Titular") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it },
                    label = { Text("Locución / Subtítulo") },
                    minLines = 2,
                    maxLines = 4,
                )
                Text("Pose", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StickmanPose.entries.forEach { p ->
                        FilterChip(selected = p == pose, onClick = { pose = p }, label = { Text(p.labelEs, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Objeto", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StickmanProp.entries.forEach { pr ->
                        FilterChip(selected = pr == prop, onClick = { prop = pr }, label = { Text(pr.labelEs, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Duración: ${durationSec}s", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 5, 6, 8, 10).forEach { d ->
                        FilterChip(selected = d == durationSec, onClick = { durationSec = d }, label = { Text("${d}s", style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        scene.copy(
                            headline = headline.trim().ifBlank { scene.headline },
                            narration = narration.trim().ifBlank { scene.narration },
                            caption = narration.trim().take(78),
                            pose = pose,
                            prop = prop,
                            durationSec = durationSec.toFloat(),
                        )
                    )
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun VideoPlayerDialog(
    file: File,
    onDismiss: () -> Unit,
    onSaveGallery: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, AntiqueGold.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = AntiqueGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cerrar reproductor")
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.fromFile(file))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onSaveGallery, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar en Galería")
                    }
                    OutlinedButton(onClick = onOpenExternal, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reproducir fuera")
                    }
                }
            }
        }
    }
}
