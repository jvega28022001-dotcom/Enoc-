package com.example.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.example.core.DocumentExtractor
import com.example.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val WIKI_TAG = "LocalWikipediaStore"
private const val WIKI_DB_NAME = "enoc_local_wikipedia.db"
private const val WIKI_DB_VERSION = 2

data class CuratedWikiPackSpec(
    val packId: String,
    val title: String,
    val description: String,
    val topicsEs: List<String>,
    val topicsEn: List<String>,
)

data class LocalWikiPackStatus(
    val packId: String,
    val title: String,
    val description: String,
    val lang: String,
    val articleCount: Int,
    val updatedAtMs: Long,
    val isCustomTopic: Boolean,
)

data class LocalWikiArticle(
    val id: Long,
    val packId: String,
    val title: String,
    val lang: String,
    val summary: String,
    val body: String,
    val url: String,
    val updatedAtMs: Long,
)

data class LocalWikiSnapshot(
    val totalArticles: Int = 0,
    val dbSizeBytes: Long = 0L,
    val downloadedPacks: List<LocalWikiPackStatus> = emptyList(),
    val isDownloading: Boolean = false,
    val progressLabel: String = "",
    val progressFraction: Float = 0f,
    val lastError: String? = null,
)

/**
 * On-device offline Wikipedia store backed by SQLite + FTS4 full-text search.
 * Downloads real encyclopedic articles directly from *.wikipedia.org on demand,
 * allows updating packs anytime, and answers Enoc queries offline automatically.
 */
class LocalWikipediaStore(context: Context) {

    private val appContext = context.applicationContext
    private val dbHelper = WikiSqliteHelper(appContext)
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _state = MutableStateFlow(LocalWikiSnapshot())
    val state: StateFlow<LocalWikiSnapshot> = _state.asStateFlow()

