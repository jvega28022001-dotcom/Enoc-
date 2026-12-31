package com.example.video

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Professional post-production pipeline exporters (Bloque 2, $0, 100% offline, plain text):
 *  - **OpenTimelineIO (`.otio`)**: standard `Timeline.1` JSON openable in Kdenlive, OpenShot,
 *    and DaVinci Resolve while keeping scene durations, markers, and captions intact.
 *  - **Provenance & Licenses (`procedencia_licencias.md/.json`)**: documents style, voice, music,
 *    AI-generated flags, open licenses, and mandatory human-approval checklist.
 *  - **HyperFrames manifest + FFmpeg desktop recipe**: plain-text templates for 1080p PC rendering
 *    (never executed on Android).
 */
object StudioPipelineExporter {

    private fun outputDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "enoc_artifacts")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slug(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(36)
        .ifBlank { "enoc_proyecto" }

    private fun isoUtcNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun rationalTime(seconds: Double, rate: Double = 24.0): JSONObject = JSONObject().apply {
        put("OTIO_SCHEMA", "RationalTime.1")
        put("value", (seconds * rate).toInt().coerceAtLeast(1).toDouble())
        put("rate", rate)
    }

    /**
     * Generates a valid OpenTimelineIO `Timeline.1` document describing video scenes,
     * voiceover timing placeholders, and subtitle markers.
     */
    fun buildOpenTimelineIoJson(project: StickmanProject): String {
        val rate = 24.0
        val videoClips = JSONArray()
        val audioClips = JSONArray()
        val markers = JSONArray()

        var cursorSec = 0.0
        project.scenes.forEachIndexed { idx, s ->
            val dur = s.durationSec.toDouble().coerceAtLeast(1.0)
            val clipName = "E${idx + 1}_${s.headline.take(32)}"

            videoClips.put(JSONObject().apply {
                put("OTIO_SCHEMA", "Clip.1")
                put("name", clipName)
                put("source_range", JSONObject().apply {
                    put("OTIO_SCHEMA", "TimeRange.1")
                    put("start_time", rationalTime(0.0, rate))
                    put("duration", rationalTime(dur, rate))
                })
                put("media_reference", JSONObject().apply {
                    put("OTIO_SCHEMA", "MissingReference.1")
                    put("name", if (s.backgroundImagePath.isNotBlank()) File(s.backgroundImagePath).name else "${project.style.code}_scene_${idx + 1}")
                })
                put("metadata", JSONObject().apply {
                    put("enoc", JSONObject().apply {
                        put("sceneIndex", idx + 1)
                        put("headline", s.headline)
                        put("caption", s.caption)
                        put("narration", s.narration)
                        put("styleCode", project.style.code)
                        put("prop", s.prop.labelEs)
                        put("cameraMove", s.cameraMove.name)
                        put("isAiBackground", s.backgroundImagePath.isNotBlank() && project.useAiBackgrounds)
                    })
                })
            })

            audioClips.put(JSONObject().apply {
                put("OTIO_SCHEMA", "Clip.1")
                put("name", "Voz_E${idx + 1}_${project.selectedVoiceId}")
                put("source_range", JSONObject().apply {
                    put("OTIO_SCHEMA", "TimeRange.1")
                    put("start_time", rationalTime(0.0, rate))
                    put("duration", rationalTime(dur, rate))
                })
                put("media_reference", JSONObject().apply {
                    put("OTIO_SCHEMA", "MissingReference.1")
                    put("name", "narration_scene_${idx + 1}.wav")
                })
            })

            markers.put(JSONObject().apply {
                put("OTIO_SCHEMA", "Marker.2")
                put("name", "E${idx + 1}: ${s.headline.take(28)}")
                put("comment", s.caption.ifBlank { s.narration })
                put("color", "GOLD")
                put("marked_range", JSONObject().apply {
                    put("OTIO_SCHEMA", "TimeRange.1")
                    put("start_time", rationalTime(cursorSec, rate))
                    put("duration", rationalTime(dur, rate))
                })
            })
            cursorSec += dur
        }

        val tracks = JSONArray().apply {
            put(JSONObject().apply {
                put("OTIO_SCHEMA", "Track.1")
                put("name", "Video_Escenas")
                put("kind", "Video")
                put("children", videoClips)
                put("markers", markers)
            })
            put(JSONObject().apply {
                put("OTIO_SCHEMA", "Track.1")
                put("name", "Audio_Narracion")
                put("kind", "Audio")
                put("children", audioClips)
            })
        }

        val timeline = JSONObject().apply {
            put("OTIO_SCHEMA", "Timeline.1")
            put("name", project.title)
            put("global_start_time", rationalTime(0.0, rate))
            put("tracks", JSONObject().apply {
                put("OTIO_SCHEMA", "Stack.1")
                put("name", "tracks")
                put("children", tracks)
            })
            put("metadata", JSONObject().apply {
                put("enoc", JSONObject().apply {
                    put("exportedAtUtc", isoUtcNow())
                    put("aspectRatio", project.aspectRatio.labelEs)
                    put("resolution", "${project.aspectRatio.widthPx}x${project.aspectRatio.heightPx}")
                    put("style", "${project.style.code} ${project.style.labelEs}")
                    put("motionPersonality", project.motionPersonality.labelEs)
                    put("totalDurationSec", cursorSec)
                    put("licenseNotice", "Revisar licencias de cada asset en procedencia_licencias.md antes de publicar.")
                })
            })
        }
        return timeline.toString(2)
    }

    /**
     * Builds a structured JSON provenance & licensing ledger covering every asset choice.
     */
    fun buildProvenanceJson(project: StickmanProject): String {
        val aiScenes = project.scenes.count { it.backgroundImagePath.isNotBlank() && project.useAiBackgrounds }
        val userScenes = project.scenes.count { it.backgroundImagePath.isNotBlank() && !project.useAiBackgrounds }
        val root = JSONObject().apply {
            put("title", project.title)
            put("generatedAtUtc", isoUtcNow())
            put("resolution", "${project.aspectRatio.widthPx}x${project.aspectRatio.heightPx}")
            put("totalDurationSec", project.totalDurationSec.toDouble())
            put("visualEngine", JSONObject().apply {
                put("styleCode", project.style.code)
                put("styleLabel", project.style.labelEs)
                put("codeRendered", true)
                put("license", "Motor nativo Enoc (código propio, sin pesos externos restrictivos)")
                put("aiGeneratedBackgroundCount", aiScenes)
                put("userProvidedBackgroundCount", userScenes)
            })
            put("voice", JSONObject().apply {
                put("enabled", project.includeVoiceover)
                put("voiceId", project.selectedVoiceId)
                put("modelNote", project.modelUsed.ifBlank { "Enoc Voice Catalog / TTS local" })
                put("cloningConsentVerified", false)
            })
            put("music", JSONObject().apply {
                put("attached", project.backgroundMusicPath.isNotBlank())
                put("fileName", project.backgroundMusicPath.takeIf { it.isNotBlank() }?.let { File(it).name } ?: "ninguna")
                put("licenseWarning", "Verificar derechos de uso comercial; no asumir que modelos CC-BY-NC (ej. MusicGen) permiten monetización.")
            })
            put("humanReview", JSONObject().apply {
                put("previewApprovedInApp", project.isPreviewApproved)
                put("historicalAccuracyChecked", false)
                put("sourcesVerified", false)
                put("readyToPublish", false)
            })
        }
        return root.toString(2)
    }

    /**
     * Builds a human-readable Markdown provenance & editorial approval checklist.
     */
    fun buildProvenanceMarkdown(project: StickmanProject): String = buildString {
        val aiScenes = project.scenes.count { it.backgroundImagePath.isNotBlank() && project.useAiBackgrounds }
        appendLine("# Registro de Procedencia y Licencias — ${project.title}")
        appendLine()
        appendLine("- **Fecha (UTC):** ${isoUtcNow()}")
        appendLine("- **Formato:** ${project.aspectRatio.labelEs} (${project.aspectRatio.widthPx}×${project.aspectRatio.heightPx})")
        appendLine("- **Duración total:** ${"%.1f".format(Locale.US, project.totalDurationSec)} s")
        appendLine("- **Estilo visual:** `${project.style.code}` · ${project.style.labelEs}")
        appendLine("- **Modelo de guion:** ${project.modelUsed.ifBlank { "Planificador local Enoc" }}")
        appendLine("- **Fondos generados con IA:** $aiScenes / ${project.scenes.size} escenas")
        appendLine("- **Voz seleccionada:** ${if (project.includeVoiceover) project.selectedVoiceId else "Sin voz"} (verificar consentimiento si usas clonación externa)")
        appendLine("- **Música de fondo:** ${project.backgroundMusicPath.takeIf { it.isNotBlank() }?.let { File(it).name } ?: "Ninguna"}")
        appendLine()
        appendLine("## Lista de verificación editorial (aprobación humana obligatoria)")
        appendLine("- [${if (project.isPreviewApproved) "x" else " "}] Vista previa revisada en Enoc")
        appendLine("- [ ] Exactitud histórica, citas y nombres propios verificados")
        appendLine("- [ ] Imágenes generadas o restauradas con IA etiquetadas internamente (no presentadas como archivo histórico real)")
        appendLine("- [ ] Licencias de música y voz confirmadas para uso público o monetizado")
        appendLine("- [ ] Revisión final y autorización humana para publicar")
    }

    /**
     * Builds a declarative manifest inspired by `heygen-com/hyperframes` (Apache-2.0)
     * plus a plain-text FFmpeg recipe for desktop 1080p assembly (never run on Android).
     */
    fun buildHyperFramesManifestJson(project: StickmanProject): String {
        val layers = JSONArray()
        var start = 0.0
        project.scenes.forEachIndexed { idx, s ->
            val dur = s.durationSec.toDouble().coerceAtLeast(1.0)
            layers.put(JSONObject().apply {
                put("id", "scene_${idx + 1}")
                put("type", "composition-block")
                put("startSec", start)
                put("durationSec", dur)
                put("headline", s.headline)
                put("caption", s.caption.ifBlank { s.narration })
                put("styleCode", project.style.code)
                put("cameraMove", s.cameraMove.name)
                put("easingEnter", project.motionPersonality.enterCurveCss)
                put("easingExit", project.motionPersonality.exitCurveCss)
            })
            start += dur
        }
        return JSONObject().apply {
            put("schema", "enoc.hyperframes.manifest/v1")
            put("licenseRef", "heygen-com/hyperframes (Apache-2.0)")
            put("title", project.title)
            put("width", if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 1080 else 1920)
            put("height", if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 1920 else 1080)
            put("fps", 30)
            put("totalDurationSec", start)
            put("playerFile", "explainer_player.html")
            put("otioFile", "proyecto.otio")
            put("subtitlesFile", "subtitulos.srt")
            put("blocks", layers)
        }.toString(2)
    }

    fun buildFfmpegRecipeText(project: StickmanProject): String = buildString {
        val safeBase = slug(project.title)
        val w = if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 1080 else 1920
        val h = if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 1920 else 1080
        appendLine("# Receta FFmpeg de referencia para PC (SOLO TEXTO — no se ejecuta en Android)")
        appendLine("# Proyecto: ${project.title} (${w}x${h}, ${project.style.code} ${project.style.labelEs})")
        appendLine()
        appendLine("# 1) Quemar subtítulos SRT sobre el MP4 exportado desde Enoc o HyperFrames:")
        appendLine("ffmpeg -i ${safeBase}_base.mp4 -vf \"scale=${w}:${h}:force_original_aspect_ratio=decrease,pad=${w}:${h}:(ow-iw)/2:(oh-ih)/2,subtitles=subtitulos.srt:force_style='FontSize=20,PrimaryColour=&H00F8FAFC,OutlineColour=&H00000000,BorderStyle=3'\" -c:v libx264 -crf 18 -preset medium -c:a aac -b:a 192k ${safeBase}_final_${w}x${h}.mp4")
        appendLine()
        appendLine("# 2) Opcional: mezclar voz + música con ducking automático:")
        appendLine("ffmpeg -i ${safeBase}_base.mp4 -i musica_autorizada.wav -filter_complex \"[1:a]volume=0.18[bgm];[0:a][bgm]amix=inputs=2:duration=first:dropout_transition=2[aout]\" -map 0:v -map \"[aout]\" -c:v copy -c:a aac -b:a 192k ${safeBase}_mezcla.mp4")
    }

    suspend fun exportOtioFile(context: Context, project: StickmanProject): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val file = File(outputDir(context), "${slug(project.title)}_$stamp.otio")
                file.writeText(buildOpenTimelineIoJson(project), StandardCharsets.UTF_8)
                file
            }
        }

    suspend fun exportProvenanceFile(context: Context, project: StickmanProject): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val file = File(outputDir(context), "${slug(project.title)}_procedencia_$stamp.md")
                file.writeText(buildProvenanceMarkdown(project), StandardCharsets.UTF_8)
                file
            }
        }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String): Boolean =
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            true
        }.getOrDefault(false)
}
