package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val NOTION_API_BASE = "https://api.notion.com/v1"
private const val NOTION_VERSION = "2022-06-28"
private const val NOTION_PREFS_NAME = "enoc_notion_secure_prefs"
private const val KEY_TOKEN_ENC = "token_enc"
private const val KEY_PERMISSION = "permission_level"
private const val KEY_WORKSPACE_NAME = "workspace_name"
private const val KEY_BOT_NAME = "bot_name"
private const val KEYSTORE_ALIAS = "enoc_notion_aes_key"

enum class NotionPermissionLevel(
    val labelEs: String,
    val summaryEs: String,
    val canRead: Boolean,
    val canEdit: Boolean,
    val canDeleteOrAdmin: Boolean,
) {
    READ_ONLY(
        labelEs = "Solo leer",
        summaryEs = "Buscar y leer páginas y bases de datos compartidas. No crea ni modifica nada.",
        canRead = true,
        canEdit = false,
        canDeleteOrAdmin = false,
    ),
    READ_AND_EDIT(
        labelEs = "Leer y editar",
        summaryEs = "Leer, crear páginas/notas y añadir texto o listas. Bloquea archivar o borrar.",
        canRead = true,
        canEdit = true,
        canDeleteOrAdmin = false,
    ),
    FULL_ACCESS(
        labelEs = "Todas las tareas",
        summaryEs = "Leer, crear, editar, marcar tareas y archivar páginas (con confirmación previa).",
        canRead = true,
        canEdit = true,
        canDeleteOrAdmin = true,
    ),
}

data class NotionItemSummary(
    val id: String,
    val title: String,
    val objectType: String, // "page" or "database"
    val lastEdited: String,
    val url: String,
)

data class NotionUiState(
    val isConfigured: Boolean = false,
    val permissionLevel: NotionPermissionLevel = NotionPermissionLevel.READ_ONLY,
    val workspaceName: String = "",
    val botName: String = "",
    val items: List<NotionItemSummary> = emptyList(),
    val selectedPageText: String = "",
    val selectedPageTitle: String = "",
    val selectedPageId: String = "",
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
)

/**
 * Real official Notion REST API client with hardware-backed Android Keystore token encryption
 * and strict user-controlled permission gating (`READ_ONLY` / `READ_AND_EDIT` / `FULL_ACCESS`).
 *
 * Security invariants:
 *  - Token is NEVER hardcoded, logged, or sent anywhere except `https://api.notion.com`.
 *  - Every mutating method enforces the user's configured [NotionPermissionLevel] BEFORE opening a socket.
 *  - Page/database IDs are validated as 32-hex UUIDs to prevent path injection.
 */
class NotionClient(private val context: Context) {

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(NOTION_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }.getOrNull()

    fun saveToken(rawToken: String) {
        val clean = rawToken.trim()
        if (clean.isEmpty()) return
        prefs.edit().putString(KEY_TOKEN_ENC, encrypt(clean)).apply()
    }

    fun getToken(): String? {
        val enc = prefs.getString(KEY_TOKEN_ENC, null) ?: return null
        return decrypt(enc)?.takeIf { it.isNotBlank() }
    }

    fun clearConnection() {
        prefs.edit()
            .remove(KEY_TOKEN_ENC)
            .remove(KEY_WORKSPACE_NAME)
            .remove(KEY_BOT_NAME)
            .putString(KEY_PERMISSION, NotionPermissionLevel.READ_ONLY.name)
            .apply()
    }

    fun getPermissionLevel(): NotionPermissionLevel {
        val stored = prefs.getString(KEY_PERMISSION, NotionPermissionLevel.READ_ONLY.name)
        return NotionPermissionLevel.entries.firstOrNull { it.name == stored }
            ?: NotionPermissionLevel.READ_ONLY
    }

    fun setPermissionLevel(level: NotionPermissionLevel) {
        prefs.edit().putString(KEY_PERMISSION, level.name).apply()
    }