    val curatedPacks: List<CuratedWikiPackSpec> = listOf(
        CuratedWikiPackSpec(
            packId = "essential",
            title = "Enciclopedia Esencial",
            description = "Conocimiento general fundamental: ciencia, geografía, historia, matemáticas, salud y filosofía.",
            topicsEs = listOf(
                "Tierra", "Sol", "Sistema solar", "Agua", "Fotosíntesis", "Evolución biológica",
                "Célula", "ADN", "Cerebro humano", "Sistema nervioso", "Corazón", "Vacuna",
                "Física", "Química", "Biología", "Matemáticas", "Geometría", "Álgebra",
                "Electricidad", "Magnetismo", "Gravedad", "Termodinámica", "Átomo", "Tabla periódica",
                "Historia universal", "Prehistoria", "Democracia", "Constitución", "Derechos humanos",
                "Economía", "Inflación", "Filosofía", "Ética", "Lógica", "Método científico",
                "Lenguaje", "Literatura", "Música", "Arquitectura", "Cambio climático",
                "Energía renovable", "Océano", "Atmósfera terrestre", "Nutrición", "Sueño"
            ),
            topicsEn = listOf(
                "Earth", "Sun", "Solar System", "Water", "Photosynthesis", "Evolution",
                "Cell (biology)", "DNA", "Human brain", "Nervous system", "Heart", "Vaccine",
                "Physics", "Chemistry", "Biology", "Mathematics", "Geometry", "Algebra",
                "Electricity", "Magnetism", "Gravity", "Thermodynamics", "Atom", "Periodic table",
                "World history", "Prehistory", "Democracy", "Constitution", "Human rights",
                "Economics", "Inflation", "Philosophy", "Ethics", "Logic", "Scientific method",
                "Language", "Literature", "Music", "Architecture", "Climate change",
                "Renewable energy", "Ocean", "Atmosphere of Earth", "Nutrition", "Sleep"
            ),
        ),
        CuratedWikiPackSpec(
            packId = "science_tech",
            title = "Ciencia, IA y Tecnología",
            description = "Inteligencia artificial, computación, física moderna, medicina, astronomía e ingeniería.",
            topicsEs = listOf(
                "Inteligencia artificial", "Aprendizaje automático", "Red neuronal artificial", "Procesamiento de lenguajes naturales",
                "Computación", "Algoritmo", "Internet", "World Wide Web", "Criptografía", "Cadena de bloques",
                "Computación cuántica", "Mecánica cuántica", "Teoría de la relatividad", "Agujero negro",
                "Vía Láctea", "Universo", "Telescopio espacial James Webb", "Exploración espacial",
                "Edición genética", "CRISPR", "Antibiótico", "Virus", "Sistema inmunitario",
                "Semiconductor", "Microprocesador", "Robótica", "Energía nuclear", "Fusión nuclear",
                "Energía solar", "Batería eléctrica", "Telecomunicación", "Fibra óptica",
                "Satélite artificial", "GPS", "Realidad virtual", "Ciberseguridad", "Linux", "Python"
            ),
            topicsEn = listOf(
                "Artificial intelligence", "Machine learning", "Neural network", "Natural language processing",
                "Computing", "Algorithm", "Internet", "World Wide Web", "Cryptography", "Blockchain",
                "Quantum computing", "Quantum mechanics", "Theory of relativity", "Black hole",
                "Milky Way", "Universe", "James Webb Space Telescope", "Space exploration",
                "Genome editing", "CRISPR", "Antibiotic", "Virus", "Immune system",
                "Semiconductor", "Microprocessor", "Robotics", "Nuclear power", "Nuclear fusion",
                "Solar energy", "Electric battery", "Telecommunication", "Optical fiber",
                "Satellite", "Global Positioning System", "Virtual reality", "Computer security", "Linux", "Python (programming language)"
            ),
        ),
        CuratedWikiPackSpec(
            packId = "world_culture",
            title = "Historia, Arte y Mundo",
            description = "Civilizaciones, continentes, grandes etapas históricas, literatura, cine y cultura global.",
            topicsEs = listOf(
                "Mesopotamia", "Antiguo Egipto", "Antigua Grecia", "Imperio romano", "Edad Media",
                "Renacimiento", "Ilustración", "Revolución Industrial", "Primera Guerra Mundial", "Segunda Guerra Mundial",
                "Guerra Fría", "Globalización", "América", "Europa", "Asia", "África", "Oceanía", "Antártida",
                "Organización de las Naciones Unidas", "Unión Europea", "Civilización maya", "Imperio incaico",
                "Mitología griega", "Pintura", "Escultura", "Cine", "Anime", "Manga", "Novela",
                "Poesía", "Teatro", "Ajedrez", "Juegos Olímpicos", "Astronomía", "Agricultura",
                "Psicología", "Sociología", "Pedagogía", "Periodismo", "Fotografía"
            ),
            topicsEn = listOf(
                "Mesopotamia", "Ancient Egypt", "Ancient Greece", "Roman Empire", "Middle Ages",
                "Renaissance", "Age of Enlightenment", "Industrial Revolution", "World War I", "World War II",
                "Cold War", "Globalization", "Americas", "Europe", "Asia", "Africa", "Oceania", "Antarctica",
                "United Nations", "European Union", "Maya civilization", "Inca Empire",
                "Greek mythology", "Painting", "Sculpture", "Film", "Anime", "Manga", "Novel",
                "Poetry", "Theatre", "Chess", "Olympic Games", "Astronomy", "Agriculture",
                "Psychology", "Sociology", "Pedagogy", "Journalism", "Photography"
            ),
        ),
    )

    init {
        refreshSnapshot()
    }

