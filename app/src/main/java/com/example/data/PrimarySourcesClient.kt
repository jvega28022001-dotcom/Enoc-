package com.example.data

import com.example.core.EnocTechnicalDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class PrimaryArchiveSource(val labelEs: String) {
    INTERNET_ARCHIVE("Internet Archive"),
    LIBRARY_OF_CONGRESS("Library of Congress"),
    OPENAIRE("OpenAIRE"),
    GOOGLE_BOOKS("Google Books"),
}

data class PrimarySourceHit(
    val source: PrimaryArchiveSource,
    val title: String,
    val creator: String,
    val year: String,
    val institution: String,
    val identifier: String,
    val url: String,
    val snippet: String,
    val fullTextAvailable: Boolean,
) {
    val accessTagEs: String
        get() = if (fullTextAvailable) "Texto/vista disponible" else "Solo metadato/resumen"

    fun toProvenanceCard(): SourceProvenanceCard = SourceProvenanceCard(
        title = title,
        creator = creator,
        date = year,
        publisherOrInstitution = institution.ifBlank { source.labelEs },
        identifierOrUrl = url.ifBlank { identifier },
        sourceTier = if (source == PrimaryArchiveSource.INTERNET_ARCHIVE || source == PrimaryArchiveSource.LIBRARY_OF_CONGRESS) {
            SourceEvidenceTier.PRIMARY
        } else {
            SourceEvidenceTier.ABSTRACT_ONLY
        },
        editionOrVersion = source.labelEs,
        fullTextAvailable = fullTextAvailable,
        notes = snippet.take(260),
    )
}

data class IiifManifestSummary(
    val manifestUrl: String,
    val apiVersion: String,
    val label: String,
    val attribution: String,
    val rights: String,
    val canvasCount: Int,
    val sampleCanvasLabels: List<String>,
)

data class OaiPmhRecord(
    val identifier: String,
    val title: String,
    val creator: String,
    val date: String,
    val rights: String,
)

/**
 * Zero-key HTTPS client for historical & academic primary archives:
 * Internet Archive, Library of Congress, OpenAIRE, Google Books, plus IIIF Manifest & OAI-PMH 2.0 readers.
 * Clearly distinguishes metadata/abstract results from full-text availability.
 */
class PrimarySourcesClient {

