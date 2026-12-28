package com.example.video

import com.example.data.EnocAiService
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Turns any idea, note, uploaded reference document/image, or pasted script into a structured storyboard.
 * Scales smoothly from 20 s shorts up to 7-minute (420 s) deep-dive videos.
 * Uses Enoc's rotating free Multi-AI Sphere online, and falls back instantaneously
 * to a clean deterministic local planner when offline or if quota is busy.
 */
object StickmanScriptPlanner {

    suspend fun planProject(
        rawInput: String,
        style: StickmanStyle,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Int,
        includeVoiceover: Boolean,
        includeSfx: Boolean,
        isOnline: Boolean,
        aiService: EnocAiService,
        selectedVoiceId: String = "Charon",
        useAiBackgrounds: Boolean = false,
        backgroundMusicPath: String = "",
        references: List<StudioReferenceAttachment> = emptyList(),
        motionPersonality: MotionPersonality = MotionPersonality.PREMIUM,
        includeStickman: Boolean = true,
    ): StickmanProject {
        val safeDuration = targetDurationSec.coerceIn(15, 420)
        val imageRefs = references.filter { it.isImage && it.localPath.isNotBlank() && File(it.localPath).exists() }
        val docExcerpts = references
            .filter { !it.isImage && it.extractedText.isNotBlank() }
            .joinToString("\n\n") { ref -> "[Referencia: ${ref.fileName}]\n${ref.extractedText.take(2_400)}" }
            .take(5_200)

        val cleanInput = buildString {
            append(rawInput.trim())
            if (docExcerpts.isNotBlank()) {
                append("\n\nMaterial de referencia adjunto:\n")
                append(docExcerpts)
            }
        }.trim()

        val desiredScenes = when {
            safeDuration <= 25 -> 4
            safeDuration <= 65 -> 6
            safeDuration <= 185 -> 10
            safeDuration <= 305 -> 14
            else -> 18
        }
        val avgSceneSec = (safeDuration.toFloat() / desiredScenes).coerceIn(4f, 30f)

        if (isOnline) {
            val systemPrompt = """
                Eres el Director de Guiones de Enoc Video Studio (estilo Stickman + NotebookLM).
                Convierte el tema, guion y documentos de referencia del usuario en un storyboard JSON puro (sin markdown, sin ```).
                Usa exactamente estas claves:
                {
                  "title": "Título corto (máx 45 caracteres)",
                  "scenes": [
                    {
                      "headline": "TITULAR CORTO (3-5 palabras)",
                      "narration": "Locución clara y natural en español adecuada para ~${avgSceneSec.toInt()} segundos",
                      "caption": "Subtítulo directo (máx 78 caracteres)",
                      "durationSec": ${avgSceneSec.toInt()},
                      "pose": "IDLE|TALKING|POINTING|WALKING|THINKING|CELEBRATING|SHOCKED|TYPING",
                      "prop": "NONE|LIGHTBULB|CHART|LAPTOP|CLOCK|CHECKLIST|ROCKET|SHIELD|ARROW_UP|QUESTION|MONEY|BOOKS|GLOBE",
                      "cameraMove": "STATIC|ZOOM_IN|PAN_LEFT|PAN_RIGHT",
                      "sfxCue": "pop|whoosh|ding|none",
                      "externalPrompt": "Visual scene prompt in English (no text), matching style ${style.labelEs}"
                    }
                  ]
                }
                Genera exactamente $desiredScenes escenas que sumen aproximadamente $safeDuration segundos.
                Aplica principios de dirección de movimiento con personalidad "${motionPersonality.labelEs}" (${motionPersonality.emotionalIntentEs}): ritmo Setup → Acción → Resolución y variación natural de poses, props y cámara.
                Si hay material de referencia adjunto, integra sus datos clave de forma fiel.
            """.trimIndent()

            val imgNote = if (imageRefs.isNotEmpty()) {
                "\nEl usuario subió ${imageRefs.size} imagen(es) de referencia que se integrarán visualmente en las escenas."
            } else {
                ""
            }

            val aiResult = runCatching {
                aiService.generateQuickJsonText(
                    systemPrompt = systemPrompt,
                    userPrompt = "Estilo: ${style.code} ${style.labelEs}. Formato: ${aspectRatio.labelEs}.$imgNote\nTema/guion y referencias:\n$cleanInput",
                )
            }.getOrNull()

            if (aiResult != null) {
                val parsed = parseAiStoryboardJson(
                    rawJson = aiResult.first,
                    fallbackTitle = rawInput.trim().take(42).ifBlank { "Video Enoc" },
                    rawScript = rawInput.trim(),
                    style = style,
                    aspectRatio = aspectRatio,
                    targetDurationSec = safeDuration,
                    includeVoiceover = includeVoiceover,
                    includeSfx = includeSfx,
                    selectedVoiceId = selectedVoiceId,
                    useAiBackgrounds = useAiBackgrounds,
                    backgroundMusicPath = backgroundMusicPath,
                    references = references,
                    imageRefs = imageRefs,
                    modelUsed = aiResult.second,
                    motionPersonality = motionPersonality,
                    includeStickman = includeStickman,
                )
                if (parsed != null && parsed.scenes.size >= 2) {
                    return parsed
                }
            }
        }

        return buildLocalFallbackProject(
            rawScript = rawInput.trim(),
            docContext = docExcerpts,
            style = style,
            aspectRatio = aspectRatio,
            targetDurationSec = safeDuration,
            desiredScenes = desiredScenes,
            includeVoiceover = includeVoiceover,
            includeSfx = includeSfx,
            selectedVoiceId = selectedVoiceId,
            useAiBackgrounds = useAiBackgrounds,
            backgroundMusicPath = backgroundMusicPath,
            references = references,
            imageRefs = imageRefs,
            motionPersonality = motionPersonality,
            includeStickman = includeStickman,
        )
    }

