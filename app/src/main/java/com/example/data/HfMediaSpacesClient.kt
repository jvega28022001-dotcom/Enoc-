package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

private const val HF_MEDIA_TAG = "HfMediaSpacesClient"
private const val MAX_MEDIA_UPLOAD_BYTES = 15L * 1024L * 1024L
private const val MAX_MEDIA_DOWNLOAD_BYTES = 35L * 1024L * 1024L
private const val MEDIA_CONNECT_TIMEOUT_MS = 15_000
private const val MEDIA_INFO_TIMEOUT_MS = 15_000
private const val MEDIA_SSE_TIMEOUT_MS = 95_000

enum class HfVoiceSpaceEngine(
    val labelEs: String,
    val badge: String,
    val baseUrl: String,
    val host: String,
    val sourceRepo: String,
) {
    KOKORO_82M(
        labelEs = "Kokoro-82M (Rápida)",
        badge = "Apache-2.0",
        baseUrl = "https://hexgrad-kokoro-tts.hf.space",
        host = "hexgrad-kokoro-tts.hf.space",
        sourceRepo = "hexgrad/Kokoro-TTS",
    ),
    QWEN3_TTS(
        labelEs = "Qwen3-TTS (Expresiva)",
        badge = "Apache-2.0",
        baseUrl = "https://qwen-qwen3-tts.hf.space",
        host = "qwen-qwen3-tts.hf.space",
        sourceRepo = "Qwen/Qwen3-TTS",
    ),
    MOSS_TTS_NANO(
        labelEs = "MOSS-Nano (Ligera CPU)",
        badge = "Apache-2.0",
        baseUrl = "https://openmoss-team-moss-tts-nano.hf.space",
        host = "openmoss-team-moss-tts-nano.hf.space",
        sourceRepo = "OpenMOSS-Team/MOSS-TTS-Nano",
    ),
}

private val ACE_STEP_BASES = listOf(
    "https://ace-music-ace-step.hf.space",
    "https://ace-music-ace-step-v1-5.hf.space",
)
private const val BIREFNET_BASE = "https://not-lain-background-removal.hf.space"

private val ALLOWED_MEDIA_HOSTS = setOf(
    "hexgrad-kokoro-tts.hf.space",
    "qwen-qwen3-tts.hf.space",
    "openmoss-team-moss-tts-nano.hf.space",
    "ace-music-ace-step.hf.space",
    "ace-music-ace-step-v1-5.hf.space",
    "not-lain-background-removal.hf.space",
)

data class HfMediaResult(
    val file: File,
    val mimeType: String,
    val sourceSpace: String,
    val latencyMs: Long,
)

/**
 * Zero-key pure-Kotlin Gradio v5 client for free public Hugging Face Spaces (Bloque 3):
 *  - Voices: `Kokoro-82M`, `Qwen3-TTS`, `MOSS-TTS-Nano` (all Apache-2.0).
 *  - Music: `ACE-Step` (open instrumental/song generation).
 *  - Image cutout: `BiRefNet / not-lain/background-removal` (transparent PNG for thumbnails).
 *
 * Strictly HTTPS, allowlisted `.hf.space` hosts, size-capped I/O, zero executable downloads.
 * Callers must gracefully handle busy/sleeping Spaces with local fallbacks.
 */
object HfMediaSpacesClient {

