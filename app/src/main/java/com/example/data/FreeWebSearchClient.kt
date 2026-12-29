package com.example.data

import android.util.Log
import com.example.core.DocumentExtractor
import com.example.core.SecretKeyResolver
import com.example.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "FreeWebSearchClient"
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

data class WebSearchHit(
    val title: String,
    val url: String,
    val snippet: String,
    val engine: String = "Web",
)

data class WebSearchOutcome(
    val queryUsed: String,
    val hits: List<WebSearchHit>,
    val enginesUsed: List<String>,
)

data class DeepResearchRead(
    val title: String,
    val url: String,
    val engine: String,
    val excerpt: String,
)

data class DeepResearchOutcome(
    val topic: String,
    val subQueries: List<String>,
    val hits: List<WebSearchHit>,
    val reads: List<DeepResearchRead>,
    val enginesUsed: List<String>,
)

/**
 * Unified Multi-Source Web Search Engine for Enoc:
 * 1) Extracts 3-5 clean high-signal keywords from any natural prompt + attachment hints.
 * 2) Runs optional free-tier Web Search APIs (Tavily, Brave Search, Serper) when configured via AI Studio Secrets.
 * 3) Runs a zero-key, zero-quota open cascade in parallel:
 *    Google News RSS + Curated RSS Feeds + Wikipedia + Wikidata + DuckDuckGo Lite/HTML + Public SearXNG +
 *    Hacker News Algolia + arXiv + Semantic Scholar + OpenAlex + Crossref REST + PubMed E-utilities.
 * 4) Deep Research upgrades live reading via Jina Reader (r.jina.ai) with Wikipedia REST & HTML fallback.
 */
class FreeWebSearchClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .writeTimeout(7, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Per-engine / per-instance cooldown map so busy or blocked sources are skipped immediately
    private val cooldownUntil = ConcurrentHashMap<String, Long>()

    @Volatile
    var customSearxngUrl: String = ""

    private val searxngInstances = listOf(
        "https://searx.be",
        "https://searx.tiekoetter.com",
        "https://priv.au",
        "https://paulgo.io",
        "https://search.sapti.me",
    )

    private val stopWords = setOf(
        // Spanish conversational / filler words
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "en", "con", "sin",
        "por", "para", "sobre", "acerca", "entre", "hacia", "desde", "hasta", "como", "cual", "cuales",
        "donde", "cuando", "quien", "quienes", "que", "cuyo", "este", "esta", "estos", "estas", "ese",
        "esa", "esos", "esas", "aquel", "aquella", "todo", "toda", "todos", "todas", "mas", "menos",
        "muy", "tambien", "pero", "sino", "porque", "aunque", "mientras", "durante", "segun", "favor",
        "hola", "enoc", "dime", "dame", "puedes", "puede", "quiero", "necesito", "buscame", "busca",
        "buscar", "investiga", "investigar", "analiza", "analizame", "analizar", "crea", "creame",
        "genera", "generame", "elabora", "hazme", "redacta", "resume", "resumen", "explica", "explicame",
        "compara", "comparar", "comparacion", "comparaciones", "documento", "archivo", "informe",
        "reporte", "tema", "texto", "pdf", "zip", "imagen", "tus", "mis", "sus", "nos", "les", "me",
        "te", "se", "lo", "le", "si", "no", "ya", "aun", "hoy", "ahora", "aqui", "alli", "ser", "estar",
        "tener", "hacer", "hay", "son", "fue", "fueron", "sea", "sido", "tiene", "tienen", "nuevo",
        // English filler words
        "the", "and", "for", "with", "from", "about", "into", "that", "this", "these", "those", "what",
        "which", "where", "when", "who", "how", "why", "please", "tell", "give", "find", "search",
        "analyze", "analyse", "create", "generate", "make", "write", "summarize", "explain", "compare",
        "comparison", "document", "report", "file", "topic", "your", "have", "has", "been", "will",
        // Portuguese / French common stop words
        "com", "sem", "uma", "uns", "umas", "dos", "das", "nos", "nas", "pelo", "pela", "mais",
        "les", "des", "une", "dans", "pour", "avec", "sur", "par", "plus", "vous", "nous", "cette",
    )

    /**
     * Converts any natural user question (and optional attached filenames) into 3-5 clean,
     * high-signal search keywords suitable for web, news, encyclopedic, and academic engines.
     */
    fun extractSmartKeywords(
        rawPrompt: String,
        attachmentHints: List<String> = emptyList(),
        maxKeywords: Int = 5,
    ): String {
        val hintText = attachmentHints.joinToString(" ") { raw ->
            raw.substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
        }

        // Expand temporal references before stripping filler words ("este año" -> current year 2026)
        val currentYearStr = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
        val temporallyExpanded = "$hintText $rawPrompt"
            .replace(Regex("\\b(este año|este ano|this year|cette annee|cette année|año actual|current year)\\b", RegexOption.IGNORE_CASE), " $currentYearStr ")

        // Remove URLs and file bracket prefixes before tokenizing
        val stripped = temporallyExpanded
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("\\[(PDF|ZIP|IMAGE|DOCUMENT):[^]]*]", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[^\\p{L}\\p{N}\\s#+]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (stripped.isBlank()) return rawPrompt.trim().take(60)

        data class ScoredToken(val original: String, val norm: String, val score: Int, val order: Int)

        val seen = linkedMapOf<String, ScoredToken>()
        stripped.split(" ").forEachIndexed { idx, token ->
            val clean = token.trim()
            if (clean.length < 2) return@forEachIndexed
            val norm = normalizeForStopWord(clean)
            if (norm.length < 2 || norm in stopWords) return@forEachIndexed

            val isYear = Regex("^20\\d{2}$").matches(clean)
            val isAcronym = clean.length in 2..6 && clean.all { it.isUpperCase() || it.isDigit() }
            val isCapitalized = clean.first().isUpperCase() && idx > 0
            val fromHint = idx < hintText.split(Regex("\\s+")).count { it.isNotBlank() }

            var score = clean.length.coerceAtMost(10)
            if (isYear) score += 6
            if (isAcronym) score += 9
            if (isCapitalized) score += 7
            if (fromHint) score += 4

            val existing = seen[norm]
            if (existing == null) {
                seen[norm] = ScoredToken(clean, norm, score, idx)
            } else {
                // Repeated topical term gets boosted
                seen[norm] = existing.copy(score = existing.score + 5)
            }
        }

        val picked = seen.values
            .sortedWith(compareByDescending<ScoredToken> { it.score }.thenBy { it.order })
            .take(maxKeywords.coerceIn(3, 5))
            .sortedBy { it.order }
            .map { it.original }

        return if (picked.isNotEmpty()) {
            picked.joinToString(" ")
        } else {
            stripped.split(" ").filter { it.length >= 3 }.take(4).joinToString(" ").ifBlank { rawPrompt.take(60) }
        }
    }

    private fun normalizeForStopWord(word: String): String = word
        .lowercase()
        .replace('á', 'a')
        .replace('é', 'e')
        .replace('í', 'i')
        .replace('ó', 'o')
        .replace('ú', 'u')
        .replace('ü', 'u')
        .replace('ñ', 'n')
        .replace('ç', 'c')
        .replace('à', 'a')
        .replace('è', 'e')
        .replace('ê', 'e')
        .replace('ô', 'o')
        .replace('ã', 'a')
        .replace('õ', 'o')

    private fun isCooledDown(key: String): Boolean =
        (cooldownUntil[key] ?: 0L) > System.currentTimeMillis()

    private fun markCooldown(key: String, durationMs: Long = 120_000L) {
        cooldownUntil[key] = System.currentTimeMillis() + durationMs
    }

    /**
     * Unified search entry point: fuses configured free-tier APIs (Tavily, Brave, Serper) with
     * the keyless zero-cost open cascade (Google News RSS, Wikipedia/Wikidata, DuckDuckGo, SearXNG, arXiv, Semantic Scholar).
     */
    suspend fun searchUnified(
        rawQuery: String,
        language: AppLanguage,
        attachmentHints: List<String> = emptyList(),
        maxResults: Int = 8,
    ): WebSearchOutcome = withContext(Dispatchers.IO) {
        val compactQuery = extractSmartKeywords(rawQuery, attachmentHints, maxKeywords = 5)
        if (compactQuery.length < 2) {
            return@withContext WebSearchOutcome(compactQuery, emptyList(), emptyList())
        }

        val mergedHits = linkedMapOf<String, WebSearchHit>()
        val enginesUsed = linkedSetOf<String>()

        fun ingest(hits: List<WebSearchHit>) {
            hits.forEach { hit ->
                val normUrl = hit.url.trim().trimEnd('/').lowercase()
                if (normUrl.startsWith("http") && !mergedHits.containsKey(normUrl)) {
                    mergedHits[normUrl] = hit
                    enginesUsed.add(hit.engine)
                }
            }
        }

        coroutineScope {
            // Layer 1: Optional Free-Tier Web Search APIs (ultra-reliable when keys exist in AI Studio Secrets)
            val apiJobs = buildList {
                SecretKeyResolver.tavilyApiKey?.let { key ->
                    if (!isCooledDown("tavily")) {
                        add(async {
                            withTimeoutOrNull(7_000L) {
                                runCatching { searchTavily(compactQuery, key, 4) }
                                    .onFailure { Log.w(TAG, "Tavily skipped: ${it.localizedMessage}") }
                                    .getOrDefault(emptyList())
                            }.orEmpty()
                        })
                    }
                }
                SecretKeyResolver.braveSearchApiKey?.let { key ->
                    if (!isCooledDown("brave")) {
                        add(async {
                            withTimeoutOrNull(7_000L) {
                                runCatching { searchBrave(compactQuery, key, language, 4) }
                                    .onFailure { Log.w(TAG, "Brave skipped: ${it.localizedMessage}") }
                                    .getOrDefault(emptyList())
                            }.orEmpty()
                        })
                    }
                }
                SecretKeyResolver.serperApiKey?.let { key ->
                    if (!isCooledDown("serper")) {
                        add(async {
                            withTimeoutOrNull(7_000L) {
                                runCatching { searchSerper(compactQuery, key, language, 4) }
                                    .onFailure { Log.w(TAG, "Serper skipped: ${it.localizedMessage}") }
                                    .getOrDefault(emptyList())
                            }.orEmpty()
                        })
                    }
                }
            }

            // Layer 2: Zero-Key, Zero-Quota Open Web Cascade (runs in parallel with fast per-source timeouts)
            val newsJob = async {
                withTimeoutOrNull(5_500L) {
                    runCatching { searchGoogleNewsRss(compactQuery, language, 3) }
                        .onFailure { Log.w(TAG, "Google News RSS skipped: ${it.localizedMessage}") }
                        .getOrDefault(emptyList())
                }.orEmpty()
            }
            val rssJob = async {
                withTimeoutOrNull(5_500L) {
                    runCatching { searchCuratedRssFeeds(compactQuery, language, 3) }
                        .onFailure { Log.w(TAG, "RSS Feeds skipped: ${it.localizedMessage}") }
                        .getOrDefault(emptyList())
                }.orEmpty()
            }
            val hnJob = async {
                withTimeoutOrNull(5_000L) {
                    runCatching { searchHackerNewsAlgolia(compactQuery, 3) }
                        .onFailure { Log.w(TAG, "HN Algolia skipped: ${it.localizedMessage}") }
                        .getOrDefault(emptyList())
                }.orEmpty()
            }
            val wikiJob = async {
                withTimeoutOrNull(5_500L) {
                    val wiki = runCatching { searchWikipedia(compactQuery, language, 3) }
                        .onFailure { Log.w(TAG, "Wikipedia skipped: ${it.localizedMessage}") }
                        .getOrDefault(emptyList())
                    val wikidata = if (wiki.size < 2) {
                        runCatching { searchWikidata(compactQuery, language, 2) }
                            .onFailure { Log.w(TAG, "Wikidata skipped: ${it.localizedMessage}") }
                            .getOrDefault(emptyList())
                    } else emptyList()
                    wiki + wikidata
                }.orEmpty()
            }
            val ddgJob = async {
                withTimeoutOrNull(6_000L) {
                    runCatching { searchDuckDuckGoCascade(compactQuery, 3) }
                        .onFailure { Log.w(TAG, "DuckDuckGo skipped: ${it.localizedMessage}") }
                        .getOrDefault(emptyList())
                }.orEmpty()
            }
            val searxJob = async {
                withTimeoutOrNull(6_000L) {
                    runCatching { searchSearxngCascade(compactQuery, 3) }
                        .onFailure { Log.w(TAG, "SearXNG skipped: ${it.localizedMessage}") }
                        .getOrDefault(emptyList())
                }.orEmpty()
            }
            val academicJob = async {
                withTimeoutOrNull(6_500L) {
                    val arxivDeferred = async {
                        runCatching { searchArxiv(compactQuery, 2) }
                            .onFailure { Log.w(TAG, "arXiv skipped: ${it.localizedMessage}") }
                            .getOrDefault(emptyList())
                    }
                    val openAlexDeferred = async {
                        runCatching { searchOpenAlex(compactQuery, 2) }
                            .onFailure { Log.w(TAG, "OpenAlex skipped: ${it.localizedMessage}") }
                            .getOrDefault(emptyList())
                    }
                    val crossrefDeferred = async {
                        runCatching { searchCrossref(compactQuery, 2) }
                            .onFailure { Log.w(TAG, "Crossref skipped: ${it.localizedMessage}") }
                            .getOrDefault(emptyList())
                    }
                    val pubmedDeferred = async {
                        runCatching { searchPubMed(compactQuery, 2) }
                            .onFailure { Log.w(TAG, "PubMed skipped: ${it.localizedMessage}") }
                            .getOrDefault(emptyList())
                    }
                    val scholarDeferred = async {
                        runCatching { searchSemanticScholar(compactQuery, 2) }
                            .onFailure { Log.w(TAG, "Semantic Scholar skipped: ${it.localizedMessage}") }
                            .getOrDefault(emptyList())
                    }
                    arxivDeferred.await() +
                        openAlexDeferred.await() +
                        crossrefDeferred.await() +
                        pubmedDeferred.await() +
                        scholarDeferred.await()
                }.orEmpty()
            }

            // Priority ingestion: Free-tier APIs first, then SearXNG/DDG, News/RSS/HN, Wiki, Academic
            apiJobs.awaitAll().forEach { ingest(it) }
            ingest(searxJob.await())
            ingest(ddgJob.await())
            ingest(newsJob.await())
            ingest(rssJob.await())
            ingest(hnJob.await())
            ingest(wikiJob.await())
            ingest(academicJob.await())
        }

        // If primary 5-keyword pass returned fewer than 2 hits, run a concise 3-keyword fallback across News, Wiki, and DDG API
        if (mergedHits.size < 2) {
            val shorter = extractSmartKeywords(rawQuery, attachmentHints, maxKeywords = 3)
            if (shorter.length >= 2) {
                runCatching { searchGoogleNewsRss(shorter, language, 3) }.getOrNull()?.let { ingest(it) }
                runCatching { searchWikipedia(shorter, language, 3) }.getOrNull()?.let { ingest(it) }
                runCatching { searchDuckDuckGoInstantAnswer(shorter, 2) }.getOrNull()?.let { ingest(it) }
            }
        }

        WebSearchOutcome(
            queryUsed = compactQuery,
            hits = mergedHits.values.take(maxResults),
            enginesUsed = enginesUsed.toList(),
        )
    }

    // Backwards-compatible helper
    suspend fun search(
        query: String,
        language: AppLanguage,
        maxResults: Int = 6,
    ): List<WebSearchHit> = searchUnified(query, language, emptyList(), maxResults).hits

    /**
     * Zero-cost real-time Deep Research pipeline:
     *  1) Generates 3 complementary search angles (core topic, latest year news, analytical/academic).
     *  2) Queries all free web/news/wiki/academic engines in parallel and deduplicates up to 16 hits.
     *  3) Reads real-time content excerpts from up to 4 top readable URLs (Wikipedia API + lightweight HTML reader).
     */
    suspend fun deepResearch(
        rawTopic: String,
        language: AppLanguage,
        attachmentHints: List<String> = emptyList(),
        onProgress: (String) -> Unit = {},
    ): DeepResearchOutcome = withContext(Dispatchers.IO) {
        val coreKeywords = extractSmartKeywords(rawTopic, attachmentHints, maxKeywords = 5)
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
        val (newsWord, analysisWord) = when (language) {
            AppLanguage.ES -> "noticias" to "analisis estudio"
            AppLanguage.EN -> "latest news" to "analysis research"
            AppLanguage.PT -> "noticias" to "analise estudo"
            AppLanguage.FR -> "actualites" to "analyse etude"
        }
        val shortTopic = extractSmartKeywords(rawTopic, attachmentHints, maxKeywords = 3)
        val subQueries = listOf(
            coreKeywords,
            if (shortTopic.contains(currentYear)) "$shortTopic $newsWord" else "$shortTopic $currentYear $newsWord",
            "$shortTopic $analysisWord",
        ).map { it.trim() }.filter { it.length >= 2 }.distinct()

        onProgress("Buscando en tiempo real en fuentes abiertas (${subQueries.size} ángulos)...")

        val mergedHits = linkedMapOf<String, WebSearchHit>()
        val enginesUsed = linkedSetOf<String>()

        coroutineScope {
            val searchJobs = subQueries.mapIndexed { idx, sq ->
                async {
                    withTimeoutOrNull(10_500L) {
                        val isCore = idx == 0
                        val outcome = searchUnified(
                            rawQuery = sq,
                            language = language,
                            attachmentHints = if (isCore) attachmentHints else emptyList(),
                            maxResults = if (isCore) 10 else 6,
                        )
                        outcome
                    }
                }
            }
            searchJobs.awaitAll().filterNotNull().forEach { outcome ->
                outcome.enginesUsed.forEach { enginesUsed.add(it) }
                outcome.hits.forEach { hit ->
                    val normUrl = hit.url.trim().trimEnd('/').lowercase()
                    if (normUrl.startsWith("http") && !mergedHits.containsKey(normUrl)) {
                        mergedHits[normUrl] = hit
                    }
                }
            }
        }

        // Round 2 (Vane / dzhng/deep-research iterative gap-fill): detect topic keywords missing from Round 1 titles/snippets
        val corpusSoFar = mergedHits.values.joinToString(" ") { "${it.title} ${it.snippet}" }.lowercase()
        val missingTerms = coreKeywords
            .split(Regex("\\s+"))
            .filter { it.length >= 4 && !corpusSoFar.contains(it.lowercase()) }
            .take(3)
        val executedQueries = subQueries.toMutableList()
        if (missingTerms.isNotEmpty() || mergedHits.size < 6) {
            val gapQuery = if (missingTerms.isNotEmpty()) {
                "$shortTopic ${missingTerms.joinToString(" ")}".trim()
            } else {
                "$shortTopic $currentYear ${if (language == AppLanguage.ES) "datos verificados fuentes" else "verified data sources"}"
            }
            if (gapQuery !in executedQueries) {
                executedQueries.add(gapQuery)
                onProgress("Ronda 2 Deep Research: cubriendo vacíos sobre «${missingTerms.joinToString(", ").ifBlank { shortTopic }}»...")
                runCatching {
                    withTimeoutOrNull(8_500L) {
                        searchUnified(
                            rawQuery = gapQuery,
                            language = language,
                            attachmentHints = emptyList(),
                            maxResults = 6,
                        )
                    }
                }.getOrNull()?.let { outcome ->
                    outcome.enginesUsed.forEach { enginesUsed.add(it) }
                    outcome.hits.forEach { hit ->
                        val normUrl = hit.url.trim().trimEnd('/').lowercase()
                        if (normUrl.startsWith("http") && !mergedHits.containsKey(normUrl)) {
                            mergedHits[normUrl] = hit
                        }
                    }
                }
            }
        }

        // Also run a direct Wikipedia intro search in English if Spanish hits were sparse
        if (mergedHits.size < 4 && language != AppLanguage.EN) {
            runCatching { searchWikipedia(shortTopic, AppLanguage.EN, 4) }.getOrNull()?.forEach { hit ->
                val normUrl = hit.url.trim().trimEnd('/').lowercase()
                if (!mergedHits.containsKey(normUrl)) {
                    mergedHits[normUrl] = hit
                    enginesUsed.add(hit.engine)
                }
            }
        }

        val allHits = mergedHits.values.take(18)
        onProgress("Analizando ${allHits.size} fuentes (${executedQueries.size} consultas) y leyendo extractos en vivo...")

        // Pick top 4 readable URLs (skip raw news RSS redirects or PDFs)
        val candidatesToRead = allHits.filter { hit ->
            val u = hit.url.lowercase()
            !u.contains("news.google.com/rss/") &&
                !u.endsWith(".pdf") &&
                !u.contains("youtube.com") &&
                !u.contains("twitter.com") &&
                !u.contains("x.com/")
        }.take(4)

        val reads = coroutineScope {
            candidatesToRead.map { hit ->
                async {
                    withTimeoutOrNull(6_200L) {
                        runCatching { fetchReadableExcerpt(hit) }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }

        reads.forEach { read ->
            if (read.engine.contains("Jina Reader")) {
                enginesUsed.add("Jina Reader")
            }
        }

        DeepResearchOutcome(
            topic = rawTopic.trim(),
            subQueries = subQueries,
            hits = allHits,
            reads = reads,
            enginesUsed = enginesUsed.toList(),
        )
    }

    private fun fetchReadableExcerpt(hit: WebSearchHit): DeepResearchRead? {
        val lowerUrl = hit.url.lowercase()
        // Fast clean REST summary extraction for Wikipedia pages
        val wikiMatch = Regex("https?://([a-z]{2,3})\\.wikipedia\\.org/wiki/([^?#]+)").find(hit.url)
        if (wikiMatch != null) {
            val langHost = wikiMatch.groupValues[1]
            val slug = wikiMatch.groupValues[2]
            val apiReq = Request.Builder()
                .url("https://$langHost.wikipedia.org/api/rest_v1/page/summary/$slug")
                .header("User-Agent", "EnocAndroidAssistant/10.4 (https://enoc.app; deep-research)")
                .header("Accept", "application/json")
                .get()
                .build()
            val extract = client.newCall(apiReq).execute().use { resp ->
                if (!resp.isSuccessful) ""
                else runCatching {
                    JSONObject(resp.body?.string().orEmpty()).optString("extract")
                }.getOrDefault("")
            }
            val clean = DocumentExtractor.sanitizeText(extract).trim()
            if (clean.length >= 80) {
                return DeepResearchRead(hit.title, hit.url, hit.engine, clean.take(1_400))
            }
        }

        if (lowerUrl.contains("arxiv.org/abs/")) {
            // arXiv API already gives the clean abstract inside hit.snippet
            if (hit.snippet.length >= 60) {
                return DeepResearchRead(hit.title, hit.url, hit.engine, DocumentExtractor.sanitizeText(hit.snippet))
            }
        }

        // Try Jina Reader (r.jina.ai) first for clean Markdown extraction without API key
        if (!isCooledDown("jina_reader")) {
            val jinaExcerpt = runCatching { fetchViaJinaReader(hit.url) }
                .onFailure { Log.w(TAG, "Jina Reader skipped: ${it.localizedMessage}") }
                .getOrNull()
            if (!jinaExcerpt.isNullOrBlank()) {
                return DeepResearchRead(
                    title = hit.title,
                    url = hit.url,
                    engine = "${hit.engine} · Jina Reader",
                    excerpt = jinaExcerpt,
                )
            }
        }

        // Lightweight capped HTML article reader fallback (keeps mobile data lean)
        val req = Request.Builder()
            .url(hit.url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()

        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (!contentType.contains("text/html") && !contentType.contains("text/plain")) return@use null
            val source = resp.body?.byteStream() ?: return@use null
            val buffer = ByteArray(140_000)
            var total = 0
            while (total < buffer.size) {
                val r = source.read(buffer, total, buffer.size - total)
                if (r <= 0) break
                total += r
            }
            val rawHtml = String(buffer, 0, total, StandardCharsets.UTF_8)
            val markdown = convertHtmlToMarkdownLite(rawHtml).take(1_600)
            if (markdown.length < 120) null else DeepResearchRead(hit.title, hit.url, "${hit.engine}+MD", markdown)
        }
    }

    /**
     * Pure-Kotlin Crawl4AI-lite HTML -> structured Markdown extractor fallback
     * when Jina Reader (`r.jina.ai`) is rate-limited or unreachable.
     */
    private fun convertHtmlToMarkdownLite(rawHtml: String): String {
        val cleaned = rawHtml
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<(nav|header|footer|aside|form|svg)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<h1[^>]*>", RegexOption.IGNORE_CASE), "\n# ")
            .replace(Regex("<h2[^>]*>", RegexOption.IGNORE_CASE), "\n## ")
            .replace(Regex("<h3[^>]*>", RegexOption.IGNORE_CASE), "\n### ")
            .replace(Regex("</h[1-6]>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "\n- ")
            .replace(Regex("<(br|p|div|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(td|th)>", RegexOption.IGNORE_CASE), " | ")
            .replace(Regex("<[^>]+>"), " ")
        val unescaped = unescapeHtml(cleaned)
        return DocumentExtractor.sanitizeText(
            unescaped.lines()
                .map { it.replace(Regex("[ \\t]+"), " ").trim() }
                .filter { it.length >= 3 }
                .joinToString("\n"),
        )
    }

    private fun fetchViaJinaReader(targetUrl: String): String? {
        val req = Request.Builder()
            .url("https://r.jina.ai/$targetUrl")
            .header("Accept", "text/plain")
            .header("X-Return-Format", "markdown")
            .header("User-Agent", "EnocAndroidAssistant/10.6 (https://enoc.app; deep-research)")
            .get()
            .build()

        return client.newCall(req).execute().use { resp ->
            if (resp.code in listOf(403, 429)) {
                markCooldown("jina_reader", 180_000L)
                return@use null
            }
            if (!resp.isSuccessful) return@use null
            val source = resp.body?.byteStream() ?: return@use null
            val buf = ByteArray(100_000)
            var total = 0
            while (total < buf.size) {
                val r = source.read(buf, total, buf.size - total)
                if (r <= 0) break
                total += r
            }
            val rawMd = String(buf, 0, total, StandardCharsets.UTF_8)
            val bodyStart = rawMd.indexOf("Markdown Content:").let { idx ->
                if (idx >= 0) idx + "Markdown Content:".length else 0
            }
            val clean = DocumentExtractor.sanitizeText(rawMd.substring(bodyStart)).trim()
            if (clean.length < 120) null else clean.take(1_800)
        }
    }

    // ==================== TIER 1: FREE-TIER SEARCH APIs ====================

    private fun searchTavily(query: String, apiKey: String, limit: Int): List<WebSearchHit> {
        val payload = JSONObject()
            .put("api_key", apiKey)
            .put("query", query)
            .put("search_depth", "basic")
            .put("max_results", limit.coerceIn(1, 6))
            .put("include_answer", false)

        val req = Request.Builder()
            .url("https://api.tavily.com/search")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code in listOf(401, 403, 429)) {
                markCooldown("tavily", 180_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    val snippet = obj.optString("content").trim()
                    if (title.isNotBlank() && url.startsWith("http")) {
                        add(WebSearchHit(title.take(140), url, snippet.take(360), "Tavily"))
                    }
                }
            }
        }
    }

    private fun searchBrave(query: String, apiKey: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val langCode = language.code.lowercase()
        val req = Request.Builder()
            .url("https://api.search.brave.com/res/v1/web/search?q=$encoded&count=${limit.coerceIn(1, 6)}&search_lang=$langCode")
            .header("Accept", "application/json")
            .header("X-Subscription-Token", apiKey)
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code in listOf(401, 403, 429)) {
                markCooldown("brave", 180_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONObject("web")?.optJSONArray("results") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    val snippet = cleanHtmlText(obj.optString("description"))
                    if (title.isNotBlank() && url.startsWith("http")) {
                        add(WebSearchHit(title.take(140), url, snippet.take(360), "Brave"))
                    }
                }
            }
        }
    }

    private fun searchSerper(query: String, apiKey: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val payload = JSONObject()
            .put("q", query)
            .put("hl", language.code.lowercase())
            .put("num", limit.coerceIn(1, 6))

        val req = Request.Builder()
            .url("https://google.serper.dev/search")
            .header("X-API-KEY", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code in listOf(401, 403, 429)) {
                markCooldown("serper", 180_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("organic") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val url = obj.optString("link").trim()
                    val snippet = obj.optString("snippet").trim()
                    if (title.isNotBlank() && url.startsWith("http")) {
                        add(WebSearchHit(title.take(140), url, snippet.take(360), "Serper"))
                    }
                }
            }
        }
    }

    // ==================== TIER 2: ZERO-KEY OPEN WEB CASCADE ====================

    private fun searchGoogleNewsRss(query: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val (hl, gl, ceid) = when (language) {
            AppLanguage.ES -> Triple("es-419", "US", "US:es-419")
            AppLanguage.EN -> Triple("en-US", "US", "US:en")
            AppLanguage.PT -> Triple("pt-BR", "BR", "BR:pt-419")
            AppLanguage.FR -> Triple("fr", "FR", "FR:fr")
        }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://news.google.com/rss/search?q=$encoded&hl=$hl&gl=$gl&ceid=$ceid")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) EnocAssistant/4.0")
            .get()
            .build()

        val xml = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (xml.isBlank()) return emptyList()

        val itemRegex = Regex("<item>(.*?)</item>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val titleRegex = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val linkRegex = Regex("<link>(.*?)</link>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val pubDateRegex = Regex("<pubDate>(.*?)</pubDate>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val sourceRegex = Regex("<source[^>]*>(.*?)</source>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        return buildList {
            itemRegex.findAll(xml).take(limit).forEach { itemMatch ->
                val block = itemMatch.groupValues[1]
                val title = cleanHtmlText(titleRegex.find(block)?.groupValues?.get(1).orEmpty())
                val link = unescapeHtml(linkRegex.find(block)?.groupValues?.get(1).orEmpty().trim())
                val source = cleanHtmlText(sourceRegex.find(block)?.groupValues?.get(1).orEmpty())
                val pubDate = cleanHtmlText(pubDateRegex.find(block)?.groupValues?.get(1).orEmpty())
                if (title.isNotBlank() && link.startsWith("http")) {
                    val meta = listOfNotNull(
                        source.takeIf { it.isNotBlank() },
                        pubDate.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    add(
                        WebSearchHit(
                            title = title.take(150),
                            url = link,
                            snippet = if (meta.isNotBlank()) "Noticia ($meta): $title" else title,
                            engine = "Google News",
                        )
                    )
                }
            }
        }
    }

    private fun searchWikipedia(query: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val primaryLang = language.code.lowercase()
        val primaryHits = queryWikipediaHost(query, primaryLang, limit)
        if (primaryHits.size >= 2 || primaryLang == "en") return primaryHits
        val englishHits = queryWikipediaHost(query, "en", (limit - primaryHits.size).coerceAtLeast(2))
        return (primaryHits + englishHits).distinctBy { it.url }.take(limit)
    }

    private fun queryWikipediaHost(query: String, langHost: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val url = "https://$langHost.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=${limit.coerceIn(1, 5)}&utf8=1&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; multi-source-search)")
            .get()
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val results = JSONObject(body).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val snippet = cleanHtmlText(item.optString("snippet"))
                if (title.isNotBlank()) {
                    val slug = URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8.name())
                    add(
                        WebSearchHit(
                            title = "$title (Wikipedia ${langHost.uppercase()})",
                            url = "https://$langHost.wikipedia.org/wiki/$slug",
                            snippet = snippet.take(320),
                            engine = "Wikipedia",
                        )
                    )
                }
            }
        }
    }

    private fun searchWikidata(query: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val lang = language.code.lowercase()
        val url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=$lang&limit=${limit.coerceIn(1, 4)}&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; multi-source-search)")
            .get()
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val arr = JSONObject(body).optJSONArray("search") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val label = obj.optString("label").trim()
                val desc = obj.optString("description").trim()
                val conceptUri = obj.optString("concepturi").trim().ifBlank { obj.optString("url").trim() }
                val fullUrl = if (conceptUri.startsWith("//")) "https:$conceptUri" else conceptUri
                if (label.isNotBlank() && fullUrl.startsWith("http")) {
                    add(
                        WebSearchHit(
                            title = "$label (Wikidata)",
                            url = fullUrl,
                            snippet = desc.ifBlank { "Entidad estructurada en Wikidata" }.take(280),
                            engine = "Wikidata",
                        )
                    )
                }
            }
        }
    }

    private fun searchDuckDuckGoCascade(query: String, limit: Int): List<WebSearchHit> {
        if (!isCooledDown("ddg")) {
            val liteHits = runCatching { searchDuckDuckGoLite(query, limit) }.getOrDefault(emptyList())
            if (liteHits.isNotEmpty()) return liteHits
            val htmlHits = runCatching { searchDuckDuckGoHtml(query, limit) }.getOrDefault(emptyList())
            if (htmlHits.isNotEmpty()) return htmlHits
            markCooldown("ddg", 90_000L)
        }
        return runCatching { searchDuckDuckGoInstantAnswer(query, limit) }.getOrDefault(emptyList())
    }

    private fun searchDuckDuckGoInstantAnswer(query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; multi-source-search)")
            .get()
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank() || !body.trimStart().startsWith("{")) return emptyList()
        val json = JSONObject(body)
        val out = mutableListOf<WebSearchHit>()
        val abstractUrl = json.optString("AbstractURL").trim()
        val abstractText = json.optString("AbstractText").trim()
        val heading = json.optString("Heading").trim()
        if (abstractUrl.startsWith("http") && abstractText.isNotBlank()) {
            out += WebSearchHit(heading.ifBlank { query }.take(140), abstractUrl, abstractText.take(320), "DuckDuckGo")
        }
        val related = json.optJSONArray("RelatedTopics")
        if (related != null) {
            for (i in 0 until related.length()) {
                if (out.size >= limit) break
                val item = related.optJSONObject(i) ?: continue
                val firstUrl = item.optString("FirstURL").trim()
                val text = item.optString("Text").trim()
                if (firstUrl.startsWith("http") && text.isNotBlank()) {
                    val title = text.substringBefore(" - ").take(120)
                    out += WebSearchHit(title, firstUrl, text.take(320), "DuckDuckGo")
                }
            }
        }
        return out
    }

    private fun searchDuckDuckGoLite(query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://lite.duckduckgo.com/lite/?q=$encoded")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .get()
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (html.isBlank() || html.contains("anomaly-modal", ignoreCase = true)) return emptyList()

        val linkRegex = Regex(
            """<a[^>]*class=['"]result-link['"][^>]*href=['"]([^'"]+)['"][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            """<td[^>]*class=['"]result-snippet['"][^>]*>(.*?)</td>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { cleanHtmlText(it.groupValues[1]) }.toList()

        return buildList {
            links.take(limit).forEachIndexed { idx, match ->
                val resolvedUrl = resolveDdgRedirect(unescapeHtml(match.groupValues[1]))
                val title = cleanHtmlText(match.groupValues[2])
                val snippet = snippets.getOrNull(idx).orEmpty()
                if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                    add(WebSearchHit(title.take(140), resolvedUrl, snippet.take(320), "DuckDuckGo"))
                }
            }
        }
    }

    private fun searchDuckDuckGoHtml(query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$encoded")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .get()
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (html.isBlank() || html.contains("anomaly-modal", ignoreCase = true)) return emptyList()

        val titleLinkRegex = Regex(
            """<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            """<a[^>]*class="result__snippet"[^>]*>(.*?)</a>|<div[^>]*class="result__snippet"[^>]*>(.*?)</div>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        val links = titleLinkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { m ->
            cleanHtmlText(m.groupValues[1].ifBlank { m.groupValues[2] })
        }.toList()

        return buildList {
            links.take(limit).forEachIndexed { idx, match ->
                val resolvedUrl = resolveDdgRedirect(unescapeHtml(match.groupValues[1]))
                val title = cleanHtmlText(match.groupValues[2])
                val snippet = snippets.getOrNull(idx).orEmpty()
                if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                    add(WebSearchHit(title.take(140), resolvedUrl, snippet.take(320), "DuckDuckGo"))
                }
            }
        }
    }

    private fun searchSearxngCascade(query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val privateBase = customSearxngUrl.trim().trimEnd('/').takeIf { url ->
            val l = url.lowercase()
            l.startsWith("https://") ||
                l.startsWith("http://127.0.0.1") ||
                l.startsWith("http://localhost") ||
                l.startsWith("http://192.168.") ||
                l.startsWith("http://10.")
        }
        val candidates = if (privateBase != null) listOf(privateBase) + searxngInstances else searxngInstances
        val activeInstances = candidates.distinct().filterNot { isCooledDown("searx:$it") }.take(3)
        for (base in activeInstances) {
            try {
                val req = Request.Builder()
                    .url("$base/search?q=$encoded&format=json&safesearch=1")
                    .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; multi-source-search)")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                val hits = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        markCooldown("searx:$base", 300_000L)
                        return@use emptyList()
                    }
                    val body = resp.body?.string().orEmpty()
                    if (!body.trimStart().startsWith("{")) {
                        markCooldown("searx:$base", 300_000L)
                        return@use emptyList()
                    }
                    val arr = JSONObject(body).optJSONArray("results") ?: return@use emptyList()
                    buildList {
                        for (i in 0 until arr.length()) {
                            if (size >= limit) break
                            val obj = arr.optJSONObject(i) ?: continue
                            val title = cleanHtmlText(obj.optString("title"))
                            val url = obj.optString("url").trim()
                            val snippet = cleanHtmlText(obj.optString("content"))
                            if (title.isNotBlank() && url.startsWith("http")) {
                                add(WebSearchHit(title.take(140), url, snippet.take(320), "SearXNG"))
                            }
                        }
                    }
                }
                if (hits.isNotEmpty()) return hits
            } catch (e: Exception) {
                markCooldown("searx:$base", 300_000L)
                Log.w(TAG, "SearXNG $base unavailable: ${e.localizedMessage}")
            }
        }
        return emptyList()
    }

    private fun searchArxiv(query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://export.arxiv.org/api/query?search_query=all:$encoded&start=0&max_results=${limit.coerceIn(1, 3)}")
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; multi-source-search)")
            .get()
            .build()

        val xml = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (xml.isBlank()) return emptyList()

        val entryRegex = Regex("<entry>(.*?)</entry>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val idRegex = Regex("<id>(.*?)</id>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val titleRegex = Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val summaryRegex = Regex("<summary>(.*?)</summary>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        return buildList {
            entryRegex.findAll(xml).take(limit).forEach { match ->
                val block = match.groupValues[1]
                val url = idRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
                val title = cleanHtmlText(titleRegex.find(block)?.groupValues?.get(1).orEmpty())
                val summary = cleanHtmlText(summaryRegex.find(block)?.groupValues?.get(1).orEmpty())
                if (title.isNotBlank() && url.startsWith("http")) {
                    add(WebSearchHit("$title (arXiv)", url, summary.take(320), "arXiv"))
                }
            }
        }
    }

    private fun searchSemanticScholar(query: String, limit: Int): List<WebSearchHit> {
        if (isCooledDown("s2")) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://api.semanticscholar.org/graph/v1/paper/search?query=$encoded&limit=${limit.coerceIn(1, 3)}&fields=title,url,abstract,year")
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; multi-source-search)")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 429) {
                markCooldown("s2", 180_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("data") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    val year = obj.optInt("year", 0)
                    val abstractText = obj.optString("abstract").trim()
                    if (title.isNotBlank() && url.startsWith("http")) {
                        val suffix = if (year > 0) " ($year)" else ""
                        add(
                            WebSearchHit(
                                title = "$title$suffix",
                                url = url,
                                snippet = abstractText.ifBlank { "Artículo indexado en Semantic Scholar." }.take(320),
                                engine = "Semantic Scholar",
                            )
                        )
                    }
                }
            }
        }
    }

    // ==================== REINFORCED ZERO-KEY RESEARCH MODULES ====================

    private fun searchOpenAlex(query: String, limit: Int): List<WebSearchHit> {
        if (isCooledDown("openalex")) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val url = "https://api.openalex.org/works?search=$encoded&per-page=${limit.coerceIn(1, 3)}&mailto=enoc-app@example.com"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/10.6 (mailto:enoc-app@example.com)")
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code in listOf(403, 429)) {
                markCooldown("openalex", 180_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val year = obj.optInt("publication_year", 0)
                    val doi = obj.optString("doi").trim()
                    val idUrl = obj.optString("id").trim()
                    val hitUrl = when {
                        doi.startsWith("http") -> doi
                        idUrl.startsWith("http") -> idUrl
                        else -> ""
                    }
                    val abstractText = reconstructOpenAlexAbstract(obj.optJSONObject("abstract_inverted_index"))
                    val citedBy = obj.optInt("cited_by_count", 0)
                    if (title.isNotBlank() && hitUrl.isNotBlank()) {
                        val suffix = if (year > 0) " ($year)" else ""
                        val meta = if (citedBy > 0) "[$citedBy citas] " else ""
                        add(
                            WebSearchHit(
                                title = "$title$suffix",
                                url = hitUrl,
                                snippet = (meta + abstractText.ifBlank { "Trabajo académico indexado en OpenAlex." }).take(340),
                                engine = "OpenAlex",
                            )
                        )
                    }
                }
            }
        }
    }

    private fun reconstructOpenAlexAbstract(indexObj: JSONObject?): String {
        if (indexObj == null) return ""
        val maxPos = 140
        val positioned = sortedMapOf<Int, String>()
        val keys = indexObj.keys()
        while (keys.hasNext()) {
            val word = keys.next()
            val positions = indexObj.optJSONArray(word) ?: continue
            for (i in 0 until positions.length()) {
                val pos = positions.optInt(i, -1)
                if (pos in 0 until maxPos) {
                    positioned[pos] = word
                }
            }
        }
        return positioned.values.joinToString(" ").trim()
    }

    private fun searchCrossref(query: String, limit: Int): List<WebSearchHit> {
        if (isCooledDown("crossref")) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val url = "https://api.crossref.org/works?query=$encoded&rows=${limit.coerceIn(1, 3)}&mailto=enoc-app@example.com"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/10.6 (mailto:enoc-app@example.com)")
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code in listOf(403, 429)) {
                markCooldown("crossref", 180_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val items = JSONObject(body).optJSONObject("message")?.optJSONArray("items") ?: return emptyList()
            return buildList {
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val title = obj.optJSONArray("title")?.optString(0)?.trim().orEmpty()
                    val urlHit = obj.optString("URL").trim()
                    val journal = obj.optJSONArray("container-title")?.optString(0)?.trim().orEmpty()
                    val year = obj.optJSONObject("published-print")?.optJSONArray("date-parts")?.optJSONArray(0)?.optInt(0, 0)
                        ?: obj.optJSONObject("created")?.optJSONArray("date-parts")?.optJSONArray(0)?.optInt(0, 0)
                        ?: 0
                    val rawAbstract = cleanHtmlText(obj.optString("abstract"))
                    if (title.isNotBlank() && urlHit.startsWith("http")) {
                        val suffix = if (year > 0) " ($year)" else ""
                        val prefix = if (journal.isNotBlank()) "[$journal] " else ""
                        add(
                            WebSearchHit(
                                title = "$title$suffix",
                                url = urlHit,
                                snippet = (prefix + rawAbstract.ifBlank { "Publicación registrada con DOI en Crossref." }).take(340),
                                engine = "Crossref",
                            )
                        )
                    }
                }
            }
        }
    }

    private fun searchPubMed(query: String, limit: Int): List<WebSearchHit> {
        if (isCooledDown("pubmed")) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val searchReq = Request.Builder()
            .url("https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esearch.fcgi?db=pubmed&retmode=json&retmax=${limit.coerceIn(1, 3)}&sort=relevance&term=$encoded")
            .header("User-Agent", "EnocAndroidAssistant/10.6 (https://enoc.app)")
            .get()
            .build()

        val pmids = client.newCall(searchReq).execute().use { resp ->
            if (resp.code == 429) {
                markCooldown("pubmed", 120_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val arr = JSONObject(resp.body?.string().orEmpty())
                .optJSONObject("esearchresult")
                ?.optJSONArray("idlist") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotBlank()) add(id)
                }
            }
        }
        if (pmids.isEmpty()) return emptyList()

        val summaryReq = Request.Builder()
            .url("https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esummary.fcgi?db=pubmed&retmode=json&id=${pmids.joinToString(",")}")
            .header("User-Agent", "EnocAndroidAssistant/10.6 (https://enoc.app)")
            .get()
            .build()

        client.newCall(summaryReq).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val resultObj = JSONObject(resp.body?.string().orEmpty()).optJSONObject("result") ?: return emptyList()
            return buildList {
                for (pmid in pmids) {
                    val item = resultObj.optJSONObject(pmid) ?: continue
                    val title = cleanHtmlText(item.optString("title"))
                    val source = item.optString("fulljournalname").ifBlank { item.optString("source") }.trim()
                    val pubDate = item.optString("pubdate").trim()
                    val authorsArr = item.optJSONArray("authors")
                    val authors = buildList {
                        if (authorsArr != null) {
                            for (a in 0 until minOf(authorsArr.length(), 3)) {
                                val name = authorsArr.optJSONObject(a)?.optString("name").orEmpty().trim()
                                if (name.isNotBlank()) add(name)
                            }
                        }
                    }.joinToString(", ")
                    if (title.isNotBlank()) {
                        val meta = listOfNotNull(
                            source.takeIf { it.isNotBlank() },
                            pubDate.takeIf { it.isNotBlank() },
                            authors.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        add(
                            WebSearchHit(
                                title = "$title (PubMed)",
                                url = "https://pubmed.ncbi.nlm.nih.gov/$pmid/",
                                snippet = if (meta.isNotBlank()) "Estudio biomédico ($meta)." else "Estudio indexado en PubMed/NCBI.",
                                engine = "PubMed",
                            )
                        )
                    }
                }
            }
        }
    }

    private fun searchHackerNewsAlgolia(query: String, limit: Int): List<WebSearchHit> {
        if (isCooledDown("hn_algolia")) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://hn.algolia.com/api/v1/search?query=$encoded&tags=story&hitsPerPage=${limit.coerceIn(1, 3)}")
            .header("User-Agent", "EnocAndroidAssistant/10.6 (https://enoc.app)")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 429) {
                markCooldown("hn_algolia", 120_000L)
                return emptyList()
            }
            if (!resp.isSuccessful) return emptyList()
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("hits") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val objectId = obj.optString("objectID").trim()
                    val storyUrl = obj.optString("url").trim().ifBlank {
                        if (objectId.isNotBlank()) "https://news.ycombinator.com/item?id=$objectId" else ""
                    }
                    val points = obj.optInt("points", 0)
                    val comments = obj.optInt("num_comments", 0)
                    val date = obj.optString("created_at").take(10)
                    if (title.isNotBlank() && storyUrl.startsWith("http")) {
                        val meta = listOfNotNull(
                            date.takeIf { it.isNotBlank() },
                            if (points > 0) "$points pts" else null,
                            if (comments > 0) "$comments comentarios" else null,
                        ).joinToString(" · ")
                        add(
                            WebSearchHit(
                                title = title.take(140),
                                url = storyUrl,
                                snippet = if (meta.isNotBlank()) "Discusión técnica en Hacker News ($meta): $title" else title,
                                engine = "Hacker News",
                            )
                        )
                    }
                }
            }
        }
    }

    private fun searchCuratedRssFeeds(query: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val feeds = when (language) {
            AppLanguage.ES -> listOf(
                "BBC Mundo" to "https://feeds.bbci.co.uk/mundo/rss.xml",
                "Xataka" to "https://www.xataka.com/feedburner.xml",
                "El País" to "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada",
            )
            AppLanguage.PT -> listOf(
                "BBC Brasil" to "https://feeds.bbci.co.uk/portuguese/rss.xml",
                "TechCrunch" to "https://techcrunch.com/feed/",
            )
            AppLanguage.FR -> listOf(
                "France 24" to "https://www.france24.com/fr/rss",
                "Le Monde" to "https://www.lemonde.fr/rss/une.xml",
            )
            AppLanguage.EN -> listOf(
                "BBC World" to "https://feeds.bbci.co.uk/news/world/rss.xml",
                "Ars Technica" to "https://feeds.arstechnica.com/arstechnica/index",
                "ScienceDaily" to "https://www.sciencedaily.com/rss/all.xml",
            )
        }
        val queryTokens = query.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .map { normalizeForStopWord(it) }
            .filter { it.length >= 3 }
            .distinct()
        if (queryTokens.isEmpty()) return emptyList()

        val itemRegex = Regex("<item[^>]*>(.*?)</item>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val titleRegex = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val linkRegex = Regex("<link>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</link>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val descRegex = Regex("<description>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</description>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val pubDateRegex = Regex("<pubDate>(.*?)</pubDate>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        val scored = mutableListOf<Pair<Int, WebSearchHit>>()
        for ((feedName, feedUrl) in feeds) {
            if (isCooledDown("rss:$feedName")) continue
            val xml = runCatching {
                val req = Request.Builder()
                    .url(feedUrl)
                    .header("User-Agent", "EnocAndroidAssistant/10.6 (https://enoc.app; rss-reader)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        markCooldown("rss:$feedName", 300_000L)
                        return@use ""
                    }
                    resp.body?.string().orEmpty().take(180_000)
                }
            }.getOrDefault("")
            if (xml.isBlank()) continue

            itemRegex.findAll(xml).take(25).forEach { m ->
                val block = m.groupValues[1]
                val title = cleanHtmlText(titleRegex.find(block)?.groupValues?.get(1).orEmpty())
                val link = unescapeHtml(linkRegex.find(block)?.groupValues?.get(1).orEmpty().trim())
                val desc = cleanHtmlText(descRegex.find(block)?.groupValues?.get(1).orEmpty())
                val pubDate = cleanHtmlText(pubDateRegex.find(block)?.groupValues?.get(1).orEmpty())
                if (title.isBlank() || !link.startsWith("http")) return@forEach

                val hay = normalizeForStopWord("$title $desc")
                val score = queryTokens.count { token -> hay.contains(token) }
                if (score > 0) {
                    val dateLabel = if (pubDate.isNotBlank()) " · ${pubDate.take(16)}" else ""
                    scored += score to WebSearchHit(
                        title = title.take(140),
                        url = link,
                        snippet = "[$feedName$dateLabel] ${desc.ifBlank { title }}".take(320),
                        engine = "Feed RSS",
                    )
                }
            }
        }
        return scored.sortedByDescending { it.first }.map { it.second }.distinctBy { it.url }.take(limit)
    }

    private fun resolveDdgRedirect(rawUrl: String): String {
        val uddgMatch = Regex("[?&]uddg=([^&]+)").find(rawUrl)
        if (uddgMatch != null) {
            return runCatching {
                URLDecoder.decode(uddgMatch.groupValues[1], StandardCharsets.UTF_8.name())
            }.getOrDefault(rawUrl)
        }
        return when {
            rawUrl.startsWith("//") -> "https:$rawUrl"
            else -> rawUrl
        }
    }

    private fun cleanHtmlText(raw: String): String =
        unescapeHtml(raw.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun unescapeHtml(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&nbsp;", " ")
}
