package com.example.video

import android.content.Context
import com.example.data.EnocAiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

data class MusicKeyOption(
    val labelEs: String,
    val rootMidi: Int,
    val scaleName: String,
)

data class MusicPlan(
    val title: String,
    val mood: String,
    val bpm: Int,
    val rootMidi: Int,
    val scaleIntervals: List<Int>,
    val chordDegrees: List<Int>,
    val drumEnergy: Float,      // 0f..1f
    val padWarmth: Float,       // 0f..1f
    val arpeggioRate: Int,      // 1 = quarter, 2 = eighth, 4 = sixteenth
    val bassPulse: Boolean,
    val engineLabel: String,
    val keyLabel: String = "Auto",
    val isInstrumental: Boolean = true,
)

/**
 * Pure-Kotlin procedural music synthesizer guided by prompt parameters.
 * Online: Enoc's AI translates the user's musical prompt into BPM/scale/chords/energy JSON.
 * Offline: Instant deterministic mood keyword planner.
 * Streams small chunks into AAC `.m4a` so even 7-minute (420 s) tracks stay fast and light on RAM.
 *
 * (Note: Firebase AI Logic Android does not currently support Google Lyria; this provides a real,
 * playable, downloadable, zero-API-key soundtrack generator directly on device.)
 */
object EnocMusicGenerator {

    val moodPresets: List<Pair<String, String>> = listOf(
        "Lo-fi estudio" to "Música lo-fi cálida para estudiar, relajada, acordes suaves y ritmo sutil",
        "Épica" to "Música épica cinematográfica enérgica con pulso grave y progresión inspiradora",
        "Misterio" to "Atmósfera de misterio y suspenso con tonos oscuros, profundos y arpegio lento",
        "Alegre tech" to "Pista alegre y moderna de tecnología, brillante, optimista y con ritmo dinámico",
        "Ambient calma" to "Ambient espacial tranquilo para concentración y meditación, sin batería fuerte",
    )

    val keyPresets: List<MusicKeyOption> = listOf(
        MusicKeyOption("Auto", 0, "auto"),
        MusicKeyOption("C Mayor", 60, "major"),
        MusicKeyOption("A menor", 57, "minor"),
        MusicKeyOption("G Mayor", 55, "major"),
        MusicKeyOption("D menor", 62, "minor"),
        MusicKeyOption("F Mayor", 53, "major"),
        MusicKeyOption("E menor", 52, "phrygian"),
    )

