package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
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
import com.example.core.DocumentExtractor
import com.example.core.GeneratedArtifact
import com.example.core.NetworkMonitor
import com.example.ui.components.MetallicBadge
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.AntiqueSilver
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.EnocMotionTokens
import com.example.video.EnocVoiceCatalog
import com.example.video.ExplainerHtmlExporter
import com.example.video.MotionPersonality
import com.example.video.StickmanPose
import com.example.video.StickmanProject
import com.example.video.StickmanProp
import com.example.video.StickmanRenderer
import com.example.video.StickmanScene
import com.example.video.StickmanStyle
import com.example.video.StickmanVideoExporter
import com.example.video.StudioPipelineExporter
import com.example.video.StudioReferenceAttachment
import com.example.video.VideoAspectRatio
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

private enum class StudioSubMode(val labelEs: String) {
    VIDEO("Video"),
    VOICES("Voces"),
    MUSIC("Música"),
}

private val VIDEO_DURATION_OPTIONS = listOf(
    20 to "20s",
    60 to "1m",
    180 to "3m",
    300 to "5m",
    420 to "7m",
)

private data class VideoPromptTemplate(
    val id: String,
    val labelEs: String,
    val recommendedStyle: StickmanStyle,
    val includeStickman: Boolean,
    val promptText: String,
)

