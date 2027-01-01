package com.example.data

import java.text.Normalizer
import java.util.Locale

/**
 * Pure-Kotlin progressive memory runtime inspired by `agent-memory` (MIT):
 * - L0: Compact one-line abstract + source path + relevance score.
 * - L1: Structural outline (headings / key clauses) for cheap inspection.
 * - L2: Full text only loaded when the task requires deep evidence.
 * - Sleep-time consolidation: deduplicates near-identical memories and
 *   surfaces stale/redundant notes during background WorkManager rounds.
 */
data class MemoryIndexEntryL0(
    val sourceKind: String,   // "PROYECTO" | "BIBLIOTECA" | "MEMORIA" | "WIKI"
    val path: String,
    val abstractLine: String,
    val outlineL1: List<String>,
    val score: Double,
)

data class MemoryConsolidationReport(
    val totalScanned: Int = 0,
    val uniqueRetained: Int = 0,
    val duplicatesDetected: Int = 0,
    val duplicatePairs: List<Pair<String, String>> = emptyList(),
    val topThemes: List<String> = emptyList(),
    val executedAtMs: Long = 0L,
) {
    val summaryEs: String
        get() = if (totalScanned == 0) {
            "Sin recuerdos para consolidar aún."
        } else if (duplicatesDetected == 0) {
            "$uniqueRetained recuerdos únicos revisados · memoria limpia y sin duplicados."
        } else {
            "$totalScanned revisados · $duplicatesDetected posible(s) duplicado(s) detectado(s) · $uniqueRetained temas base."
        }
}

data class MemoryContradiction(
    val topicTokens: List<String>,
    val memoryA: String,
    val memoryB: String,
    val reasonEs: String,
)

object AgentMemoryRuntime {

