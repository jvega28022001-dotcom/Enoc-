package com.example.video

import com.example.data.EnocAiService
import org.json.JSONObject
import java.util.Locale

/**
 * Turns any idea, note, or pasted script into a structured Stickman storyboard.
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
    ): StickmanProject {
        val cleanInput = rawInput.trim()
        val desiredScenes = when {
            targetDurationSec <= 22 -> 4
            targetDurationSec <= 38 -> 5
            else -> 7
        }

        if (isOnline) {
            val systemPrompt = """
                Eres el Director de Guiones de Enoc Stickman Video Director.
                Convierte el tema o texto del usuario en un storyboard JSON puro (sin markdown, sin ```).
                Usa exactamente estas claves:
                {
                  "title": "Título corto (máx 45 caracteres)",
                  "scenes": [
                    {
                      "headline": "TITULAR CORTO (3-5 palabras)",
                      "narration": "Locución clara y natural en español (1-2 frases cortas)",
                      "caption": "Subtítulo directo (máx 75 caracteres)",
                      "durationSec": 5,
                      "pose": "IDLE|TALKING|POINTING|WALKING|THINKING|CELEBRATING|SHOCKED|TYPING",
                      "prop": "NONE|LIGHTBULB|CHART|LAPTOP|CLOCK|CHECKLIST|ROCKET|SHIELD|ARROW_UP|QUESTION|MONEY|BOOKS|GLOBE",
                      "cameraMove": "STATIC|ZOOM_IN|PAN_LEFT|PAN_RIGHT",
                      "sfxCue": "pop|whoosh|ding|none",
                      "externalPrompt": "Prompt visual breve en inglés para modelos de video IA"
                    }
                  ]
                }
                Genera exactamente $desiredScenes escenas que sumen aproximadamente $targetDurationSec segundos.
            """.trimIndent()

            val aiResult = runCatching {
                aiService.generateQuickJsonText(
                    systemPrompt = systemPrompt,
                    userPrompt = "Estilo: ${style.code} ${style.labelEs}. Formato: ${aspectRatio.labelEs}. Tema/guion:\n$cleanInput",
                )
            }.getOrNull()

            if (aiResult != null) {
                val parsed = parseAiStoryboardJson(
                    rawJson = aiResult.first,
                    fallbackTitle = cleanInput.take(42),
                    rawScript = cleanInput,
                    style = style,
                    aspectRatio = aspectRatio,
                    includeVoiceover = includeVoiceover,
                    includeSfx = includeSfx,
                    modelUsed = aiResult.second,
                )
                if (parsed != null && parsed.scenes.size >= 2) {
                    return parsed
                }
            }
        }

        // 100% Offline / Zero-Failure deterministic local planner
        return buildLocalFallbackProject(
            rawScript = cleanInput,
            style = style,
            aspectRatio = aspectRatio,
            targetDurationSec = targetDurationSec,
            includeVoiceover = includeVoiceover,
            includeSfx = includeSfx,
        )
    }

    private fun parseAiStoryboardJson(
        rawJson: String,
        fallbackTitle: String,
        rawScript: String,
        style: StickmanStyle,
        aspectRatio: VideoAspectRatio,
        includeVoiceover: Boolean,
        includeSfx: Boolean,
        modelUsed: String,
    ): StickmanProject? {
        val start = rawJson.indexOf('{')
        val end = rawJson.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { JSONObject(rawJson.substring(start, end + 1)) }.getOrNull() ?: return null
        val arr = obj.optJSONArray("scenes") ?: return null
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
                add(
                    StickmanScene(
                        index = size,
                        durationSec = s.optDouble("durationSec", 5.0).toFloat().coerceIn(3f, 12f),
                        headline = s.optString("headline").trim().ifBlank { "Escena ${size + 1}" }.take(46),
                        narration = narration,
                        caption = s.optString("caption").trim().ifBlank { narration.take(78) },
                        pose = pose,
                        prop = prop,
                        cameraMove = cam,
                        sfxCue = s.optString("sfxCue", "pop").lowercase(Locale.ROOT).ifBlank { "pop" },
                        externalPrompt = s.optString("externalPrompt").trim(),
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
            modelUsed = modelUsed,
        )
    }

    private fun buildLocalFallbackProject(
        rawScript: String,
        style: StickmanStyle,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Int,
        includeVoiceover: Boolean,
        includeSfx: Boolean,
    ): StickmanProject {
        val sentences = rawScript
            .split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length >= 8 }

        val targetCount = when {
            sentences.size >= 4 -> sentences.size.coerceAtMost(7)
            targetDurationSec <= 22 -> 4
            targetDurationSec <= 38 -> 5
            else -> 6
        }
        val perSceneDur = (targetDurationSec.toFloat() / targetCount).coerceIn(3.5f, 8.5f)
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
        )
        val sfxList = listOf("whoosh", "pop", "pop", "ding")

        val baseTopic = rawScript.replace("\n", " ").trim().take(72).ifBlank { "Tu idea explicada en minutos" }
        val builtScenes = (0 until targetCount).map { idx ->
            val narration = when {
                idx < sentences.size -> sentences[idx]
                idx == 0 -> "¿Sabías que entender $baseTopic es más simple de lo que parece?"
                idx == targetCount - 1 -> "Guarda este video y pon en práctica estas ideas hoy mismo."
                else -> "Paso ${idx}: enfócate en lo esencial y avanza con claridad sobre $baseTopic."
            }
            val words = narration.split(" ").take(4).joinToString(" ").trimEnd(',', '.', ';', ':')
            val prop = props[idx % props.size]
            val pose = poses[idx % poses.size]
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
                externalPrompt = "Animated stickman (${pose.name.lowercase()}) next to a ${prop.name.lowercase()} symbol, ${style.code} ${style.labelEs} style, clean 2D animation.",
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
            modelUsed = "Director Local (Offline)",
        )
    }
}