    suspend fun searchAll(
        rawQuery: String,
        selectedSources: Set<PrimaryArchiveSource> = PrimaryArchiveSource.entries.toSet(),
        limitPerSource: Int = 4,
    ): List<PrimarySourceHit> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isBlank()) return@withContext emptyList()
        coroutineScope {
            val jobs = selectedSources.map { src ->
                async {
                    runCatching {
                        when (src) {
                            PrimaryArchiveSource.INTERNET_ARCHIVE -> searchInternetArchive(query, limitPerSource)
                            PrimaryArchiveSource.LIBRARY_OF_CONGRESS -> searchLibraryOfCongress(query, limitPerSource)
                            PrimaryArchiveSource.OPENAIRE -> searchOpenAire(query, limitPerSource)
                            PrimaryArchiveSource.GOOGLE_BOOKS -> searchGoogleBooks(query, limitPerSource)
                        }
                    }.getOrDefault(emptyList())
                }
            }
            jobs.flatMap { it.await() }
        }
    }

    private fun searchInternetArchive(query: String, limit: Int): List<PrimarySourceHit> {
        val enc = URLEncoder.encode("($query) AND mediatype:(texts)", "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$enc&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=description&fl[]=publisher&rows=${limit.coerceIn(1, 8)}&output=json"
        val root = JSONObject(httpGetHttps(url))
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        return buildList {
            for (i in 0 until docs.length()) {
                val d = docs.optJSONObject(i) ?: continue
                val id = d.optString("identifier").trim()
                val title = d.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                val creator = d.opt("creator")?.let {
                    if (it is org.json.JSONArray) (0 until minOf(it.length(), 3)).joinToString(", ") { k -> it.optString(k) } else it.toString()
                }.orEmpty()
                val desc = d.opt("description")?.let {
                    if (it is org.json.JSONArray) it.optString(0) else it.toString()
                }.orEmpty().replace(Regex("<[^>]+>"), " ").trim().take(240)
                add(
                    PrimarySourceHit(
                        source = PrimaryArchiveSource.INTERNET_ARCHIVE,
                        title = title,
                        creator = creator,
                        year = d.optString("year"),
                        institution = d.optString("publisher").ifBlank { "Internet Archive" },
                        identifier = id,
                        url = "https://archive.org/details/$id",
                        snippet = desc,
                        fullTextAvailable = true,
                    )
                )
            }
        }
    }

    private fun searchLibraryOfCongress(query: String, limit: Int): List<PrimarySourceHit> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.loc.gov/search/?q=$enc&fo=json&c=${limit.coerceIn(1, 8)}"
        val root = JSONObject(httpGetHttps(url))
        val results = root.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val title = r.optString("title").trim()
                val itemUrl = r.optString("id").ifBlank { r.optString("url") }.trim()
                if (title.isBlank() || !itemUrl.startsWith("http")) continue
                val contributors = r.optJSONArray("contributor")?.let { arr ->
                    (0 until minOf(arr.length(), 3)).joinToString(", ") { arr.optString(it) }
                }.orEmpty()
                val desc = r.optJSONArray("description")?.optString(0).orEmpty().take(240)
                val date = r.optString("date").take(10)
                val online = r.optBoolean("online_format", false) || r.optJSONArray("online_format")?.length()?.let { it > 0 } == true
                add(
                    PrimarySourceHit(
                        source = PrimaryArchiveSource.LIBRARY_OF_CONGRESS,
                        title = title,
                        creator = contributors,
                        year = date,
                        institution = "Library of Congress",
                        identifier = itemUrl,
                        url = itemUrl.replace("http://", "https://"),
                        snippet = desc,
                        fullTextAvailable = online,
                    )
                )
            }
        }
    }

    private fun searchOpenAire(query: String, limit: Int): List<PrimarySourceHit> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.openaire.eu/search/publications?keywords=$enc&size=${limit.coerceIn(1, 8)}&format=json"
        val root = JSONObject(httpGetHttps(url))
        val results = root.optJSONObject("response")
            ?.optJSONObject("results")
            ?.optJSONArray("result") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val res = results.optJSONObject(i) ?: continue
                val oaf = res.optJSONObject("metadata")
                    ?.optJSONObject("oaf:entity")
                    ?.optJSONObject("oaf:result") ?: continue
                val titleObj = oaf.opt("title")
                val title = when (titleObj) {
                    is JSONObject -> titleObj.optString("$")
                    is org.json.JSONArray -> titleObj.optJSONObject(0)?.optString("$").orEmpty()
                    else -> ""
                }.trim()
                if (title.isBlank()) continue
                val creatorObj = oaf.opt("creator")
                val creator = when (creatorObj) {
                    is JSONObject -> creatorObj.optString("$")
                    is org.json.JSONArray -> (0 until minOf(creatorObj.length(), 3))
                        .mapNotNull { creatorObj.optJSONObject(it)?.optString("$") }
                        .joinToString(", ")
                    else -> ""
                }
                val date = oaf.optJSONObject("dateofacceptance")?.optString("$").orEmpty().take(4)
                val desc = oaf.optJSONObject("description")?.optString("$").orEmpty().take(240)
                val doiId = res.optJSONObject("header")
                    ?.optJSONObject("dri:objIdentifier")?.optString("$").orEmpty()
                val link = oaf.optJSONObject("bestaccessright")?.optString("@classname").orEmpty()
                val isOa = link.contains("OPEN", ignoreCase = true)
                add(
                    PrimarySourceHit(
                        source = PrimaryArchiveSource.OPENAIRE,
                        title = title,
                        creator = creator,
                        year = date,
                        institution = "OpenAIRE",
                        identifier = doiId,
                        url = "https://explore.openaire.eu/search/publication?articleId=$doiId",
                        snippet = desc,
                        fullTextAvailable = isOa,
                    )
                )
            }
        }
    }

    private fun searchGoogleBooks(query: String, limit: Int): List<PrimarySourceHit> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.googleapis.com/books/v1/volumes?q=$enc&maxResults=${limit.coerceIn(1, 8)}"
        val root = JSONObject(httpGetHttps(url))
        val items = root.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val info = item.optJSONObject("volumeInfo") ?: continue
                val title = info.optString("title").trim()
                if (title.isBlank()) continue
                val authors = info.optJSONArray("authors")?.let { arr ->
                    (0 until minOf(arr.length(), 4)).joinToString(", ") { arr.optString(it) }
                }.orEmpty()
                val desc = info.optString("description").take(240)
                val link = info.optString("infoLink").ifBlank { info.optString("previewLink") }
                val access = item.optJSONObject("accessInfo")?.optString("viewability").orEmpty()
                val hasView = access == "ALL_PAGES" || access == "PARTIAL"
                add(
                    PrimarySourceHit(
                        source = PrimaryArchiveSource.GOOGLE_BOOKS,
                        title = title,
                        creator = authors,
                        year = info.optString("publishedDate").take(4),
                        institution = info.optString("publisher").ifBlank { "Google Books" },
                        identifier = item.optString("id"),
                        url = link.replace("http://", "https://"),
                        snippet = desc,
                        fullTextAvailable = hasView,
                    )
                )
            }
        }
    }

    /**
     * Inspects a public IIIF Presentation API v2 or v3 Manifest (folios/manuscript metadata only).
     */
    suspend fun inspectIiifManifest(rawUrl: String): Result<IiifManifestSummary> = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim()
        if (!clean.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Usa una URL HTTPS de manifiesto IIIF."))
        }
        runCatching {
            val root = JSONObject(httpGetHttps(clean))
            val contextStr = root.opt("@context")?.toString().orEmpty()
            val isV3 = contextStr.contains("presentation/3") || root.has("items")
            val label = extractIiifText(root.opt("label"))
            val rights = root.optString("rights").ifBlank { root.optString("license") }
            val attribution = extractIiifText(root.opt("requiredStatement") ?: root.opt("attribution"))
            val canvases = if (isV3) {
                root.optJSONArray("items")
            } else {
                root.optJSONArray("sequences")?.optJSONObject(0)?.optJSONArray("canvases")
            }
            val count = canvases?.length() ?: 0
            val samples = buildList {
                if (canvases != null) {
                    for (i in 0 until minOf(count, 6)) {
                        val c = canvases.optJSONObject(i) ?: continue
                        add(extractIiifText(c.opt("label")).ifBlank { "Folio ${i + 1}" })
                    }
                }
            }
            IiifManifestSummary(
                manifestUrl = clean,
                apiVersion = if (isV3) "IIIF Presentation 3.0" else "IIIF Presentation 2.x",
                label = label.ifBlank { "Manifiesto IIIF" },
                attribution = attribution.take(180),
                rights = rights.take(180),
                canvasCount = count,
                sampleCanvasLabels = samples,
            )
        }
    }

    /**
     * Reads up to [maxRecords] Dublin Core records from a public OAI-PMH 2.0 endpoint.
     * Strictly uses XmlPullParser (no XXE / DTD entity expansion).
     */
    suspend fun queryOaiPmh(rawBaseUrl: String, maxRecords: Int = 8): Result<List<OaiPmhRecord>> = withContext(Dispatchers.IO) {
        val base = rawBaseUrl.trim().substringBefore("?")
        if (!base.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Usa una URL base HTTPS de OAI-PMH."))
        }
        runCatching {
            val xml = httpGetHttps("$base?verb=ListRecords&metadataPrefix=oai_dc")
            parseOaiDcRecords(xml, maxRecords)
        }
    }

    private fun parseOaiDcRecords(xml: String, maxRecords: Int): List<OaiPmhRecord> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        val records = mutableListOf<OaiPmhRecord>()
        var inRecord = false
        var tag = ""
        var id = ""
        var title = ""
        var creator = ""
        var date = ""
        var rights = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && records.size < maxRecords) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.orEmpty().lowercase()
                    if (name == "record") {
                        inRecord = true
                        id = ""; title = ""; creator = ""; date = ""; rights = ""
                    } else if (inRecord) {
                        tag = name
                    }
                }
                XmlPullParser.TEXT -> if (inRecord) {
                    val t = parser.text.orEmpty().trim()
                    if (t.isNotBlank()) {
                        when {
                            tag.endsWith("identifier") && id.isBlank() -> id = t
                            tag.endsWith("title") && title.isBlank() -> title = t
                            tag.endsWith("creator") && creator.isBlank() -> creator = t
                            tag.endsWith("date") && date.isBlank() -> date = t
                            tag.endsWith("rights") && rights.isBlank() -> rights = t
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.orEmpty().lowercase()
                    if (name == "record" && inRecord) {
                        if (title.isNotBlank()) {
                            records.add(OaiPmhRecord(id, title, creator, date, rights))
                        }
                        inRecord = false
                    }
                    tag = ""
                }
            }
            event = parser.next()
        }
        return records
    }

    private fun extractIiifText(raw: Any?): String = when (raw) {
        is String -> raw.trim()
        is JSONObject -> {
            if (raw.has("value")) extractIiifText(raw.opt("value"))
            else {
                val keys = raw.keys()
                var found = ""
                while (keys.hasNext() && found.isBlank()) {
                    val k = keys.next()
                    val v = raw.optJSONArray(k)
                    if (v != null && v.length() > 0) found = v.optString(0)
                }
                found.trim()
            }
        }
        else -> ""
    }

    private fun httpGetHttps(urlStr: String): String {
        val url = URL(urlStr)
        if (url.protocol != "https") throw SecurityException("Solo HTTPS permitido.")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 14_000
            setRequestProperty("User-Agent", EnocTechnicalDiagnostics.USER_AGENT_ACADEMIC)
            setRequestProperty("Accept", "application/json, application/xml, text/xml;q=0.9")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
