package com.example.data

import java.text.Normalizer
import java.util.Locale

/**
 * Pure-Kotlin lightweight entity & concept graph inspired by
 * `HKUDS/LightRAG` (MIT) and `microsoft/graphrag` (MIT).
 *
 * Links concepts across Enoc's three local organs (Projects, Library Documents,
 * Local Wikipedia) so global questions ("¿qué conecta todos mis documentos?")
 * get high-signal relational context without needing a vector DB or cloud server.
 */
data class LightRagNode(
    val concept: String,
    val frequency: Int,
    val sources: Set<String>, // "Proyecto", "Biblioteca", "Wiki"
    val linkedTitles: Set<String>,
)

data class LightRagEdge(
    val from: String,
    val to: String,
    val weight: Int,
)

data class LightRagGraphSnapshot(
    val topNodes: List<LightRagNode> = emptyList(),
    val topEdges: List<LightRagEdge> = emptyList(),
    val totalDocumentsIndexed: Int = 0,
    val crossSourceBridges: Int = 0,
) {
    fun buildPromptContext(maxConcepts: Int = 8): String {
        if (topNodes.isEmpty()) return ""
        val hubs = topNodes.take(maxConcepts).joinToString("; ") { node ->
            val src = node.sources.joinToString("+")
            "${node.concept} ($src, ${node.frequency}×)"
        }
        val links = topEdges.take(6).joinToString("; ") { "${it.from}⇄${it.to}" }
        return buildString {
            append("[Grafo LightRAG Local · $totalDocumentsIndexed fuentes · $crossSourceBridges puentes]: ")
            append("Conceptos eje: $hubs.")
            if (links.isNotBlank()) append(" Relaciones: $links.")
        }
    }
}

object LightRagGraphEngine {

    private val stopWords = setOf(
        "para", "como", "sobre", "entre", "desde", "hasta", "donde", "cuando", "quien",
        "cual", "estos", "estas", "todos", "todas", "pero", "sino", "porque", "aunque",
        "puede", "pueden", "tiene", "tienen", "hacer", "cada", "solo", "mas", "menos",
        "esta", "este", "esos", "esas", "unos", "unas", "aqui", "alli", "ahora", "antes",
        "luego", "otro", "otra", "otros", "otras", "muy", "bien", "algo", "nada", "todo",
        "with", "from", "that", "this", "have", "been", "will", "into", "about", "what",
        "when", "where", "which", "their", "there", "these", "those", "your", "more",
        "than", "also", "just", "over", "such", "only", "most", "some", "does", "used",
    )

    fun buildGraph(
        projects: List<ProjectPage>,
        libraryDocs: List<LibraryDocument>,
        wikiArticles: List<LocalWikiArticle>,
    ): LightRagGraphSnapshot {
        val docs = mutableListOf<Triple<String, String, List<String>>>() // sourceLabel, title, topTokens

        projects.take(40).forEach { p ->
            val text = "${p.title} ${p.tags.joinToString(" ")} ${p.content}"
            val tokens = extractKeywords(text, 12)
            if (tokens.isNotEmpty()) docs += Triple("Proyecto", p.title.take(36), tokens)
        }
        libraryDocs.take(50).forEach { d ->
            val text = "${d.fileName} ${d.content.take(3500)}"
            val tokens = extractKeywords(text, 14)
            if (tokens.isNotEmpty()) docs += Triple("Biblioteca", d.fileName.take(36), tokens)
        }
        wikiArticles.take(50).forEach { w ->
            val text = "${w.title} ${w.summary} ${w.body.take(1800)}"
            val tokens = extractKeywords(text, 12)
            if (tokens.isNotEmpty()) docs += Triple("Wiki", w.title.take(36), tokens)
        }

        if (docs.isEmpty()) return LightRagGraphSnapshot()

        val freq = mutableMapOf<String, Int>()
        val nodeSources = mutableMapOf<String, MutableSet<String>>()
        val nodeTitles = mutableMapOf<String, MutableSet<String>>()
        val edgeWeights = mutableMapOf<Pair<String, String>, Int>()

        docs.forEach { (sourceLabel, title, tokens) ->
            val unique = tokens.distinct()
            tokens.forEach { tok ->
                freq[tok] = (freq[tok] ?: 0) + 1
                nodeSources.getOrPut(tok) { mutableSetOf() }.add(sourceLabel)
                nodeTitles.getOrPut(tok) { mutableSetOf() }.add(title)
            }
            for (i in unique.indices) {
                for (j in i + 1 until minOf(unique.size, i + 6)) {
                    val a = unique[i]
                    val b = unique[j]
                    val key = if (a <= b) a to b else b to a
                    edgeWeights[key] = (edgeWeights[key] ?: 0) + 1
                }
            }
        }

        val topNodes = freq.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { (nodeSources[it.key]?.size ?: 0) > 1 }
                    .thenByDescending { it.value * (nodeSources[it.key]?.size ?: 1) }
            )
            .take(18)
            .map { (term, count) ->
                LightRagNode(
                    concept = term.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                    frequency = count,
                    sources = nodeSources[term].orEmpty(),
                    linkedTitles = nodeTitles[term].orEmpty().take(5).toSet(),
                )
            }

        val topEdges = edgeWeights.entries
            .filter { it.value >= 1 }
            .sortedByDescending { it.value }
            .take(14)
            .map { (pair, w) ->
                LightRagEdge(
                    from = pair.first.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                    to = pair.second.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                    weight = w,
                )
            }

        val bridges = nodeSources.count { it.value.size >= 2 }

        return LightRagGraphSnapshot(
            topNodes = topNodes,
            topEdges = topEdges,
            totalDocumentsIndexed = docs.size,
            crossSourceBridges = bridges,
        )
    }

    private fun extractKeywords(raw: String, maxTokens: Int): List<String> {
        val norm = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
        val counts = mutableMapOf<String, Int>()
        norm.split(Regex("""\s+""")).forEach { token ->
            if (token.length in 4..20 && token !in stopWords && !token.all { it.isDigit() }) {
                counts[token] = (counts[token] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .take(maxTokens)
            .map { it.key }
    }
}
