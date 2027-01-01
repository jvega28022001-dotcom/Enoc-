package com.example.data

import android.content.Context
import com.example.core.EnocTechnicalDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class SourceEvidenceTier(val labelEs: String) {
    PRIMARY("Fuente primaria"),
    CRITICAL_EDITION("Edición crítica"),
    TRANSLATION("Traducción"),
    SECONDARY("Estudio secundario"),
    ABSTRACT_ONLY("Solo resumen/metadato"),
}

enum class ClaimVerificationStatus(val labelEs: String) {
    VERIFIED("Verificada"),
    PARTIAL("Parcial"),
    PENDING("Pendiente"),
    DISPUTED("Cuestionada"),
}

enum class EvidenceRelationKind(val labelEs: String) {
    DIRECT("Directa"),
    INDIRECT("Indirecta"),
    CONTEXTUAL("Contextual"),
    INTERPRETIVE("Interpretativa"),
}

/**
 * Dublin Core-inspired provenance card for every source incorporated into Enoc's research.
 */
data class SourceProvenanceCard(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val creator: String = "",
    val date: String = "",
    val consultedAt: String = todayIso(),
    val publisherOrInstitution: String = "",
    val identifierOrUrl: String = "",
    val sourceTier: SourceEvidenceTier = SourceEvidenceTier.ABSTRACT_ONLY,
    val editionOrVersion: String = "",
    val language: String = "es",
    val rights: String = "Por verificar",
    val fullTextAvailable: Boolean = false,
    val notes: String = "",
)

/**
 * Explicit Claim <-> Evidence link separating assertions from verified citations.
 */
data class ClaimEvidenceEntry(
    val id: String = UUID.randomUUID().toString(),
    val claim: String,
    val sourceRef: String,
    val location: String = "", // page, chapter, paragraph, folio, DOI section
    val evidenceKind: EvidenceRelationKind = EvidenceRelationKind.DIRECT,
    val status: ClaimVerificationStatus = ClaimVerificationStatus.PENDING,
    val notes: String = "",
    val updatedAt: String = todayIso(),
)

data class DoiVerificationResult(
    val doi: String,
    val crossrefFound: Boolean,
    val openAlexFound: Boolean,
    val title: String,
    val authors: String,
    val year: String,
    val container: String,
    val publisher: String,
    val url: String,
    val isOpenAccess: Boolean,
    val discrepancies: List<String>,
    val statusLabelEs: String,
) {
    fun toBibTex(): String {
        val key = (authors.substringBefore(",").substringBefore(" ").lowercase(Locale.ROOT)
            .replace(Regex("[^a-z]"), "").ifBlank { "ref" }) + year.ifBlank { "nd" }
        return buildString {
            appendLine("@article{$key,")
            appendLine("  title = {${title.replace("{", "").replace("}", "")}},")
            if (authors.isNotBlank()) appendLine("  author = {${authors}},")
            if (container.isNotBlank()) appendLine("  journal = {${container}},")
            if (year.isNotBlank()) appendLine("  year = {${year}},")
            if (publisher.isNotBlank()) appendLine("  publisher = {${publisher}},")
            appendLine("  doi = {${doi}},")
            if (url.isNotBlank()) appendLine("  url = {${url}},")
            append("}")
        }
    }

    fun toRis(): String = buildString {
        appendLine("TY  - JOUR")
        appendLine("TI  - $title")
        authors.split(";").map { it.trim() }.filter { it.isNotBlank() }.forEach {
            appendLine("AU  - $it")
        }
        if (container.isNotBlank()) appendLine("JO  - $container")
        if (year.isNotBlank()) appendLine("PY  - $year")
        if (publisher.isNotBlank()) appendLine("PB  - $publisher")
        appendLine("DO  - $doi")
        if (url.isNotBlank()) appendLine("UR  - $url")
        append("ER  - ")
    }

    fun toCslJson(): String {
        val obj = JSONObject()
        obj.put("id", doi)
        obj.put("type", "article-journal")
        obj.put("title", title)
        obj.put("DOI", doi)
        if (url.isNotBlank()) obj.put("URL", url)
        if (container.isNotBlank()) obj.put("container-title", container)
        if (publisher.isNotBlank()) obj.put("publisher", publisher)
        val authorArr = JSONArray()
        authors.split(";").map { it.trim() }.filter { it.isNotBlank() }.forEach { name ->
            authorArr.put(JSONObject().put("literal", name))
        }
        obj.put("author", authorArr)
        year.toIntOrNull()?.let { yr ->
            obj.put("issued", JSONObject().put("date-parts", JSONArray().put(JSONArray().put(yr))))
        }
        return obj.toString(2)
    }

    fun toProvenanceCard(): SourceProvenanceCard = SourceProvenanceCard(
        title = title.ifBlank { "DOI $doi" },
        creator = authors,
        date = year,
        publisherOrInstitution = publisher.ifBlank { container },
        identifierOrUrl = "https://doi.org/$doi",
        sourceTier = SourceEvidenceTier.ABSTRACT_ONLY,
        editionOrVersion = if (crossrefFound && openAlexFound) "Contrastado Crossref + OpenAlex" else "Registro único",
        rights = if (isOpenAccess) "Acceso abierto reportado" else "Por verificar",
        fullTextAvailable = false,
        notes = discrepancies.joinToString(" · ").ifBlank { "Metadatos verificados; no equivale a haber leído el texto completo." },
    )
}

