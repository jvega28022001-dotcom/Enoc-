package com.example.data

import android.content.Context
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
import java.util.Locale

enum class AgenticApiCategory(val labelEs: String) {
    AGENTS("Agents"),
    AI_MODELS("AI Models"),
    MCP_SERVERS("MCP Servers"),
}

data class AgenticApiEntry(
    val id: String,
    val name: String,
    val category: AgenticApiCategory,
    val endpointUrl: String,
    val method: String = "GET",
    val descriptionEs: String,
    val requiresApiKey: Boolean,
    val recommendedPermission: ConnectorPermission,
    val sourceLabel: String = "Curada",
)

data class AgenticApiCatalogState(
    val entries: List<AgenticApiEntry> = AgenticApiCatalogDefaults.curatedEntries,
    val isSyncing: Boolean = false,
    val lastSyncedMs: Long = 0L,
    val repoSummary: String = "Catálogo curado offline · listo para sincronizar con cporter202/agentic-ai-apis",
    val syncError: String? = null,
)

/**
 * Hybrid catalog of agentic AI, model, and MCP Server APIs inspired by and synced
 * read-only from `cporter202/agentic-ai-apis` on GitHub.
 *
 * Security notes:
 * - Zero hardcoded private API keys.
 * - Never executes remote code.
 * - Only accepts HTTPS endpoints when importing into Enoc Connectors.
 * - Endpoints requiring a user key or write actions default to APPROVAL_REQUIRED.
 */
class AgenticApiCatalogStore(private val context: Context) {

    private val cacheFile: File
        get() = File(context.filesDir, "enoc_agentic_apis_cache_v1.json")

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AgenticApiCatalogState> = _state.asStateFlow()

    suspend fun syncFromGitHub(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isSyncing = true, syncError = null)
        try {
            val collected = LinkedHashMap<String, AgenticApiEntry>()
            // Always retain curated verified entries first so free zero-key endpoints stay accessible.
            AgenticApiCatalogDefaults.curatedEntries.forEach { collected[it.id] = it }

            var repoCountsSummary = ""
            // Fetch live README stats & curated links from cporter202/agentic-ai-apis
            val readmeRaw = runCatching {
                fetchGetText("https://raw.githubusercontent.com/cporter202/agentic-ai-apis/main/README.md")
            }.getOrNull().orEmpty()

            if (readmeRaw.isNotBlank()) {
                val statsMatch = Regex("""(\d[\d,]*)\s+production-ready\s+APIs""", RegexOption.IGNORE_CASE).find(readmeRaw)
                if (statsMatch != null) {
                    repoCountsSummary = "${statsMatch.groupValues[1]} APIs en repo"
                }
                extractMarkdownLinks(readmeRaw, AgenticApiCategory.AGENTS, "README").forEach {
                    if (collected.size < 180) collected.putIfAbsent(it.id, it)
                }
            }

            // Read top-level folder listings via public GitHub Contents API (zero key)
            val categoryFolders = listOf(
                "agents-apis" to AgenticApiCategory.AGENTS,
                "ai-models-apis" to AgenticApiCategory.AI_MODELS,
                "mcp-servers-apis" to AgenticApiCategory.MCP_SERVERS,
            )
            var foldersLoaded = 0
            for ((folder, category) in categoryFolders) {
                val jsonText = runCatching {
                    fetchGetText("https://api.github.com/repos/cporter202/agentic-ai-apis/contents/$folder")
                }.getOrNull() ?: continue
                val arr = runCatching { JSONArray(jsonText) }.getOrNull() ?: continue
                foldersLoaded++
                val mdFile = (0 until arr.length())
                    .mapNotNull { arr.optJSONObject(it) }
                    .firstOrNull {
                        it.optString("type") == "file" &&
                            it.optString("name").endsWith(".md", ignoreCase = true)
                    }
                val downloadUrl = mdFile?.optString("download_url").orEmpty()
                if (downloadUrl.startsWith("https://")) {
                    val mdText = runCatching { fetchGetText(downloadUrl) }.getOrNull().orEmpty()
                    extractMarkdownLinks(mdText, category, folder).take(45).forEach { entry ->
                        if (collected.size < 220) {
                            collected.putIfAbsent(entry.id, entry)
                        }
                    }
                }
            }

            val finalList = collected.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = buildString {
                append("cporter202/agentic-ai-apis · ")
                append(if (repoCountsSummary.isNotBlank()) repoCountsSummary else "${finalList.size} APIs indexadas")
                if (foldersLoaded > 0) append(" ($foldersLoaded/3 carpetas)")
            }
            saveCache(finalList, nowMs, summary)
            _state.value = AgenticApiCatalogState(
                entries = finalList,
                isSyncing = false,
                lastSyncedMs = nowMs,
                repoSummary = summary,
                syncError = null,
            )
            Result.success(finalList.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "No se pudo consultar GitHub"
            _state.value = _state.value.copy(isSyncing = false, syncError = msg)
            Result.failure(e)
        }
    }

