package com.example.core

import com.example.BuildConfig

data class ProviderKeyStatus(
    val id: String,
    val displayName: String,
    val category: String, // "AI" or "SEARCH"
    val keyless: Boolean,
    val configured: Boolean,
    val secretName: String? = null,
)

/**
 * Resolves optional third-party API keys injected via AI Studio Secrets (BuildConfig).
 * Never stores hardcoded secrets; safely treats OPTIONAL_ placeholders as unconfigured.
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

    fun allAiProviderStatuses(): List<ProviderKeyStatus> = listOf(
        ProviderKeyStatus("gemini", "Gemini (3.5 Lite · 4 Hydrogen · 3.8)", "AI", keyless = true, configured = true),
        ProviderKeyStatus("groq", "Groq (Llama 3.3 70B · Instant)", "AI", keyless = false, configured = groqApiKey != null, secretName = "GROQ_API_KEY"),
        ProviderKeyStatus("openrouter", "OpenRouter :free (DeepSeek · Llama · Qwen)", "AI", keyless = false, configured = openRouterApiKey != null, secretName = "OPENROUTER_API_KEY"),
        ProviderKeyStatus("github_models", "GitHub Models (ChatGPT 4o-mini · Copilot · DeepSeek)", "AI", keyless = false, configured = githubModelsToken != null, secretName = "GITHUB_MODELS_TOKEN"),
        ProviderKeyStatus("deepseek", "DeepSeek API (Chat / Reasoner)", "AI", keyless = false, configured = deepSeekApiKey != null, secretName = "DEEPSEEK_API_KEY"),
        ProviderKeyStatus("openai", "OpenAI ChatGPT (GPT-4o-mini)", "AI", keyless = false, configured = openAiApiKey != null, secretName = "OPENAI_API_KEY"),
        ProviderKeyStatus("pollinations", "Pollinations Open AI (Respaldo sin clave)", "AI", keyless = true, configured = true),
        ProviderKeyStatus("aihorde", "AI Horde Open (Texto e Imagen sin clave)", "AI", keyless = true, configured = true),
    )

    fun allSearchProviderStatuses(): List<ProviderKeyStatus> = listOf(
        ProviderKeyStatus("tavily", "Tavily Search API (Gratis mensual)", "SEARCH", keyless = false, configured = tavilyApiKey != null, secretName = "TAVILY_API_KEY"),
        ProviderKeyStatus("brave", "Brave Search API (Gratis mensual)", "SEARCH", keyless = false, configured = braveSearchApiKey != null, secretName = "BRAVE_SEARCH_API_KEY"),
        ProviderKeyStatus("serper", "Serper Google API (Gratis inicial)", "SEARCH", keyless = false, configured = serperApiKey != null, secretName = "SERPER_API_KEY"),
        ProviderKeyStatus("google_news", "Google News RSS (Sin clave · Coste 0)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("wikipedia", "Wikipedia & Wikidata (Sin clave · Coste 0)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("ddg", "DuckDuckGo Lite / HTML (Sin clave · Coste 0)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("searxng", "SearXNG Público (Rotación sin clave)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("academic", "arXiv & Semantic Scholar (Sin clave · Coste 0)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("jina_reader", "Jina Reader (Lectura Markdown sin clave)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("openalex", "OpenAlex (Gráfico científico sin clave)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("crossref", "Crossref REST (DOIs y estudios sin clave)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("pubmed", "PubMed E-utilities (Biomédica sin clave)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("hn_algolia", "Hacker News Algolia (Tech/IA sin clave)", "SEARCH", keyless = true, configured = true),
        ProviderKeyStatus("rss_feeds", "Feeds RSS curados (Noticias sin clave)", "SEARCH", keyless = true, configured = true),
    )
}