    private fun outputDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "enoc_artifacts")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slug(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(36)
        .ifBlank { "enoc_musica" }

    suspend fun planMusicFromPrompt(
        prompt: String,
        durationSec: Int,
        isOnline: Boolean,
        aiService: EnocAiService,
        forcedBpm: Int? = null,
        forcedKeyLabel: String = "Auto",
        instrumentalOnly: Boolean = true,
    ): MusicPlan {
        val clean = prompt.trim()
        val keyOpt = keyPresets.firstOrNull { it.labelEs == forcedKeyLabel } ?: keyPresets.first()
        val basePlan = run {
            if (isOnline && clean.isNotBlank()) {
                val systemPrompt = """
                    Eres el compositor algorítmico de Enoc. Traduce el prompt del usuario en parámetros JSON puros (sin markdown ni ```):
                    {
                      "title": "Título corto (máx 40 chars)",
                      "mood": "lo-fi|epica|misterio|alegre|ambient|synth",
                      "bpm": 92,
                      "rootMidi": 60,
                      "scale": "major|minor|dorian|pentatonic|phrygian",
                      "chordDegrees": [0, 3, 4, 0],
                      "drumEnergy": 0.45,
                      "padWarmth": 0.72,
                      "arpeggioRate": 2,
                      "bassPulse": true
                    }
                    Valores válidos: bpm 58..180, rootMidi 50..67, drumEnergy 0..1, padWarmth 0.2..1, arpeggioRate 1|2|4.
                """.trimIndent()
                val tag = if (instrumentalOnly) "[Instrumental] " else ""
                val keyHint = if (keyOpt.scaleName != "auto") " Tonalidad fija: ${keyOpt.labelEs}." else ""
                val bpmHint = if (forcedBpm != null) " Tempo fijo: $forcedBpm BPM." else ""
                val aiRes = runCatching {
                    aiService.generateQuickJsonText(
                        systemPrompt = systemPrompt,
                        userPrompt = "${tag}Duración objetivo: ${durationSec}s.$keyHint$bpmHint Estilo/Prompt musical: $clean",
                    )
                }.getOrNull()

                if (aiRes != null) {
                    parsePlanJson(aiRes.first, clean, aiRes.second)?.let { return@run it }
                }
            }
            offlinePlanFromPrompt(clean)
        }
        return basePlan.copy(
            bpm = (forcedBpm ?: basePlan.bpm).coerceIn(58, 180),
            rootMidi = if (keyOpt.rootMidi > 0) keyOpt.rootMidi else basePlan.rootMidi,
            scaleIntervals = if (keyOpt.scaleName != "auto") scaleForName(keyOpt.scaleName) else basePlan.scaleIntervals,
            keyLabel = keyOpt.labelEs,
            isInstrumental = instrumentalOnly,
        )
    }

    private fun parsePlanJson(rawJson: String, fallbackPrompt: String, modelUsed: String): MusicPlan? {
        val start = rawJson.indexOf('{')
        val end = rawJson.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { JSONObject(rawJson.substring(start, end + 1)) }.getOrNull() ?: return null
        val scaleName = obj.optString("scale", "minor").lowercase(Locale.ROOT)
        val scale = scaleForName(scaleName)
        val degArr = obj.optJSONArray("chordDegrees")
        val degrees = buildList {
            if (degArr != null) {
                for (i in 0 until degArr.length()) add(degArr.optInt(i, 0).coerceIn(0, 6))
            }
        }.ifEmpty { listOf(0, 5, 3, 4) }

        return MusicPlan(
            title = obj.optString("title").trim().ifBlank { fallbackPrompt.take(36) }.ifBlank { "Pista Enoc" },
            mood = obj.optString("mood", scaleName).trim(),
            bpm = obj.optInt("bpm", 88).coerceIn(58, 180),
            rootMidi = obj.optInt("rootMidi", 60).coerceIn(48, 67),
            scaleIntervals = scale,
            chordDegrees = degrees,
            drumEnergy = obj.optDouble("drumEnergy", 0.35).toFloat().coerceIn(0f, 1f),
            padWarmth = obj.optDouble("padWarmth", 0.72).toFloat().coerceIn(0.2f, 1f),
            arpeggioRate = obj.optInt("arpeggioRate", 2).let { if (it >= 4) 4 else if (it <= 1) 1 else 2 },
            bassPulse = obj.optBoolean("bassPulse", true),
            engineLabel = "Plan IA ($modelUsed) + Síntesis Kotlin",
        )
    }

    private fun offlinePlanFromPrompt(prompt: String): MusicPlan {
        val lower = prompt.lowercase(Locale.ROOT)
        return when {
            lower.contains("épic") || lower.contains("epic") || lower.contains("cinemat") || lower.contains("acción") -> MusicPlan(
                title = prompt.take(36).ifBlank { "Pulso Épico" },
                mood = "epica",
                bpm = 112,
                rootMidi = 57, // A3
                scaleIntervals = scaleForName("minor"),
                chordDegrees = listOf(0, 5, 2, 6),
                drumEnergy = 0.78f,
                padWarmth = 0.85f,
                arpeggioRate = 4,
                bassPulse = true,
                engineLabel = "Síntesis Local Kotlin",
            )
            lower.contains("mister") || lower.contains("oscur") || lower.contains("suspens") || lower.contains("terror") -> MusicPlan(
                title = prompt.take(36).ifBlank { "Sombra Nocturna" },
                mood = "misterio",
                bpm = 72,
                rootMidi = 52, // E3
                scaleIntervals = scaleForName("phrygian"),
                chordDegrees = listOf(0, 1, 0, 4),
                drumEnergy = 0.25f,
                padWarmth = 0.90f,
                arpeggioRate = 2,
                bassPulse = true,
                engineLabel = "Síntesis Local Kotlin",
            )
            lower.contains("alegr") || lower.contains("tech") || lower.contains("optim") || lower.contains("pop") -> MusicPlan(
                title = prompt.take(36).ifBlank { "Brillo Tech" },
                mood = "alegre",
                bpm = 118,
                rootMidi = 60, // C4
                scaleIntervals = scaleForName("major"),
                chordDegrees = listOf(0, 4, 5, 3),
                drumEnergy = 0.65f,
                padWarmth = 0.62f,
                arpeggioRate = 2,
                bassPulse = true,
                engineLabel = "Síntesis Local Kotlin",
            )
            lower.contains("ambient") || lower.contains("calma") || lower.contains("medit") || lower.contains("espac") -> MusicPlan(
                title = prompt.take(36).ifBlank { "Calma Orbital" },
                mood = "ambient",
                bpm = 64,
                rootMidi = 55, // G3
                scaleIntervals = scaleForName("pentatonic"),
                chordDegrees = listOf(0, 2, 3, 1),
                drumEnergy = 0.0f,
                padWarmth = 0.96f,
                arpeggioRate = 1,
                bassPulse = false,
                engineLabel = "Síntesis Local Kotlin",
            )
            else -> MusicPlan(
                title = prompt.take(36).ifBlank { "Lo-Fi Enoc" },
                mood = "lo-fi",
                bpm = 82,
                rootMidi = 58, // Bb3
                scaleIntervals = scaleForName("dorian"),
                chordDegrees = listOf(0, 3, 4, 1),
                drumEnergy = 0.42f,
                padWarmth = 0.78f,
                arpeggioRate = 2,
                bassPulse = true,
                engineLabel = "Síntesis Local Kotlin",
            )
        }
    }

    private fun scaleForName(name: String): List<Int> = when (name) {
        "major" -> listOf(0, 2, 4, 5, 7, 9, 11)
        "dorian" -> listOf(0, 2, 3, 5, 7, 9, 10)
        "pentatonic" -> listOf(0, 2, 4, 7, 9, 12, 14)
        "phrygian" -> listOf(0, 1, 3, 5, 7, 8, 10)
        else -> listOf(0, 2, 3, 5, 7, 8, 10)
    }

    private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    /**
     * Generates a real, warm, musical `.m4a` track up to [durationSec] (max 420 s / 7 min)
     * using streaming 1-second chunks for low memory usage.
     */
    suspend fun generateMusicM4a(
        context: Context,
        plan: MusicPlan,
        durationSec: Int,
        onProgress: (Float, String) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeSec = durationSec.coerceIn(10, 420)
        val sampleRate = if (safeSec > 120) 16_000 else 22_050
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(outputDir(context), "${slug(plan.title)}_musica_$stamp.m4a")
        val encoder = StreamingAacEncoder(outFile, sampleRate, bitrate = 64_000)

        try {
            encoder.start()
            val totalSamples = safeSec * sampleRate
            val chunkSize = sampleRate // 1-second streaming window
            val chunk = ShortArray(chunkSize)

            val beatSec = 60.0 / plan.bpm.coerceIn(58, 180)
            val barSec = beatSec * 4.0
            val arpStepSec = beatSec / plan.arpeggioRate.coerceIn(1, 4)
            val rng = Random(plan.title.hashCode())
            var lpState = 0.0 // Simple warm low-pass filter

            var sampleCursor = 0
            while (sampleCursor < totalSamples) {
                val len = minOf(chunkSize, totalSamples - sampleCursor)
                for (i in 0 until len) {
                    val globalIdx = sampleCursor + i
                    val t = globalIdx.toDouble() / sampleRate

                    // Fade-in (2.0s) and fade-out (3.0s)
                    val fadeIn = (t / 2.0).coerceIn(0.0, 1.0)
                    val fadeOut = ((safeSec - t) / 3.0).coerceIn(0.0, 1.0)
                    val masterEnv = fadeIn * fadeOut

                    val barIndex = (t / barSec).toInt()
                    val chordDegree = plan.chordDegrees[barIndex % plan.chordDegrees.size]
                    val chordBarPos = (t % barSec) / barSec
                    val chordEnv = sin(PI * chordBarPos).coerceIn(0.0, 1.0).pow(0.45)

                    // Triad pad frequencies
                    val n0 = plan.rootMidi + degreeSemitones(plan.scaleIntervals, chordDegree)
                    val n1 = plan.rootMidi + degreeSemitones(plan.scaleIntervals, chordDegree + 2)
                    val n2 = plan.rootMidi + degreeSemitones(plan.scaleIntervals, chordDegree + 4)

                    val f0 = midiToFreq(n0)
                    val f1 = midiToFreq(n1)
                    val f2 = midiToFreq(n2)

                    val pad = (sin(2.0 * PI * f0 * t) * 0.45 +
                        sin(2.0 * PI * f1 * t) * 0.30 +
                        sin(2.0 * PI * f2 * t) * 0.25 +
                        sin(2.0 * PI * (f0 * 2.0) * t) * 0.08 * (1.0 - plan.padWarmth * 0.5)) *
                        chordEnv * (0.28 + 0.14 * plan.padWarmth)

                    // Warm bass pulse
                    val beatPos = (t % beatSec) / beatSec
                    val bassEnv = if (plan.bassPulse) exp(-beatPos * 3.5) else 0.7
                    val bass = sin(2.0 * PI * (f0 * 0.5) * t) * bassEnv * 0.24

                    // Gentle melodic arpeggio
                    val arpIndex = (t / arpStepSec).toInt()
                    val arpPos = (t % arpStepSec) / arpStepSec
                    val arpNotes = listOf(n0 + 12, n1 + 12, n2 + 12, n1 + 12)
                    val arpNote = arpNotes[(arpIndex + (barIndex % 2)) % arpNotes.size]
                    val arpEnv = exp(-arpPos * 5.2) * (if (barIndex >= 1) 1.0 else 0.55)
                    val arp = sin(2.0 * PI * midiToFreq(arpNote) * t) * arpEnv * 0.15

                    // Subtle percussion (kick on beats 0/2, soft hat on offbeats)
                    var drums = 0.0
                    if (plan.drumEnergy > 0.05f) {
                        val beatInBar = ((t % barSec) / beatSec).toInt()
                        if (beatInBar == 0 || beatInBar == 2) {
                            val kickT = t % beatSec
                            val kickFreq = 52.0 + 95.0 * exp(-kickT * 28.0)
                            drums += sin(2.0 * PI * kickFreq * kickT) * exp(-kickT * 14.0) * 0.28 * plan.drumEnergy
                        }
                        if (beatPos > 0.48 && beatPos < 0.72) {
                            val hatT = (beatPos - 0.5) * beatSec
                            if (hatT >= 0.0) {
                                val noise = rng.nextDouble(-1.0, 1.0)
                                drums += noise * exp(-hatT * 42.0) * 0.055 * plan.drumEnergy
                            }
                        }
                    }

                    val raw = (pad + bass + arp + drums) * masterEnv
                    // Warm analog low-pass smoothing
                    val alpha = 0.22 + (1.0 - plan.padWarmth) * 0.35
                    lpState += alpha * (raw - lpState)
                    val finalSample = lpState.coerceIn(-0.96, 0.96)
                    chunk[i] = (finalSample * Short.MAX_VALUE).toInt().toShort()
                }
                encoder.writePcm(chunk, 0, len)
                sampleCursor += len
                if (sampleCursor % (sampleRate * 4) == 0 || sampleCursor == totalSamples) {
                    val frac = sampleCursor.toFloat() / totalSamples.toFloat()
                    onProgress(frac * 0.94f, "Componiendo audio (${(frac * 100).toInt()}%)…")
                }
            }
            onProgress(0.97f, "Codificando pista .m4a…")
            encoder.finish()
            onProgress(1f, "Pista musical lista")
            Result.success(outFile)
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            Result.failure(e)
        } finally {
            encoder.releaseSafe()
        }
    }

    private fun degreeSemitones(scale: List<Int>, degree: Int): Int {
        val size = scale.size
        val octaves = degree / size
        val rem = degree % size
        return scale[rem] + octaves * 12
    }
}