private val VIDEO_PROMPT_TEMPLATES = listOf(
    VideoPromptTemplate(
        id = "vox_explainer",
        labelEs = "Explicación Vox",
        recommendedStyle = StickmanStyle.EXPLAINER_VOX,
        includeStickman = false,
        promptText = "Explica en estilo documental periodístico cómo funcionan los microhábitos diarios: abre con una pregunta sorprendente, muestra 3 datos comparativos claros, contrasta el error más común y cierra con una regla práctica aplicable hoy.",
    ),
    VideoPromptTemplate(
        id = "kurz_science",
        labelEs = "Ciencia Vector",
        recommendedStyle = StickmanStyle.EXPLAINER_KURZGESAGT,
        includeStickman = false,
        promptText = "Explica qué ocurre dentro del cerebro cuando aprendemos una habilidad nueva: metáfora visual clara, 3 etapas de conexión neuronal, impacto del descanso y cierre optimista.",
    ),
    VideoPromptTemplate(
        id = "math_visual",
        labelEs = "Matemática Visual",
        recommendedStyle = StickmanStyle.EXPLAINER_3B1B,
        includeStickman = false,
        promptText = "Visualiza el interés compuesto paso a paso en estilo matemático limpio: punto de partida, crecimiento en línea recta vs exponencial, efecto del tiempo y conclusión accionable.",
    ),
    VideoPromptTemplate(
        id = "keynote_launch",
        labelEs = "Keynote Producto",
        recommendedStyle = StickmanStyle.EXPLAINER_KEYNOTE,
        includeStickman = false,
        promptText = "Presenta una idea o producto nuevo en estilo keynote minimalista: problema real en 1 frase, solución en 3 beneficios concretos, caso de uso rápido y llamado final claro.",
    ),
    VideoPromptTemplate(
        id = "iso_systems",
        labelEs = "Sistemas ISO",
        recommendedStyle = StickmanStyle.EXPLAINER_FERN,
        includeStickman = false,
        promptText = "Recorre cómo fluye una consulta desde tu teléfono hasta una respuesta de IA local vs en la nube: diagrama paso a paso, privacidad, latencia y ventajas de un enfoque híbrido.",
    ),
    VideoPromptTemplate(
        id = "stickman_story",
        labelEs = "Historia Stickman",
        recommendedStyle = StickmanStyle.B9_WHITEBOARD,
        includeStickman = true,
        promptText = "Cuenta una historia breve y cercana sobre alguien que siempre posponía sus proyectos: el obstáculo inicial, el descubrimiento de dividir tareas en pasos de 10 minutos, el giro y la lección final.",
    ),
    VideoPromptTemplate(
        id = "lemmino_dossier",
        labelEs = "Dossier Noir",
        recommendedStyle = StickmanStyle.EXPLAINER_LEMMINO,
        includeStickman = false,
        promptText = "Investiga un misterio histórico o tecnológico en estilo documental oscuro: plantea la pregunta central, recorre 3 pistas clave en orden cronológico, descarta la teoría más débil y cierra con una reflexión sobria.",
    ),
    VideoPromptTemplate(
        id = "branch_blueprint",
        labelEs = "Plano Técnico",
        recommendedStyle = StickmanStyle.EXPLAINER_BRANCH,
        includeStickman = false,
        promptText = "Explica paso a paso cómo funciona por dentro un motor o microprocesador en estilo blueprint técnico: vista general, las 3 capas principales, cómo fluye la energía o los datos y el cuello de botella clave.",
    ),
    VideoPromptTemplate(
        id = "harris_map",
        labelEs = "Mapa Editorial",
        recommendedStyle = StickmanStyle.EXPLAINER_HARRIS,
        includeStickman = false,
        promptText = "Relata cómo la geografía moldeó una ruta comercial clave: punto de origen, el obstáculo geográfico, el giro que cambió el mapa y por qué sigue importando hoy.",
    ),
    VideoPromptTemplate(
        id = "fireship_cli",
        labelEs = "Terminal 100s",
        recommendedStyle = StickmanStyle.EXPLAINER_FIRESHIP,
        includeStickman = false,
        promptText = "Resume una tecnología o framework moderno en menos de 60 segundos con ritmo ágil: qué problema resuelve, cómo se usa en 3 pasos directos, su ventaja principal y cuándo evitarlo.",
    ),
)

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
    val savedAudios = remember(artifacts) {
        artifacts.filter { it.kind == ArtifactKind.AUDIO && File(it.filePath).exists() && !it.fileName.contains("_musica_") }
    }
    val savedMusic = remember(artifacts) {
        artifacts.filter { it.kind == ArtifactKind.AUDIO && File(it.filePath).exists() && it.fileName.contains("_musica_") }
    }

    var subMode by remember { mutableStateOf(StudioSubMode.VIDEO) }
    var selectedVoiceId by remember { mutableStateOf("Charon") }
    var selectedMusicPath by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean 3-mode switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioSubMode.entries.forEach { mode ->
                val icon = when (mode) {
                    StudioSubMode.VIDEO -> Icons.Outlined.Movie
                    StudioSubMode.VOICES -> Icons.Outlined.RecordVoiceOver
                    StudioSubMode.MUSIC -> Icons.Outlined.MusicNote
                }
                FilterChip(
                    selected = subMode == mode,
                    onClick = { subMode = mode },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(mode.labelEs, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                        selectedLabelColor = AntiqueGold,
                        selectedLeadingIconColor = AntiqueGold,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_mode_${mode.name.lowercase(Locale.ROOT)}"),
                )
            }
        }

        AnimatedContent(
            targetState = subMode,
            transitionSpec = {
                EnocMotionTokens.tabTransition(targetState.ordinal, initialState.ordinal)
            },
            label = "studio_submode_anim",
            modifier = Modifier.weight(1f),
        ) { activeMode ->
            when (activeMode) {
                StudioSubMode.VIDEO -> VideoStudioContent(
                    viewModel = viewModel,
                    artifacts = artifacts,
                    savedVideos = savedVideos,
                    savedMusic = savedMusic,
                    driveConfigured = localPrefs.driveBridgeConfig.isConfigured,
                    selectedVoiceId = selectedVoiceId,
                    onSelectVoiceId = { selectedVoiceId = it },
                    selectedMusicPath = selectedMusicPath,
                    onSelectMusicPath = { selectedMusicPath = it },
                )
                StudioSubMode.VOICES -> StudioVoiceSubTab(
                    viewModel = viewModel,
                    savedAudios = savedAudios,
                    driveConfigured = localPrefs.driveBridgeConfig.isConfigured,
                    selectedVoiceId = selectedVoiceId,
                    onSelectVoiceId = { selectedVoiceId = it },
                )
                StudioSubMode.MUSIC -> StudioMusicSubTab(
                    viewModel = viewModel,
                    savedMusic = savedMusic,
                    driveConfigured = localPrefs.driveBridgeConfig.isConfigured,
                    onUseTrackInVideo = { path ->
                        selectedMusicPath = path
                        subMode = StudioSubMode.VIDEO
                        viewModel.showMessage("Música de fondo seleccionada para tu video")
                    },
                )
            }
        }
    }
}