    private val stopWords = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "en",
        "con", "sin", "por", "para", "sobre", "entre", "como", "que", "este", "esta",
        "estos", "estas", "todo", "toda", "todos", "todas", "pero", "porque", "cuando",
        "donde", "mas", "menos", "muy", "the", "and", "for", "with", "from", "that", "this",
    )

    /**
     * Builds a ranked L0/L1 progressive index across local sources so the Triad
     * inspects compact abstracts first instead of pasting entire documents.
     */
    fun buildProgressiveIndex(
        query: String,
        projects: List<ProjectPage>,
        libraryDocs: List<LibraryDocument>,
        memories: List<String>,
        wikiArticles: List<LocalWikiArticle>,
        limit: Int = 10,
    ): List<MemoryIndexEntryL0> {
        val qTokens = tokenize(query).toSet()
        val entries = mutableListOf<MemoryIndexEntryL0>()

        projects.forEach { p ->
            val score = scoreMatch(qTokens, p.title, p.tags.joinToString(" "), p.content.take(1_200))
            if (score > 0.0 || qTokens.isEmpty()) {
                entries.add(
                    MemoryIndexEntryL0(
                        sourceKind = "PROYECTO",
                        path = "proyectos/${slug(p.title)}.md",
                        abstractLine = firstMeaningfulLine(p.content, fallback = p.title),
                        outlineL1 = extractOutlineL1(p.content),
                        score = score,
                    )
                )
            }
        }

        libraryDocs.forEach { d ->
            val score = scoreMatch(qTokens, d.title, d.fileName, d.content.take(1_500))
            if (score > 0.0 || qTokens.isEmpty()) {
                entries.add(
                    MemoryIndexEntryL0(
                        sourceKind = "BIBLIOTECA",
                        path = "biblioteca/${slug(d.title)}.md",
                        abstractLine = firstMeaningfulLine(d.content, fallback = d.fileName.ifBlank { d.title }),
                        outlineL1 = extractOutlineL1(d.content),
                        score = score,
                    )
                )
            }
        }

        memories.forEachIndexed { idx, mem ->
            val score = scoreMatch(qTokens, mem, "", "")
            if (score > 0.0) {
                val head = mem.substringBefore(":").take(48)
                entries.add(
                    MemoryIndexEntryL0(
                        sourceKind = "MEMORIA",
                        path = "memoria/recuerdo_${idx + 1}_${slug(head)}.md",
                        abstractLine = mem.replace("\n", " ").take(120),
                        outlineL1 = emptyList(),
                        score = score + 0.25,
                    )
                )
            }
        }

        wikiArticles.forEach { w ->
            val score = scoreMatch(qTokens, w.title, w.summary, w.body.take(800))
            if (score > 0.0) {
                entries.add(
                    MemoryIndexEntryL0(
                        sourceKind = "WIKI",
                        path = "wiki/${slug(w.title)}.md",
                        abstractLine = w.summary.ifBlank { w.body }.replace("\n", " ").take(120),
                        outlineL1 = extractOutlineL1(w.body),
                        score = score,
                    )
                )
            }
        }

        return entries
            .sortedByDescending { it.score }
            .take(limit)
    }

    /**
     * Read-only sleep-time consolidation pass: scans active memories for
     * near-duplicate pairs (token Jaccard >= 0.72) and extracts top themes
     * without deleting any user-authored record silently.
     */
    fun consolidateSleepTime(memories: List<String>): MemoryConsolidationReport {
        val cleaned = memories.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) {
            return MemoryConsolidationReport(executedAtMs = System.currentTimeMillis())
        }

        val tokenSets = cleaned.map { tokenize(it).toSet() }
        val duplicateIndices = mutableSetOf<Int>()
        val pairs = mutableListOf<Pair<String, String>>()

        for (i in cleaned.indices) {
            if (i in duplicateIndices) continue
            for (j in i + 1 until cleaned.size) {
                if (j in duplicateIndices) continue
                val sim = jaccard(tokenSets[i], tokenSets[j])
                if (sim >= 0.72) {
                    duplicateIndices.add(j)
                    if (pairs.size < 6) {
                        pairs.add(cleaned[i].take(48) to cleaned[j].take(48))
                    }
                }
            }
        }

        val freq = mutableMapOf<String, Int>()
        tokenSets.forEach { set ->
            set.forEach { tok -> freq[tok] = (freq[tok] ?: 0) + 1 }
        }
        val topThemes = freq.entries
            .filter { it.value >= 2 && it.key.length >= 4 }
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key }

        return MemoryConsolidationReport(
            totalScanned = cleaned.size,
            uniqueRetained = cleaned.size - duplicateIndices.size,
            duplicatesDetected = duplicateIndices.size,
            duplicatePairs = pairs,
            topThemes = topThemes,
            executedAtMs = System.currentTimeMillis(),
        )
    }

    private val yearRegex = Regex("""\b(1\d{3}|20\d{2})\b""")
    private val negationTokens = setOf("no", "nunca", "jamas", "sin", "descartado", "cancelado", "falso", "never", "not")

    /**
     * Heuristic contradiction scanner: flags pairs of memories sharing topic tokens
     * that conflict on years/dates or explicit polarity (affirmative vs negation).
     * Never deletes or overwrites memories automatically.
     */
    fun detectPotentialContradictions(memories: List<String>, maxFindings: Int = 8): List<MemoryContradiction> {
        val cleaned = memories.map { it.trim() }.filter { it.length >= 10 }
        val findings = mutableListOf<MemoryContradiction>()
        val tokenSets = cleaned.map { tokenize(it).toSet() }
        val yearSets = cleaned.map { m -> yearRegex.findAll(m).map { it.value }.toSet() }
        val hasNeg = cleaned.map { m ->
            normalize(m).split(Regex("[^a-z0-9]+")).any { it in negationTokens }
        }

        for (i in cleaned.indices) {
            if (findings.size >= maxFindings) break
            for (j in i + 1 until cleaned.size) {
                if (findings.size >= maxFindings) break
                val shared = tokenSets[i].intersect(tokenSets[j]).filter { it.length >= 4 }
                if (shared.size < 2) continue
                val yearsA = yearSets[i]
                val yearsB = yearSets[j]
                val conflictingYears = yearsA.isNotEmpty() && yearsB.isNotEmpty() && yearsA.intersect(yearsB).isEmpty()
                val conflictingPolarity = hasNeg[i] != hasNeg[j] && shared.size >= 3
                if (conflictingYears) {
                    findings.add(
                        MemoryContradiction(
                            topicTokens = shared.take(4),
                            memoryA = cleaned[i].take(110),
                            memoryB = cleaned[j].take(110),
                            reasonEs = "Fechas distintas sobre el mismo tema (${yearsA.joinToString()} vs ${yearsB.joinToString()}).",
                        )
                    )
                } else if (conflictingPolarity) {
                    findings.add(
                        MemoryContradiction(
                            topicTokens = shared.take(4),
                            memoryA = cleaned[i].take(110),
                            memoryB = cleaned[j].take(110),
                            reasonEs = "Posible polaridad opuesta (afirmación vs negación) sobre ${shared.take(2).joinToString(", ")}.",
                        )
                    )
                }
            }
        }
        return findings
    }

    private fun extractOutlineL1(raw: String): List<String> {
        return raw.lines()
            .map { it.trim() }
            .filter { it.startsWith("#") || (it.length in 6..58 && it.endsWith(":")) }
            .map { it.trimStart('#', ' ').trimEnd(':') }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
    }

    private fun firstMeaningfulLine(raw: String, fallback: String): String {
        val line = raw.lines()
            .map { it.replace(Regex("[#*`]+"), "").trim() }
            .firstOrNull { it.length >= 12 }
        return (line ?: fallback).take(125)
    }

    private fun scoreMatch(qTokens: Set<String>, title: String, meta: String, body: String): Double {
        if (qTokens.isEmpty()) return 0.5
        val titleToks = tokenize(title).toSet()
        val metaToks = tokenize(meta).toSet()
        val bodyToks = tokenize(body).toSet()
        var score = 0.0
        qTokens.forEach { t ->
            if (t in titleToks) score += 3.0
            else if (t in metaToks) score += 1.6
            else if (t in bodyToks) score += 0.8
        }
        return score
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union == 0.0) 0.0 else inter / union
    }

    private fun slug(raw: String): String {
        return normalize(raw).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(28).ifBlank { "nota" }
    }

    private fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun tokenize(raw: String): List<String> {
        return normalize(raw)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()
    }
}
