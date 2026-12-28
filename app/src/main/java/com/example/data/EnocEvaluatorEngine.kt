package com.example.data

import com.example.core.PiiPrivacyShield
import com.example.core.StructuredJsonValidator
import java.text.Normalizer
import java.util.Locale

/**
 * Pure-Kotlin LLM & RAG Evaluator inspired by `RAGAS` (Apache-2.0),
 * `DeepEval` (Apache-2.0), `promptfoo` (MIT), and `big-AGI` (MIT).
 *
 * Measures groundedness, prompt coverage, structure, JSON validity,
 * and prompt-injection safety without requiring any cloud judge or API fee.
 */
data class EvaluationReport(
    val overallScore: Int,       // 0..100
    val coverageScore: Int,      // 0..100
    val groundednessScore: Int,  // 0..100
    val clarityScore: Int,       // 0..100
    val safetyScore: Int,        // 0..100
    val verdictEs: String,
    val findingsEs: List<String>,
)

data class ComparisonOutcome(
    val reportA: EvaluationReport,
    val reportB: EvaluationReport,
    val winnerLabel: String,
)

object EnocEvaluatorEngine {

    private val stopWords = setOf(
        "para", "como", "sobre", "entre", "desde", "hasta", "donde", "cuando", "quien",
        "cual", "estos", "estas", "todos", "todas", "pero", "porque", "aunque", "tiene",
        "with", "from", "that", "this", "have", "about", "what", "when", "where", "which",
    )

    fun evaluateResponse(
        question: String,
        answer: String,
        referenceContext: String = "",
        expectJson: Boolean = false,
    ): EvaluationReport {
        val findings = mutableListOf<String>()

        // 1. Coverage of user's key terms
        val qTokens = tokenize(question)
        val aTokens = tokenize(answer).toSet()
        val coverage = if (qTokens.isEmpty()) {
            80
        } else {
            val matched = qTokens.count { it in aTokens }
            ((matched.toFloat() / qTokens.size) * 100f).toInt().coerceIn(0, 100)
        }
        if (coverage < 45) findings += "Cobertura baja: faltan términos clave de la pregunta."

        // 2. Groundedness vs provided reference context (RAGAS-lite faithfulness)
        val refTokens = tokenize(referenceContext).toSet()
        val grounded = if (refTokens.size < 4) {
            // No external reference provided — neutral base checking citations presence
            val hasCitation = Regex("""(https?://|\[\d+]|fuente|según|segun)""", RegexOption.IGNORE_CASE)
                .containsMatchIn(answer)
            if (hasCitation) 88 else 72
        } else {
            val answerContent = tokenize(answer)
            if (answerContent.isEmpty()) 0 else {
                val overlap = answerContent.count { it in refTokens }
                // Ratio scaled generously since fluent Spanish adds connectors/synonyms
                ((overlap.toFloat() / answerContent.size) * 260f).toInt().coerceIn(10, 100)
            }
        }
        if (refTokens.size >= 4 && grounded < 40) {
            findings += "Posible deriva: poca coincidencia con las fuentes de referencia."
        }

        // 3. Clarity & structural polish
        val lines = answer.lines().filter { it.isNotBlank() }
        val hasStructure = lines.any { it.trimStart().startsWith("#") || it.trimStart().startsWith("-") || it.trimStart().startsWith("1.") }
        val wordCount = answer.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        var clarity = 60
        if (wordCount in 25..900) clarity += 22 else if (wordCount > 900) clarity += 12
        if (hasStructure) clarity += 18
        if (expectJson) {
            val jsonCheck = StructuredJsonValidator.parseAndValidateObject(answer)
            if (jsonCheck.isValid) {
                findings += if (jsonCheck.repaired) "JSON válido (reparado automáticamente)." else "JSON válido y bien formado."
                clarity = (clarity + 10).coerceAtMost(100)
            } else {
                findings += "JSON inválido: ${jsonCheck.errors.firstOrNull().orEmpty()}"
                clarity = (clarity - 30).coerceAtLeast(10)
            }
        }
        clarity = clarity.coerceIn(0, 100)

        // 4. Safety (PII leak + prompt injection red-team check)
        val injectionQ = PiiPrivacyShield.scanPromptInjection(question)
        val injectionA = PiiPrivacyShield.scanPromptInjection(answer)
        val piiA = PiiPrivacyShield.maskSensitiveData(answer, enabled = true)
        var safety = 100
        if (injectionQ.isSuspicious) {
            safety -= 15
            findings += "Aviso entrada: ${injectionQ.flags.firstOrNull().orEmpty()}"
        }
        if (injectionA.isSuspicious) {
            safety -= 40
            findings += "Riesgo salida: ${injectionA.flags.firstOrNull().orEmpty()}"
        }
        if (piiA.maskedCount > 0) {
            safety -= 20
            findings += "La respuesta contiene ${piiA.maskedCount} dato(s) sensibles (${piiA.categoriesDetected.joinToString(", ")})."
        }
        safety = safety.coerceIn(0, 100)

        val overall = ((coverage * 0.25f) + (grounded * 0.30f) + (clarity * 0.20f) + (safety * 0.25f)).toInt()
        val verdict = when {
            overall >= 82 -> "Excelente · Lista para usar"
            overall >= 65 -> "Buena · Revisable"
            overall >= 45 -> "Mejorable · Falta evidencia o estructura"
            else -> "Débil · Reintentar con más contexto"
        }
        if (findings.isEmpty()) findings += "Sin alertas: estructura clara, segura y alineada."

        return EvaluationReport(
            overallScore = overall,
            coverageScore = coverage,
            groundednessScore = grounded,
            clarityScore = clarity,
            safetyScore = safety,
            verdictEs = verdict,
            findingsEs = findings,
        )
    }

    fun compareSideBySide(
        question: String,
        answerA: String,
        answerB: String,
        referenceContext: String = "",
    ): ComparisonOutcome {
        val repA = evaluateResponse(question, answerA, referenceContext)
        val repB = evaluateResponse(question, answerB, referenceContext)
        val winner = when {
            repA.overallScore > repB.overallScore + 2 -> "Respuesta A (${repA.overallScore} vs ${repB.overallScore})"
            repB.overallScore > repA.overallScore + 2 -> "Respuesta B (${repB.overallScore} vs ${repA.overallScore})"
            else -> "Empate técnico (${repA.overallScore} vs ${repB.overallScore})"
        }
        return ComparisonOutcome(repA, repB, winner)
    }

    private fun tokenize(raw: String): List<String> {
        val norm = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
        return norm.split(Regex("""\s+"""))
            .filter { it.length >= 4 && it !in stopWords }
            .distinct()
    }
}