@Composable
private fun VideoStudioContent(
    viewModel: EnocViewModel,
    artifacts: List<GeneratedArtifact>,
    savedVideos: List<GeneratedArtifact>,
    savedMusic: List<GeneratedArtifact>,
    driveConfigured: Boolean,
    selectedVoiceId: String,
    onSelectVoiceId: (String) -> Unit,
    selectedMusicPath: String,
    onSelectMusicPath: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawScript by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(StickmanStyle.B9_WHITEBOARD) }
    var selectedRatio by remember { mutableStateOf(VideoAspectRatio.PORTRAIT_9_16) }
    var targetDurationSec by remember { mutableStateOf(60) }
    var includeVoiceover by remember { mutableStateOf(true) }
    var includeSfx by remember { mutableStateOf(true) }
    var useAiBackgrounds by remember { mutableStateOf(false) }
    var includeStickman by remember { mutableStateOf(true) }
    var selectedMotion by remember { mutableStateOf(MotionPersonality.PREMIUM) }
    var references by remember { mutableStateOf<List<StudioReferenceAttachment>>(emptyList()) }

    var project by remember { mutableStateOf<StickmanProject?>(null) }
    var isPlanning by remember { mutableStateOf(false) }
    var isRendering by remember { mutableStateOf(false) }
    var isPreviewingVoice by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    var isPreviewPlaying by remember { mutableStateOf(true) }
    var previewTimeSec by remember { mutableFloatStateOf(0f) }
    var editingScene by remember { mutableStateOf<StickmanScene?>(null) }
    var playerFile by remember { mutableStateOf<File?>(null) }
    var latestHtmlFile by remember { mutableStateOf<File?>(null) }
    var deleteCandidate by remember { mutableStateOf<GeneratedArtifact?>(null) }
    var pendingSafSource by remember { mutableStateOf<File?>(null) }

    // Zero-permission Photo Picker for reference images
    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val savedRef = copyUriToStudioReference(context, uri, forceImage = true)
            if (savedRef != null) {
                references = references + savedRef
                viewModel.showMessage("Imagen agregada: ${savedRef.fileName}")
            } else {
                viewModel.showMessage("No se pudo leer la imagen seleccionada")
            }
        }
    }

    // SAF Document Picker for PDF/TXT/MD/DOCX reference docs
    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val savedRef = copyUriToStudioReference(context, uri, forceImage = false)
            if (savedRef != null) {
                references = references + savedRef
                viewModel.showMessage("Documento adjuntado: ${savedRef.fileName}")
            } else {
                viewModel.showMessage("No se pudo extraer texto del documento")
            }
        }
    }

    val safSaveVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri: Uri? ->
        val src = pendingSafSource
        pendingSafSource = null
        if (uri != null && src != null && src.exists()) {
            scope.launch {
                StickmanVideoExporter.copyFileToUri(context, src, uri)
                    .onSuccess { viewModel.showMessage("Video MP4 guardado en tu teléfono") }
                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "No se pudo guardar el video") }
            }
        }
    }

    // Smooth live Canvas preview loop (~24 fps)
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
            StickmanVideoExporter.saveVideoToGallery(context, mp4File, title)
                .onSuccess { uriStr ->
                    if (uriStr != null) {
                        project = project?.copy(savedGalleryUri = uriStr)
                        viewModel.showMessage("Video guardado en Galería → Movies/Enoc")
                    } else {
                        pendingSafSource = mp4File
                        safSaveVideoLauncher.launch(mp4File.name)
                    }
                }
                .onFailure { viewModel.showMessage(it.localizedMessage ?: "Error al guardar en Galería") }
        }
    }

    fun triggerRender(previewOnly20s: Boolean) {
        val current = project ?: return
        if (isRendering) return
        scope.launch {
            isRendering = true
            errorText = null
            progress = 0.02f

            // If hybrid AI backgrounds enabled & online, generate missing scene backgrounds first
            var workingProject = current.copy(
                selectedVoiceId = selectedVoiceId,
                useAiBackgrounds = useAiBackgrounds,
                backgroundMusicPath = selectedMusicPath,
                includeVoiceover = includeVoiceover,
                includeSfx = includeSfx,
                includeStickman = includeStickman,
                motionPersonality = selectedMotion,
            )
            val isOnline = NetworkMonitor.currentStatus(context).isOnline
            if (useAiBackgrounds && isOnline) {
                val maxBgCount = if (previewOnly20s) 3 else minOf(workingProject.scenes.size, 8)
                val updatedScenes = workingProject.scenes.toMutableList()
                for (i in 0 until maxBgCount) {
                    if (updatedScenes[i].backgroundImagePath.isBlank()) {
                        statusText = "Generando fondo IA Nano Banana (${i + 1}/$maxBgCount)…"
                        progress = 0.02f + (i.toFloat() / maxBgCount) * 0.14f
                        val bgPath = viewModel.generateSceneBackground(workingProject.style, updatedScenes[i], workingProject.title)
                        if (bgPath != null) {
                            updatedScenes[i] = updatedScenes[i].copy(backgroundImagePath = bgPath)
                        }
                    }
                }
                workingProject = workingProject.copy(scenes = updatedScenes)
                project = workingProject
            }

            statusText = if (previewOnly20s) "Renderizando vista previa 20 s…" else "Renderizando video MP4…"
            val res = StickmanVideoExporter.exportToMp4(
                context = context,
                project = workingProject,
                previewOnly20s = previewOnly20s,
                onProgress = { p, msg ->
                    progress = p
                    statusText = msg
                },
            )
            res.onSuccess { mp4File ->
                val artifact = ArtifactGenerator.registerExistingFile(
                    context = context,
                    title = if (previewOnly20s) "${workingProject.title} (Preview 20s)" else workingProject.title,
                    file = mp4File,
                    mimeType = "video/mp4",
                    kind = ArtifactKind.VIDEO,
                )
                viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = !previewOnly20s)
                project = if (previewOnly20s) {
                    workingProject.copy(renderedPreviewPath = mp4File.absolutePath)
                } else {
                    workingProject.copy(renderedMp4Path = mp4File.absolutePath, isPreviewApproved = true)
                }
                viewModel.showMessage(if (previewOnly20s) "Vista previa lista" else "¡Video MP4 completo listo!")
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
            statusText = "Empaquetando storyboard.json, SRT y prompts…"
            progress = 0.5f
            StickmanVideoExporter.exportHybridBundleZip(context, current)
                .onSuccess { zipFile ->
                    val artifact = ArtifactGenerator.registerExistingFile(
                        context = context,
                        title = "${current.title} (Paquete Híbrido)",
                        file = zipFile,
                        mimeType = "application/zip",
                        kind = ArtifactKind.ZIP,
                    )
                    viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = true)
                    project = current.copy(exportedZipPath = zipFile.absolutePath)
                    viewModel.showMessage("Paquete Híbrido ZIP creado (incluye HTML5)")
                }
                .onFailure { errorText = it.localizedMessage ?: "Error creando ZIP" }
            isRendering = false
        }
    }

    fun triggerExportHtml() {
        val current = project ?: return
        if (isRendering) return
        scope.launch {
            isRendering = true
            errorText = null
            statusText = "Generando reproductor HTML5/Canvas offline…"
            progress = 0.6f
            ExplainerHtmlExporter.exportToHtmlFile(context, current)
                .onSuccess { htmlFile ->
                    latestHtmlFile = htmlFile
                    val artifact = ArtifactGenerator.registerExistingFile(
                        context = context,
                        title = "${current.title} (HTML5 Interactivo)",
                        file = htmlFile,
                        mimeType = "text/html",
                        kind = ArtifactKind.DOCUMENT,
                    )
                    viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = false)
                    viewModel.showMessage("Explainer HTML5 listo para PC o navegador")
                }
                .onFailure { errorText = it.localizedMessage ?: "Error generando HTML5" }
            isRendering = false
        }
    }

    fun triggerExportOtio() {
        val current = project ?: return
        if (isRendering) return
        scope.launch {
            isRendering = true
            errorText = null
            statusText = "Exportando línea de tiempo OpenTimelineIO (.otio)…"
            progress = 0.7f
            StudioPipelineExporter.exportOtioFile(context, current)
                .onSuccess { otioFile ->
                    val artifact = ArtifactGenerator.registerExistingFile(
                        context = context,
                        title = "${current.title} (Timeline OTIO)",
                        file = otioFile,
                        mimeType = "application/json",
                        kind = ArtifactKind.DOCUMENT,
                    )
                    viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = false)
                    viewModel.showMessage("Archivo .otio listo para Kdenlive / Resolve")
                    StudioPipelineExporter.shareFile(context, otioFile, "application/json", "Compartir OpenTimelineIO (.otio)")
                }
                .onFailure { errorText = it.localizedMessage ?: "Error exportando .otio" }
            isRendering = false
        }
    }

    fun triggerExportProvenance() {
        val current = project ?: return
        if (isRendering) return
        scope.launch {
            isRendering = true
            errorText = null
            statusText = "Generando ficha de procedencia y licencias…"
            progress = 0.7f
            StudioPipelineExporter.exportProvenanceFile(context, current)
                .onSuccess { mdFile ->
                    val artifact = ArtifactGenerator.registerExistingFile(
                        context = context,
                        title = "${current.title} (Procedencia y Licencias)",
                        file = mdFile,
                        mimeType = "text/markdown",
                        kind = ArtifactKind.DOCUMENT,
                    )
                    viewModel.registerExternalArtifact(artifact, syncToDriveIfEnabled = false)
                    viewModel.showMessage("Registro de licencias y checklist listo")
                    StudioPipelineExporter.shareFile(context, mdFile, "text/markdown", "Compartir procedencia y licencias")
                }
                .onFailure { errorText = it.localizedMessage ?: "Error exportando licencias" }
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Movie, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(22.dp))
                            Text(
                                text = "Estudio Video Híbrido",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                            )
                        }
                        MetallicBadge(text = "Hasta 7m", accentGold = true)
                    }
                    Text(
                        text = "Estilos Stickman, NotebookLM y Explainer (código puro + fondos IA opcionales), personaje Stickman opcional, referencias locales, 14 voces M/F y música de fondo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Step 1: Script, References, Styles, Durations, Voices & Music
        item(key = "studio_composer") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.65.dp, AntiqueSilver.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1. Idea, guion y referencias",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = rawScript,
                        onValueChange = { rawScript = it },
                        placeholder = { Text("Describe tu video o pega un guion. También puedes adjuntar imágenes o documentos…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stickman_script_input"),
                    )

                    Text(
                        text = "Plantillas de prompts (offline · listas para editar)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AntiqueSilver,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VIDEO_PROMPT_TEMPLATES.forEach { tpl ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    rawScript = tpl.promptText
                                    selectedStyle = tpl.recommendedStyle
                                    includeStickman = tpl.includeStickman
                                    project = project?.copy(
                                        style = tpl.recommendedStyle,
                                        includeStickman = tpl.includeStickman,
                                    )
                                    viewModel.showMessage("Plantilla \"${tpl.labelEs}\" cargada (${tpl.recommendedStyle.labelEs})")
                                },
                                label = { Text(tpl.labelEs, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("video_template_${tpl.id}"),
                            )
                        }
                    }

                    // Reference Upload Row (Zero-permission Photo Picker + SAF Document Picker)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_add_image_btn"),
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ Imagen", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                pickDocumentLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "text/plain",
                                        "text/markdown",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_add_doc_btn"),
                        ) {
                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ Documento", maxLines = 1)
                        }
                    }

                    if (references.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            references.forEach { ref ->
                                FilterChip(
                                    selected = true,
                                    onClick = { references = references.filterNot { it.id == ref.id } },
                                    leadingIcon = {
                                        Icon(
                                            if (ref.isImage) Icons.Outlined.Image else Icons.Outlined.Description,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(Icons.Outlined.Close, contentDescription = "Quitar referencia", modifier = Modifier.size(14.dp))
                                    },
                                    label = {
                                        Text(ref.fileName.take(18), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    },
                                )
                            }
                        }
                    }

                    // Styles: Stickman B-modes + 7 NotebookLM styles + 5 Explainer styles
                    Text(
                        text = "Estilos Stickman (código puro)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AntiqueSilver,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StickmanStyle.entries.filter { !it.isNotebookStyle && !it.isExplainerStyle }.forEach { st ->
                            StyleChip(st, selectedStyle == st) {
                                selectedStyle = st
                                project = project?.copy(style = st)
                            }
                        }
                    }

                    Text(
                        text = "Estilos NotebookLM (Híbrido: código + IA opcional)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AntiqueGold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StickmanStyle.entries.filter { it.isNotebookStyle }.forEach { st ->
                            StyleChip(st, selectedStyle == st) {
                                selectedStyle = st
                                project = project?.copy(style = st)
                            }
                        }
                    }

                    Text(
                        text = "Estilos Explainer (ideal sin Stickman)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AntiqueGold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StickmanStyle.entries.filter { it.isExplainerStyle }.forEach { st ->
                            StyleChip(st, selectedStyle == st) {
                                selectedStyle = st
                                project = project?.copy(style = st)
                            }
                        }
                    }

                    // Stickman Character ON/OFF Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Incluir personaje Stickman", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Desactívalo para videos solo con gráficos, texto y fondos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = includeStickman,
                            onCheckedChange = {
                                includeStickman = it
                                project = project?.copy(includeStickman = it)
                            },
                            modifier = Modifier.testTag("studio_include_stickman_switch"),
                        )
                    }

                    // Aspect Ratio + Extended Duration up to 7 min
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                        VIDEO_DURATION_OPTIONS.forEach { (sec, label) ->
                            FilterChip(
                                selected = targetDurationSec == sec,
                                onClick = { targetDurationSec = sec },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    // Motion Design Personality Selector
                    Text(
                        text = "Personalidad de movimiento (Motion Design)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AntiqueGold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MotionPersonality.entries.forEach { mp ->
                            FilterChip(
                                selected = selectedMotion == mp,
                                onClick = {
                                    selectedMotion = mp
                                    project = project?.copy(motionPersonality = mp)
                                },
                                label = { Text(mp.labelEs, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                                    selectedLabelColor = AntiqueGold,
                                ),
                                modifier = Modifier.testTag("motion_chip_${mp.name.lowercase(Locale.ROOT)}"),
                            )
                        }
                    }
                    Text(
                        text = "${selectedMotion.emotionalIntentEs} · Stagger ${selectedMotion.staggerMs} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Hybrid Nano Banana Backgrounds Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fondos IA con Nano Banana (Online)", style = MaterialTheme.typography.bodySmall)
                            Text("Genera fondos por escena y los mezcla con animación", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = useAiBackgrounds,
                            onCheckedChange = {
                                useAiBackgrounds = it
                                project = project?.copy(useAiBackgrounds = it)
                            },
                        )
                    }

                    // Voice Pack Selector Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Voz narrativa (14 voces M/F)", style = MaterialTheme.typography.bodySmall)
                            Text("Gemini 3.1 TTS online + respaldo local offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = includeVoiceover,
                            onCheckedChange = {
                                includeVoiceover = it
                                project = project?.copy(includeVoiceover = it)
                            },
                        )
                    }
                    if (includeVoiceover) {
                        VoicePackSelectorStrip(
                            selectedVoiceId = selectedVoiceId,
                            isPreviewing = isPreviewingVoice,
                            onSelectVoice = { voice ->
                                onSelectVoiceId(voice.id)
                                project = project?.copy(selectedVoiceId = voice.id)
                            },
                            onPreviewVoice = { voice ->
                                scope.launch {
                                    isPreviewingVoice = true
                                    EnocVoiceCatalog.previewVoice(context, voice)
                                        .onSuccess { eng -> viewModel.showMessage("Muestra: $eng") }
                                        .onFailure { viewModel.showMessage(it.localizedMessage ?: "Error de audio") }
                                    isPreviewingVoice = false
                                }
                            },
                        )
                    }

                    // Background Music Picker
                    if (savedMusic.isNotEmpty()) {
                        Text("Música de fondo (auto-ducking bajo la voz)", style = MaterialTheme.typography.labelSmall, color = AntiqueSilver)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = selectedMusicPath.isBlank(),
                                onClick = {
                                    onSelectMusicPath("")
                                    project = project?.copy(backgroundMusicPath = "")
                                },
                                label = { Text("Sin música", style = MaterialTheme.typography.labelSmall) },
                            )
                            savedMusic.forEach { track ->
                                FilterChip(
                                    selected = selectedMusicPath == track.filePath,
                                    onClick = {
                                        onSelectMusicPath(track.filePath)
                                        project = project?.copy(backgroundMusicPath = track.filePath)
                                    },
                                    label = { Text(track.title.take(20), style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }

                    // SFX Switch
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
                            if (rawScript.isBlank() && references.isEmpty()) {
                                viewModel.showMessage("Escribe una idea o adjunta una referencia")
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
                                    selectedVoiceId = selectedVoiceId,
                                    useAiBackgrounds = useAiBackgrounds,
                                    backgroundMusicPath = selectedMusicPath,
                                    motionPersonality = selectedMotion,
                                    references = references,
                                    includeStickman = includeStickman,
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
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isRendering) {
                            Text(statusText, style = MaterialTheme.typography.bodySmall, color = AntiqueGold)
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        }
                        errorText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        // Step 2: Live Preview Gate + Export Controls
        project?.let { proj ->
            item(key = "studio_preview") {
                val (activeScene, localProg) = remember(proj, previewTimeSec) {
                    resolveSceneAtTime(proj.scenes, previewTimeSec)
                }
                val previewBitmap: Bitmap? = remember(activeScene.backgroundImagePath) {
                    StickmanVideoExporter.decodeSampledBitmap(activeScene.backgroundImagePath, 480, 480)
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    text = "${proj.scenes.size} escenas · ${"%.0f".format(Locale.US, proj.totalDurationSec)} s · ${proj.style.code} ${proj.style.labelEs} · ${proj.motionPersonality.labelEs}",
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
                                        bgBitmap = previewBitmap,
                                        motionPersonality = proj.motionPersonality,
                                        includeStickman = proj.includeStickman,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            proj.scenes.forEachIndexed { idx, s ->
                                FilterChip(
                                    selected = s.index == activeScene.index,
                                    onClick = {
                                        previewTimeSec = proj.scenes.take(idx).sumOf { it.durationSec.toDouble() }.toFloat()
                                    },
                                    label = { Text("E${idx + 1}", style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { triggerRender(previewOnly20s = true) },
                                enabled = !isRendering,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stickman_render_preview_btn"),
                            ) { Text("Preview 20s", maxLines = 1) }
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
                                Text("Exportar MP4", maxLines = 1)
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
                            Text("Exportar Paquete Híbrido ZIP")
                        }

                        OutlinedButton(
                            onClick = { viewModel.exportStoryboardToPptx(proj) },
                            enabled = !isRendering && proj.scenes.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stickman_export_pptx_btn"),
                        ) {
                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar Presentación PPTX")
                        }

                        OutlinedButton(
                            onClick = { triggerExportHtml() },
                            enabled = !isRendering && proj.scenes.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stickman_export_html_btn"),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar HTML5/Canvas (PC / Web)")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { triggerExportOtio() },
                                enabled = !isRendering && proj.scenes.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stickman_export_otio_btn"),
                            ) {
                                Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("OTIO (.otio)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { triggerExportProvenance() },
                                enabled = !isRendering && proj.scenes.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stickman_export_provenance_btn"),
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Licencias", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        latestHtmlFile?.takeIf { it.exists() }?.let { htmlFile ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { ExplainerHtmlExporter.openHtmlExternally(context, htmlFile) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("stickman_open_html_btn"),
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Abrir HTML5", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { ExplainerHtmlExporter.shareHtml(context, htmlFile) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("stickman_share_html_btn"),
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Compartir", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Step 3: Ready Actions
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
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "3. Video listo (${"%.1f".format(Locale.US, mp4.length() / (1024f * 1024f))} MB)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = EmeraldVerified,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(onClick = { playerFile = mp4 }) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ver aquí")
                                }
                                OutlinedButton(onClick = { triggerSaveToGallery(mp4, proj.title) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Galería")
                                }
                                OutlinedButton(onClick = { StickmanVideoExporter.openVideoExternally(context, mp4) }) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Abrir")
                                }
                                OutlinedButton(onClick = { StickmanVideoExporter.shareVideo(context, mp4) }) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Compartir")
                                }
                                if (driveConfigured) {
                                    OutlinedButton(
                                        onClick = {
                                            artifacts.firstOrNull { it.filePath == mp4.absolutePath }?.let {
                                                viewModel.uploadArtifactToDrive(it)
                                            }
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

            // Scene Cards
            item(key = "scenes_header") {
                Text(
                    text = "Escenas (${proj.scenes.size}) · toca el lápiz para editar o asignar fondo",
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
                            val bgTag = if (scene.backgroundImagePath.isNotBlank()) " · Fondo adjunto" else ""
                            Text(
                                text = "Pose: ${scene.pose.labelEs} · Objeto: ${scene.prop.labelEs}$bgTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (scene.reviewNote.isNotBlank()) {
                                MetallicBadge(text = "Nota: ${scene.reviewNote.take(36)}", accentGold = true)
                            }
                        }
                        IconButton(onClick = { editingScene = scene }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Editar escena ${scene.index + 1}", tint = AntiqueSilver, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Saved Videos Library with Delete Button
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
                    driveConfigured = driveConfigured,
                    onWatch = { playerFile = File(art.filePath) },
                    onSaveGallery = { triggerSaveToGallery(File(art.filePath), art.title) },
                    onShare = { StickmanVideoExporter.shareVideo(context, File(art.filePath)) },
                    onUploadDrive = { viewModel.uploadArtifactToDrive(art) },
                    onDelete = { deleteCandidate = art },
                )
            }
        }
    }

    editingScene?.let { scene ->
        val curProject = project
        EditSceneDialog(
            scene = scene,
            uploadedImages = references.filter { it.isImage },
            onDismiss = { editingScene = null },
            onGenerateAiBg = if (curProject != null) {
                { targetScene ->
                    viewModel.generateSceneBackground(curProject.style, targetScene, curProject.title)
                }
            } else null,
            onRegenerateScene = if (curProject != null) {
                { targetScene, note ->
                    val online = NetworkMonitor.currentStatus(context).isOnline
                    viewModel.regenerateStickmanScene(curProject, targetScene, note, online)
                }
            } else null,
            onSave = { updated ->
                project = project?.let { p ->
                    p.copy(scenes = p.scenes.map { if (it.id == updated.id) updated else it })
                }
                editingScene = null
            },
        )
    }

    playerFile?.let { file ->
        VideoPlayerDialog(
            file = file,
            onDismiss = { playerFile = null },
            onSaveGallery = { triggerSaveToGallery(file, file.nameWithoutExtension) },
            onOpenExternal = { StickmanVideoExporter.openVideoExternally(context, file) },
        )
    }

    deleteCandidate?.let { target ->
        ConfirmDeleteArtifactDialog(
            title = target.title,
            kindLabel = "video",
            onDismiss = { deleteCandidate = null },
            onConfirm = {
                if (project?.renderedMp4Path == target.filePath) {
                    project = project?.copy(renderedMp4Path = "")
                }
                if (project?.renderedPreviewPath == target.filePath) {
                    project = project?.copy(renderedPreviewPath = "")
                }
                viewModel.deleteArtifact(target)
                deleteCandidate = null
            },
        )
    }
}

@Composable
private fun StyleChip(
    style: StickmanStyle,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("${style.code} · ${style.labelEs}", style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AntiqueGold.copy(alpha = 0.2f),
            selectedLabelColor = AntiqueGold,
        ),
        modifier = Modifier.testTag("stickman_style_${style.code.lowercase(Locale.ROOT)}"),
    )
}

private suspend fun copyUriToStudioReference(
    context: android.content.Context,
    uri: Uri,
    forceImage: Boolean,
): StudioReferenceAttachment? = withContext(Dispatchers.IO) {
    runCatching {
        val (name, _) = DocumentExtractor.readFileInfo(context, uri)
        val mime = context.contentResolver.getType(uri).orEmpty().ifBlank {
            if (forceImage) "image/jpeg" else "application/octet-stream"
        }
        val isImage = forceImage || mime.startsWith("image/")
        val refDir = File(context.applicationContext.filesDir, "enoc_studio_refs").apply { if (!exists()) mkdirs() }
        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(48)
        val destFile = File(refDir, "${System.currentTimeMillis()}_$safeName")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output -> input.copyTo(output) }
        } ?: return@runCatching null

        val extractedText = if (!isImage) {
            DocumentExtractor.extractChatAttachment(context, uri).getOrNull()?.extractedText.orEmpty().take(4_000)
        } else {
            ""
        }

        StudioReferenceAttachment(
            fileName = name,
            mimeType = mime,
            isImage = isImage,
            localPath = destFile.absolutePath,
            extractedText = extractedText,
        )
    }.getOrNull()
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
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.55.dp, AntiqueSilver.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(Icons.Outlined.Movie, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(4.dp))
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
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("studio_delete_video_${artifact.id}"),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar video", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun EditSceneDialog(
    scene: StickmanScene,
    uploadedImages: List<StudioReferenceAttachment>,
    onDismiss: () -> Unit,
    onGenerateAiBg: (suspend (StickmanScene) -> String?)?,
    onRegenerateScene: (suspend (StickmanScene, String) -> StickmanScene)?,
    onSave: (StickmanScene) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var headline by remember { mutableStateOf(scene.headline) }
    var narration by remember { mutableStateOf(scene.narration) }
    var pose by remember { mutableStateOf(scene.pose) }
    var prop by remember { mutableStateOf(scene.prop) }
    var durationSec by remember { mutableStateOf(scene.durationSec.toInt().coerceIn(3, 35)) }
    var bgPath by remember { mutableStateOf(scene.backgroundImagePath) }
    var reviewNote by remember { mutableStateOf(scene.reviewNote) }
    var isGenBg by remember { mutableStateOf(false) }
    var isRegenerating by remember { mutableStateOf(false) }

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
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StickmanPose.entries.forEach { p ->
                        FilterChip(selected = p == pose, onClick = { pose = p }, label = { Text(p.labelEs, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Objeto", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StickmanProp.entries.forEach { pr ->
                        FilterChip(selected = pr == prop, onClick = { prop = pr }, label = { Text(pr.labelEs, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Duración: ${durationSec}s", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 6, 10, 15, 20, 25).forEach { d ->
                        FilterChip(selected = d == durationSec, onClick = { durationSec = d }, label = { Text("${d}s", style = MaterialTheme.typography.labelSmall) })
                    }
                }
                if (uploadedImages.isNotEmpty() || onGenerateAiBg != null) {
                    Text("Fondo de escena", style = MaterialTheme.typography.labelSmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = bgPath.isBlank(),
                            onClick = { bgPath = "" },
                            label = { Text("Estilo puro", style = MaterialTheme.typography.labelSmall) },
                        )
                        uploadedImages.forEach { img ->
                            FilterChip(
                                selected = bgPath == img.localPath,
                                onClick = { bgPath = img.localPath },
                                label = { Text(img.fileName.take(14), style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    if (onGenerateAiBg != null) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isGenBg = true
                                    val generated = onGenerateAiBg(scene.copy(headline = headline, narration = narration))
                                    if (generated != null) bgPath = generated
                                    isGenBg = false
                                }
                            },
                            enabled = !isGenBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isGenBg) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Generando fondo IA…")
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generar fondo IA (Nano Banana)")
                            }
                        }
                    }
                }
                if (onRegenerateScene != null) {
                    OutlinedTextField(
                        value = reviewNote,
                        onValueChange = { reviewNote = it.take(180) },
                        label = { Text("Nota de revisión (regenerar escena)") },
                        placeholder = { Text("Ej: Hazlo más dinámico, añade un dato concreto…") },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scene_review_note_input"),
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isRegenerating = true
                                val currentDraft = scene.copy(
                                    headline = headline.trim().ifBlank { scene.headline },
                                    narration = narration.trim().ifBlank { scene.narration },
                                    pose = pose,
                                    prop = prop,
                                    durationSec = durationSec.toFloat(),
                                    backgroundImagePath = bgPath,
                                    reviewNote = reviewNote.trim(),
                                )
                                val regenerated = onRegenerateScene(currentDraft, reviewNote.trim())
                                headline = regenerated.headline
                                narration = regenerated.narration
                                pose = regenerated.pose
                                prop = regenerated.prop
                                durationSec = regenerated.durationSec.toInt().coerceIn(3, 35)
                                reviewNote = regenerated.reviewNote
                                isRegenerating = false
                            }
                        },
                        enabled = !isRegenerating && !isGenBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scene_regenerate_btn"),
                    ) {
                        if (isRegenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerando escena…")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerar escena")
                        }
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
                            backgroundImagePath = bgPath,
                            reviewNote = reviewNote.trim(),
                        )
                    )
                }
            ) { Text("Guardar") }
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
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSaveGallery, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Galería")
                    }
                    OutlinedButton(onClick = onOpenExternal, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Abrir fuera")
                    }
                }
            }
        }
    }
}