private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/**
 * Zero-key HTTPS DOI verifier cross-checking Crossref and OpenAlex without sending user PII or fake emails.
 */
class ResearchProvenanceClient {

    private val doiRegex = Regex("""^10\.\d{4,9}/[-._;()/:A-Za-z0-9]+$""")

    fun normalizeDoi(raw: String): String {
        return raw.trim()
            .removePrefix("https://doi.org/")
            .removePrefix("http://doi.org/")
            .removePrefix("https://dx.doi.org/")
            .removePrefix("doi:")
            .removePrefix("DOI:")
            .trim()
    }

    fun isValidDoiFormat(raw: String): Boolean {
        val clean = normalizeDoi(raw)
        return doiRegex.matches(clean)
    }

    suspend fun verifyDoi(rawDoi: String): Result<DoiVerificationResult> = withContext(Dispatchers.IO) {
        val clean = normalizeDoi(rawDoi)
        if (!doiRegex.matches(clean)) {
            return@withContext Result.failure(
                IllegalArgumentException("Formato de DOI inválido. Ejemplo válido: 10.1038/nature12373")
            )
        }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val crossrefJson = runCatching { fetchHttpsJson("https://api.crossref.org/works/$encoded") }.getOrNull()
        val openAlexJson = runCatching { fetchHttpsJson("https://api.openalex.org/works/https://doi.org/$encoded") }.getOrNull()

        if (crossrefJson == null && openAlexJson == null) {
            return@withContext Result.failure(
                IllegalStateException("No se encontró el DOI $clean en Crossref ni en OpenAlex (o sin conexión).")
            )
        }

        val crMsg = crossrefJson?.optJSONObject("message")
        val crTitle = crMsg?.optJSONArray("title")?.optString(0).orEmpty().trim()
        val crYear = crMsg?.optJSONObject("published")
            ?.optJSONArray("date-parts")?.optJSONArray(0)?.optString(0).orEmpty()
            .ifBlank {
                crMsg?.optJSONObject("issued")?.optJSONArray("date-parts")?.optJSONArray(0)?.optString(0).orEmpty()
            }
        val crContainer = crMsg?.optJSONArray("container-title")?.optString(0).orEmpty().trim()
        val crPublisher = crMsg?.optString("publisher").orEmpty().trim()
        val crAuthors = buildList {
            val arr = crMsg?.optJSONArray("author")
            if (arr != null) {
                for (i in 0 until minOf(arr.length(), 8)) {
                    val a = arr.optJSONObject(i) ?: continue
                    val full = listOf(a.optString("given"), a.optString("family"))
                        .filter { it.isNotBlank() }.joinToString(" ")
                    if (full.isNotBlank()) add(full)
                }
            }
        }.joinToString("; ")

        val oaTitle = openAlexJson?.optString("title").orEmpty().trim()
        val oaYear = openAlexJson?.optInt("publication_year", 0)?.takeIf { it > 0 }?.toString().orEmpty()
        val oaOpenAccess = openAlexJson?.optJSONObject("open_access")?.optBoolean("is_oa", false) == true
        val oaAuthors = buildList {
            val arr = openAlexJson?.optJSONArray("authorships")
            if (arr != null) {
                for (i in 0 until minOf(arr.length(), 8)) {
                    val name = arr.optJSONObject(i)?.optJSONObject("author")?.optString("display_name").orEmpty()
                    if (name.isNotBlank()) add(name)
                }
            }
        }.joinToString("; ")
        val oaContainer = openAlexJson?.optJSONObject("primary_location")
            ?.optJSONObject("source")?.optString("display_name").orEmpty().trim()

        val discrepancies = mutableListOf<String>()
        if (crTitle.isNotBlank() && oaTitle.isNotBlank()) {
            val normCr = crTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            val normOa = oaTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            if (normCr != normOa) discrepancies += "Títulos ligeramente distintos entre Crossref y OpenAlex."
        }
        if (crYear.isNotBlank() && oaYear.isNotBlank() && crYear != oaYear) {
            discrepancies += "Año distinto: Crossref ($crYear) vs OpenAlex ($oaYear)."
        }

        val statusLabel = when {
            crossrefJson != null && openAlexJson != null && discrepancies.isEmpty() -> "Verificado (Crossref + OpenAlex)"
            crossrefJson != null && openAlexJson != null -> "Contrastado con diferencias"
            crossrefJson != null -> "Confirmado solo en Crossref"
            else -> "Confirmado solo en OpenAlex"
        }

        Result.success(
            DoiVerificationResult(
                doi = clean,
                crossrefFound = crossrefJson != null,
                openAlexFound = openAlexJson != null,
                title = crTitle.ifBlank { oaTitle },
                authors = crAuthors.ifBlank { oaAuthors },
                year = crYear.ifBlank { oaYear },
                container = crContainer.ifBlank { oaContainer },
                publisher = crPublisher,
                url = "https://doi.org/$clean",
                isOpenAccess = oaOpenAccess,
                discrepancies = discrepancies,
                statusLabelEs = statusLabel,
            )
        )
    }