    private fun extractMarkdownLinks(
        markdown: String,
        defaultCategory: AgenticApiCategory,
        sourceTag: String,
    ): List<AgenticApiEntry> {
        val linkRegex = Regex("""\[([^\]]{3,52})]\((https://[^)\s]+)\)""")
        val skipHosts = listOf(
            "img.shields.io",
            "star-history.com",
            "api.github.com/repos",
            "raw.githubusercontent.com",
        )
        val out = mutableListOf<AgenticApiEntry>()
        val seenUrls = mutableSetOf<String>()
        for (match in linkRegex.findAll(markdown)) {
            val rawName = match.groupValues[1].replace(Regex("[*_`]"), "").trim()
            val url = match.groupValues[2].trim().trimEnd('.', ',')
            if (rawName.length < 3 || !url.startsWith("https://")) continue
            if (skipHosts.any { url.contains(it, ignoreCase = true) }) continue
            if (!seenUrls.add(url)) continue
            if (rawName.equals("badge", ignoreCase = true) || rawName.startsWith("http")) continue
            val guessedCat = when {
                url.contains("mcp", true) || rawName.contains("mcp", true) -> AgenticApiCategory.MCP_SERVERS
                url.contains("model", true) || url.contains("llm", true) || url.contains("openai", true) -> AgenticApiCategory.AI_MODELS
                else -> defaultCategory
            }
            val needsKey = listOf("api.openai.com", "api.anthropic.com", "apify.com", "api.cohere", "api.mistral").any {
                url.contains(it, ignoreCase = true)
            }
            val slug = (rawName + "_" + url.hashCode().toUInt().toString(16))
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9_]+"), "_")
                .take(40)
            out += AgenticApiEntry(
                id = "gh_$slug",
                name = rawName.take(48),
                category = guessedCat,
                endpointUrl = url,
                method = "GET",
                descriptionEs = "Importada desde cporter202/agentic-ai-apis ($sourceTag). Verifica si requiere clave propia antes de probar.",
                requiresApiKey = needsKey,
                recommendedPermission = ConnectorPermission.APPROVAL_REQUIRED,
                sourceLabel = "GitHub",
            )
            if (out.size >= 50) break
        }
        return out
    }

    private fun fetchGetText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 14_000
            readTimeout = 14_000
            setRequestProperty("User-Agent", "EnocAndroid/27.0")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun loadInitialState(): AgenticApiCatalogState {
        if (!cacheFile.exists()) return AgenticApiCatalogState()
        return runCatching {
            val root = JSONObject(cacheFile.readText())
            val arr = root.optJSONArray("entries") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("endpointUrl")
                    if (!url.startsWith("https://")) continue
                    val cat = runCatching { AgenticApiCategory.valueOf(o.optString("category")) }
                        .getOrDefault(AgenticApiCategory.AGENTS)
                    val perm = ConnectorPermission.fromRaw(o.optString("recommendedPermission"))
                    add(
                        AgenticApiEntry(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            category = cat,
                            endpointUrl = url,
                            method = o.optString("method", "GET"),
                            descriptionEs = o.optString("descriptionEs"),
                            requiresApiKey = o.optBoolean("requiresApiKey", false),
                            recommendedPermission = perm,
                            sourceLabel = o.optString("sourceLabel", "GitHub"),
                        )
                    )
                }
            }
            if (list.isEmpty()) AgenticApiCatalogState()
            else AgenticApiCatalogState(
                entries = list,
                lastSyncedMs = root.optLong("lastSyncedMs", 0L),
                repoSummary = root.optString("repoSummary", AgenticApiCatalogState().repoSummary),
            )
        }.getOrDefault(AgenticApiCatalogState())
    }

    private fun saveCache(entries: List<AgenticApiEntry>, syncedAtMs: Long, summary: String) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("category", e.category.name)
                        put("endpointUrl", e.endpointUrl)
                        put("method", e.method)
                        put("descriptionEs", e.descriptionEs)
                        put("requiresApiKey", e.requiresApiKey)
                        put("recommendedPermission", e.recommendedPermission.name)
                        put("sourceLabel", e.sourceLabel)
                    }
                )
            }
            val root = JSONObject().apply {
                put("lastSyncedMs", syncedAtMs)
                put("repoSummary", summary)
                put("entries", arr)
            }
            cacheFile.writeText(root.toString())
        }
    }
}

