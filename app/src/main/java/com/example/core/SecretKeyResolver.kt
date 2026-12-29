package com.example.core

import com.example.BuildConfig

data class TriadOrganSlot(
    val code: String,
    val role: String,
    val detail: String,
)

data class ProviderKeyStatus(
    val id: String,
    val displayName: String,
    val category: String, // "AI", "LOCAL", or "SEARCH"
    val keyless: Boolean,
    val configured: Boolean,
    val secretName: String? = null,
    val roleLabel: String = "",
    val shortLabel: String = displayName,
    val executionKind: String = "TEXT", // TEXT, VOICE, IMAGE, FALLBACK, LOCAL
    val triadSlots: List<TriadOrganSlot> = emptyList(),
)

/**
 * Resolves active zero-key engines for the Free Online Organ Sphere (9 organs × 3 nodes = 27),
 * the 100% On-Device Local Organ Sphere (3 organs × 3 nodes = 9),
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

    private fun reasoningTriad(prefix: String, specialty: String): List<TriadOrganSlot> = listOf(
        TriadOrganSlot("${prefix}A", "Explorador", "Primer pase de $specialty y extracción clave."),
        TriadOrganSlot("${prefix}B", "Contrastador", "Revisión crítica contra Web, Deep Research y esfera local."),
        TriadOrganSlot("${prefix}C", "Refinador", "Consenso interno del órgano unificando A y B."),
    )

    val groqApiKey: String? get() = resolve(BuildConfig.GROQ_API_KEY)
    val openRouterApiKey: String? get() = resolve(BuildConfig.OPENROUTER_API_KEY)
    val cerebrasApiKey: String? get() = resolve(BuildConfig.CEREBRAS_API_KEY)
    val cloudflareApiToken: String? get() = resolve(BuildConfig.CLOUDFLARE_API_TOKEN)
    val cloudflareAccountId: String? get() = resolve(BuildConfig.CLOUDFLARE_ACCOUNT_ID)
    val hfApiToken: String? get() = resolve(BuildConfig.HF_API_TOKEN)
    val cohereApiKey: String? get() = resolve(BuildConfig.COHERE_API_KEY)
    val githubModelsToken: String? get() = resolve(BuildConfig.GITHUB_MODELS_TOKEN)
    val deepSeekApiKey: String? get() = resolve(BuildConfig.DEEPSEEK_API_KEY)
    val openAiApiKey: String? get() = resolve(BuildConfig.OPENAI_API_KEY)

    val tavilyApiKey: String? get() = resolve(BuildConfig.TAVILY_API_KEY)
    val braveSearchApiKey: String? get() = resolve(BuildConfig.BRAVE_SEARCH_API_KEY)
    val serperApiKey: String? get() = resolve(BuildConfig.SERPER_API_KEY)

    /**
     * Active zero-key Online Sphere Organs (9 organs × 3 identical-model nodes = 27 nodes).
     */
    fun allAiProviderStatuses(): List<ProviderKeyStatus> = listOf(
        ProviderKeyStatus(
            id = "gemini_hydrogen",
            displayName = "Gemini 4 Hydrogen",
            shortLabel = "4-Hydrogen",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Razonamiento (Tríada ×3)",
            executionKind = "TEXT",
            triadSlots = reasoningTriad("H", "razonamiento profundo"),
        ),
        ProviderKeyStatus(
            id = "gemini_helium",
            displayName = "Gemini Helium",
            shortLabel = "Helium",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Síntesis y velocidad (Tríada ×3)",
            executionKind = "TEXT",
            triadSlots = reasoningTriad("He", "síntesis ágil"),
        ),
        ProviderKeyStatus(
            id = "gemini_flash_38",
            displayName = "Gemini 3.8 Flash",
            shortLabel = "3.8-Flash",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Análisis multimodal (Tríada ×3)",
            executionKind = "TEXT",
            triadSlots = reasoningTriad("F8", "análisis multimodal"),
        ),
        ProviderKeyStatus(
            id = "gemini_flash_36",
            displayName = "Gemini 3.6 Flash",
            shortLabel = "3.6-Flash",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Rotación extra* (Tríada ×3)",
            executionKind = "TEXT",
            triadSlots = reasoningTriad("F6", "rotación de respaldo"),
        ),
        ProviderKeyStatus(
            id = "gemini_flash_lite",
            displayName = "Gemini 3.5 Flash-Lite",
            shortLabel = "3.5-Lite",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Consenso rápido (Tríada ×3)",
            executionKind = "TEXT",
            triadSlots = reasoningTriad("FL", "consenso veloz"),
        ),
        ProviderKeyStatus(
            id = "gemini_tts_31",
            displayName = "Gemini 3.1 Flash TTS",
            shortLabel = "TTS-3.1",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Voz neuronal (Tríada ×3)",
            executionKind = "VOICE",
            triadSlots = listOf(
                TriadOrganSlot("TA", "Prosodia", "Limpia guion y marcas de ritmo vocal."),
                TriadOrganSlot("TB", "Síntesis", "Genera audio neuronal en tiempo real."),
                TriadOrganSlot("TC", "Control", "Verifica entrega o conmuta a TTS local."),
            ),
        ),
        ProviderKeyStatus(
            id = "gemini_image",
            displayName = "Gemini Nano Banana 2.1",
            shortLabel = "Imagen",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Imagen IA (Tríada ×3)",
            executionKind = "IMAGE",
            triadSlots = listOf(
                TriadOrganSlot("IA", "Composición", "Estructura prompt visual y estilo editorial."),
                TriadOrganSlot("IB", "Generación", "Renderiza imagen con Nano Banana 2.1."),
                TriadOrganSlot("IC", "Revisión", "Valida salida o rota a motor abierto."),
            ),
        ),
        ProviderKeyStatus(
            id = "pollinations",
            displayName = "Pollinations Open (GPT/DeepSeek/Mistral)",
            shortLabel = "Pollinations",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Respaldo malla (Tríada ×3)",
            executionKind = "FALLBACK",
            triadSlots = listOf(
                TriadOrganSlot("PA", "GPT/DeepSeek", "Primer nodo abierto sin clave."),
                TriadOrganSlot("PB", "Mistral/Open", "Segundo nodo de contraste abierto."),
                TriadOrganSlot("PC", "Consenso", "Selección del mejor borrador de respaldo."),
            ),
        ),
        ProviderKeyStatus(
            id = "aihorde",
            displayName = "AI Horde Open (GPU comunitaria)",
            shortLabel = "AI Horde",
            category = "AI",
            keyless = true,
            configured = true,
            roleLabel = "Respaldo independiente (Tríada ×3)",
            executionKind = "FALLBACK",
            triadSlots = listOf(
                TriadOrganSlot("AA", "Cola GPU", "Enrutamiento hacia voluntarios activos."),
                TriadOrganSlot("AB", "Inferencia", "Generación de texto independiente."),
                TriadOrganSlot("AC", "Filtrado", "Limpieza y verificación del texto retornado."),
            ),
        ),
    )

    /**
     * 3-Organ 100% On-Device Local Sphere (3 organs × 3 micro-nodes = 9 local nodes).
     * Zero internet, zero API key.
     */
    fun allLocalTriadStatuses(): List<ProviderKeyStatus> = listOf(
        ProviderKeyStatus(
            id = "local_retriever",
            displayName = "Órgano 1 · Recuperador BM25 / FTS4",
            shortLabel = "Recuperador",
            category = "LOCAL",
            keyless = true,
            configured = true,
            roleLabel = "3 micro-nodos · Proyectos/Bib/Wiki",
            executionKind = "LOCAL",
            triadSlots = listOf(
                TriadOrganSlot("1A", "Proyectos", "Recupera y pondera páginas y subpáginas."),
                TriadOrganSlot("1B", "Biblioteca Viva", "Extrae ventanas relevantes de documentos."),
                TriadOrganSlot("1C", "Wikipedia Local", "Consulta artículos descargados offline."),
            ),
        ),
        ProviderKeyStatus(
            id = "local_analyst",
            displayName = "Órgano 2 · Analista Semántico y Grafo",
            shortLabel = "Analista",
            category = "LOCAL",
            keyless = true,
            configured = true,
            roleLabel = "3 micro-nodos · Grafo/TF-IDF/Lagunas",
            executionKind = "LOCAL",
            triadSlots = listOf(
                TriadOrganSlot("2A", "Vínculos Cruzados", "Conecta conceptos presentes en ≥2 fuentes."),
                TriadOrganSlot("2B", "Ranker TF-IDF", "Prioriza oraciones con mayor densidad clave."),
                TriadOrganSlot("2C", "Cobertura", "Detecta vacíos literales y fuentes faltantes."),
            ),
        ),
        ProviderKeyStatus(
            id = "local_synthesizer",
            displayName = "Órgano 3 · Sintetizador Editorial",
            shortLabel = "Sintetizador",
            category = "LOCAL",
            keyless = true,
            configured = true,
            roleLabel = "3 micro-nodos · Offline/Dossier/Citas",
            executionKind = "LOCAL",
            triadSlots = listOf(
                TriadOrganSlot("3A", "Estructurador", "Compone respuesta Markdown offline."),
                TriadOrganSlot("3B", "Intercambio", "Empaqueta dossier Local ⇄ Online."),
                TriadOrganSlot("3C", "Auditor Citas", "Verifica trazabilidad para PDF/MD/TTS."),
            ),
        ),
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
