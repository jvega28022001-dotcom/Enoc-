package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Pure-Kotlin MCP (Model Context Protocol) JSON-RPC 2.0 HTTPS Client
 * compatible with `modelcontextprotocol/kotlin-sdk` semantics and curated
 * server references from `punkpeye/awesome-mcp-servers` (MIT).
 *
 * Security design:
 * - Strictly requires `https://` (or loopback `http://127.0.0.1` / `localhost`).
 * - Never executes downloaded scripts or local binaries.
 * - Never stores hardcoded API keys; user enters optional Bearer token manually.
 */
data class McpServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val endpointUrl: String,
    val bearerToken: String = "",
    val readOnlyOnly: Boolean = true,
    val discoveredTools: List<McpToolInfo> = emptyList(),
    val lastStatus: String = "Sin probar",
)

data class McpToolInfo(
    val name: String,
    val description: String,
)

data class McpCatalogReference(
    val name: String,
    val category: String,
    val license: String,
    val summaryEs: String,
    val transportHint: String,
)

data class McpHubState(
    val servers: List<McpServerConfig> = emptyList(),
    val isBusy: Boolean = false,
    val lastMessage: String? = null,
)

private const val MCP_SERVERS_FILE = "enoc_mcp_servers_v1.json"
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
private const val MAX_MCP_RESPONSE_CHARS = 12_000

class McpClientStore(private val context: Context) {

