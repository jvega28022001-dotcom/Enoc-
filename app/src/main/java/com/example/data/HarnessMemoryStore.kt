package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Native Kotlin Recursive Agent Harnessing memory store inspired by
 * `google-research/harness2` (Apache-2.0).
 *
 * Implements two-level recursion with fixed model weights:
 * 1) Task-level: contrastive Propose → Probe → Compose verification trace.
 * 2) Harnessing-level: persists winning prompt/orchestration lessons locally
 *    by task category so future runs reuse verified recipes automatically.
 */
data class HarnessLesson(
    val id: String = UUID.randomUUID().toString(),
    val category: String,      // "Investigación", "Código", "Video/Guion", "Redacción", "Análisis", "General"
    val patternCode: String,   // COORD | PIPE | GEN⇄CRIT | LOCAL
    val lessonText: String,
    val hitCount: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class HarnessState(
    val lessons: List<HarnessLesson> = emptyList(),
    val totalOptimizations: Int = 0,
    val enabled: Boolean = true,
)

private const val HARNESS_FILE = "enoc_harness_lessons_v1.json"
private const val MAX_LESSONS = 40

class HarnessMemoryStore(private val context: Context) {

    private val storeFile: File
        get() = File(context.applicationContext.filesDir, HARNESS_FILE)

    private val _state = MutableStateFlow(loadFromDisk())
    val state: StateFlow<HarnessState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        val next = _state.value.copy(enabled = enabled)
        _state.value = next
        saveToDisk(next)
    }

    /**
     * Classifies a prompt into a concise task category for lesson indexing.
     */
    fun classifyCategory(prompt: String): String {
        val lower = prompt.lowercase()
        return when {
            listOf("código", "codigo", "kotlin", "python", "sql", "bug", "error", "api", "app").any { it in lower } -> "Código"
            listOf("video", "guion", "escena", "short", "youtube", "storyboard", "gancho").any { it in lower } -> "Video/Guion"
            listOf("investiga", "dossier", "fuente", "factcheck", "verifica", "datos").any { it in lower } -> "Investigación"
            listOf("correo", "artículo", "articulo", "redacta", "reescribe", "resume", "post").any { it in lower } -> "Redacción"
            listOf("compara", "tabla", "foda", "decisión", "decision", "riesgo", "plan").any { it in lower } -> "Análisis"
            else -> "General"
        }
    }

    /**
     * Returns up to 2 compact verified lessons matching the prompt category
     * to inject into the task harness without bloating token context.
     */
    fun lessonsPromptSnippet(prompt: String): String {
        val current = _state.value
        if (!current.enabled || current.lessons.isEmpty()) return ""
        val category = classifyCategory(prompt)
        val matched = current.lessons
            .filter { it.category == category }
            .sortedByDescending { it.hitCount }
            .take(2)
        if (matched.isEmpty()) return ""
        return buildString {
            append("[Lecciones Harness2 verificadas · ")
            append(category)
            append("]: ")
            append(matched.joinToString(" | ") { it.lessonText })
        }
    }

    /**
     * Records or reinforces a reusable lesson extracted after a successful
     * Propose → Probe → Compose run.
     */
    fun recordRunOutcome(
        prompt: String,
        patternCode: String,
        hadCritiquePass: Boolean,
        hadWebSources: Boolean,
        hadLocalHits: Boolean,
    ): HarnessLesson? {
        val current = _state.value
        if (!current.enabled || prompt.trim().length < 12) return null

        val category = classifyCategory(prompt)
        val lessonText = when {
            hadCritiquePass && hadWebSources ->
                "Para $category, contrastar borrador con fuentes web en ciclo Propose→Probe→Compose reduce omisiones."
            hadCritiquePass ->
                "Para $category, aplicar doble pasada crítica ($patternCode) antes de responder mejora claridad y rigor."
            hadLocalHits && hadWebSources ->
                "Para $category, fusionar contexto local 3×3 con verificación web antes de sintetizar."
            hadWebSources ->
                "Para $category, priorizar pipeline de lectura web verificada con citas concretas."
            else ->
                "Para $category, usar despacho directo estructurado con pasos claros y resumen inicial."
        }

        val mutable = current.lessons.toMutableList()
        val existingIdx = mutable.indexOfFirst { it.category == category && it.patternCode == patternCode }
        val saved = if (existingIdx >= 0) {
            val prev = mutable[existingIdx]
            prev.copy(
                lessonText = lessonText,
                hitCount = prev.hitCount + 1,
                updatedAtMs = System.currentTimeMillis(),
            ).also { mutable[existingIdx] = it }
        } else {
            HarnessLesson(
                category = category,
                patternCode = patternCode,
                lessonText = lessonText,
            ).also { mutable.add(0, it) }
        }

        val trimmed = mutable
            .sortedByDescending { it.updatedAtMs }
            .take(MAX_LESSONS)
        val next = current.copy(
            lessons = trimmed,
            totalOptimizations = current.totalOptimizations + 1,
        )
        _state.value = next
        saveToDisk(next)
        return saved
    }

    fun resetLessons() {
        val next = HarnessState(lessons = emptyList(), totalOptimizations = 0, enabled = _state.value.enabled)
        _state.value = next
        saveToDisk(next)
    }

    private fun saveToDisk(state: HarnessState) {
        runCatching {
            val arr = JSONArray()
            state.lessons.forEach { l ->
                arr.put(
                    JSONObject().apply {
                        put("id", l.id)
                        put("category", l.category)
                        put("patternCode", l.patternCode)
                        put("lessonText", l.lessonText)
                        put("hitCount", l.hitCount)
                        put("updatedAtMs", l.updatedAtMs)
                    }
                )
            }
            val root = JSONObject().apply {
                put("enabled", state.enabled)
                put("totalOptimizations", state.totalOptimizations)
                put("lessons", arr)
            }
            storeFile.writeText(root.toString())
        }
    }

    private fun loadFromDisk(): HarnessState {
        if (!storeFile.exists()) return HarnessState()
        return runCatching {
            val root = JSONObject(storeFile.readText())
            val arr = root.optJSONArray("lessons") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HarnessLesson(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            category = o.optString("category", "General"),
                            patternCode = o.optString("patternCode", "COORD"),
                            lessonText = o.optString("lessonText"),
                            hitCount = o.optInt("hitCount", 1),
                            updatedAtMs = o.optLong("updatedAtMs", 0L),
                        )
                    )
                }
            }.filter { it.lessonText.isNotBlank() }
            HarnessState(
                lessons = list,
                totalOptimizations = root.optInt("totalOptimizations", list.size),
                enabled = root.optBoolean("enabled", true),
            )
        }.getOrDefault(HarnessState())
    }
}
