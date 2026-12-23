package com.example.core

import com.example.BuildConfig

data class ProviderKeyStatus(
    val id: String,
    val displayName: String,
    val category: String, // "AI", "LOCAL", or "SEARCH"
    val keyless: Boolean,
    val configured: Boolean,
    val secretName: String? = null,
    val roleLabel: String = "",
)

/**
 * Resolves active zero-key engines for the Free Online Sphere, the 3-Node Local Triad,
 * and the Zero-Key Web/Deep Research modules.
 * Optional API-key providers remain available in code for future expansion but are omitted
 * from the active sphere list per user configuration.
 */
object SecretKeyResolver {

    private fun resolve(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("OPTIONAL_", ignoreCase = true)) return null
        if (trimmed.startsWith("MY_", ignoreCase = true)) return null
        if (trimmed.startsWith("YOUR_", ignoreCase = true)) return null
        if (trimmed.equals("null", ignoreCase = true)) return null
        return trimmed
    }

    val groqApiKey: String? get() = resolve(BuildConfig.GROQ_API_KEY)
    val openRouterApiKey: String? get() = resolve(BuildConfig.OPENROUTER_API_KEY)
    val githubModelsToken: String? get() = resolve(BuildConfig.GITHUB_MODELS_TOKEN)
    val deepSeekApiKey: String? get() = resolve(BuildConfig.DEEPSEEK_API_KEY)
    val openAiApiKey: String? get() = resolve(BuildConfig.OPENAI_API_KEY)

    val tavilyApiKey: String? get() = resolve(BuildConfig.TAVILY_API_KEY)
    val braveSearchApiKey: String? get() = resolve(BuildConfig.BRAVE_SEARCH_API_KEY)
    val serperApiKey: String? get() = resolve(BuildConfig.SERPER_API_KEY)

    /**
     * Active zero-key Online Sphere nodes (no API keys required).
     */
    fun allAiProviderStatuses(): List<ProviderKeyStatus> = listOf(
        ProviderKeyStatus("gemini_hydrogen", "Gemini 4 Hydrogen", "AI", keyless = true, configured = true, roleLabel = "Razonamiento"),
        ProviderKeyStatus("gemini_helium", "Gemini Helium", "AI", keyless = true, configured = true, roleLabel = "Síntesis y velocidad"),
        ProviderKeyStatus("gemini_flash_38", "Gemini 3.8 Flash", "AI", keyless = true, configured = true, roleLabel = "Análisis multimodal"),
        ProviderKeyStatus("gemini_flash_36", "Gemini 3.6 Flash", "AI", keyless = true, configured = true, roleLabel = "Rotación extra*"),
        ProviderKeyStatus("gemini_flash_lite", "Gemini 3.5 Flash-Lite", "AI", keyless = true, configured = true, roleLabel = "Consenso rápido"),
        ProviderKeyStatus("gemini_tts_31", "Gemini 3.1 Flash TTS", "AI", keyless = true, configured = true, roleLabel = "Voz neuronal"),
        ProviderKeyStatus("gemini_image", "Gemini Nano Banana 2.1", "AI", keyless = true, configured = true, roleLabel = "Imagen IA"),
        ProviderKeyStatus("pollinations", "Pollinations Open (GPT/DeepSeek/Mistral)", "AI", keyless = true, configured = true, roleLabel = "Respaldo malla"),
        ProviderKeyStatus("aihorde", "AI Horde Open (GPU comunitaria)", "AI", keyless = true, configured = true, roleLabel = "Respaldo independiente"),
    )

    /**
     * 3-node 100% On-Device Local Triad (zero internet, zero API key).
     */
    fun allLocalTriadStatuses(): List<ProviderKeyStatus> = listOf(
        ProviderKeyStatus("local_retriever", "Nodo 1 · Recuperador BM25 / FTS4", "LOCAL", keyless = true, configured = true, roleLabel = "Proyectos · Biblioteca · Wiki"),
        ProviderKeyStatus("local_analyst", "Nodo 2 · Analista Semántico y Grafo", "LOCAL", keyless = true, configured = true, roleLabel = "Vínculos · TF-IDF"),
        ProviderKeyStatus("local_synthesizer", "Nodo 3 · Sintetizador Editorial + TTS", "LOCAL", keyless = true, configured = true, roleLabel = "Offline · Intercambio"),
    )

    /**
     * Optional API-key engines kept dormant until the user wants to add them to the sphere.
     */
    fun dormantKeyProviderCount(): Int = listOf(
        groqApiKey, openRouterApiKey, githubModelsToken, deepSeekApiKey, openAiApiKey,
        tavilyApiKey, braveSearchApiKey, serperApiKey,
    ).count { it == null }

    /**
     * Active zero-key Web Search & Deep Research reinforcement modules.
     */
    fun allSearchProviderStatuses(): List<ProviderKeyStatus> {
        val list = mutableListOf(
            ProviderKeyStatus("google_news", "Google News RSS", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("wikipedia", "Wikipedia & Wikidata", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("ddg", "DuckDuckGo Lite / HTML", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("searxng", "SearXNG Público (Rotación)", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("academic", "arXiv & Semantic Scholar", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("jina_reader", "Jina Reader (Markdown en vivo)", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("openalex", "OpenAlex (Gráfico científico)", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("crossref", "Crossref REST (DOIs y estudios)", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("pubmed", "PubMed E-utilities (Biomédica)", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("hn_algolia", "Hacker News Algolia (Tech/IA)", "SEARCH", keyless = true, configured = true),
            ProviderKeyStatus("rss_feeds", "Feeds RSS curados (Noticias)", "SEARCH", keyless = true, configured = true),
        )
        // Include optional search keys ONLY if the user actually configured them in Secrets
        if (tavilyApiKey != null) list.add(0, ProviderKeyStatus("tavily", "Tavily Search API", "SEARCH", keyless = false, configured = true, secretName = "TAVILY_API_KEY"))
        if (braveSearchApiKey != null) list.add(0, ProviderKeyStatus("brave", "Brave Search API", "SEARCH", keyless = false, configured = true, secretName = "BRAVE_SEARCH_API_KEY"))
        if (serperApiKey != null) list.add(0, ProviderKeyStatus("serper", "Serper Google API", "SEARCH", keyless = false, configured = true, secretName = "SERPER_API_KEY"))
        return list
    }
}
