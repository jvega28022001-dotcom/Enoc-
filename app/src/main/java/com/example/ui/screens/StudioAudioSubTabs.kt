package com.example.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.core.ArtifactGenerator
import com.example.core.ArtifactKind
import com.example.core.GeneratedArtifact
import com.example.core.NetworkMonitor
import com.example.data.HfAudioSpacesClient
import com.example.data.HfMediaSpacesClient
import com.example.data.HfVoiceSpaceEngine
import com.example.data.SeparatedStemResult
import com.example.ui.components.MetallicBadge
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.AntiqueSilver
import com.example.video.EnocMusicGenerator
import com.example.video.EnocVoiceCatalog
import com.example.video.EnocVoiceProfile
import com.example.video.StickmanVideoExporter
import com.example.video.StudioPipelineExporter
import com.example.video.VoiceGender
import com.example.viewmodel.EnocViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val AUDIO_DURATION_OPTIONS = listOf(
    30 to "30s",
    60 to "1m",
    180 to "3m",
    300 to "5m",
    420 to "7m",
)

@Composable
fun VoicePackSelectorStrip(
    selectedVoiceId: String,
    isPreviewing: Boolean,
    onSelectVoice: (EnocVoiceProfile) -> Unit,
    onPreviewVoice: (EnocVoiceProfile) -> Unit,
) {
    val selected = remember(selectedVoiceId) { EnocVoiceCatalog.findById(selectedVoiceId) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Voz: ${selected.displayName} (${selected.gender.shortBadge} · ${selected.toneLabelEs})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = AntiqueSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { onPreviewVoice(selected) },
                enabled = !isPreviewing,
                modifier = Modifier.testTag("studio_voice_preview_btn"),
            ) {
                if (isPreviewing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.VolumeUp, contentDescription = "Probar voz", modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("Probar", style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EnocVoiceCatalog.voices.forEach { voice ->
                val isSelected = voice.id.equals(selectedVoiceId, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectVoice(voice) },
                    label = {
                        val badge = if (voice.gender == VoiceGender.MALE) "♂" else "♀"
                        Text("$badge ${voice.displayName}", style = MaterialTheme.typography.labelSmall)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                        selectedLabelColor = AntiqueGold,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioVoiceSubTab(
    viewModel: EnocViewModel,
    savedAudios: List<GeneratedArtifact>,
    driveConfigured: Boolean,
    selectedVoiceId: String,
    onSelectVoiceId: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var scriptText by remember { mutableStateOf("") }
    var maxDurationSec by remember { mutableStateOf(60) }
    var isPreviewing by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var voxStylePrompt by remember { mutableStateOf("") }
    var isRunningVoxCpm by remember { mutableStateOf(false) }
    var voxStatusText by remember { mutableStateOf("") }
    var voxProgress by remember { mutableFloatStateOf(0f) }

    var selectedHfEngine by remember { mutableStateOf(HfVoiceSpaceEngine.KOKORO_82M) }
    var isRunningHfVoice by remember { mutableStateOf(false) }
    var hfVoiceStatusText by remember { mutableStateOf("") }
    var hfVoiceProgress by remember { mutableFloatStateOf(0f) }

    var playingPath by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var deleteCandidate by remember { mutableStateOf<GeneratedArtifact?>(null) }
    var pendingSafSource by remember { mutableStateOf<File?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
        }
    }

    val safSaveAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mp4")
    ) { uri: Uri? ->
        val src = pendingSafSource
        pendingSafSource = null
        if (uri != null && src != null && src.exists()) {
            scope.launch {
                StickmanVideoExporter.copyFileToUri(context, src, uri)
                    .onSuccess { viewModel.showMessage("Audio .m4a guardado en tu teléfono") }
                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "No se pudo guardar el audio") }
            }
        }
    }

    fun togglePlayback(file: File) {
        if (playingPath == file.absolutePath) {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            playingPath = null
            return
        }
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = runCatching {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    playingPath = null
                    runCatching { release() }
                    mediaPlayer = null
                }
                prepare()
                start()
            }
        }.getOrNull()
        playingPath = if (mediaPlayer != null) file.absolutePath else null
    }

    fun saveAudioToDevice(file: File, label: String) {
        scope.launch {
            EnocVoiceCatalog.saveAudioToGallery(context, file, label)
                .onSuccess { uriStr ->
                    if (uriStr != null) {
                        viewModel.showMessage("Audio guardado en Música → Music/Enoc")
                    } else {
                        pendingSafSource = file
                        safSaveAudioLauncher.launch(file.name)
                    }
                }
                .onFailure { viewModel.showMessage(it.localizedMessage ?: "Error al guardar audio") }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("studio_voices_tab"),
    ) {
        item(key = "voices_hero") {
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
                            Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(20.dp))
                            Text("Estudio de Voces (14 perfiles)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = AntiqueGold)
                        }
                        MetallicBadge(text = "7M · 7F", accentGold = true)
                    }
                    Text(
                        text = "Graba narraciones .m4a de hasta 7 min con voces masculinas y femeninas de Gemini 3.1 TTS (online, sin clave API) y respaldo local offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "voices_form") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.65.dp, AntiqueSilver.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(50) },
                        label = { Text("Título de la grabación (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = scriptText,
                        onValueChange = { scriptText = it },
                        label = { Text("Texto o guion a narrar") },
                        placeholder = { Text("Escribe lo que quieres escuchar y guardar en formato .m4a…") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_voice_script_input"),
                    )

                    VoicePackSelectorStrip(
                        selectedVoiceId = selectedVoiceId,
                        isPreviewing = isPreviewing,
                        onSelectVoice = { onSelectVoiceId(it.id) },
                        onPreviewVoice = { voice ->
                            scope.launch {
                                isPreviewing = true
                                EnocVoiceCatalog.previewVoice(context, voice)
                                    .onSuccess { eng -> viewModel.showMessage("Muestra: $eng") }
                                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "Error de audio") }
                                isPreviewing = false
                            }
                        },
                    )

                    Text("Duración máxima", style = MaterialTheme.typography.labelSmall, color = AntiqueSilver)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AUDIO_DURATION_OPTIONS.forEach { (sec, label) ->
                            FilterChip(
                                selected = maxDurationSec == sec,
                                onClick = { maxDurationSec = sec },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (scriptText.isBlank()) {
                                viewModel.showMessage("Escribe un texto para narrar")
                                return@Button
                            }
                            scope.launch {
                                isGenerating = true
                                errorText = null
                                progress = 0.05f
                                statusText = "Preparando síntesis de voz…"
                                val voice = EnocVoiceCatalog.findById(selectedVoiceId)
                                val label = title.trim().ifBlank { scriptText.trim().take(36) }
                                val res = EnocVoiceCatalog.exportStandaloneVoiceM4a(
                                    context = context,
                                    title = label,
                                    script = scriptText,
                                    voice = voice,
                                    maxDurationSec = maxDurationSec,
                                    onProgress = { p, msg ->
                                        progress = p
                                        statusText = msg
                                    },
                                )
                                res.onSuccess { (file, engineUsed) ->
                                    val art = ArtifactGenerator.registerExistingFile(
                                        context = context,
                                        title = "$label (${voice.displayName})",
                                        file = file,
                                        mimeType = "audio/mp4",
                                        kind = ArtifactKind.AUDIO,
                                    )
                                    viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                    viewModel.showMessage("Grabación lista · $engineUsed")
                                }.onFailure { err ->
                                    errorText = err.localizedMessage ?: "Error al grabar voz"
                                }
                                isGenerating = false
                            }
                        },
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_voice_generate_btn"),
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Grabando…")
                        } else {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generar grabación (.m4a)")
                        }
                    }

                    if (isGenerating) {
                        Text(statusText, style = MaterialTheme.typography.bodySmall, color = AntiqueGold)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                    errorText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // VoxCPM2 (Apache-2.0 · 48 kHz · 30 idiomas) free Hugging Face Space card
        item(key = "voxcpm2_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "VoxCPM2 · Voz 48 kHz",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MetallicBadge(text = "Apache-2.0 · HF", accentGold = true)
                    }
                    Text(
                        text = "Usa el Space público gratis de OpenBMB/VoxCPM2 (30 idiomas incluido español) con diseño de voz por texto. Si la cola HF está saturada o sin red, Enoc hace respaldo automático a tu voz local.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = voxStylePrompt,
                        onValueChange = { voxStylePrompt = it.take(220) },
                        label = { Text("Estilo de voz (opcional)") },
                        placeholder = { Text("Ej: voz masculina cálida, pausada, tono documental") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_voxcpm2_style_input"),
                    )
                    Button(
                        onClick = {
                            if (scriptText.isBlank()) {
                                viewModel.showMessage("Escribe primero el texto a narrar arriba")
                                return@Button
                            }
                            scope.launch {
                                isRunningVoxCpm = true
                                voxProgress = 0.08f
                                voxStatusText = "Conectando con VoxCPM2…"
                                val label = title.trim().ifBlank { scriptText.trim().take(32) }
                                val online = NetworkMonitor.currentStatus(context).isOnline
                                val voxRes = if (online) {
                                    HfAudioSpacesClient.generateVoxCpm2Speech(
                                        context = context,
                                        text = scriptText,
                                        styleInstruction = voxStylePrompt,
                                        onProgress = { p, msg ->
                                            voxProgress = p
                                            voxStatusText = msg
                                        },
                                    )
                                } else {
                                    Result.failure(IllegalStateException("Sin conexión a internet"))
                                }
                                voxRes.onSuccess { res ->
                                    val mime = if (res.file.extension.equals("mp3", true)) "audio/mpeg" else "audio/wav"
                                    val art = ArtifactGenerator.registerExistingFile(
                                        context = context,
                                        title = "$label (VoxCPM2 48kHz)",
                                        file = res.file,
                                        mimeType = mime,
                                        kind = ArtifactKind.AUDIO,
                                    )
                                    viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                    viewModel.showMessage("Audio VoxCPM2 listo (${res.latencyMs / 1000}s)")
                                }.onFailure { err ->
                                    voxStatusText = "Respaldo local activo (${err.localizedMessage?.take(60)})"
                                    val fallbackVoice = EnocVoiceCatalog.findById(selectedVoiceId)
                                    val fbRes = EnocVoiceCatalog.exportStandaloneVoiceM4a(
                                        context = context,
                                        title = label,
                                        script = scriptText,
                                        voice = fallbackVoice,
                                        maxDurationSec = maxDurationSec,
                                        onProgress = { p, msg ->
                                            voxProgress = p
                                            voxStatusText = "Fallback local: $msg"
                                        },
                                    )
                                    fbRes.onSuccess { (fbFile, eng) ->
                                        val art = ArtifactGenerator.registerExistingFile(
                                            context = context,
                                            title = "$label (${fallbackVoice.displayName})",
                                            file = fbFile,
                                            mimeType = "audio/mp4",
                                            kind = ArtifactKind.AUDIO,
                                        )
                                        viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                        viewModel.showMessage("VoxCPM2 ocupado · generado con $eng")
                                    }.onFailure { fbErr ->
                                        errorText = fbErr.localizedMessage ?: "No se pudo generar audio"
                                    }
                                }
                                isRunningVoxCpm = false
                            }
                        },
                        enabled = !isRunningVoxCpm && !isGenerating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_voxcpm2_generate_btn"),
                    ) {
                        if (isRunningVoxCpm) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Sintetizando en VoxCPM2…")
                        } else {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generar con VoxCPM2 (HF Gratis)")
                        }
                    }
                    if (isRunningVoxCpm || voxStatusText.startsWith("Respaldo local")) {
                        Text(voxStatusText, style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                        if (isRunningVoxCpm) {
                            LinearProgressIndicator(progress = { voxProgress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // Bloque 3: Kokoro-82M / Qwen3-TTS / MOSS-Nano free Hugging Face Spaces selector
        item(key = "hf_voices_suite_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueSilver.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Kokoro · Qwen3 · MOSS-Nano",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MetallicBadge(text = "Apache-2.0 · $0", accentGold = false)
                    }
                    Text(
                        text = "Motores abiertos de voz en Hugging Face Spaces (sin API keys). Si la cola pública está ocupada o sin conexión, Enoc activa el respaldo de voz local.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HfVoiceSpaceEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = selectedHfEngine == engine,
                                onClick = { selectedHfEngine = engine },
                                label = { Text(engine.labelEs, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                                    selectedLabelColor = AntiqueGold,
                                ),
                                modifier = Modifier.testTag("hf_voice_engine_${engine.name.lowercase()}"),
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (scriptText.isBlank()) {
                                viewModel.showMessage("Escribe primero el texto a narrar arriba")
                                return@Button
                            }
                            scope.launch {
                                isRunningHfVoice = true
                                hfVoiceProgress = 0.08f
                                hfVoiceStatusText = "Conectando con ${selectedHfEngine.sourceRepo}…"
                                val label = title.trim().ifBlank { scriptText.trim().take(32) }
                                val online = NetworkMonitor.currentStatus(context).isOnline
                                val res = if (online) {
                                    HfMediaSpacesClient.generateSpeech(
                                        context = context,
                                        engine = selectedHfEngine,
                                        text = scriptText,
                                        styleOrVoiceHint = voxStylePrompt,
                                        onProgress = { p, msg ->
                                            hfVoiceProgress = p
                                            hfVoiceStatusText = msg
                                        },
                                    )
                                } else {
                                    Result.failure(IllegalStateException("Sin conexión a internet"))
                                }
                                res.onSuccess { media ->
                                    val art = ArtifactGenerator.registerExistingFile(
                                        context = context,
                                        title = "$label (${selectedHfEngine.labelEs.substringBefore(" ")})",
                                        file = media.file,
                                        mimeType = media.mimeType,
                                        kind = ArtifactKind.AUDIO,
                                    )
                                    viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                    viewModel.showMessage("${selectedHfEngine.labelEs} listo (${media.latencyMs / 1000}s)")
                                    hfVoiceStatusText = "Generado con ${media.sourceSpace}"
                                }.onFailure { err ->
                                    hfVoiceStatusText = "Respaldo local activo (${err.localizedMessage?.take(60)})"
                                    val fallbackVoice = EnocVoiceCatalog.findById(selectedVoiceId)
                                    EnocVoiceCatalog.exportStandaloneVoiceM4a(
                                        context = context,
                                        title = label,
                                        script = scriptText,
                                        voice = fallbackVoice,
                                        maxDurationSec = maxDurationSec,
                                        onProgress = { p, msg ->
                                            hfVoiceProgress = p
                                            hfVoiceStatusText = "Respaldo local: $msg"
                                        },
                                    ).onSuccess { (fbFile, eng) ->
                                        val art = ArtifactGenerator.registerExistingFile(
                                            context = context,
                                            title = "$label (${fallbackVoice.displayName})",
                                            file = fbFile,
                                            mimeType = "audio/mp4",
                                            kind = ArtifactKind.AUDIO,
                                        )
                                        viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                        viewModel.showMessage("Space ocupado · generado con $eng")
                                    }.onFailure { fbErr ->
                                        errorText = fbErr.localizedMessage ?: "No se pudo generar audio"
                                    }
                                }
                                isRunningHfVoice = false
                            }
                        },
                        enabled = !isRunningHfVoice && !isRunningVoxCpm && !isGenerating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_hf_voice_generate_btn"),
                    ) {
                        if (isRunningHfVoice) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Sintetizando en HF…")
                        } else {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Narrar con ${selectedHfEngine.labelEs.substringBefore(" ")} (Gratis)")
                        }
                    }
                    if (isRunningHfVoice || hfVoiceStatusText.isNotBlank()) {
                        Text(hfVoiceStatusText, style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                        if (isRunningHfVoice) {
                            LinearProgressIndicator(progress = { hfVoiceProgress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        if (savedAudios.isNotEmpty()) {
            item(key = "voices_saved_header") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Audios guardados en Enoc (${savedAudios.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AntiqueGold,
                )
            }
            items(savedAudios, key = { it.id }) { art ->
                AudioArtifactRow(
                    artifact = art,
                    isPlaying = playingPath == art.filePath,
                    driveConfigured = driveConfigured,
                    onPlayToggle = { togglePlayback(File(art.filePath)) },
                    onSaveMusic = { saveAudioToDevice(File(art.filePath), art.title) },
                    onShare = { EnocVoiceCatalog.shareAudio(context, File(art.filePath)) },
                    onUploadDrive = { viewModel.uploadArtifactToDrive(art) },
                    onDelete = { deleteCandidate = art },
                )
            }
        }
    }

    deleteCandidate?.let { target ->
        ConfirmDeleteArtifactDialog(
            title = target.title,
            kindLabel = "audio",
            onDismiss = { deleteCandidate = null },
            onConfirm = {
                if (playingPath == target.filePath) {
                    runCatching { mediaPlayer?.stop() }
                    runCatching { mediaPlayer?.release() }
                    mediaPlayer = null
                    playingPath = null
                }
                viewModel.deleteArtifact(target)
                deleteCandidate = null
            },
        )
    }
}

@Composable
fun StudioMusicSubTab(
    viewModel: EnocViewModel,
    savedMusic: List<GeneratedArtifact>,
    driveConfigured: Boolean,
    onUseTrackInVideo: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var musicPrompt by remember { mutableStateOf("") }
    var durationSec by remember { mutableStateOf(60) }
    var useManualBpm by remember { mutableStateOf(false) }
    var manualBpm by remember { mutableFloatStateOf(96f) }
    var selectedKeyLabel by remember { mutableStateOf("Auto") }
    var instrumentalOnly by remember { mutableStateOf(true) }
    var isGenerating by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    var playingPath by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var deleteCandidate by remember { mutableStateOf<GeneratedArtifact?>(null) }
    var pendingSafSource by remember { mutableStateOf<File?>(null) }
    var stemModelVariant by remember { mutableStateOf("v1-Small") }
    var isSeparatingStems by remember { mutableStateOf(false) }
    var stemProgress by remember { mutableFloatStateOf(0f) }
    var stemStatusText by remember { mutableStateOf("") }
    var stemErrorText by remember { mutableStateOf<String?>(null) }
    var separatedStems by remember { mutableStateOf<List<SeparatedStemResult>>(emptyList()) }

    // Bloque 3: ACE-Step music generator & BiRefNet background removal
    var acePrompt by remember { mutableStateOf("") }
    var aceDurationSec by remember { mutableStateOf(30) }
    var isRunningAceStep by remember { mutableStateOf(false) }
    var aceProgress by remember { mutableFloatStateOf(0f) }
    var aceStatusText by remember { mutableStateOf("") }
    var aceErrorText by remember { mutableStateOf<String?>(null) }

    var isRemovingBg by remember { mutableStateOf(false) }
    var bgProgress by remember { mutableFloatStateOf(0f) }
    var bgStatusText by remember { mutableStateOf("") }
    var bgErrorText by remember { mutableStateOf<String?>(null) }
    var lastCutoutFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
        }
    }

    val safSaveMusicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mp4")
    ) { uri: Uri? ->
        val src = pendingSafSource
        pendingSafSource = null
        if (uri != null && src != null && src.exists()) {
            scope.launch {
                StickmanVideoExporter.copyFileToUri(context, src, uri)
                    .onSuccess { viewModel.showMessage("Pista musical guardada en tu teléfono") }
                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "Error al guardar pista") }
            }
        }
    }

    val pickAudioForStemsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!NetworkMonitor.currentStatus(context).isOnline) {
            stemErrorText = "Sin conexión para usar el Space público de Stem Fission."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isSeparatingStems = true
            stemErrorText = null
            stemProgress = 0.05f
            stemStatusText = "Preparando audio…"
            val res = HfAudioSpacesClient.separateStemsWithStemFission(
                context = context,
                sourceUri = uri,
                modelVariant = stemModelVariant,
                onProgress = { p, msg ->
                    stemProgress = p
                    stemStatusText = msg
                },
            )
            res.onSuccess { stems ->
                separatedStems = stems
                stems.forEach { stem ->
                    val art = ArtifactGenerator.registerExistingFile(
                        context = context,
                        title = "Stem · ${stem.labelEs}",
                        file = stem.file,
                        mimeType = stem.mimeType,
                        kind = ArtifactKind.AUDIO,
                    )
                    viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                }
                viewModel.showMessage("Stem Fission separó ${stems.size} pistas")
            }.onFailure { err ->
                stemErrorText = err.localizedMessage ?: "No se pudo separar pistas"
            }
            isSeparatingStems = false
        }
    }

    val pickImageForCutoutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!NetworkMonitor.currentStatus(context).isOnline) {
            bgErrorText = "Sin conexión para usar el Space público de BiRefNet."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isRemovingBg = true
            bgErrorText = null
            bgProgress = 0.08f
            bgStatusText = "Preparando imagen…"
            HfMediaSpacesClient.removeBackgroundWithBiRefNet(
                context = context,
                imageUri = uri,
                onProgress = { p, msg ->
                    bgProgress = p
                    bgStatusText = msg
                },
            ).onSuccess { media ->
                lastCutoutFile = media.file
                val art = ArtifactGenerator.registerExistingFile(
                    context = context,
                    title = "Recorte PNG (BiRefNet)",
                    file = media.file,
                    mimeType = media.mimeType,
                    kind = ArtifactKind.IMAGE,
                )
                viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                bgStatusText = "PNG transparente listo (${media.latencyMs / 1000}s)"
                viewModel.showMessage("Fondo eliminado con BiRefNet · guardado en Enoc")
            }.onFailure { err ->
                bgErrorText = err.localizedMessage ?: "No se pudo recortar el fondo"
            }
            isRemovingBg = false
        }
    }

    fun togglePlayback(file: File) {
        if (playingPath == file.absolutePath) {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            playingPath = null
            return
        }
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = runCatching {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    playingPath = null
                    runCatching { release() }
                    mediaPlayer = null
                }
                prepare()
                start()
            }
        }.getOrNull()
        playingPath = if (mediaPlayer != null) file.absolutePath else null
    }

    fun saveMusicToDevice(file: File, label: String) {
        scope.launch {
            EnocVoiceCatalog.saveAudioToGallery(context, file, label)
                .onSuccess { uriStr ->
                    if (uriStr != null) {
                        viewModel.showMessage("Pista guardada en Música → Music/Enoc")
                    } else {
                        pendingSafSource = file
                        safSaveMusicLauncher.launch(file.name)
                    }
                }
                .onFailure { viewModel.showMessage(it.localizedMessage ?: "Error al guardar pista") }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("studio_music_tab"),
    ) {
        item(key = "music_hero") {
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
                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(20.dp))
                            Text("Estudio Musical (Síntesis IA)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = AntiqueGold)
                        }
                        MetallicBadge(text = "Hasta 7m", accentGold = true)
                    }
                    Text(
                        text = "La IA traduce tu prompt a BPM, escala, acordes y energía, y el motor Kotlin sintetiza música instrumental real .m4a (sin Lyria en Firebase AI Logic), lista para mezclar como fondo en tus videos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "music_form") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.65.dp, AntiqueSilver.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = musicPrompt,
                        onValueChange = { musicPrompt = it },
                        label = { Text("Describe la música que deseas") },
                        placeholder = { Text("Ej: Lo-fi cálido y relajado para un video sobre hábitos…") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_music_prompt_input"),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EnocMusicGenerator.moodPresets.forEach { (label, prompt) ->
                            FilterChip(
                                selected = false,
                                onClick = { musicPrompt = prompt },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Text("Duración de la pista", style = MaterialTheme.typography.labelSmall, color = AntiqueSilver)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AUDIO_DURATION_OPTIONS.forEach { (sec, label) ->
                            FilterChip(
                                selected = durationSec == sec,
                                onClick = { durationSec = sec },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    // Structured Music Controls (BPM, Key/Scale, Instrumental)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (useManualBpm) "Tempo manual: ${manualBpm.toInt()} BPM" else "Tempo (BPM): Automático",
                            style = MaterialTheme.typography.labelSmall,
                            color = AntiqueSilver,
                        )
                        FilterChip(
                            selected = useManualBpm,
                            onClick = { useManualBpm = !useManualBpm },
                            label = { Text(if (useManualBpm) "Manual" else "Auto", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("music_manual_bpm_chip"),
                        )
                    }
                    if (useManualBpm) {
                        Slider(
                            value = manualBpm,
                            onValueChange = { manualBpm = it },
                            valueRange = 58f..180f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("music_bpm_slider"),
                        )
                    }

                    Text("Tonalidad / Escala", style = MaterialTheme.typography.labelSmall, color = AntiqueSilver)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EnocMusicGenerator.keyPresets.forEach { preset ->
                            FilterChip(
                                selected = selectedKeyLabel == preset.labelEs,
                                onClick = { selectedKeyLabel = preset.labelEs },
                                label = { Text(preset.labelEs, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                                    selectedLabelColor = AntiqueGold,
                                ),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("[Instrumental] sin voz principal", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Mantiene el espacio limpio para narrar encima",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = instrumentalOnly,
                            onCheckedChange = { instrumentalOnly = it },
                            modifier = Modifier.testTag("music_instrumental_switch"),
                        )
                    }

                    Button(
                        onClick = {
                            if (musicPrompt.isBlank()) {
                                viewModel.showMessage("Escribe un estilo o elige un preset")
                                return@Button
                            }
                            scope.launch {
                                isGenerating = true
                                errorText = null
                                progress = 0.04f
                                statusText = "Planificando armonía y BPM…"
                                val online = NetworkMonitor.currentStatus(context).isOnline
                                val plan = viewModel.planMusicFromPrompt(
                                    prompt = musicPrompt,
                                    durationSec = durationSec,
                                    isOnline = online,
                                    forcedBpm = if (useManualBpm) manualBpm.toInt() else null,
                                    forcedKeyLabel = selectedKeyLabel,
                                    instrumentalOnly = instrumentalOnly,
                                )
                                val res = EnocMusicGenerator.generateMusicM4a(
                                    context = context,
                                    plan = plan,
                                    durationSec = durationSec,
                                    onProgress = { p, msg ->
                                        progress = p
                                        statusText = msg
                                    },
                                )
                                res.onSuccess { file ->
                                    val keyPart = if (plan.keyLabel != "Auto") " · ${plan.keyLabel}" else ""
                                    val art = ArtifactGenerator.registerExistingFile(
                                        context = context,
                                        title = "${plan.title} (${plan.bpm} BPM$keyPart)",
                                        file = file,
                                        mimeType = "audio/mp4",
                                        kind = ArtifactKind.AUDIO,
                                    )
                                    viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                    viewModel.showMessage("Pista lista · ${plan.engineLabel}")
                                }.onFailure { err ->
                                    errorText = err.localizedMessage ?: "Error componiendo pista"
                                }
                                isGenerating = false
                            }
                        },
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_music_generate_btn"),
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Componiendo…")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Componer pista (.m4a)")
                        }
                    }

                    if (isGenerating) {
                        Text(statusText, style = MaterialTheme.typography.bodySmall, color = AntiqueGold)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                    errorText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Stem Fission (Meta · MIT) free Hugging Face Space separator
        item(key = "stem_fission_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Separador Stem Fission",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MetallicBadge(text = "Meta · MIT", accentGold = true)
                    }
                    Text(
                        text = "Separa una canción en voz, batería, bajo y otros instrumentos vía Space público gratis de Hugging Face (máx. 20 MB, sin permisos amplios).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("v1-Small" to "Rápido (v1-Small)", "v1-Large" to "Alta calidad (v1-Large)").forEach { (id, label) ->
                            FilterChip(
                                selected = stemModelVariant == id,
                                onClick = { stemModelVariant = id },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGold.copy(alpha = 0.22f),
                                    selectedLabelColor = AntiqueGold,
                                ),
                            )
                        }
                    }
                    Button(
                        onClick = { pickAudioForStemsLauncher.launch(arrayOf("audio/*")) },
                        enabled = !isSeparatingStems,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_stem_fission_pick_btn"),
                    ) {
                        if (isSeparatingStems) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Separando pistas…")
                        } else {
                            Icon(Icons.Outlined.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Elegir audio y separar (HF Gratis)")
                        }
                    }
                    Text(
                        text = "Aviso: los Spaces comunitarios comparten GPU gratuita; pueden tardar o tener límite diario.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    if (isSeparatingStems) {
                        Text(stemStatusText, style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                        LinearProgressIndicator(progress = { stemProgress }, modifier = Modifier.fillMaxWidth())
                    }
                    stemErrorText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (separatedStems.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Pistas separadas listas (${separatedStems.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                            )
                            separatedStems.forEach { stem ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${stem.labelEs} · ${"%.2f".format(Locale.US, stem.sizeBytes / (1024f * 1024f))} MB",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { togglePlayback(stem.file) }) {
                                        Icon(
                                            imageVector = if (playingPath == stem.file.absolutePath) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                            contentDescription = "Reproducir ${stem.labelEs}",
                                            tint = AntiqueGold,
                                        )
                                    }
                                    IconButton(onClick = { EnocVoiceCatalog.shareAudio(context, stem.file) }) {
                                        Icon(Icons.Outlined.Share, contentDescription = "Compartir ${stem.labelEs}", tint = AntiqueSilver)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bloque 3: ACE-Step (open music generation via free HF Space)
        item(key = "ace_step_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueSilver.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "ACE-Step · Música IA",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MetallicBadge(text = "HF Gratis · $0", accentGold = false)
                    }
                    Text(
                        text = "Genera música instrumental o canciones completas desde prompt usando el Space público de ACE-Music/ACE-Step. Usa el sintetizador local de arriba si la cola está saturada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = acePrompt,
                        onValueChange = { acePrompt = it.take(360) },
                        label = { Text("Estilo musical / atmósfera (opcional)") },
                        placeholder = { Text("Ej: ambient documental con cuerdas suaves, 80 bpm") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_ace_step_prompt_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(20 to "20s", 30 to "30s", 60 to "60s").forEach { (sec, label) ->
                            FilterChip(
                                selected = aceDurationSec == sec,
                                onClick = { aceDurationSec = sec },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val promptToUse = acePrompt.trim().ifBlank { musicPrompt.trim() }
                            if (promptToUse.isBlank()) {
                                viewModel.showMessage("Escribe un estilo musical en ACE-Step o arriba")
                                return@Button
                            }
                            if (!NetworkMonitor.currentStatus(context).isOnline) {
                                aceErrorText = "Sin conexión para usar el Space público de ACE-Step."
                                return@Button
                            }
                            scope.launch {
                                isRunningAceStep = true
                                aceErrorText = null
                                aceProgress = 0.08f
                                aceStatusText = "Conectando con ACE-Step…"
                                HfMediaSpacesClient.generateMusicWithAceStep(
                                    context = context,
                                    prompt = promptToUse,
                                    durationSec = aceDurationSec,
                                    onProgress = { p, msg ->
                                        aceProgress = p
                                        aceStatusText = msg
                                    },
                                ).onSuccess { media ->
                                    val art = ArtifactGenerator.registerExistingFile(
                                        context = context,
                                        title = "ACE-Step (${aceDurationSec}s) · ${promptToUse.take(24)}",
                                        file = media.file,
                                        mimeType = media.mimeType,
                                        kind = ArtifactKind.AUDIO,
                                    )
                                    viewModel.registerExternalArtifact(art, syncToDriveIfEnabled = false)
                                    aceStatusText = "Pista lista (${media.latencyMs / 1000}s)"
                                    viewModel.showMessage("Música ACE-Step guardada en Enoc")
                                }.onFailure { err ->
                                    aceErrorText = err.localizedMessage ?: "ACE-Step no disponible ahora"
                                }
                                isRunningAceStep = false
                            }
                        },
                        enabled = !isRunningAceStep && !isGenerating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_ace_step_generate_btn"),
                    ) {
                        if (isRunningAceStep) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Componiendo en ACE-Step…")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generar con ACE-Step (HF Gratis)")
                        }
                    }
                    if (isRunningAceStep || aceStatusText.isNotBlank()) {
                        Text(aceStatusText, style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                        if (isRunningAceStep) {
                            LinearProgressIndicator(progress = { aceProgress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    aceErrorText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Bloque 3: BiRefNet background removal for thumbnails (zero-permission PickVisualMedia)
        item(key = "birefnet_cutout_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, AntiqueSilver.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "BiRefNet · Quitar fondo (PNG)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AntiqueGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MetallicBadge(text = "Miniaturas · $0", accentGold = false)
                    }
                    Text(
                        text = "Recorta personas u objetos de tus portadas y miniaturas usando el selector de fotos del sistema (sin permisos extra) vía Space público BiRefNet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            pickImageForCutoutLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isRemovingBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_birefnet_pick_btn"),
                    ) {
                        if (isRemovingBg) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Recortando fondo…")
                        } else {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Elegir imagen y recortar (HF Gratis)")
                        }
                    }
                    if (isRemovingBg || bgStatusText.isNotBlank()) {
                        Text(bgStatusText, style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                        if (isRemovingBg) {
                            LinearProgressIndicator(progress = { bgProgress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    bgErrorText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    lastCutoutFile?.takeIf { it.exists() }?.let { png ->
                        OutlinedButton(
                            onClick = {
                                StudioPipelineExporter.shareFile(context, png, "image/png", "Compartir PNG recortado")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_birefnet_share_btn"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Compartir último recorte PNG")
                        }
                    }
                }
            }
        }

        if (savedMusic.isNotEmpty()) {
            item(key = "music_saved_header") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pistas musicales guardadas (${savedMusic.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AntiqueGold,
                )
            }
            items(savedMusic, key = { it.id }) { art ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AudioArtifactRow(
                        artifact = art,
                        isPlaying = playingPath == art.filePath,
                        driveConfigured = driveConfigured,
                        onPlayToggle = { togglePlayback(File(art.filePath)) },
                        onSaveMusic = { saveMusicToDevice(File(art.filePath), art.title) },
                        onShare = { EnocVoiceCatalog.shareAudio(context, File(art.filePath)) },
                        onUploadDrive = { viewModel.uploadArtifactToDrive(art) },
                        onDelete = { deleteCandidate = art },
                    )
                    OutlinedButton(
                        onClick = { onUseTrackInVideo(art.filePath) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Usar como música de fondo en Video", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    deleteCandidate?.let { target ->
        ConfirmDeleteArtifactDialog(
            title = target.title,
            kindLabel = "pista musical",
            onDismiss = { deleteCandidate = null },
            onConfirm = {
                if (playingPath == target.filePath) {
                    runCatching { mediaPlayer?.stop() }
                    runCatching { mediaPlayer?.release() }
                    mediaPlayer = null
                    playingPath = null
                }
                viewModel.deleteArtifact(target)
                deleteCandidate = null
            },
        )
    }
}

@Composable
private fun AudioArtifactRow(
    artifact: GeneratedArtifact,
    isPlaying: Boolean,
    driveConfigured: Boolean,
    onPlayToggle: () -> Unit,
    onSaveMusic: () -> Unit,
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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Outlined.Audiotrack, contentDescription = null, tint = AntiqueGold, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artifact.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val extBadge = remember(artifact.filePath) {
                    File(artifact.filePath).extension.uppercase(Locale.ROOT).ifBlank { "AUDIO" }
                }
                Text(
                    text = "${"%.2f".format(Locale.US, artifact.sizeBytes / (1024f * 1024f))} MB · $extBadge",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onPlayToggle) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Detener" else "Reproducir",
                    tint = AntiqueGold,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onSaveMusic) {
                Icon(Icons.Outlined.Download, contentDescription = "Guardar en Música", tint = AntiqueSilver, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Outlined.Share, contentDescription = "Compartir audio", tint = AntiqueSilver, modifier = Modifier.size(19.dp))
            }
            if (driveConfigured) {
                IconButton(onClick = onUploadDrive) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = "Subir a Google Drive", tint = AntiqueGold, modifier = Modifier.size(19.dp))
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar audio", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
fun ConfirmDeleteArtifactDialog(
    title: String,
    kindLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Eliminar $kindLabel?") },
        text = {
            Text("Se borrará \"$title\" del almacenamiento interno de Enoc. Si ya lo guardaste antes en Galería, Música o Drive, esa copia externa no se elimina.")
        },
        confirmButton = {
            Button(onClick = onConfirm) { Text("Eliminar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