    fun refreshSnapshot(
        isDownloading: Boolean = _state.value.isDownloading,
        progressLabel: String = _state.value.progressLabel,
        progressFraction: Float = _state.value.progressFraction,
        lastError: String? = _state.value.lastError,
    ) {
        val db = dbHelper.readableDatabase
        var total = 0
        db.rawQuery("SELECT COUNT(*) FROM articles", null).use { c ->
            if (c.moveToFirst()) total = c.getInt(0)
        }
        val packs = mutableListOf<LocalWikiPackStatus>()
        db.rawQuery(
            "SELECT pack_id, title, description, lang, article_count, updated_at_ms FROM wiki_packs ORDER BY updated_at_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                packs += LocalWikiPackStatus(
                    packId = id,
                    title = c.getString(1),
                    description = c.getString(2),
                    lang = c.getString(3),
                    articleCount = c.getInt(4),
                    updatedAtMs = c.getLong(5),
                    isCustomTopic = curatedPacks.none { it.packId == id },
                )
            }
        }
        val dbFile = appContext.getDatabasePath(WIKI_DB_NAME)
        val sizeBytes = if (dbFile.exists()) dbFile.length() else 0L
        _state.value = LocalWikiSnapshot(
            totalArticles = total,
            dbSizeBytes = sizeBytes,
            downloadedPacks = packs,
            isDownloading = isDownloading,
            progressLabel = progressLabel,
            progressFraction = progressFraction,
            lastError = lastError,
        )
    }

    suspend fun downloadCuratedPack(packId: String, language: AppLanguage): Result<Int> =
        withContext(Dispatchers.IO) {
            val spec = curatedPacks.firstOrNull { it.packId == packId }
                ?: return@withContext Result.failure(IllegalArgumentException("Paquete desconocido: $packId"))
            // Curated packs provide verified titles in Spanish and English so PT/FR fall back to English cleanly
            val langHost = if (language == AppLanguage.ES) "es" else "en"
            val titles = if (langHost == "es") spec.topicsEs else spec.topicsEn
            downloadTitleListIntoPack(
                packId = spec.packId,
                packTitle = spec.title,
                packDescription = spec.description,
                langHost = langHost,
                titles = titles,
            )
        }

    suspend fun downloadAllCuratedPacks(language: AppLanguage): Result<Int> =
        withContext(Dispatchers.IO) {
            var totalSaved = 0
            for (spec in curatedPacks) {
                val res = downloadCuratedPack(spec.packId, language)
                res.onSuccess { totalSaved += it }
                    .onFailure { return@withContext Result.failure(it) }
            }
            Result.success(totalSaved)
        }

    suspend fun updateAllDownloadedPacks(language: AppLanguage): Result<Int> =
        withContext(Dispatchers.IO) {
            val existing = _state.value.downloadedPacks
            if (existing.isEmpty()) {
                return@withContext downloadAllCuratedPacks(language)
            }
            var totalSaved = 0
            for (pack in existing) {
                val res = if (!pack.isCustomTopic) {
                    downloadCuratedPack(pack.packId, language)
                } else {
                    val topicQuery = pack.title.removePrefix("Tema: ").trim()
                    downloadCustomTopic(topicQuery, language)
                }
                res.onSuccess { totalSaved += it }
                    .onFailure { return@withContext Result.failure(it) }
            }
            Result.success(totalSaved)
        }

    suspend fun downloadCustomTopic(topicQuery: String, language: AppLanguage): Result<Int> =
        withContext(Dispatchers.IO) {
            val cleanTopic = topicQuery.trim()
            if (cleanTopic.length < 2) {
                return@withContext Result.failure(IllegalArgumentException("Escribe un tema de al menos 2 caracteres."))
            }
            val langHost = resolveWikiLangHost(language)
            refreshSnapshot(
                isDownloading = true,
                progressLabel = "Buscando artículos de \"$cleanTopic\" en Wikipedia...",
                progressFraction = 0.1f,
                lastError = null,
            )
            val discoveredTitles = runCatching { searchWikipediaTitles(cleanTopic, langHost, 16) }
                .getOrElse { err ->
                    refreshSnapshot(isDownloading = false, progressLabel = "", progressFraction = 0f, lastError = err.localizedMessage)
                    return@withContext Result.failure(err)
                }

            val finalTitles = if (discoveredTitles.isEmpty() && langHost != "en") {
                runCatching { searchWikipediaTitles(cleanTopic, "en", 16) }.getOrDefault(emptyList())
            } else {
                discoveredTitles
            }
            val targetHost = if (discoveredTitles.isEmpty() && finalTitles.isNotEmpty()) "en" else langHost
            if (finalTitles.isEmpty()) {
                val errMsg = "No se encontraron artículos de Wikipedia para \"$cleanTopic\"."
                refreshSnapshot(isDownloading = false, progressLabel = "", progressFraction = 0f, lastError = errMsg)
                return@withContext Result.failure(IllegalStateException(errMsg))
            }

            val slug = normalizeText(cleanTopic).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40)
            val packId = "topic_${slug.ifBlank { cleanTopic.hashCode().toString() }}"
            downloadTitleListIntoPack(
                packId = packId,
                packTitle = "Tema: $cleanTopic",
                packDescription = "Paquete temático descargado para consulta offline (${finalTitles.size} artículos).",
                langHost = targetHost,
                titles = finalTitles,
            )
        }

    private fun downloadTitleListIntoPack(
        packId: String,
        packTitle: String,
        packDescription: String,
        langHost: String,
        titles: List<String>,
    ): Result<Int> {
        return try {
            refreshSnapshot(
                isDownloading = true,
                progressLabel = "Descargando $packTitle (0/${titles.size})...",
                progressFraction = 0.05f,
                lastError = null,
            )
            val chunks = titles.distinct().chunked(12)
            val fetchedByTitle = linkedMapOf<String, LocalWikiArticle>()
            val nowMs = System.currentTimeMillis()
            var chunkFailures = 0

            chunks.forEachIndexed { idx, batch ->
                val batchArticles = runCatching {
                    fetchWikipediaBatch(batch, langHost, packId, nowMs)
                }.onFailure { err ->
                    chunkFailures++
                    Log.w(WIKI_TAG, "Batch ${idx + 1} failed (${err.localizedMessage}); retrying individually")
                }.getOrDefault(emptyList())

                batchArticles.forEach { art ->
                    fetchedByTitle[normalizeText(art.title)] = art
                }

                // If a batch returned very few results (or failed), retry missing items individually via REST summary fallback
                if (batchArticles.size < (batch.size / 2).coerceAtLeast(1)) {
                    batch.forEach { singleTitle ->
                        if (!fetchedByTitle.containsKey(normalizeText(singleTitle))) {
                            runCatching { fetchSingleSummaryFallback(singleTitle, langHost, packId, nowMs) }
                                .getOrNull()
                                ?.let { fetchedByTitle[normalizeText(it.title)] = it }
                        }
                    }
                }

                val doneCount = ((idx + 1) * 12).coerceAtMost(titles.size)
                val frac = (idx + 1).toFloat() / chunks.size.coerceAtLeast(1).toFloat()
                refreshSnapshot(
                    isDownloading = true,
                    progressLabel = "Descargando $packTitle ($doneCount/${titles.size}) · ${fetchedByTitle.size} guardados…",
                    progressFraction = frac.coerceIn(0.08f, 0.95f),
                    lastError = null,
                )
            }

            val fetched = fetchedByTitle.values.toList()
            if (fetched.isEmpty()) {
                val msg = if (chunkFailures > 0) {
                    "No se pudo conectar con Wikipedia ($langHost). Revisa tu conexión e intenta de nuevo."
                } else {
                    "No se pudieron descargar artículos de Wikipedia ($langHost)."
                }
                refreshSnapshot(isDownloading = false, progressLabel = "", progressFraction = 0f, lastError = msg)
                return Result.failure(IllegalStateException(msg))
            }

            val db = dbHelper.writableDatabase
            db.beginTransaction()
            var storedPackCount = fetched.size
            try {
                // Delete previous entries of this pack and any colliding (title, lang) explicitly
                db.delete("articles", "pack_id = ?", arrayOf(packId))
                fetched.forEach { art ->
                    db.delete("articles", "title = ? AND lang = ?", arrayOf(art.title, art.lang))
                    val cv = ContentValues().apply {
                        put("pack_id", packId)
                        put("title", art.title)
                        put("norm_title", normalizeText(art.title))
                        put("lang", art.lang)
                        put("summary", art.summary)
                        put("body", art.body)
                        put("url", art.url)
                        put("updated_at_ms", nowMs)
                    }
                    db.insertWithOnConflict("articles", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
                // Sync standalone FTS4 index cleanly (avoids SQLITE_ERROR from legacy external-content triggers)
                syncFtsIndex(db)

                db.rawQuery("SELECT COUNT(*) FROM articles WHERE pack_id = ?", arrayOf(packId)).use { c ->
                    if (c.moveToFirst()) storedPackCount = c.getInt(0)
                }

                val packCv = ContentValues().apply {
                    put("pack_id", packId)
                    put("title", packTitle)
                    put("description", packDescription)
                    put("lang", langHost.uppercase(Locale.ROOT))
                    put("article_count", storedPackCount)
                    put("updated_at_ms", nowMs)
                }
                db.insertWithOnConflict("wiki_packs", null, packCv, SQLiteDatabase.CONFLICT_REPLACE)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            refreshSnapshot(
                isDownloading = false,
                progressLabel = "",
                progressFraction = 1f,
                lastError = null,
            )
            Result.success(storedPackCount)
        } catch (e: Exception) {
            Log.e(WIKI_TAG, "Wikipedia pack download failed: $packId", e)
            refreshSnapshot(
                isDownloading = false,
                progressLabel = "",
                progressFraction = 0f,
                lastError = e.localizedMessage ?: "Error al descargar Wikipedia Local",
            )
            Result.failure(e)
        }
    }

    suspend fun deletePack(packId: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("articles", "pack_id = ?", arrayOf(packId))
            db.delete("wiki_packs", "pack_id = ?", arrayOf(packId))
            syncFtsIndex(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshSnapshot(lastError = null)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("articles", null, null)
            db.delete("wiki_packs", null, null)
            syncFtsIndex(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshSnapshot(lastError = null)
    }

    private fun syncFtsIndex(db: SQLiteDatabase) {
        runCatching {
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS articles_fts USING fts4(title, summary, body)")
            db.execSQL("DELETE FROM articles_fts")
            db.execSQL(
                "INSERT INTO articles_fts(docid, title, summary, body) SELECT id, title, summary, body FROM articles"
            )
        }.onFailure { err ->
            Log.w(WIKI_TAG, "Standalone FTS sync skipped: ${err.localizedMessage}")
        }
    }

    suspend fun searchLocalArticles(query: String, limit: Int = 6): List<LocalWikiArticle> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            val db = dbHelper.readableDatabase
            if (clean.isBlank()) {
                return@withContext queryRawArticles(
                    sql = "SELECT id, pack_id, title, lang, summary, body, url, updated_at_ms FROM articles ORDER BY updated_at_ms DESC, title ASC LIMIT ?",
                    args = arrayOf(limit.toString()),
                    db = db,
                )
            }

            val keywords = extractOfflineKeywords(clean)
            val results = linkedMapOf<Long, LocalWikiArticle>()

            // 1. Direct normalized title match first (highest precision)
            val normQuery = normalizeText(clean)
            keywords.take(4).forEach { kw ->
                val rows = queryRawArticles(
                    sql = "SELECT id, pack_id, title, lang, summary, body, url, updated_at_ms FROM articles WHERE norm_title LIKE ? LIMIT ?",
                    args = arrayOf("%$kw%", limit.toString()),
                    db = db,
                )
                rows.forEach { results.putIfAbsent(it.id, it) }
            }

            // 2. Full-text FTS4 search if we need more articles
            if (results.size < limit && keywords.isNotEmpty()) {
                val ftsQuery = keywords.take(5).joinToString(" OR ") { "\"$it\"" }
                runCatching {
                    val ftsRows = queryRawArticles(
                        sql = """
                            SELECT a.id, a.pack_id, a.title, a.lang, a.summary, a.body, a.url, a.updated_at_ms
                            FROM articles a
                            JOIN articles_fts f ON a.id = f.docid
                            WHERE articles_fts MATCH ?
                            LIMIT ?
                        """.trimIndent(),
                        args = arrayOf(ftsQuery, limit.toString()),
                        db = db,
                    )
                    ftsRows.forEach { results.putIfAbsent(it.id, it) }
                }
            }

            // 3. Fallback LIKE scan across body/summary if FTS missed unaccented vs accented variants
            if (results.size < limit) {
                val primaryKw = keywords.firstOrNull() ?: normQuery.take(24)
                if (primaryKw.length >= 2) {
                    val likeRows = queryRawArticles(
                        sql = "SELECT id, pack_id, title, lang, summary, body, url, updated_at_ms FROM articles WHERE LOWER(body) LIKE ? OR LOWER(title) LIKE ? LIMIT ?",
                        args = arrayOf("%$primaryKw%", "%$primaryKw%", limit.toString()),
                        db = db,
                    )
                    likeRows.forEach { results.putIfAbsent(it.id, it) }
                }
            }

            // Score by keyword frequency in title + summary
            results.values.sortedByDescending { art ->
                val normT = normalizeText(art.title)
                val normB = normalizeText(art.summary)
                var score = 0
                if (normT == normQuery) score += 100
                if (normT.contains(normQuery)) score += 45
                keywords.forEach { kw ->
                    if (normT.contains(kw)) score += 20
                    if (normB.contains(kw)) score += 5
                }
                score
            }.take(limit)
        }

    fun buildOfflineAssistantReply(
        rawPrompt: String,
        wikiHits: List<LocalWikiArticle>,
        libraryDocs: List<LibraryDocument>,
        language: AppLanguage,
    ): String = buildString {
        if (wikiHits.isEmpty() && libraryDocs.isEmpty()) {
            appendLine("### Respuesta sin conexión (Wikipedia Local)")
            appendLine()
            appendLine("Enoc está en **modo sin conexión** con Wikipedia Local activa (${_state.value.totalArticles} artículos en el dispositivo), pero no encontró artículos exactos sobre **\"$rawPrompt\"**.")
            appendLine()
            appendLine("**Sugerencia:** Cuando recuperes Wi-Fi o datos móviles, ve a **Memoria → Wikipedia** y descarga un paquete temático sobre ese tema para consultarlo sin internet.")
            return@buildString
        }

        appendLine("### Wikipedia Local (Modo sin conexión)")
        appendLine()
        if (wikiHits.isNotEmpty()) {
            wikiHits.forEachIndexed { index, art ->
                appendLine("#### ${index + 1}. ${art.title} *(Wikipedia ${art.lang})*")
                val excerpt = if (art.body.length > 1400) {
                    art.body.take(1400).substringBeforeLast('.') + "."
                } else {
                    art.body
                }
                appendLine(excerpt)
                if (art.url.isNotBlank()) {
                    appendLine("- Fuente: ${art.url}")
                }
                appendLine()
            }
        }
        if (libraryDocs.isNotEmpty()) {
            appendLine("---")
            appendLine("### Documentos de tu Biblioteca Viva")
            libraryDocs.forEach { doc ->
                appendLine("**${DocumentExtractor.sanitizeText(doc.title)}** (${doc.fileName}):")
                appendLine(DocumentExtractor.sanitizeText(doc.content).take(750))
                appendLine()
            }
        }
        append("_Respondido localmente sin internet desde tu base Wikipedia Local (se desactiva automáticamente al reconectarte)._")
    }

    private fun queryRawArticles(sql: String, args: Array<String>, db: SQLiteDatabase): List<LocalWikiArticle> {
        val list = mutableListOf<LocalWikiArticle>()
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                list += LocalWikiArticle(
                    id = c.getLong(0),
                    packId = c.getString(1),
                    title = c.getString(2),
                    lang = c.getString(3),
                    summary = c.getString(4),
                    body = c.getString(5),
                    url = c.getString(6),
                    updatedAtMs = c.getLong(7),
                )
            }
        }
        return list
    }

    private fun searchWikipediaTitles(topic: String, langHost: String, limit: Int): List<String> {
        val encoded = URLEncoder.encode(topic, StandardCharsets.UTF_8.name())
        val url = "https://$langHost.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=${limit.coerceIn(1, 20)}&utf8=1&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; offline-reader)")
            .header("Accept", "application/json")
            .get()
            .build()
        val body = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Wikipedia HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val title = arr.optJSONObject(i)?.optString("title").orEmpty().trim()
                if (title.isNotBlank()) add(title)
            }
        }
    }

    private fun fetchWikipediaBatch(
        titles: List<String>,
        langHost: String,
        packId: String,
        nowMs: Long,
    ): List<LocalWikiArticle> {
        val joinedTitles = titles.joinToString("|")
        val encoded = URLEncoder.encode(joinedTitles, StandardCharsets.UTF_8.name())
        val collected = linkedMapOf<String, LocalWikiArticle>()
        var exContinue: String? = null
        var safetyPages = 0

        // Follow MediaWiki excontinue pagination so batches never silently drop articles
        while (safetyPages < 6) {
            safetyPages++
            val contParam = if (!exContinue.isNullOrBlank()) {
                "&excontinue=${URLEncoder.encode(exContinue, StandardCharsets.UTF_8.name())}"
            } else ""
            val url = "https://$langHost.wikipedia.org/w/api.php?action=query&prop=extracts|info&exintro=1&exlimit=max&explaintext=1&exchars=4000&inprop=url&redirects=1&titles=$encoded&format=json&utf8=1$contParam"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; offline-reader)")
                .header("Accept", "application/json")
                .get()
                .build()

            val body = http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Wikipedia HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val root = JSONObject(body)
            val pagesObj = root.optJSONObject("query")?.optJSONObject("pages")
            if (pagesObj != null) {
                val keys = pagesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val page = pagesObj.optJSONObject(key) ?: continue
                    if (page.has("missing")) continue
                    val title = DocumentExtractor.sanitizeText(page.optString("title")).trim()
                    val extract = DocumentExtractor.sanitizeText(page.optString("extract")).trim()
                    val fullUrl = page.optString("fullurl").trim().ifBlank {
                        "https://$langHost.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8.name())}"
                    }
                    if (title.isNotBlank() && extract.length >= 40) {
                        val summary = extract.lineSequence().firstOrNull { it.isNotBlank() }?.take(340) ?: extract.take(340)
                        collected[normalizeText(title)] = LocalWikiArticle(
                            id = 0L,
                            packId = packId,
                            title = title,
                            lang = langHost.uppercase(Locale.ROOT),
                            summary = summary,
                            body = extract,
                            url = fullUrl,
                            updatedAtMs = nowMs,
                        )
                    }
                }
            }
            val nextCont = root.optJSONObject("continue")?.optString("excontinue").orEmpty()
            if (nextCont.isBlank() || nextCont == exContinue) break
            exContinue = nextCont
        }
        return collected.values.toList()
    }

    private fun fetchSingleSummaryFallback(
        title: String,
        langHost: String,
        packId: String,
        nowMs: Long,
    ): LocalWikiArticle? {
        val slug = URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8.name()).replace("+", "%20")
        val req = Request.Builder()
            .url("https://$langHost.wikipedia.org/api/rest_v1/page/summary/$slug")
            .header("User-Agent", "EnocAndroidAssistant/10.3 (https://enoc.app; offline-reader)")
            .header("Accept", "application/json")
            .get()
            .build()
        return http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val json = JSONObject(resp.body?.string().orEmpty())
            val resolvedTitle = DocumentExtractor.sanitizeText(json.optString("title")).trim()
            val extract = DocumentExtractor.sanitizeText(json.optString("extract")).trim()
            if (resolvedTitle.isBlank() || extract.length < 40) return@use null
            val url = json.optJSONObject("content_urls")
                ?.optJSONObject("desktop")
                ?.optString("page")
                .orEmpty()
                .ifBlank { "https://$langHost.wikipedia.org/wiki/$slug" }
            LocalWikiArticle(
                id = 0L,
                packId = packId,
                title = resolvedTitle,
                lang = langHost.uppercase(Locale.ROOT),
                summary = extract.take(340),
                body = extract,
                url = url,
                updatedAtMs = nowMs,
            )
        }
    }

    private fun resolveWikiLangHost(language: AppLanguage): String = when (language) {
        AppLanguage.ES -> "es"
        AppLanguage.EN -> "en"
        AppLanguage.PT -> "pt"
        AppLanguage.FR -> "fr"
    }

    private fun extractOfflineKeywords(raw: String): List<String> {
        val stop = setOf(
            "que", "como", "cual", "cuales", "donde", "cuando", "quien", "sobre", "acerca",
            "para", "con", "sin", "por", "una", "uno", "unos", "unas", "los", "las", "del",
            "este", "esta", "estos", "estas", "dime", "explica", "explicame", "busca", "buscame",
            "enoc", "what", "how", "who", "where", "when", "why", "about", "explain", "tell", "the", "and"
        )
        return normalizeText(raw)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in stop }
            .distinct()
    }

    private fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private class WikiSqliteHelper(context: Context) :
        SQLiteOpenHelper(context, WIKI_DB_NAME, null, WIKI_DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS wiki_packs (
                    pack_id TEXT PRIMARY KEY,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    lang TEXT NOT NULL,
                    article_count INTEGER NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS articles (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    pack_id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    norm_title TEXT NOT NULL,
                    lang TEXT NOT NULL,
                    summary TEXT NOT NULL,
                    body TEXT NOT NULL,
                    url TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    UNIQUE(title, lang) ON CONFLICT REPLACE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_articles_pack ON articles(pack_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_articles_norm_title ON articles(norm_title)")
            ensureStandaloneFtsSchema(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Migrate v1 -> v2 cleanly: remove broken external-content FTS4 triggers while keeping all downloaded articles
            ensureStandaloneFtsSchema(db)
        }

        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            if (!db.isReadOnly) {
                ensureStandaloneFtsSchema(db)
            }
        }

        private fun ensureStandaloneFtsSchema(db: SQLiteDatabase) {
            runCatching {
                db.execSQL("DROP TRIGGER IF EXISTS articles_ai")
                db.execSQL("DROP TRIGGER IF EXISTS articles_ad")
                db.execSQL("DROP TRIGGER IF EXISTS articles_au")

                var needsRecreate = false
                var tableExists = false
                db.rawQuery(
                    "SELECT sql FROM sqlite_master WHERE type='table' AND name='articles_fts'",
                    null,
                ).use { c ->
                    if (c.moveToFirst()) {
                        tableExists = true
                        val sql = c.getString(0).orEmpty()
                        if (sql.contains("content=", ignoreCase = true)) {
                            needsRecreate = true
                        }
                    }
                }

                if (needsRecreate) {
                    db.execSQL("DROP TABLE IF EXISTS articles_fts")
                    tableExists = false
                }

                if (!tableExists) {
                    db.execSQL(
                        "CREATE VIRTUAL TABLE IF NOT EXISTS articles_fts USING fts4(title, summary, body)"
                    )
                    db.execSQL(
                        "INSERT INTO articles_fts(docid, title, summary, body) SELECT id, title, summary, body FROM articles"
                    )
                }
            }.onFailure { err ->
                Log.w(WIKI_TAG, "ensureStandaloneFtsSchema warning: ${err.localizedMessage}")
            }
        }
    }
}
