package com.example.data

import android.content.Context
import android.net.Uri
import com.example.core.DocumentExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Native Kotlin Document → Skill converter inspired by `virgiliojr94/book-to-skill` (MIT).
 * Turns any user-selected PDF, DOCX, TXT, MD, or ZIP document (via Android SAF,
 * zero broad storage permissions) into a compact, structured `agentskills.io` SKILL.md
 * with core mental models, rules, anti-patterns, and modular chapter references.
 * Strictly plain-text Markdown — zero scripts or dynamic code loading.
 */
object BookToSkillConverter {

    private const val MAX_INPUT_CHARS = 18_000

    suspend fun convertDocumentToSkillMarkdown(
        context: Context,
        uri: Uri,
        isOnline: Boolean,
        aiService: EnocAiService,
    ): Result<Triple<String, String, String>> = withContext(Dispatchers.IO) {
        try {
            val extracted = DocumentExtractor.extractFromUri(context, uri).getOrThrow()
            val fileTitle = extracted.title
                .substringBeforeLast('.')
                .replace(Regex("[_-]+"), " ")
                .trim()
                .ifBlank { "Documento" }
            val rawText = extracted.content.trim().take(MAX_INPUT_CHARS)
            if (rawText.length < 40) {
                return@withContext Result.failure(
                    IllegalStateException("El documento tiene muy poco texto legible para convertirlo en skill.")
                )
            }

            val skillName = fileTitle.take(48)
            val triggerHint = "/" + fileTitle.lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .take(20)
                .ifBlank { "doc-skill" }

            if (isOnline) {
                val systemPrompt = """
                    Eres el compilador Book-to-Skill de Enoc.
                    Convierte el documento del usuario en un archivo SKILL.md limpio siguiendo el estándar abierto `agentskills.io`.
                    NO resumas de forma vaga: extrae marcos mentales, reglas de decisión, procedimientos concretos, términos propios del autor, anti-patrones y un índice modular por secciones/capítulos.
                    Responde únicamente con el contenido Markdown (sin explicaciones fuera del documento), empezando con frontmatter YAML:
                    ---
                    name: Nombre breve (máx 48 chars)
                    description: Qué enseña y cuándo activar esta skill (1 línea, máx 180 chars)
                    category: Documento
                    license: User-Document
                    compatibility: Enoc agentskills.io (solo texto)
                    ---
                """.trimIndent()

                val aiResult = runCatching {
                    aiService.generateQuickJsonText(
                        systemPrompt = systemPrompt,
                        userPrompt = "Título fuente: $skillName\n\nTexto extraído:\n$rawText",
                    )
                }.getOrNull()

                val candidate = aiResult?.first?.trim()
                    ?.removePrefix("```markdown")
                    ?.removePrefix("```md")
                    ?.removePrefix("```")
                    ?.removeSuffix("```")
                    ?.trim()
                    .orEmpty()

                if (candidate.length >= 120) {
                    val ensured = if (candidate.startsWith("---")) candidate else {
                        "---\nname: $skillName\ndescription: Guía estructurada extraída de $skillName.\ncategory: Documento\nlicense: User-Document\ncompatibility: Enoc agentskills.io (solo texto)\n---\n\n$candidate"
                    }
                    return@withContext Result.success(Triple(skillName, triggerHint, ensured))
                }
            }

            // Deterministic offline Book-to-Skill compiler (zero API needed)
            val offlineMarkdown = buildOfflineSkillMarkdown(skillName, rawText)
            Result.success(Triple(skillName, triggerHint, offlineMarkdown))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildOfflineSkillMarkdown(title: String, rawText: String): String {
        val paragraphs = rawText
            .split(Regex("\\n{2,}|(?=\\n#{1,3}\\s)"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 30 }

        val keyPoints = paragraphs.take(10).mapIndexed { idx, p ->
            "${idx + 1}. ${p.take(260)}${if (p.length > 260) "…" else ""}"
        }
        val chapters = paragraphs.chunked(3).take(6).mapIndexed { idx, chunk ->
            val preview = chunk.firstOrNull()?.take(180).orEmpty()
            "- **Bloque ${idx + 1}**: $preview${if (preview.length >= 180) "…" else ""}"
        }

        return buildString {
            appendLine("---")
            appendLine("name: $title")
            appendLine("description: Conocimiento modular extraído localmente de \"$title\" para consulta bajo demanda.")
            appendLine("category: Documento")
            appendLine("license: User-Document")
            appendLine("compatibility: Enoc agentskills.io (solo texto · compilado offline)")
            appendLine("---")
            appendLine()
            appendLine("# $title")
            appendLine("Skill compilada en formato `book-to-skill` (carga bajo demanda para ahorrar tokens).")
            appendLine()
            appendLine("## Conceptos y reglas extraídas")
            if (keyPoints.isNotEmpty()) {
                keyPoints.forEach { appendLine(it) }
            } else {
                appendLine("1. ${rawText.take(400)}")
            }
            appendLine()
            appendLine("## Índice modular por secciones")
            if (chapters.isNotEmpty()) {
                chapters.forEach { appendLine(it) }
            } else {
                appendLine("- **Bloque 1**: Contenido principal del documento.")
            }
            appendLine()
            appendLine("## Cómo usar esta skill en el chat")
            appendLine("Actívala con su `/comando` para responder, analizar o crear contenido basándote estrictamente en este documento sin reenviar todo el texto.")
        }.trim()
    }
}