    private fun fetchHttpsJson(urlStr: String): JSONObject {
        val url = URL(urlStr)
        if (url.protocol != "https") throw SecurityException("Solo HTTPS permitido.")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", EnocTechnicalDiagnostics.USER_AGENT_ACADEMIC)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Local offline-first store for Dublin Core provenance cards and Claim <-> Evidence links.
 */
class ResearchProvenanceStore(private val context: Context) {

    private val file: File
        get() = File(context.applicationContext.filesDir, "enoc_provenance_v1.json")

    private val _cards = MutableStateFlow<List<SourceProvenanceCard>>(emptyList())
    val cards: StateFlow<List<SourceProvenanceCard>> = _cards.asStateFlow()

    private val _claims = MutableStateFlow<List<ClaimEvidenceEntry>>(emptyList())
    val claims: StateFlow<List<ClaimEvidenceEntry>> = _claims.asStateFlow()

    init {
        load()
    }

    fun addOrUpdateCard(card: SourceProvenanceCard) {
        val list = _cards.value.toMutableList()
        val idx = list.indexOfFirst { it.id == card.id || (card.identifierOrUrl.isNotBlank() && it.identifierOrUrl == card.identifierOrUrl) }
        if (idx >= 0) list[idx] = card else list.add(0, card)
        _cards.value = list
        save()
    }

    fun removeCard(id: String) {
        _cards.value = _cards.value.filterNot { it.id == id }
        save()
    }

    fun addOrUpdateClaim(entry: ClaimEvidenceEntry) {
        val list = _claims.value.toMutableList()
        val idx = list.indexOfFirst { it.id == entry.id }
        if (idx >= 0) list[idx] = entry else list.add(0, entry)
        _claims.value = list
        save()
    }

    fun updateClaimStatus(id: String, status: ClaimVerificationStatus) {
        _claims.value = _claims.value.map {
            if (it.id == id) it.copy(status = status, updatedAt = todayIso()) else it
        }
        save()
    }

    fun removeClaim(id: String) {
        _claims.value = _claims.value.filterNot { it.id == id }
        save()
    }

    private fun save() {
        runCatching {
            val root = JSONObject()
            val cArr = JSONArray()
            _cards.value.take(200).forEach { c ->
                cArr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("title", c.title)
                        .put("creator", c.creator)
                        .put("date", c.date)
                        .put("consultedAt", c.consultedAt)
                        .put("publisher", c.publisherOrInstitution)
                        .put("identifierOrUrl", c.identifierOrUrl)
                        .put("sourceTier", c.sourceTier.name)
                        .put("edition", c.editionOrVersion)
                        .put("language", c.language)
                        .put("rights", c.rights)
                        .put("fullTextAvailable", c.fullTextAvailable)
                        .put("notes", c.notes)
                )
            }
            val eArr = JSONArray()
            _claims.value.take(300).forEach { e ->
                eArr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("claim", e.claim)
                        .put("sourceRef", e.sourceRef)
                        .put("location", e.location)
                        .put("evidenceKind", e.evidenceKind.name)
                        .put("status", e.status.name)
                        .put("notes", e.notes)
                        .put("updatedAt", e.updatedAt)
                )
            }
            root.put("cards", cArr).put("claims", eArr)
            file.writeText(root.toString())
        }
    }

