package com.example.data

import android.util.Base64
import com.example.core.ArtifactKind
import com.example.core.DriveBridgeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val section: String,
    val url: String,
    val updatedAtMs: Long,
)

data class DriveListSnapshot(
    val rootFolderUrl: String = "",
    val sections: List<String> = emptyList(),
    val files: List<DriveFileItem> = emptyList(),
)

data class DriveReadResult(
    val id: String,
    val name: String,
    val mimeType: String,
    val url: String,
    val isBinary: Boolean,
    val content: String,
)

data class DriveWorkspaceUiState(
    val isBusy: Boolean = false,
    val isConnected: Boolean = false,
    val rootFolderUrl: String = "",
    val sections: List<String> = emptyList(),
    val files: List<DriveFileItem> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

/**
 * Client for the user's free permanent Google Apps Script Web App bridge
 * (confined strictly to `/Enoc Workspace` inside their personal 15 GB Google Drive).
 * Handles Google Apps Script's standard 302 POST->GET echo redirect explicitly.
 */
class EnocDriveBridgeClient {

    suspend fun ping(config: DriveBridgeConfig): Result<DriveListSnapshot> = runAction(config) {
        val obj = postJson(config, JSONObject().put("action", "ping"))
        val sections = parseStringArray(obj.optJSONArray("sections"))
        DriveListSnapshot(
            rootFolderUrl = obj.optString("rootFolderUrl"),
            sections = sections,
            files = emptyList(),
        )
    }

    suspend fun ensureStructure(config: DriveBridgeConfig): Result<DriveListSnapshot> = runAction(config) {
        val obj = postJson(config, JSONObject().put("action", "ensure_structure"))
        val sections = parseStringArray(obj.optJSONArray("sections"))
        DriveListSnapshot(
            rootFolderUrl = obj.optString("rootFolderUrl"),
            sections = sections,
            files = emptyList(),
        )
    }

    suspend fun createSection(config: DriveBridgeConfig, sectionName: String): Result<String> = runAction(config) {
        val obj = postJson(
            config,
            JSONObject()
                .put("action", "create_section")
                .put("sectionName", sectionName.trim().take(80)),
        )
        obj.optString("sectionName", sectionName.trim())
    }

    suspend fun listFiles(
        config: DriveBridgeConfig,
        sectionFilter: String? = null,
        limit: Int = 60,
    ): Result<DriveListSnapshot> = runAction(config) {
        val payload = JSONObject()
            .put("action", "list_files")
            .put("limit", limit.coerceIn(1, 100))
        if (!sectionFilter.isNullOrBlank() && sectionFilter != "Todas") {
            payload.put("section", sectionFilter)
        }
        val obj = postJson(config, payload)
        val sections = parseStringArray(obj.optJSONArray("sections"))
        val filesArr = obj.optJSONArray("files")
        val files = buildList {
            if (filesArr != null) {
                for (i in 0 until filesArr.length()) {
                    val f = filesArr.optJSONObject(i) ?: continue
                    add(parseFileItem(f))
                }
            }
        }
        DriveListSnapshot(
            rootFolderUrl = obj.optString("rootFolderUrl"),
            sections = sections,
            files = files,
        )
    }

    suspend fun uploadTextFile(
        config: DriveBridgeConfig,
        section: String,
        fileName: String,
        mimeType: String = "text/markdown; charset=utf-8",
        textContent: String,
        overwrite: Boolean = false,
    ): Result<DriveFileItem> = runAction(config) {
        val obj = postJson(
            config,
            JSONObject()
                .put("action", "upload_file")
                .put("section", section.trim().ifBlank { "Documentos" })
                .put("fileName", sanitizeFileName(fileName, "documento_enoc.md"))
                .put("mimeType", mimeType)
                .put("textContent", textContent)
                .put("overwrite", overwrite),
        )
        parseFileItem(obj.getJSONObject("file"))
    }

    suspend fun uploadBinaryFile(
        config: DriveBridgeConfig,
        section: String,
        fileName: String,
        mimeType: String,
        file: File,
        overwrite: Boolean = false,
    ): Result<DriveFileItem> = runAction(config) {
        require(file.exists() && file.canRead()) { "El archivo local no está disponible." }
        require(file.length() <= MAX_BINARY_BYTES) {
            "El archivo supera el límite seguro de 12 MB del puente Drive."
        }
        val base64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        val obj = postJson(
            config,
            JSONObject()
                .put("action", "upload_file")
                .put("section", section.trim().ifBlank { "Documentos" })
                .put("fileName", sanitizeFileName(fileName, file.name))
                .put("mimeType", mimeType.ifBlank { "application/octet-stream" })
                .put("base64Data", base64)
                .put("overwrite", overwrite),
        )
        parseFileItem(obj.getJSONObject("file"))
    }

    suspend fun readFile(config: DriveBridgeConfig, fileId: String): Result<DriveReadResult> = runAction(config) {
        val obj = postJson(
            config,
            JSONObject()
                .put("action", "read_file")
                .put("fileId", fileId),
        )
        DriveReadResult(
            id = obj.optString("id", fileId),
            name = obj.optString("name"),
            mimeType = obj.optString("mimeType"),
            url = obj.optString("url"),
            isBinary = obj.optBoolean("isBinary", false),
            content = obj.optString("content"),
        )
    }

    suspend fun moveFile(
        config: DriveBridgeConfig,
        fileId: String,
        targetSection: String,
    ): Result<String> = runAction(config) {
        val obj = postJson(
            config,
            JSONObject()
                .put("action", "move_file")
                .put("fileId", fileId)
                .put("targetSection", targetSection.trim()),
        )
        obj.optString("section", targetSection.trim())
    }

    suspend fun trashFile(config: DriveBridgeConfig, fileId: String): Result<Unit> = runAction(config) {
        postJson(
            config,
            JSONObject()
                .put("action", "delete_file")
                .put("fileId", fileId),
        )
        Unit
    }

    private suspend fun <T> runAction(
        config: DriveBridgeConfig,
        block: () -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            if (!config.isConfigured) {
                throw IllegalStateException("Configura primero la URL HTTPS de Apps Script y el token en Tareas → Drive.")
            }
            Result.success(block())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postJson(config: DriveBridgeConfig, payload: JSONObject): JSONObject {
        val url = config.bridgeUrl.trim()
        require(url.startsWith("https://script.google.com/")) {
            "La URL debe comenzar con https://script.google.com/"
        }
        payload.put("token", config.bridgeToken.trim())
        val bodyBytes = payload.toString().toByteArray(Charsets.UTF_8)

        val responseText = executeAppsScriptPost(url, bodyBytes)
        val obj = runCatching { JSONObject(responseText) }.getOrElse {
            throw IllegalStateException("Respuesta inesperada de Apps Script. Verifica que esté publicado como 'Cualquier usuario'.")
        }
        if (!obj.optBoolean("ok", false)) {
            throw IllegalStateException(obj.optString("error", "Error devuelto por Google Drive Bridge."))
        }
        return obj
    }

    private fun executeAppsScriptPost(urlString: String, bodyBytes: ByteArray): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EnocAndroid/11.0")
            setFixedLengthStreamingMode(bodyBytes.size)
        }
        return try {
            conn.outputStream.use { it.write(bodyBytes) }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                    ?: throw IllegalStateException("Redirección sin URL desde Apps Script.")
                followRedirectGet(location)
            } else if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull().orEmpty()
                throw IllegalStateException("HTTP $code desde Apps Script${if (errBody.isNotBlank()) ": ${errBody.take(120)}" else ""}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun followRedirectGet(location: String): String {
        var current = location
        repeat(4) {
            val getConn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 45_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "EnocAndroid/11.0")
            }
            try {
                val code = getConn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    current = getConn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirección inválida de Google Drive.")
                } else if (code in 200..299) {
                    return getConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    throw IllegalStateException("HTTP $code al leer respuesta de Google Drive.")
                }
            } finally {
                getConn.disconnect()
            }
        }
        throw IllegalStateException("Demasiadas redirecciones desde Apps Script.")
    }

    private fun parseFileItem(o: JSONObject): DriveFileItem = DriveFileItem(
        id = o.optString("id"),
        name = o.optString("name", "archivo"),
        mimeType = o.optString("mimeType", "application/octet-stream"),
        sizeBytes = o.optLong("sizeBytes", 0L),
        section = o.optString("section", "Documentos"),
        url = o.optString("url"),
        updatedAtMs = o.optLong("updatedAtMs", 0L),
    )

    private fun parseStringArray(arr: org.json.JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotBlank()) add(v)
            }
        }
    }

    companion object {
        const val MAX_BINARY_BYTES = 12L * 1024L * 1024L

        val DEFAULT_SECTIONS = listOf(
            "Proyectos",
            "Biblioteca Viva",
            "PDFs",
            "Documentos",
            "Imágenes",
            "Videos",
            "Audios",
            "ZIPs",
            "Tareas 24-7",
        )

        fun sectionForArtifact(kind: ArtifactKind): String = when (kind) {
            ArtifactKind.PDF -> "PDFs"
            ArtifactKind.DOCUMENT -> "Documentos"
            ArtifactKind.ZIP -> "ZIPs"
            ArtifactKind.IMAGE -> "Imágenes"
            ArtifactKind.VIDEO -> "Videos"
            ArtifactKind.AUDIO -> "Audios"
        }

        fun sanitizeFileName(raw: String, fallback: String): String {
            return raw.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                .trim()
                .take(120)
                .ifBlank { fallback }
        }
    }
}