object AgenticApiCatalogDefaults {
    val curatedEntries: List<AgenticApiEntry> = listOf(
        // AI Models
        AgenticApiEntry(
            id = "api_openrouter_models",
            name = "OpenRouter Models Catalog",
            category = AgenticApiCategory.AI_MODELS,
            endpointUrl = "https://openrouter.ai/api/v1/models",
            descriptionEs = "Índice público de modelos LLM, ventanas de contexto y precios en tiempo real (sin clave para listar).",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_huggingface_models",
            name = "Hugging Face Hub API",
            category = AgenticApiCategory.AI_MODELS,
            endpointUrl = "https://huggingface.co/api/models?limit=10&sort=downloads&direction=-1",
            descriptionEs = "Consulta los modelos open-source más descargados de Hugging Face (solo lectura pública).",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_pollinations_text",
            name = "Pollinations AI Models",
            category = AgenticApiCategory.AI_MODELS,
            endpointUrl = "https://text.pollinations.ai/models",
            descriptionEs = "Lista de modelos de texto gratuitos disponibles vía Pollinations sin API key.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        // Agents & Research
        AgenticApiEntry(
            id = "api_wikipedia_rest",
            name = "Wikipedia REST API (ES)",
            category = AgenticApiCategory.AGENTS,
            endpointUrl = "https://es.wikipedia.org/api/rest_v1/page/summary/Inteligencia_artificial",
            descriptionEs = "Resúmenes estructurados de Wikipedia en español para agentes de investigación.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_arxiv",
            name = "arXiv Papers API",
            category = AgenticApiCategory.AGENTS,
            endpointUrl = "https://export.arxiv.org/api/query?search_query=all:ai+agents&max_results=3",
            descriptionEs = "Búsqueda abierta de preprints científicos sobre IA, agentes y computación.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_openalex",
            name = "OpenAlex Academic API",
            category = AgenticApiCategory.AGENTS,
            endpointUrl = "https://api.openalex.org/works?search=llm+agents&per-page=3",
            descriptionEs = "Catálogo académico global abierto con citas, autores y publicaciones recientes.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_crossref",
            name = "Crossref Works API",
            category = AgenticApiCategory.AGENTS,
            endpointUrl = "https://api.crossref.org/works?rows=3&query=artificial+intelligence",
            descriptionEs = "Verificación de DOIs y metadatos bibliográficos oficiales sin clave.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_hackernews",
            name = "Hacker News Top Stories",
            category = AgenticApiCategory.AGENTS,
            endpointUrl = "https://hacker-news.firebaseio.com/v0/topstories.json",
            descriptionEs = "Tendencias tecnológicas y lanzamientos de IA en tiempo real (API pública Firebase).",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_github_agentic_repo",
            name = "Agentic AI APIs (GitHub Meta)",
            category = AgenticApiCategory.AGENTS,
            endpointUrl = "https://api.github.com/repos/cporter202/agentic-ai-apis",
            descriptionEs = "Metadatos en vivo del repositorio cporter202/agentic-ai-apis (estrellas y fecha de sync).",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        // MCP Servers & Tools
        AgenticApiEntry(
            id = "api_mcp_registry",
            name = "Official MCP Registry",
            category = AgenticApiCategory.MCP_SERVERS,
            endpointUrl = "https://registry.modelcontextprotocol.io/v0/servers?limit=10",
            descriptionEs = "Registro oficial público de servidores Model Context Protocol (MCP) verificables.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_duckduckgo_ia",
            name = "DuckDuckGo Instant Answer",
            category = AgenticApiCategory.MCP_SERVERS,
            endpointUrl = "https://api.duckduckgo.com/?q=model+context+protocol&format=json",
            descriptionEs = "Herramienta ligera de respuesta rápida y entidades sin clave.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_open_meteo",
            name = "Open-Meteo Weather Tool",
            category = AgenticApiCategory.MCP_SERVERS,
            endpointUrl = "https://api.open-meteo.com/v1/forecast?latitude=19.43&longitude=-99.13&current_weather=true",
            descriptionEs = "Clima en vivo por coordenadas sin API key, ideal como herramienta para agentes.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_frankfurter_fx",
            name = "Frankfurter Exchange Rates",
            category = AgenticApiCategory.MCP_SERVERS,
            endpointUrl = "https://api.frankfurter.app/latest?from=USD&to=EUR,MXN",
            descriptionEs = "Tipos de cambio oficiales del Banco Central Europeo sin clave.",
            requiresApiKey = false,
            recommendedPermission = ConnectorPermission.READ_ONLY,
        ),
        AgenticApiEntry(
            id = "api_openai_docs_gate",
            name = "OpenAI Responses API (Key propia)",
            category = AgenticApiCategory.AI_MODELS,
            endpointUrl = "https://api.openai.com/v1/models",
            descriptionEs = "Endpoint externo que requiere tu propia API key (protegido por Aprobación Sentinel).",
            requiresApiKey = true,
            recommendedPermission = ConnectorPermission.APPROVAL_REQUIRED,
        ),
    )
}