    private fun parseAiStoryboardJson(
        rawJson: String,
        fallbackTitle: String,
        rawScript: String,
        style: StickmanStyle,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Int,
        includeVoiceover: Boolean,
        includeSfx: Boolean,
        selectedVoiceId: String,
        useAiBackgrounds: Boolean,
        backgroundMusicPath: String,
        references: List<StudioReferenceAttachment>,
        imageRefs: List<StudioReferenceAttachment>,
        modelUsed: String,
        motionPersonality: MotionPersonality = MotionPersonality.PREMIUM,
        includeStickman: Boolean = true,
    ): StickmanProject? {
        val start = rawJson.indexOf('{')
        val end = rawJson.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { JSONObject(rawJson.substring(start, end + 1)) }.getOrNull() ?: return null
        val arr = obj.optJSONArray("scenes") ?: return null
        val maxSceneSec = (targetDurationSec.toFloat() / arr.length().coerceAtLeast(1)).coerceIn(4f, 45f)
        val scenes = buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val narration = s.optString("narration").trim()
                if (narration.isBlank()) continue
                val pose = runCatching { StickmanPose.valueOf(s.optString("pose").uppercase(Locale.ROOT)) }
                    .getOrDefault(StickmanPose.TALKING)
                val prop = runCatching { StickmanProp.valueOf(s.optString("prop").uppercase(Locale.ROOT)) }
                    .getOrDefault(StickmanProp.LIGHTBULB)
                val cam = runCatching { CameraMove.valueOf(s.optString("cameraMove").uppercase(Locale.ROOT)) }
                    .getOrDefault(CameraMove.ZOOM_IN)
                val assignedImg = if (imageRefs.isNotEmpty()) imageRefs[size % imageRefs.size].localPath else ""
                add(
                    StickmanScene(
                        index = size,
                        durationSec = s.optDouble("durationSec", maxSceneSec.toDouble()).toFloat().coerceIn(3f, 45f),
                        headline = s.optString("headline").trim().ifBlank { "Escena ${size + 1}" }.take(46),
                        narration = narration,
                        caption = s.optString("caption").trim().ifBlank { narration.take(78) },
                        pose = pose,
                        prop = prop,
                        cameraMove = cam,
                        sfxCue = s.optString("sfxCue", "pop").lowercase(Locale.ROOT).ifBlank { "pop" },
                        externalPrompt = s.optString("externalPrompt").trim(),
                        backgroundImagePath = assignedImg,
                    )
                )
            }
        }
        if (scenes.isEmpty()) return null
        return StickmanProject(
            title = obj.optString("title").trim().ifBlank { fallbackTitle }.take(56),
            rawScript = rawScript,
            style = style,
            aspectRatio = aspectRatio,
            scenes = scenes,
            includeVoiceover = includeVoiceover,
            includeSfx = includeSfx,
            selectedVoiceId = selectedVoiceId,
            useAiBackgrounds = useAiBackgrounds,
            backgroundMusicPath = backgroundMusicPath,
            references = references,
            modelUsed = modelUsed,
            motionPersonality = motionPersonality,
            includeStickman = includeStickman,
        )
    }

    private fun buildLocalFallbackProject(
        rawScript: String,
        docContext: String,
        style: StickmanStyle,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Int,
        desiredScenes: Int,
        includeVoiceover: Boolean,
        includeSfx: Boolean,
        selectedVoiceId: String,
        useAiBackgrounds: Boolean,
        backgroundMusicPath: String,
        references: List<StudioReferenceAttachment>,
        imageRefs: List<StudioReferenceAttachment>,
        motionPersonality: MotionPersonality = MotionPersonality.PREMIUM,
        includeStickman: Boolean = true,
    ): StickmanProject {
        val combinedText = listOf(rawScript, docContext).filter { it.isNotBlank() }.joinToString(". ")
        val sentences = combinedText
            .split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length >= 10 && !it.startsWith("[Referencia:") }

        val targetCount = desiredScenes.coerceIn(4, 18)
        val perSceneDur = (targetDurationSec.toFloat() / targetCount).coerceIn(4f, 32f)
        val poses = listOf(
            StickmanPose.SHOCKED,
            StickmanPose.TALKING,
            StickmanPose.POINTING,
            StickmanPose.THINKING,
            StickmanPose.TYPING,
            StickmanPose.WALKING,
            StickmanPose.CELEBRATING,
        )
        val props = listOf(
            StickmanProp.LIGHTBULB,
            StickmanProp.QUESTION,
            StickmanProp.CHART,
            StickmanProp.CHECKLIST,
            StickmanProp.LAPTOP,
            StickmanProp.ARROW_UP,
            StickmanProp.ROCKET,
            StickmanProp.BOOKS,
            StickmanProp.GLOBE,
        )
        val sfxList = listOf("whoosh", "pop", "pop", "ding")

        val baseTopic = rawScript.replace("\n", " ").trim().take(72)
            .ifBlank { references.firstOrNull()?.fileName ?: "Tu idea explicada" }
        val builtScenes = (0 until targetCount).map { idx ->
            val narration = when {
                idx < sentences.size -> sentences[idx]
                idx == 0 -> "¿Sabías que entender $baseTopic es más simple de lo que parece?"
                idx == targetCount - 1 -> "Guarda este video y pon en práctica estas ideas hoy mismo."
                else -> "Punto clave ${idx}: enfócate en lo esencial y avanza con claridad sobre $baseTopic."
            }
            val words = narration.split(" ").take(4).joinToString(" ").trimEnd(',', '.', ';', ':')
            val prop = props[idx % props.size]
            val pose = poses[idx % poses.size]
            val assignedImg = if (imageRefs.isNotEmpty()) imageRefs[idx % imageRefs.size].localPath else ""
            StickmanScene(
                index = idx,
                durationSec = perSceneDur,
                headline = words.ifBlank { "Escena ${idx + 1}" }.take(40),
                narration = narration,
                caption = narration.take(78) + if (narration.length > 78) "…" else "",
                pose = pose,
                prop = prop,
                cameraMove = if (idx % 2 == 0) CameraMove.ZOOM_IN else CameraMove.PAN_RIGHT,
                sfxCue = sfxList[idx % sfxList.size],
                externalPrompt = "Scene representing $words, ${style.stylePromptEn.ifBlank { style.labelEs }}",
                backgroundImagePath = assignedImg,
            )
        }

        return StickmanProject(
            title = baseTopic.take(44),
            rawScript = rawScript,
            style = style,
            aspectRatio = aspectRatio,
            scenes = builtScenes,
            includeVoiceover = includeVoiceover,
            includeSfx = includeSfx,
            selectedVoiceId = selectedVoiceId,
            useAiBackgrounds = useAiBackgrounds,
            backgroundMusicPath = backgroundMusicPath,
            references = references,
            modelUsed = "Director Local (Offline)",
            motionPersonality = motionPersonality,
            includeStickman = includeStickman,
        )
    }

    /**
     * Rewrites a single scene based on the user's editorial review note
     * (inspired by blotato/contentskills storyboard → preview → notes → approve loop).
     */
    suspend fun regenerateSingleScene(
        project: StickmanProject,
        scene: StickmanScene,
        reviewNote: String,
        isOnline: Boolean,
        aiService: EnocAiService,
    ): StickmanScene {
        val cleanNote = reviewNote.trim()
        if (cleanNote.isBlank()) return scene
        if (isOnline) {
            val systemPrompt = """
                Eres el Editor de Escenas de Enoc Video Studio.
                Reescribe únicamente UNA escena aplicando con precisión la nota de revisión del usuario.
                Devuelve JSON puro (sin markdown ni ```):
                {
                  "headline": "TITULAR CORTO (3-5 palabras)",
                  "narration": "Locución refinada en español adecuada para ${scene.durationSec.toInt()}s",
                  "caption": "Subtítulo directo (máx 78 chars)",
                  "pose": "IDLE|TALKING|POINTING|WALKING|THINKING|CELEBRATING|SHOCKED|TYPING",
                  "prop": "NONE|LIGHTBULB|CHART|LAPTOP|CLOCK|CHECKLIST|ROCKET|SHIELD|ARROW_UP|QUESTION|MONEY|BOOKS|GLOBE",
                  "cameraMove": "STATIC|ZOOM_IN|PAN_LEFT|PAN_RIGHT",
                  "externalPrompt": "Updated visual prompt in English (no text)"
                }
            """.trimIndent()
            val userPrompt = """
                Proyecto: ${project.title} (${project.style.labelEs}, personaje stickman: ${if (project.includeStickman) "SI" else "NO"})
                Escena actual #${scene.index + 1}:
                Titular: ${scene.headline}
                Locución: ${scene.narration}
                Nota de revisión del usuario: $cleanNote
            """.trimIndent()
            val aiRes = runCatching {
                aiService.generateQuickJsonText(systemPrompt, userPrompt)
            }.getOrNull()
            if (aiRes != null) {
                val start = aiRes.first.indexOf('{')
                val end = aiRes.first.lastIndexOf('}')
                if (start >= 0 && end > start) {
                    val obj = runCatching { JSONObject(aiRes.first.substring(start, end + 1)) }.getOrNull()
                    if (obj != null) {
                        val narration = obj.optString("narration").trim().ifBlank { scene.narration }
                        return scene.copy(
                            headline = obj.optString("headline").trim().ifBlank { scene.headline }.take(46),
                            narration = narration,
                            caption = obj.optString("caption").trim().ifBlank { narration.take(78) },
                            pose = runCatching { StickmanPose.valueOf(obj.optString("pose").uppercase(Locale.ROOT)) }.getOrDefault(scene.pose),
                            prop = runCatching { StickmanProp.valueOf(obj.optString("prop").uppercase(Locale.ROOT)) }.getOrDefault(scene.prop),
                            cameraMove = runCatching { CameraMove.valueOf(obj.optString("cameraMove").uppercase(Locale.ROOT)) }.getOrDefault(scene.cameraMove),
                            externalPrompt = obj.optString("externalPrompt").trim().ifBlank { scene.externalPrompt },
                            reviewNote = cleanNote,
                        )
                    }
                }
            }
        }
        // Offline deterministic polish applying the note tag directly
        val refinedNarration = "${scene.narration.trim()} (${cleanNote.take(80)})"
        return scene.copy(
            narration = refinedNarration,
            caption = refinedNarration.take(78),
            reviewNote = cleanNote,
        )
    }
}
