package com.example.data

import android.util.Log
import com.example.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val TAG = "FreeWebSearchClient"

data class WebSearchHit(
    val title: String,
    val url: String,
    val snippet: String,
)

/**
 * Zero-cost, zero-quota live web search client using public web endpoints over Wi-Fi / Mobile Data.
 * Avoids paid/quota-restricted Google Search Grounding billing errors on free-tier Firebase plans.
 */
class FreeWebSearchClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun search(
        query: String,
        language: AppLanguage,
        maxResults: Int = 6,
    ): List<WebSearchHit> = withContext(Dispatchers.IO) {
        val cleanQuery = query
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(180)
        if (cleanQuery.length < 3) return@withContext emptyList()

        val hits = linkedMapOf<String, WebSearchHit>()

        // 1. Live web search via DuckDuckGo HTML endpoint (no API key, no quota)
        runCatching { searchDuckDuckGoHtml(cleanQuery, maxResults) }
            .onFailure { Log.w(TAG, "DDG search skipped: ${it.localizedMessage}") }
            .getOrDefault(emptyList())
            .forEach { hit -> hits.putIfAbsent(hit.url, hit) }

        // 2. Supplementary encyclopedic / reference lookup via Wikipedia OpenSearch + Summary API
        if (hits.size < maxResults) {
            runCatching { searchWikipedia(cleanQuery, language, maxResults - hits.size) }
                .onFailure { Log.w(TAG, "Wikipedia search skipped: ${it.localizedMessage}") }
                .getOrDefault(emptyList())
                .forEach { hit -> hits.putIfAbsent(hit.url, hit) }
        }

        hits.values.take(maxResults)
    }

    private fun searchDuckDuckGoHtml(query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$encoded")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .get()
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (html.isBlank()) return emptyList()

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
                val rawHref = unescapeHtml(match.groupValues[1])
                val resolvedUrl = resolveDdgRedirect(rawHref)
                val title = cleanHtmlText(match.groupValues[2])
                val snippet = snippets.getOrNull(idx).orEmpty()
                if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                    add(WebSearchHit(title = title.take(140), url = resolvedUrl, snippet = snippet.take(320)))
                }
            }
        }
    }

    private fun searchWikipedia(query: String, language: AppLanguage, limit: Int): List<WebSearchHit> {
        val langHost = when (language) {
            AppLanguage.ES -> "es"
            AppLanguage.EN -> "en"
            AppLanguage.PT -> "pt"
            AppLanguage.FR -> "fr"
        }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val url = "https://$langHost.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=${limit.coerceIn(1, 5)}&utf8=1&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/1.0")
            .get()
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val results = JSONObject(body)
            .optJSONObject("query")
            ?.optJSONArray("search")
            ?: return emptyList()

        return buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val snippet = cleanHtmlText(item.optString("snippet"))
                if (title.isNotBlank()) {
                    val pageSlug = URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8.name())
                    add(
                        WebSearchHit(
                            title = "$title (Wikipedia)",
                            url = "https://$langHost.wikipedia.org/wiki/$pageSlug",
                            snippet = snippet.take(320),
                        )
                    )
                }
            }
        }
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