    private val file: File
        get() = File(context.applicationContext.filesDir, MCP_SERVERS_FILE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(McpHubState(servers = loadFromDisk()))
    val state: StateFlow<McpHubState> = _state.asStateFlow()

    val curatedCatalog: List<McpCatalogReference> = listOf(
        McpCatalogReference("Fetch (Oficial MCP)", "Web", "MIT", "Descarga páginas web y las convierte en Markdown limpio.", "HTTPS / Remoto"),
        McpCatalogReference("Time (Oficial MCP)", "Utilidades", "MIT", "Consulta hora local, husos horarios y conversiones.", "HTTPS / Remoto"),
        McpCatalogReference("Memory Graph (Oficial)", "Memoria", "MIT", "Grafo persistente de entidades y relaciones en JSON.", "Remoto autorizado"),
        McpCatalogReference("Context7 Docs", "Desarrollo", "MIT", "Documentación actualizada de librerías para LLMs.", "HTTPS / Remoto"),
        McpCatalogReference("Filesystem (Solo lectura)", "Archivos", "MIT", "Lectura segura de carpetas explícitamente autorizadas.", "PC / LAN propia"),
        McpCatalogReference("Sequential Thinking", "Razonamiento", "MIT", "Descompone problemas complejos en pasos verificables.", "HTTPS / Remoto"),
    )

    fun isAllowedEndpoint(url: String): Boolean {
        val clean = url.trim().lowercase()
        return clean.startsWith("https://") ||
            clean.startsWith("http://127.0.0.1") ||
            clean.startsWith("http://localhost")
    }

    fun addServer(name: String, endpointUrl: String, bearerToken: String = ""): Result<McpServerConfig> {
        val cleanUrl = endpointUrl.trim()
        if (!isAllowedEndpoint(cleanUrl)) {
            return Result.failure(IllegalArgumentException("Usa una URL HTTPS (o localhost para pruebas locales)."))
        }
        val config = McpServerConfig(
            name = name.trim().ifBlank { "Servidor MCP" },
            endpointUrl = cleanUrl,
            bearerToken = bearerToken.trim(),
        )
        val next = listOf(config) + _state.value.servers
        persist(next)
        return Result.success(config)
    }

    fun deleteServer(id: String) {
        persist(_state.value.servers.filterNot { it.id == id })
    }

    suspend fun discoverTools(serverId: String): Result<List<McpToolInfo>> = withContext(Dispatchers.IO) {
        val server = _state.value.servers.firstOrNull { it.id == serverId }
            ?: return@withContext Result.failure(IllegalArgumentException("Servidor no encontrado."))
        _state.value = _state.value.copy(isBusy = true, lastMessage = null)
        try {
            // 1. MCP initialize handshake
            val initPayload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "initialize")
                put(
                    "params",
                    JSONObject().apply {
                        put("protocolVersion", "2024-11-05")
                        put("capabilities", JSONObject())
                        put("clientInfo", JSONObject().put("name", "EnocAndroid").put("version", "30.0"))
                    },
                )
            }
            runCatching { postJsonRpc(server, initPayload) }

            // 2. tools/list
            val listPayload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 2)
                put("method", "tools/list")
                put("params", JSONObject())
            }
            val raw = postJsonRpc(server, listPayload)
            val root = JSONObject(raw)
            val toolsArr = root.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val tools = buildList {
                for (i in 0 until toolsArr.length()) {
                    val obj = toolsArr.optJSONObject(i) ?: continue
                    val tName = obj.optString("name").trim()
                    if (tName.isNotBlank()) {
                        add(McpToolInfo(tName, obj.optString("description").trim().take(160)))
                    }
                }
            }
            val updated = _state.value.servers.map {
                if (it.id == serverId) it.copy(discoveredTools = tools, lastStatus = "${tools.size} herramientas activas")
                else it
            }
            persist(updated)
            _state.value = _state.value.copy(isBusy = false, lastMessage = "MCP conectado: ${tools.size} herramientas")
            Result.success(tools)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error conectando al servidor MCP"
            val updated = _state.value.servers.map {
                if (it.id == serverId) it.copy(lastStatus = "Error: ${msg.take(48)}") else it
            }
            persist(updated)
            _state.value = _state.value.copy(isBusy = false, lastMessage = msg)
            Result.failure(e)
        }
    }

    suspend fun callTool(
        serverId: String,
        toolName: String,
        argumentsJson: JSONObject = JSONObject(),
    ): Result<String> = withContext(Dispatchers.IO) {
        val server = _state.value.servers.firstOrNull { it.id == serverId }
            ?: return@withContext Result.failure(IllegalArgumentException("Servidor no encontrado."))
        try {
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 3)
                put("method", "tools/call")
                put(
                    "params",
                    JSONObject().apply {
                        put("name", toolName)
                        put("arguments", argumentsJson)
                    },
                )
            }
            val raw = postJsonRpc(server, payload)
            Result.success(raw.take(MAX_MCP_RESPONSE_CHARS))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postJsonRpc(server: McpServerConfig, body: JSONObject): String {
        val reqBuilder = Request.Builder()
            .url(server.endpointUrl)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .post(body.toString().toRequestBody(JSON_MEDIA))
        if (server.bearerToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${server.bearerToken}")
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty().take(MAX_MCP_RESPONSE_CHARS)
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${raw.take(120)}")
            }
            // Support simple SSE `data: {...}` responses transparently
            return if (raw.contains("data:")) {
                raw.lines()
                    .lastOrNull { it.trimStart().startsWith("data:") }
                    ?.substringAfter("data:")
                    ?.trim()
                    ?.ifBlank { raw } ?: raw
            } else {
                raw
            }
        }
    }

    private fun persist(list: List<McpServerConfig>) {
        _state.value = _state.value.copy(servers = list)
        runCatching {
            val arr = JSONArray()
            list.forEach { s ->
                val toolsArr = JSONArray()
                s.discoveredTools.forEach { t ->
                    toolsArr.put(JSONObject().put("name", t.name).put("description", t.description))
                }
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("endpointUrl", s.endpointUrl)
                        put("bearerToken", s.bearerToken)
                        put("readOnlyOnly", s.readOnlyOnly)
                        put("lastStatus", s.lastStatus)
                        put("tools", toolsArr)
                    }
                )
            }
            file.writeText(arr.toString())
        }
    }

    private fun loadFromDisk(): List<McpServerConfig> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val toolsArr = o.optJSONArray("tools") ?: JSONArray()
                    val tools = buildList {
                        for (j in 0 until toolsArr.length()) {
                            val t = toolsArr.optJSONObject(j) ?: continue
                            add(McpToolInfo(t.optString("name"), t.optString("description")))
                        }
                    }
                    add(
                        McpServerConfig(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name"),
                            endpointUrl = o.optString("endpointUrl"),
                            bearerToken = o.optString("bearerToken"),
                            readOnlyOnly = o.optBoolean("readOnlyOnly", true),
                            discoveredTools = tools,
                            lastStatus = o.optString("lastStatus", "Sin probar"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