    fun getSavedWorkspaceName(): String = prefs.getString(KEY_WORKSPACE_NAME, "").orEmpty()
    fun getSavedBotName(): String = prefs.getString(KEY_BOT_NAME, "").orEmpty()

    private fun sanitizeNotionId(rawId: String): String {
        val hex = rawId.replace("-", "").trim()
        if (!hex.matches(Regex("^[a-fA-F0-9]{32}$"))) {
            throw IllegalArgumentException("ID de Notion inválido.")
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private fun requireToken(): String =
        getToken() ?: throw IllegalStateException("Configura primero tu token de integración de Notion.")

    private fun requireEditPermission() {
        val level = getPermissionLevel()
        if (!level.canEdit) {
            throw SecurityException("Permiso denegado: Notion está en modo '${level.labelEs}'. Activa 'Leer y editar' o 'Todas las tareas'.")
        }
    }

    private fun requireFullAccess() {
        val level = getPermissionLevel()
        if (!level.canDeleteOrAdmin) {
            throw SecurityException("Permiso denegado: archivar o borrar requiere el modo 'Todas las tareas'.")
        }
    }

    private fun executeNotionRequest(
        path: String,
        method: String,
        body: JSONObject? = null,
    ): JSONObject {
        val token = requireToken()
        val fullUrl = "$NOTION_API_BASE$path"
        val url = URL(fullUrl)
        if (url.protocol != "https" || !url.host.equals("api.notion.com", ignoreCase = true)) {
            throw SecurityException("Destino no permitido para Notion.")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Notion-Version", NOTION_VERSION)
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText().take(500_000) }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException("Notion HTTP $code: ${msg.ifBlank { text.take(140) }}")
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun testConnection(): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = executeNotionRequest("/users/me", "GET")
            val botName = res.optString("name").ifBlank { "Integración Notion" }
            val workspace = res.optJSONObject("bot")?.optString("workspace_name").orEmpty()
                .ifBlank { "Workspace conectado" }
            prefs.edit()
                .putString(KEY_BOT_NAME, botName)
                .putString(KEY_WORKSPACE_NAME, workspace)
                .apply()
            botName to workspace
        }
    }

    suspend fun searchWorkspace(query: String = ""): Result<List<NotionItemSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    if (query.isNotBlank()) put("query", query.trim().take(120))
                    put("page_size", 25)
                }
                val res = executeNotionRequest("/search", "POST", body)
                val results = res.optJSONArray("results") ?: JSONArray()
                val out = mutableListOf<NotionItemSummary>()
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val type = obj.optString("object")
                    val lastEdited = obj.optString("last_edited_time").take(10)
                    val url = obj.optString("url")
                    val title = extractTitle(obj, type)
                    if (id.isNotBlank()) {
                        out.add(
                            NotionItemSummary(
                                id = id,
                                title = title.ifBlank { if (type == "database") "Base sin título" else "Página sin título" },
                                objectType = type,
                                lastEdited = lastEdited,
                                url = url,
                            )
                        )
                    }
                }
                out
            }
        }

    suspend fun readPageText(pageId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = sanitizeNotionId(pageId)
            val res = executeNotionRequest("/blocks/$safeId/children?page_size=60", "GET")
            val results = res.optJSONArray("results") ?: JSONArray()
            val lines = mutableListOf<String>()
            for (i in 0 until results.length()) {
                val block = results.optJSONObject(i) ?: continue
                val type = block.optString("type")
                val payload = block.optJSONObject(type) ?: continue
                val richText = payload.optJSONArray("rich_text")
                val text = extractRichText(richText)
                if (text.isBlank()) continue
                when (type) {
                    "heading_1" -> lines.add("# $text")
                    "heading_2" -> lines.add("## $text")
                    "heading_3" -> lines.add("### $text")
                    "bulleted_list_item" -> lines.add("• $text")
                    "numbered_list_item" -> lines.add("- $text")
                    "to_do" -> {
                        val done = payload.optBoolean("checked", false)
                        lines.add("[${if (done) "x" else " "}] $text")
                    }
                    "quote" -> lines.add("> $text")
                    else -> lines.add(text)
                }
            }
            if (lines.isEmpty()) "(Página vacía o sin bloques de texto legibles)" else lines.joinToString("\n")
        }
    }

    suspend fun createPage(
        parentId: String,
        parentIsDatabase: Boolean,
        title: String,
        contentLines: List<String>,
        asTodos: Boolean = false,
    ): Result<NotionItemSummary> = withContext(Dispatchers.IO) {
        runCatching {
            requireEditPermission()
            val safeParent = sanitizeNotionId(parentId)
            val cleanTitle = title.trim().take(200).ifBlank { "Nota de Enoc" }
            val body = JSONObject().apply {
                put(
                    "parent",
                    JSONObject().apply {
                        if (parentIsDatabase) put("database_id", safeParent)
                        else put("page_id", safeParent)
                    }
                )
                put(
                    "properties",
                    JSONObject().apply {
                        put(
                            if (parentIsDatabase) "Name" else "title",
                            JSONObject().apply {
                                put("title", JSONArray().put(textSpan(cleanTitle)))
                            }
                        )
                    }
                )
                val children = buildBlocksArray(contentLines, asTodos)
                if (children.length() > 0) put("children", children)
            }
            val res = executeNotionRequest("/pages", "POST", body)
            NotionItemSummary(
                id = res.optString("id"),
                title = cleanTitle,
                objectType = "page",
                lastEdited = res.optString("last_edited_time").take(10),
                url = res.optString("url"),
            )
        }
    }

    suspend fun appendBlocks(
        pageId: String,
        lines: List<String>,
        asTodos: Boolean = false,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireEditPermission()
            val safeId = sanitizeNotionId(pageId)
            val children = buildBlocksArray(lines, asTodos)
            if (children.length() == 0) {
                throw IllegalArgumentException("Escribe al menos una línea para añadir.")
            }
            executeNotionRequest(
                path = "/blocks/$safeId/children",
                method = "PATCH",
                body = JSONObject().put("children", children),
            )
            Unit
        }
    }

    suspend fun archivePage(pageId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireFullAccess()
            val safeId = sanitizeNotionId(pageId)
            executeNotionRequest(
                path = "/pages/$safeId",
                method = "PATCH",
                body = JSONObject().put("archived", true),
            )
            Unit
        }
    }

    private fun buildBlocksArray(lines: List<String>, asTodos: Boolean): JSONArray = JSONArray().apply {
        lines.map { it.trim() }.filter { it.isNotBlank() }.take(30).forEach { line ->
            val clipped = line.take(1800)
            val type = if (asTodos) "to_do" else "paragraph"
            put(JSONObject().apply {
                put("object", "block")
                put("type", type)
                put(type, JSONObject().apply {
                    put("rich_text", JSONArray().put(textSpan(clipped)))
                    if (asTodos) put("checked", false)
                })
            })
        }
    }

    private fun textSpan(text: String): JSONObject = JSONObject().apply {
        put("type", "text")
        put("text", JSONObject().put("content", text))
    }

    private fun extractTitle(obj: JSONObject, type: String): String {
        if (type == "database") {
            return extractRichText(obj.optJSONArray("title"))
        }
        val props = obj.optJSONObject("properties") ?: return ""
        val keys = props.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val p = props.optJSONObject(k) ?: continue
            if (p.optString("type") == "title") {
                val t = extractRichText(p.optJSONArray("title"))
                if (t.isNotBlank()) return t
            }
        }
        return ""
    }

    private fun extractRichText(arr: JSONArray?): String {
        if (arr == null) return ""
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            val span = arr.optJSONObject(i) ?: continue
            sb.append(span.optString("plain_text"))
        }
        return sb.toString().trim()
    }
}