    suspend fun generateSpeech(
        context: Context,
        engine: HfVoiceSpaceEngine,
        text: String,
        styleOrVoiceHint: String = "",
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<HfMediaResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim().take(900)
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Escribe un texto para narrar."))
        }
        val started = System.currentTimeMillis()
        try {
            onProgress(0.14f, "Consultando ${engine.labelEs}…")
            val infoJson = runCatching { fetchJson("${engine.baseUrl}/gradio_api/info") }.getOrNull()
            val (endpoint, params) = resolveEndpoint(
                infoJson = infoJson,
                preferred = listOf("generate", "tts", "synthesize", "predict", "speak"),
                fallback = "generate",
            )
            val args = buildDynamicTextArgs(params, cleanText, styleOrVoiceHint.trim().take(180))

            onProgress(0.36f, "Enviando texto a ${engine.sourceRepo}…")
            val eventId = submitGradioCall(engine.baseUrl, endpoint, args)

            onProgress(0.58f, "Esperando GPU compartida de Hugging Face…")
            val completed = awaitGradioSse(
                baseUrl = engine.baseUrl,
                endpoint = endpoint,
                eventId = eventId,
                onHeartbeat = { onProgress(0.72f, "Sintetizando voz en ${engine.labelEs}…") },
            )
            val url = extractMediaUrls(engine.baseUrl, completed, isAudio = true).firstOrNull()
                ?: throw IllegalStateException("${engine.labelEs} respondió sin archivo de audio.")

            onProgress(0.88f, "Descargando audio…")
            val dir = File(context.filesDir, "enoc_artifacts").apply { if (!exists()) mkdirs() }
            val ext = guessExt(url, isAudio = true)
            val out = File(dir, "enoc_${engine.name.lowercase(Locale.ROOT)}_${System.currentTimeMillis()}.$ext")
            downloadAllowed(url, out)
            onProgress(1f, "Audio listo")
            Result.success(
                HfMediaResult(
                    file = out,
                    mimeType = if (ext == "mp3") "audio/mpeg" else "audio/wav",
                    sourceSpace = "${engine.sourceRepo} (${engine.badge})",
                    latencyMs = System.currentTimeMillis() - started,
                )
            )
        } catch (e: Exception) {
            Log.w(HF_MEDIA_TAG, "${engine.name} failed: ${e.localizedMessage}")
            Result.failure(
                IllegalStateException("${engine.labelEs} ocupado o sin respuesta: ${e.localizedMessage ?: "error de red"}")
            )
        }
    }

    suspend fun generateMusicWithAceStep(
        context: Context,
        prompt: String,
        durationSec: Int = 30,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<HfMediaResult> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim().take(400)
        if (cleanPrompt.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Describe la música instrumental que deseas."))
        }
        val safeDur = durationSec.coerceIn(10, 120)
        val started = System.currentTimeMillis()
        var lastErr: Exception? = null
        for ((idx, baseUrl) in ACE_STEP_BASES.withIndex()) {
            try {
                val spaceName = baseUrl.removePrefix("https://").removeSuffix(".hf.space")
                onProgress(0.10f + idx * 0.08f, "Conectando con $spaceName…")
                val infoJson = runCatching { fetchJson("$baseUrl/gradio_api/info") }.getOrNull()
                val (endpoint, params) = resolveEndpoint(
                    infoJson = infoJson,
                    preferred = listOf("generate", "music", "predict", "create"),
                    fallback = "predict",
                )
                val args = buildAceStepArgs(params, cleanPrompt, safeDur)
                onProgress(0.34f, "Encolando composición en ACE-Step (HF gratis)…")
                val eventId = submitGradioCall(baseUrl, endpoint, args)
                onProgress(0.55f, "Generando pista musical (puede tardar 20–60 s)…")
                val completed = awaitGradioSse(
                    baseUrl = baseUrl,
                    endpoint = endpoint,
                    eventId = eventId,
                    onHeartbeat = { onProgress(0.70f, "Mezclando pista en ACE-Step…") },
                )
                val audioUrl = extractMediaUrls(baseUrl, completed, isAudio = true).firstOrNull()
                    ?: throw IllegalStateException("ACE-Step no devolvió un archivo de audio.")
                onProgress(0.88f, "Descargando pista…")
                val dir = File(context.filesDir, "enoc_artifacts").apply { if (!exists()) mkdirs() }
                val ext = guessExt(audioUrl, isAudio = true)
                val out = File(dir, "enoc_musica_acestep_${System.currentTimeMillis()}.$ext")
                downloadAllowed(audioUrl, out)
                onProgress(1f, "Pista ACE-Step lista")
                return@withContext Result.success(
                    HfMediaResult(
                        file = out,
                        mimeType = if (ext == "mp3") "audio/mpeg" else "audio/wav",
                        sourceSpace = "ACE-Music/ACE-Step",
                        latencyMs = System.currentTimeMillis() - started,
                    )
                )
            } catch (e: Exception) {
                lastErr = e
                Log.w(HF_MEDIA_TAG, "ACE-Step attempt failed ($baseUrl): ${e.localizedMessage}")
            }
        }
        Result.failure(
            IllegalStateException("ACE-Step no disponible ahora (cola HF saturada): ${lastErr?.localizedMessage ?: "sin respuesta"}")
        )
    }

    suspend fun removeBackgroundWithBiRefNet(
        context: Context,
        imageUri: Uri,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<HfMediaResult> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val tempFile = copyUriToTempFile(context, imageUri, "cutout.jpg").getOrElse {
            return@withContext Result.failure(it)
        }
        try {
            onProgress(0.16f, "Subiendo imagen a BiRefNet (HF gratis)…")
            val uploadedPath = uploadFileToGradio(BIREFNET_BASE, tempFile, "image/jpeg")
            val infoJson = runCatching { fetchJson("$BIREFNET_BASE/gradio_api/info") }.getOrNull()
            val (endpoint, params) = resolveEndpoint(
                infoJson = infoJson,
                preferred = listOf("image", "remove", "predict", "process"),
                fallback = "predict",
            )
            val fileObj = JSONObject().apply {
                put("path", uploadedPath)
                put("meta", JSONObject().put("_type", "gradio.FileData"))
            }
            val args = JSONArray().apply {
                put(fileObj)
                if (params != null && params.length() > 1) {
                    for (i in 1 until params.length()) {
                        val def = params.optJSONObject(i)?.opt("parameter_default")
                        put(def ?: JSONObject.NULL)
                    }
                }
            }
            onProgress(0.45f, "Recortando fondo con BiRefNet…")
            val eventId = submitGradioCall(BIREFNET_BASE, endpoint, args)
            val completed = awaitGradioSse(
                baseUrl = BIREFNET_BASE,
                endpoint = endpoint,
                eventId = eventId,
                onHeartbeat = { onProgress(0.72f, "Refinando bordes en BiRefNet…") },
            )
            val imgUrl = extractMediaUrls(BIREFNET_BASE, completed, isAudio = false).firstOrNull()
                ?: throw IllegalStateException("BiRefNet no devolvió la imagen recortada.")
            onProgress(0.90f, "Descargando PNG transparente…")
            val dir = File(context.filesDir, "enoc_artifacts").apply { if (!exists()) mkdirs() }
            val out = File(dir, "enoc_birefnet_${System.currentTimeMillis()}.png")
            downloadAllowed(imgUrl, out)
            onProgress(1f, "Recorte PNG listo")
            Result.success(
                HfMediaResult(
                    file = out,
                    mimeType = "image/png",
                    sourceSpace = "not-lain/background-removal (BiRefNet)",
                    latencyMs = System.currentTimeMillis() - started,
                )
            )
        } catch (e: Exception) {
            Log.w(HF_MEDIA_TAG, "BiRefNet failed: ${e.localizedMessage}")
            Result.failure(
                IllegalStateException("BiRefNet no disponible ahora: ${e.localizedMessage ?: "error de red"}")
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun openAllowedConnection(urlString: String, method: String): HttpURLConnection {
        val url = URL(urlString)
        val host = url.host.lowercase(Locale.ROOT)
        if (url.protocol != "https" || (host !in ALLOWED_MEDIA_HOSTS && !host.endsWith(".hf.space"))) {
            throw SecurityException("Host no permitido: $host")
        }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = MEDIA_CONNECT_TIMEOUT_MS
            readTimeout = MEDIA_INFO_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "EnocAndroid/36.0")
        }
    }

    private fun fetchJson(urlString: String): JSONObject {
        val conn = openAllowedConnection(urlString, "GET")
        try {
            val code = conn.responseCode
            val body = readText(conn, code)
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveEndpoint(
        infoJson: JSONObject?,
        preferred: List<String>,
        fallback: String,
    ): Pair<String, JSONArray?> {
        val named = infoJson?.optJSONObject("named_endpoints") ?: return fallback to null
        val keys = named.keys().asSequence().toList()
        val chosen = preferred.firstNotNullOfOrNull { p ->
            keys.firstOrNull { it.removePrefix("/").equals(p, ignoreCase = true) }
        } ?: preferred.firstNotNullOfOrNull { p ->
            keys.firstOrNull { it.lowercase(Locale.ROOT).contains(p) }
        } ?: keys.firstOrNull() ?: "/$fallback"
        return chosen.removePrefix("/") to named.optJSONObject(chosen)?.optJSONArray("parameters")
    }

    private fun buildDynamicTextArgs(params: JSONArray?, text: String, hint: String): JSONArray {
        if (params == null || params.length() == 0) {
            return JSONArray().put(text)
        }
        val out = JSONArray()
        var textPlaced = false
        for (i in 0 until params.length()) {
            val p = params.optJSONObject(i) ?: continue
            val label = "${p.optString("label")} ${p.optString("parameter_name")}".lowercase(Locale.ROOT)
            val comp = p.optString("component").lowercase(Locale.ROOT)
            val hasDefault = p.has("parameter_default") && !p.isNull("parameter_default")
            val defVal = p.opt("parameter_default")
            when {
                !textPlaced && (comp.contains("textbox") || label.contains("text") || label.contains("input")) -> {
                    out.put(text); textPlaced = true
                }
                hint.isNotBlank() && (label.contains("instruct") || label.contains("style") || label.contains("voice") || label.contains("prompt")) && comp.contains("textbox") -> {
                    out.put(hint)
                }
                hasDefault -> out.put(defVal)
                comp.contains("checkbox") -> out.put(false)
                comp.contains("number") || comp.contains("slider") -> out.put(1.0)
                else -> out.put(JSONObject.NULL)
            }
        }
        return out
    }

    private fun buildAceStepArgs(params: JSONArray?, prompt: String, durationSec: Int): JSONArray {
        if (params == null || params.length() == 0) {
            return JSONArray().put(durationSec).put(prompt).put("[inst]")
        }
        val out = JSONArray()
        var promptPlaced = false
        for (i in 0 until params.length()) {
            val p = params.optJSONObject(i) ?: continue
            val label = "${p.optString("label")} ${p.optString("parameter_name")}".lowercase(Locale.ROOT)
            val comp = p.optString("component").lowercase(Locale.ROOT)
            val hasDefault = p.has("parameter_default") && !p.isNull("parameter_default")
            val defVal = p.opt("parameter_default")
            when {
                !promptPlaced && (label.contains("prompt") || label.contains("tag") || label.contains("caption") || label.contains("desc")) -> {
                    out.put(prompt); promptPlaced = true
                }
                label.contains("lyric") -> out.put("[inst]")
                label.contains("duration") || label.contains("second") || label.contains("length") -> out.put(durationSec)
                hasDefault -> out.put(defVal)
                comp.contains("checkbox") -> out.put(false)
                comp.contains("number") || comp.contains("slider") -> out.put(1.0)
                else -> out.put(JSONObject.NULL)
            }
        }
        return out
    }

    private fun submitGradioCall(baseUrl: String, endpoint: String, data: JSONArray): String {
        val payload = JSONObject().put("data", data).toString()
        val conn = openAllowedConnection("$baseUrl/gradio_api/call/$endpoint", "POST").apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readText(conn, code)
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${body.take(140)}")
            }
            val eventId = JSONObject(body).optString("event_id")
            if (eventId.isBlank()) throw IllegalStateException("Sin event_id de Gradio.")
            return eventId
        } finally {
            conn.disconnect()
        }
    }

    private fun awaitGradioSse(
        baseUrl: String,
        endpoint: String,
        eventId: String,
        onHeartbeat: () -> Unit,
    ): JSONArray {
        val conn = openAllowedConnection("$baseUrl/gradio_api/call/$endpoint/$eventId", "GET").apply {
            readTimeout = MEDIA_SSE_TIMEOUT_MS
            setRequestProperty("Accept", "text/event-stream")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code al esperar respuesta")
            var currentEvent = ""
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("event:") -> {
                            currentEvent = line.removePrefix("event:").trim()
                            if (currentEvent == "heartbeat" || currentEvent == "generating") onHeartbeat()
                        }
                        line.startsWith("data:") -> {
                            val data = line.removePrefix("data:").trim()
                            if (currentEvent == "error") {
                                throw IllegalStateException(
                                    if (data.isBlank() || data == "null") "Cola GPU HF saturada." else data.take(160)
                                )
                            }
                            if (currentEvent == "complete" && data.startsWith("[")) {
                                return JSONArray(data)
                            }
                        }
                    }
                }
            }
            throw IllegalStateException("Conexión cerrada antes de completar.")
        } finally {
            conn.disconnect()
        }
    }

    private fun extractMediaUrls(baseUrl: String, arr: JSONArray, isAudio: Boolean): List<String> {
        val urls = LinkedHashSet<String>()
        val exts = if (isAudio) listOf(".wav", ".mp3", ".flac", ".ogg", ".m4a") else listOf(".png", ".webp", ".jpg", ".jpeg")
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val u = node.optString("url")
                    val p = node.optString("path")
                    if (u.startsWith("https://")) {
                        urls.add(u)
                    } else if (p.isNotBlank() && exts.any { p.lowercase(Locale.ROOT).endsWith(it) }) {
                        urls.add("$baseUrl/gradio_api/file=$p")
                    }
                    val it = node.keys()
                    while (it.hasNext()) walk(node.opt(it.next()))
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(arr)
        return urls.toList()
    }

    private fun uploadFileToGradio(baseUrl: String, file: File, mime: String): String {
        val boundary = "----EnocBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val conn = openAllowedConnection("$baseUrl/gradio_api/upload", "POST").apply {
            doOutput = true
            readTimeout = 35_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            DataOutputStream(conn.outputStream).use { out ->
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"files\"; filename=\"${file.name}\"\r\n")
                out.writeBytes("Content-Type: $mime\r\n\r\n")
                FileInputStream(file).use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
                out.writeBytes("\r\n--$boundary--\r\n")
            }
            val code = conn.responseCode
            val body = readText(conn, code)
            if (code !in 200..299) throw IllegalStateException("Error subiendo imagen (HTTP $code)")
            val arr = JSONArray(body)
            return arr.optString(0).takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Respuesta vacía al subir imagen.")
        } finally {
            conn.disconnect()
        }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, fallbackName: String): Result<File> = runCatching {
        val resolver = context.contentResolver
        var name = fallbackName
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nIdx >= 0) {
                    c.getString(nIdx)?.trim()?.takeIf { it.isNotBlank() }?.let {
                        name = it.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48)
                    }
                }
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (sIdx >= 0 && !c.isNull(sIdx) && c.getLong(sIdx) > MAX_MEDIA_UPLOAD_BYTES) {
                    throw IllegalArgumentException("La imagen supera el límite de 15 MB.")
                }
            }
        }
        val tmpDir = File(context.cacheDir, "hf_media_tmp").apply { if (!exists()) mkdirs() }
        val tmp = File(tmpDir, "${System.currentTimeMillis()}_$name")
        var copied = 0L
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tmp).use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    copied += n
                    if (copied > MAX_MEDIA_UPLOAD_BYTES) {
                        tmp.delete()
                        throw IllegalArgumentException("La imagen supera el límite de 15 MB.")
                    }
                    output.write(buf, 0, n)
                }
            }
        } ?: throw IllegalStateException("No se pudo abrir la imagen.")
        tmp
    }

    private fun downloadAllowed(urlString: String, outFile: File) {
        val conn = openAllowedConnection(urlString, "GET").apply { readTimeout = 45_000 }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("Error descargando resultado (HTTP $code)")
            var total = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_MEDIA_DOWNLOAD_BYTES) {
                            outFile.delete()
                            throw IllegalStateException("Archivo descargado demasiado grande (>35 MB).")
                        }
                        output.write(buf, 0, n)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readText(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(256_000) }.orEmpty()
    }

    private fun guessExt(url: String, isAudio: Boolean): String {
        val lower = url.lowercase(Locale.ROOT)
        return if (isAudio) {
            when {
                lower.contains(".mp3") -> "mp3"
                lower.contains(".m4a") -> "m4a"
                lower.contains(".ogg") -> "ogg"
                else -> "wav"
            }
        } else {
            when {
                lower.contains(".webp") -> "webp"
                lower.contains(".jpg") || lower.contains(".jpeg") -> "jpg"
                else -> "png"
            }
        }
    }
}
