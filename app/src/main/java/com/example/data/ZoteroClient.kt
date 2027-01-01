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
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ZOTERO_API_BASE = "https://api.zotero.org"
private const val ZOTERO_PREFS_NAME = "enoc_zotero_secure_prefs"
private const val KEY_API_KEY_ENC = "api_key_enc"
private const val KEY_USER_ID = "user_id"
private const val KEY_PERMISSION = "permission_level"
private const val KEY_USERNAME = "username"
private const val ZOTERO_KEYSTORE_ALIAS = "enoc_zotero_aes_key"

enum class ZoteroPermissionLevel(
    val labelEs: String,
    val summaryEs: String,
    val canAddItems: Boolean,
) {
    READ_ONLY(
        labelEs = "Solo leer",
        summaryEs = "Consultar colecciones y referencias sin modificar tu biblioteca de Zotero.",
        canAddItems = false,
    ),
    READ_AND_ADD(
        labelEs = "Leer y añadir",
        summaryEs = "Leer tu biblioteca y guardar nuevas fichas de investigación en Zotero (nunca borra).",
        canAddItems = true,
    ),
}

data class ZoteroCollectionSummary(
    val key: String,
    val name: String,
    val itemCount: Int,
)

data class ZoteroItemSummary(
    val key: String,
    val itemType: String,
    val title: String,
    val creators: String,
    val date: String,
    val doi: String,
    val url: String,
    val publicationTitle: String,
)

data class ZoteroUiState(
    val isConfigured: Boolean = false,
    val userId: String = "",
    val username: String = "",
    val permissionLevel: ZoteroPermissionLevel = ZoteroPermissionLevel.READ_ONLY,
    val collections: List<ZoteroCollectionSummary> = emptyList(),
    val items: List<ZoteroItemSummary> = emptyList(),
    val exportedText: String = "",
    val exportedFormat: String = "",
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
)

/**
 * Official Zotero Web API v3 client using hardware-backed Android Keystore AES-GCM encryption.
 * Enforces strict permission gating (`READ_ONLY` by default; optional `READ_AND_ADD`; never deletes).
 */