    private fun load() {
        runCatching {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            val loadedCards = mutableListOf<SourceProvenanceCard>()
            val cArr = root.optJSONArray("cards") ?: JSONArray()
            for (i in 0 until cArr.length()) {
                val o = cArr.optJSONObject(i) ?: continue
                loadedCards.add(
                    SourceProvenanceCard(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title"),
                        creator = o.optString("creator"),
                        date = o.optString("date"),
                        consultedAt = o.optString("consultedAt", todayIso()),
                        publisherOrInstitution = o.optString("publisher"),
                        identifierOrUrl = o.optString("identifierOrUrl"),
                        sourceTier = SourceEvidenceTier.entries.firstOrNull { it.name == o.optString("sourceTier") }
                            ?: SourceEvidenceTier.ABSTRACT_ONLY,
                        editionOrVersion = o.optString("edition"),
                        language = o.optString("language", "es"),
                        rights = o.optString("rights", "Por verificar"),
                        fullTextAvailable = o.optBoolean("fullTextAvailable", false),
                        notes = o.optString("notes"),
                    )
                )
            }
            val loadedClaims = mutableListOf<ClaimEvidenceEntry>()
            val eArr = root.optJSONArray("claims") ?: JSONArray()
            for (i in 0 until eArr.length()) {
                val o = eArr.optJSONObject(i) ?: continue
                loadedClaims.add(
                    ClaimEvidenceEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        claim = o.optString("claim"),
                        sourceRef = o.optString("sourceRef"),
                        location = o.optString("location"),
                        evidenceKind = EvidenceRelationKind.entries.firstOrNull { it.name == o.optString("evidenceKind") }
                            ?: EvidenceRelationKind.DIRECT,
                        status = ClaimVerificationStatus.entries.firstOrNull { it.name == o.optString("status") }
                            ?: ClaimVerificationStatus.PENDING,
                        notes = o.optString("notes"),
                        updatedAt = o.optString("updatedAt", todayIso()),
                    )
                )
            }
            _cards.value = loadedCards
            _claims.value = loadedClaims
        }
    }
}
