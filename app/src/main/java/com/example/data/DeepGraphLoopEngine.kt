package com.example.data

/**
 * Pure-Kotlin 5-step research loop inspired by `billion-token-one-task/Deepgraph` (MIT):
 *   1. Leer (Read)       — gathers claims & fragments across active local stores.
 *   2. Mapear (Map)      — builds the cross-source LightRAG evidence graph.
 *   3. Preguntar (Ask)   — detects structural open questions WITHOUT calling an LLM.
 *   4. Verificar (Test)  — checks citation density and multi-source corroboration.
 *   5. Juzgar (Judge)    — emits an audited verdict (Respaldado / Parcial / Hueco).
 */
data class DeepGraphStep(
    val number: Int,
    val label: String,
    val detail: String,
)

data class DeepGraphReport(
    val steps: List<DeepGraphStep>,
    val openQuestions: List<String>,
    val verdict: String,
    val confidencePercent: Int,
) {
    fun toMarkdownSection(): String = buildString {
        appendLine("### Ciclo DeepGraph (5 pasos · Veredicto: $verdict · $confidencePercent%)")
        steps.forEach { step ->
            appendLine("- **${step.number}. ${step.label}:** ${step.detail}")
        }
        if (openQuestions.isNotEmpty()) {
            appendLine()
            appendLine("**Preguntas abiertas detectadas (sin LLM):**")
            openQuestions.forEach { q ->
                appendLine("- ¿$q?")
            }
        }
    }.trim()
}

object DeepGraphLoopEngine {

    fun runFiveStepLoop(
        query: String,
        analysis: LocalTriadAnalysis,
        graph: LightRagGraphSnapshot,
    ): DeepGraphReport {
        val sourcesConsulted = buildList {
            if (analysis.projectHits.isNotEmpty()) add("Proyectos (${analysis.projectHits.size})")
            if (analysis.libraryHits.isNotEmpty()) add("Biblioteca (${analysis.libraryHits.size})")
            if (analysis.wikiHits.isNotEmpty()) add("Wiki (${analysis.wikiHits.size})")
        }

        // Step 1: Read
        val readDetail = if (analysis.totalHits == 0) {
            "0 fragmentos coincidentes para «${query.take(56)}»."
        } else {
            "${analysis.totalHits} fragmentos leídos en ${sourcesConsulted.joinToString(", ")}."
        }

        // Step 2: Map evidence graph
        val mapDetail = "${graph.topNodes.size} conceptos clave, ${graph.crossSourceBridges} puente(s) entre secciones."

        // Step 3: Ask structural open questions (zero-LLM gap detector)
        val unbridgedHubs = graph.topNodes
            .filter { it.sources.size == 1 && it.frequency >= 2 }
            .take(3)
        val openQuestions = buildList {
            unbridgedHubs.forEach { node ->
                val presentIn = node.sources.firstOrNull().orEmpty()
                add("Cómo se relaciona «${node.concept}» (solo en $presentIn) con el resto de tus secciones")
            }
            if (analysis.projectHits.isNotEmpty() && analysis.libraryHits.isEmpty()) {
                add("Hay documentos en Biblioteca Viva que respalden o actualicen este proyecto")
            }
            if (analysis.wikiHits.isEmpty() && analysis.totalHits > 0) {
                add("Conviene descargar artículos de Wikipedia Local sobre este tema para contrastar")
            }
            if (analysis.coverageGapNote != null && size < 4) {
                add(analysis.coverageGapNote.trimEnd('.', '?', ' '))
            }
        }.distinct().take(4)
        val askDetail = if (openQuestions.isEmpty()) {
            "No se detectaron vacíos estructurales evidentes."
        } else {
            "${openQuestions.size} pregunta(s) abierta(s) identificada(s) por estructura del grafo."
        }

        // Step 4: Test corroboration & citation ratio
        val sourceDiversity = sourcesConsulted.size
        val citationPct = (analysis.verifiedCitationRatio * 100f).toInt().coerceIn(0, 100)
        val testDetail = "Citas verificadas: $citationPct% · Diversidad de fuentes: $sourceDiversity/3."

        // Step 5: Judge verdict
        val confidence = when {
            analysis.totalHits == 0 -> 10
            sourceDiversity >= 3 && graph.crossSourceBridges >= 2 -> (78 + (citationPct / 5)).coerceAtMost(98)
            sourceDiversity >= 2 -> (56 + (citationPct / 4)).coerceAtMost(84)
            else -> (30 + (citationPct / 3)).coerceAtMost(62)
        }
        val verdict = when {
            confidence >= 75 -> "Respaldo sólido cruzado"
            confidence >= 48 -> "Evidencia parcial"
            else -> "Hueco de información local"
        }
        val judgeDetail = "$verdict ($confidence% de respaldo estructural en dispositivo)."

        val steps = listOf(
            DeepGraphStep(1, "Leer", readDetail),
            DeepGraphStep(2, "Mapear grafo", mapDetail),
            DeepGraphStep(3, "Preguntar (sin LLM)", askDetail),
            DeepGraphStep(4, "Verificar", testDetail),
            DeepGraphStep(5, "Juzgar", judgeDetail),
        )

        return DeepGraphReport(
            steps = steps,
            openQuestions = openQuestions,
            verdict = verdict,
            confidencePercent = confidence,
        )
    }
}