class ZoteroClient(private val context: Context) {

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(ZOTERO_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(ZOTERO_KEYSTORE_ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ZOTERO_KEYSTORE_ALIAS,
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

    fun saveCredentials(userId: String, apiKey: String) {
        val cleanUser = userId.trim()
        val cleanKey = apiKey.trim()
        if (!cleanUser.matches(Regex("^\\d{1,12}$"))) {
            throw IllegalArgumentException("El User ID de Zotero debe ser numérico.")
        }
        if (cleanKey.isBlank()) throw IllegalArgumentException("Ingresa tu API Key de Zotero.")
        prefs.edit()
            .putString(KEY_USER_ID, cleanUser)
            .putString(KEY_API_KEY_ENC, encrypt(cleanKey))
            .apply()
    }

    fun getUserId(): String = prefs.getString(KEY_USER_ID, "").orEmpty()
    fun getUsername(): String = prefs.getString(KEY_USERNAME, "").orEmpty()
    fun getApiKey(): String? = prefs.getString(KEY_API_KEY_ENC, null)?.let { decrypt(it) }?.takeIf { it.isNotBlank() }

    fun getPermissionLevel(): ZoteroPermissionLevel {
        val stored = prefs.getString(KEY_PERMISSION, ZoteroPermissionLevel.READ_ONLY.name)
        return ZoteroPermissionLevel.entries.firstOrNull { it.name == stored } ?: ZoteroPermissionLevel.READ_ONLY
    }

    fun setPermissionLevel(level: ZoteroPermissionLevel) {
        prefs.edit().putString(KEY_PERMISSION, level.name).apply()
    }

    fun clearConnection() {
        prefs.edit()
            .remove(KEY_API_KEY_ENC)
            .remove(KEY_USER_ID)
            .remove(KEY_USERNAME)
            .putString(KEY_PERMISSION, ZoteroPermissionLevel.READ_ONLY.name)
            .apply()
    }

    private fun executeRequest(path: String, method: String = "GET", body: String? = null): String {
        val key = getApiKey() ?: throw IllegalStateException("Configura primero tu API Key de Zotero.")
        val url = URL("$ZOTERO_API_BASE$path")
        if (url.protocol != "https" || !url.host.equals("api.zotero.org", ignoreCase = true)) {
            throw SecurityException("Destino no permitido para Zotero.")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 18_000
            setRequestProperty("Zotero-API-Version", "3")
            setRequestProperty("Zotero-API-Key", key)
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Zotero HTTP $code: ${text.take(140)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    suspend fun verifyAndLoad(): Result<Triple<String, List<ZoteroCollectionSummary>, List<ZoteroItemSummary>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uid = getUserId()
                val key = getApiKey() ?: throw IllegalStateException("Falta la API Key de Zotero.")
                val keyInfo = JSONObject(executeRequest("/keys/$key"))
                val username = keyInfo.optString("username").ifBlank { "Usuario $uid" }
                prefs.edit().putString(KEY_USERNAME, username).apply()

                val colArr = JSONArray(executeRequest("/users/$uid/collections?limit=30"))
                val collections = buildList {
                    for (i in 0 until colArr.length()) {
                        val c = colArr.optJSONObject(i) ?: continue
                        val data = c.optJSONObject("data") ?: continue
                        add(
                            ZoteroCollectionSummary(
                                key = c.optString("key"),
                                name = data.optString("name"),
                                itemCount = c.optJSONObject("meta")?.optInt("numItems", 0) ?: 0,
                            )
                        )
                    }
                }
                val items = parseItems(executeRequest("/users/$uid/items/top?limit=25&sort=dateModified&direction=desc"))
                Triple(username, collections, items)
            }
        }

    suspend fun searchItems(query: String): Result<List<ZoteroItemSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = getUserId()
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            val raw = if (query.isBlank()) {
                executeRequest("/users/$uid/items/top?limit=25&sort=dateModified&direction=desc")
            } else {
                executeRequest("/users/$uid/items/top?q=$q&limit=25")
            }
            parseItems(raw)
        }
    }

    suspend fun addResearchItem(title: String, abstractNote: String, url: String, doi: String = ""): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!getPermissionLevel().canAddItems) {
                    throw SecurityException("Zotero está en modo 'Solo leer'. Cambia el permiso a 'Leer y añadir'.")
                }
                val uid = getUserId()
                val item = JSONObject()
                    .put("itemType", if (doi.isNotBlank()) "journalArticle" else "webpage")
                    .put("title", title.trim().take(240))
                    .put("abstractNote", abstractNote.trim().take(1_500))
                    .put("url", url.trim())
                    .put("DOI", doi.trim())
                    .put("tags", JSONArray().put(JSONObject().put("tag", "Enoc")))
                val payload = JSONArray().put(item).toString()
                val resp = JSONObject(executeRequest("/users/$uid/items", method = "POST", body = payload))
                val success = resp.optJSONObject("success")
                if (success != null && success.length() > 0) {
                    "Ficha guardada en Zotero (${success.optString("0")})"
                } else {
                    "Zotero recibió la solicitud, verifica permisos de escritura de tu API Key."
                }
            }
        }

    private fun parseItems(raw: String): List<ZoteroItemSummary> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val d = o.optJSONObject("data") ?: continue
                val title = d.optString("title").trim()
                if (title.isBlank()) continue
                val creators = d.optJSONArray("creators")?.let { cArr ->
                    (0 until minOf(cArr.length(), 4)).mapNotNull { k ->
                        val c = cArr.optJSONObject(k) ?: return@mapNotNull null
                        listOf(c.optString("firstName"), c.optString("lastName"), c.optString("name"))
                            .filter { it.isNotBlank() }.joinToString(" ").ifBlank { null }
                    }.joinToString("; ")
                }.orEmpty()
                add(
                    ZoteroItemSummary(
                        key = o.optString("key"),
                        itemType = d.optString("itemType", "document"),
                        title = title,
                        creators = creators,
                        date = d.optString("date"),
                        doi = d.optString("DOI"),
                        url = d.optString("url"),
                        publicationTitle = d.optString("publicationTitle"),
                    )
                )
            }
        }
    }

    fun exportBibTex(items: List<ZoteroItemSummary>): String = items.joinToString("\n\n") { item ->
        val year = Regex("\\d{4}").find(item.date)?.value.orEmpty()
        val key = item.creators.substringBefore(" ").lowercase(Locale.ROOT)
            .replace(Regex("[^a-z]"), "").ifBlank { "zot" } + year.ifBlank { item.key.take(4) }
        buildString {
            appendLine("@misc{$key,")
            appendLine("  title = {${item.title}},")
            if (item.creators.isNotBlank()) appendLine("  author = {${item.creators}},")
            if (year.isNotBlank()) appendLine("  year = {${year}},")
            if (item.publicationTitle.isNotBlank()) appendLine("  journal = {${item.publicationTitle}},")
            if (item.doi.isNotBlank()) appendLine("  doi = {${item.doi}},")
            if (item.url.isNotBlank()) appendLine("  url = {${item.url}},")
            append("}")
        }
    }

    fun exportRis(items: List<ZoteroItemSummary>): String = items.joinToString("\n\n") { item ->
        buildString {
            appendLine("TY  - GEN")
            appendLine("TI  - ${item.title}")
            item.creators.split(";").map { it.trim() }.filter { it.isNotBlank() }.forEach {
                appendLine("AU  - $it")
            }
            if (item.date.isNotBlank()) appendLine("PY  - ${item.date}")
            if (item.publicationTitle.isNotBlank()) appendLine("JO  - ${item.publicationTitle}")
            if (item.doi.isNotBlank()) appendLine("DO  - ${item.doi}")
            if (item.url.isNotBlank()) appendLine("UR  - ${item.url}")
            append("ER  - ")
        }
    }

    fun exportCslJson(items: List<ZoteroItemSummary>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
                .put("id", item.key)
                .put("type", "article-journal")
                .put("title", item.title)
            if (item.doi.isNotBlank()) obj.put("DOI", item.doi)
            if (item.url.isNotBlank()) obj.put("URL", item.url)
            if (item.publicationTitle.isNotBlank()) obj.put("container-title", item.publicationTitle)
            val authors = JSONArray()
            item.creators.split(";").map { it.trim() }.filter { it.isNotBlank() }.forEach {
                authors.put(JSONObject().put("literal", it))
            }
            obj.put("author", authors)
            arr.put(obj)
        }
        return arr.toString(2)
    }
}
