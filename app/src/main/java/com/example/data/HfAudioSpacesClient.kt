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

private const val HF_AUDIO_TAG = "HfAudioSpacesClient"
private const val VOXCPM2_BASE = "https://openbmb-voxcpm-demo.hf.space"
private val STEM_FISSION_BASES = listOf(
    "https://hugging-apps-stem-fission.hf.space",
    "https://mrfakename-stem-fission.hf.space",
)
private val ALLOWED_HOSTS = setOf(
    "openbmb-voxcpm-demo.hf.space",
    "hugging-apps-stem-fission.hf.space",
    "mrfakename-stem-fission.hf.space",
)
private const val MAX_UPLOAD_BYTES = 20L * 1024L * 1024L
private const val MAX_DOWNLOAD_BYTES = 35L * 1024L * 1024L
private const val CONNECT_TIMEOUT_MS = 15_000
private const val INFO_READ_TIMEOUT_MS = 15_000
private const val SSE_READ_TIMEOUT_MS = 95_000

data class VoxCpm2SpeechResult(
    val file: File,
    val sourceSpace: String,
    val latencyMs: Long,
)

data class SeparatedStemResult(
    val labelEs: String,
    val file: File,
    val mimeType: String,
    val sizeBytes: Long,
)

/**
 * Zero-key pure-Kotlin Gradio API client for free public Hugging Face Spaces:
 *  - `OpenBMB/VoxCPM2` (Apache-2.0): multilingual tokenizer-free 48kHz TTS & voice design.
 *  - `facebookresearch/stem-fission` (MIT): music stem separation (vocals, drums, bass, other).
 *
 * Strictly HTTPS, allowlisted `.hf.space` hosts, size-capped I/O, zero executable downloads.
 * Because public Spaces share free GPU queues, callers must handle busy/offline fallbacks gracefully.
 */
object HfAudioSpacesClient {

    suspend fun generateVoxCpm2Speech(
        context: Context,
        text: String,
        styleInstruction: String = "",
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<VoxCpm2SpeechResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim().take(900)
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Escribe un texto para sintetizar con VoxCPM2."))
        }
        val cleanStyle = styleInstruction.trim().take(240)
        val started = System.currentTimeMillis()
        try {
            onProgress(0.12f, "Consultando esquema del Space VoxCPM2…")
            val infoJson = runCatching { fetchJson("$VOXCPM2_BASE/gradio_api/info", INFO_READ_TIMEOUT_MS) }.getOrNull()
            val (endpointName, paramsArray) = resolveEndpoint(
                infoJson = infoJson,
                preferredNames = listOf("generate", "tts", "predict", "synthesize"),
                fallbackName = "generate",
            )

            val payloadData = buildVoxCpm2Args(
                paramsArray = paramsArray,
                text = cleanText,
                style = cleanStyle,
            )

            onProgress(0.32f, "Encolando síntesis neuronal en VoxCPM2 (HF gratis)…")
            val eventId = submitGradioCall(
                baseUrl = VOXCPM2_BASE,
                endpointName = endpointName,
                data = payloadData,
            )

            onProgress(0.55f, "Esperando GPU compartida de Hugging Face…")
            val resultJsonArray = awaitGradioSseComplete(
                baseUrl = VOXCPM2_BASE,
                endpointName = endpointName,
                eventId = eventId,
                onHeartbeat = { onProgress(0.68f, "Generando audio 48 kHz en VoxCPM2…") },
            )

            val audioUrl = extractAudioUrls(VOXCPM2_BASE, resultJsonArray).firstOrNull()
                ?: throw IllegalStateException("VoxCPM2 respondió sin archivo de audio.")

            onProgress(0.86f, "Descargando audio generado…")
            val outDir = File(context.filesDir, "enoc_artifacts").apply { if (!exists()) mkdirs() }
            val ext = guessAudioExt(audioUrl, fallback = "wav")
            val outFile = File(outDir, "enoc_voxcpm2_${System.currentTimeMillis()}.$ext")
            downloadAllowedAudio(audioUrl, outFile)

            onProgress(1f, "Audio VoxCPM2 listo")
            Result.success(
                VoxCpm2SpeechResult(
                    file = outFile,
                    sourceSpace = "openbmb/VoxCPM-Demo (Apache-2.0)",
                    latencyMs = System.currentTimeMillis() - started,
                )
            )
        } catch (e: Exception) {
            Log.w(HF_AUDIO_TAG, "VoxCPM2 call failed: ${e.localizedMessage}")
            Result.failure(
                IllegalStateException(
                    "VoxCPM2 no disponible en este momento (cola HF saturada o sin acceso): ${e.localizedMessage ?: "error de red"}"
                )
            )
        }
    }

    suspend fun separateStemsWithStemFission(
        context: Context,
        sourceUri: Uri,
        modelVariant: String = "v1-Small",
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<List<SeparatedStemResult>> = withContext(Dispatchers.IO) {
        val tempInput = copyUriToTempAudio(context, sourceUri).getOrElse {
            return@withContext Result.failure(it)
        }
        try {
            var lastError: Exception? = null
            for ((idx, baseUrl) in STEM_FISSION_BASES.withIndex()) {
                try {
                    val spaceLabel = baseUrl.removePrefix("https://").removeSuffix(".hf.space")
                    onProgress(0.10f + idx * 0.05f, "Conectando con $spaceLabel…")
                    val infoJson = runCatching { fetchJson("$baseUrl/gradio_api/info", INFO_READ_TIMEOUT_MS) }.getOrNull()
                    val (endpointName, paramsArray) = resolveEndpoint(
                        infoJson = infoJson,
                        preferredNames = listOf("separate", "predict", "split", "run", "fission"),
                        fallbackName = "predict",
                    )

                    onProgress(0.28f, "Subiendo audio a $spaceLabel (máx. 20 MB)…")
                    val remotePath = uploadFileToGradio(baseUrl, tempInput)

                    val args = buildStemFissionArgs(
                        paramsArray = paramsArray,
                        remotePath = remotePath,
                        originalName = tempInput.name,
                        modelVariant = modelVariant,
                    )

                    onProgress(0.48f, "Separando pistas con Stem Fission ($modelVariant)…")
                    val eventId = submitGradioCall(
                        baseUrl = baseUrl,
                        endpointName = endpointName,
                        data = args,
                    )

                    val resultArray = awaitGradioSseComplete(
                        baseUrl = baseUrl,
                        endpointName = endpointName,
                        eventId = eventId,
                        onHeartbeat = { onProgress(0.68f, "Procesando voz, batería, bajo y otros en GPU HF…") },
                    )

                    val audioUrls = extractAudioUrls(baseUrl, resultArray)
                    if (audioUrls.isEmpty()) {
                        throw IllegalStateException("El Space $spaceLabel no devolvió pistas de audio.")
                    }

                    onProgress(0.84f, "Descargando ${audioUrls.size} pista(s) separada(s)…")
                    val stemsDir = File(context.filesDir, "enoc_artifacts/stems").apply { if (!exists()) mkdirs() }
                    val timestamp = System.currentTimeMillis()
                    val results = mutableListOf<SeparatedStemResult>()
                    val defaultLabels = listOf("Voz", "Batería", "Bajo", "Otros")

                    audioUrls.take(6).forEachIndexed { stemIdx, urlStr ->
                        val label = inferStemLabel(urlStr, stemIdx, defaultLabels)
                        val ext = guessAudioExt(urlStr, fallback = "wav")
                        val slug = label.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")
                        val outFile = File(stemsDir, "stem_${timestamp}_${stemIdx}_$slug.$ext")
                        downloadAllowedAudio(urlStr, outFile)
                        results.add(
                            SeparatedStemResult(
                                labelEs = label,
                                file = outFile,
                                mimeType = mimeTypeForExt(ext),
                                sizeBytes = outFile.length(),
                            )
                        )
                    }

                    if (results.isEmpty()) {
                        throw IllegalStateException("No se pudieron guardar las pistas descargadas.")
                    }
                    onProgress(1f, "${results.size} pista(s) separada(s) listas")
                    return@withContext Result.success(results)
                } catch (e: Exception) {
                    lastError = e
                    Log.w(HF_AUDIO_TAG, "Stem Fission space $baseUrl failed: ${e.localizedMessage}")
                }
            }
            Result.failure(
                IllegalStateException(
                    "Los Spaces públicos de Stem Fission están ocupados o sin GPU libre ahora mismo: ${lastError?.localizedMessage ?: "intenta en unos minutos"}"
                )
            )
        } finally {
            runCatching { tempInput.delete() }
        }
    }

    private fun copyUriToTempAudio(context: Context, uri: Uri): Result<File> {
        return try {
            val resolver = context.contentResolver
            var displayName = "audio_input.wav"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        val rawName = c.getString(nameIdx)?.trim().orEmpty()
                        if (rawName.isNotBlank()) {
                            displayName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
                        }
                    }
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                        val reportedSize = c.getLong(sizeIdx)
                        if (reportedSize > MAX_UPLOAD_BYTES) {
                            return Result.failure(IllegalArgumentException("El audio supera el límite de 20 MB para Spaces públicos."))
                        }
                    }
                }
            }
            val tmpDir = File(context.cacheDir, "hf_audio_tmp").apply { if (!exists()) mkdirs() }
            val tempFile = File(tmpDir, "${System.currentTimeMillis()}_$displayName")
            var copied = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        copied += n
                        if (copied > MAX_UPLOAD_BYTES) {
                            tempFile.delete()
                            return Result.failure(IllegalArgumentException("El audio supera el límite de 20 MB para Spaces públicos."))
                        }
                        output.write(buf, 0, n)
                    }
                }
            } ?: return Result.failure(IllegalStateException("No se pudo abrir el archivo de audio seleccionado."))
            if (copied < 256L) {
                tempFile.delete()
                return Result.failure(IllegalArgumentException("El archivo de audio parece vacío."))
            }
            Result.success(tempFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveEndpoint(
        infoJson: JSONObject?,
        preferredNames: List<String>,
        fallbackName: String,
    ): Pair<String, JSONArray?> {
        val named = infoJson?.optJSONObject("named_endpoints") ?: return fallbackName to null
        val keys = named.keys().asSequence().toList()
        val chosenKey = preferredNames.firstNotNullOfOrNull { pref ->
            keys.firstOrNull { it.removePrefix("/").equals(pref, ignoreCase = true) }
        } ?: preferredNames.firstNotNullOfOrNull { pref ->
            keys.firstOrNull { it.lowercase(Locale.ROOT).contains(pref) }
        } ?: keys.firstOrNull() ?: "/$fallbackName"
        val params = named.optJSONObject(chosenKey)?.optJSONArray("parameters")
        return chosenKey.removePrefix("/") to params
    }

    private fun buildVoxCpm2Args(
        paramsArray: JSONArray?,
        text: String,
        style: String,
    ): JSONArray {
        if (paramsArray == null || paramsArray.length() == 0) {
            return JSONArray().apply {
                put(text)
                put(style)
                put(JSONObject.NULL)
                put(false)
                put("")
                put(2.0)
                put(false)
                put(true)
                put(10)
            }
        }
        val out = JSONArray()
        for (i in 0 until paramsArray.length()) {
            val p = paramsArray.optJSONObject(i) ?: continue
            val name = (p.optString("parameter_name") + " " + p.optString("label")).lowercase(Locale.ROOT)
            val typeStr = p.optJSONObject("python_type")?.optString("type").orEmpty().lowercase(Locale.ROOT)
            val hasDefault = p.has("parameter_default") && !p.isNull("parameter_default")
            val defaultVal = if (hasDefault) p.opt("parameter_default") else null
            when {
                i == 0 || (name.contains("text") && !name.contains("prompt") && !name.contains("norm")) -> out.put(text)
                name.contains("control") || name.contains("instruct") || name.contains("style") -> out.put(style)
                typeStr.contains("filepath") || typeStr.contains("filedata") || name.contains("wav") || name.contains("audio") -> out.put(JSONObject.NULL)
                name.contains("cfg") -> out.put(2.0)
                name.contains("step") -> out.put(10)
                typeStr == "bool" || defaultVal is Boolean -> out.put(defaultVal as? Boolean ?: false)
                name.contains("prompt") -> out.put("")
                defaultVal != null -> out.put(defaultVal)
                typeStr == "str" -> out.put("")
                typeStr == "float" -> out.put(2.0)
                typeStr == "int" -> out.put(10)
                else -> out.put(JSONObject.NULL)
            }
        }
        return out
    }

    private fun buildStemFissionArgs(
        paramsArray: JSONArray?,
        remotePath: String,
        originalName: String,
        modelVariant: String,
    ): JSONArray {
        val fileObj = JSONObject().apply {
            put("path", remotePath)
            put("orig_name", originalName)
            put("meta", JSONObject().apply { put("_type", "gradio.FileData") })
        }
        if (paramsArray == null || paramsArray.length() == 0) {
            return JSONArray().apply { put(fileObj) }
        }
        val out = JSONArray()
        var placedAudio = false
        for (i in 0 until paramsArray.length()) {
            val p = paramsArray.optJSONObject(i) ?: continue
            val name = (p.optString("parameter_name") + " " + p.optString("label")).lowercase(Locale.ROOT)
            val typeStr = p.optJSONObject("python_type")?.optString("type").orEmpty().lowercase(Locale.ROOT)
            val hasDefault = p.has("parameter_default") && !p.isNull("parameter_default")
            val defaultVal = if (hasDefault) p.opt("parameter_default") else null
            when {
                !placedAudio && (typeStr.contains("file") || name.contains("audio") || name.contains("song") || name.contains("input") || i == 0) -> {
                    placedAudio = true
                    out.put(fileObj)
                }
                name.contains("model") || name.contains("variant") || name.contains("size") -> out.put(modelVariant)
                defaultVal != null -> out.put(defaultVal)
                typeStr == "bool" -> out.put(false)
                typeStr == "str" -> out.put("")
                else -> out.put(JSONObject.NULL)
            }
        }
        return out
    }

    private fun uploadFileToGradio(baseUrl: String, file: File): String {
        val boundary = "----EnocGradioBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val conn = openValidatedConnection("$baseUrl/gradio_api/upload", "POST").apply {
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            DataOutputStream(conn.outputStream).use { out ->
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"files\"; filename=\"${file.name}\"\r\n")
                out.writeBytes("Content-Type: ${mimeTypeForExt(file.extension)}\r\n\r\n")
                FileInputStream(file).use { fis ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = fis.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) {
                throw IllegalStateException("Upload HTTP $code: ${body.take(140)}")
            }
            val arr = JSONArray(body)
            return arr.optString(0).takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gradio no devolvió ruta temporal del audio.")
        } finally {
            conn.disconnect()
        }
    }

    private fun submitGradioCall(baseUrl: String, endpointName: String, data: JSONArray): String {
        val payload = JSONObject().apply { put("data", data) }.toString()
        val urls = listOf(
            "$baseUrl/gradio_api/call/$endpointName",
            "$baseUrl/gradio_api/call/v2/$endpointName",
        )
        var lastErr: Exception? = null
        for (target in urls) {
            val conn = openValidatedConnection(target, "POST").apply {
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = readBody(conn, code)
                if (code in 200..299) {
                    val eventId = JSONObject(body).optString("event_id")
                    if (eventId.isNotBlank()) return eventId
                } else {
                    lastErr = IllegalStateException("HTTP $code en $endpointName: ${body.take(140)}")
                }
            } catch (e: Exception) {
                lastErr = e
            } finally {
                conn.disconnect()
            }
        }
        throw lastErr ?: IllegalStateException("No se pudo iniciar la llamada en Gradio.")
    }

    private fun awaitGradioSseComplete(
        baseUrl: String,
        endpointName: String,
        eventId: String,
        onHeartbeat: () -> Unit,
    ): JSONArray {
        val conn = openValidatedConnection("$baseUrl/gradio_api/call/$endpointName/$eventId", "GET").apply {
            readTimeout = SSE_READ_TIMEOUT_MS
            setRequestProperty("Accept", "text/event-stream")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readBody(conn, code)
                throw IllegalStateException("Error SSE HTTP $code: ${errBody.take(160)}")
            }
            var currentEvent = ""
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("event:") -> {
                            currentEvent = line.removePrefix("event:").trim()
                            if (currentEvent == "heartbeat" || currentEvent == "generating") {
                                onHeartbeat()
                            }
                        }
                        line.startsWith("data:") -> {
                            val dataStr = line.removePrefix("data:").trim()
                            if (currentEvent == "error") {
                                throw IllegalStateException(
                                    if (dataStr.isBlank() || dataStr == "null") "Cola GPU HF saturada o error interno."
                                    else dataStr.take(180)
                                )
                            }
                            if (currentEvent == "complete" && dataStr.startsWith("[")) {
                                return JSONArray(dataStr)
                            }
                        }
                    }
                }
            }
            throw IllegalStateException("La conexión SSE se cerró antes de completar el audio.")
        } finally {
            conn.disconnect()
        }
    }

    private fun extractAudioUrls(baseUrl: String, jsonArray: JSONArray): List<String> {
        val urls = LinkedHashSet<String>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val urlField = node.optString("url")
                    val pathField = node.optString("path")
                    if (urlField.startsWith("https://")) {
                        urls.add(urlField)
                    } else if (pathField.isNotBlank() && isAudioFilename(pathField)) {
                        urls.add("$baseUrl/gradio_api/file=$pathField")
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        walk(node.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.opt(i))
                }
                is String -> {
                    if (node.startsWith("https://") && isAudioFilename(node)) {
                        urls.add(node)
                    }
                }
            }
        }
        walk(jsonArray)
        return urls.toList()
    }

    private fun downloadAllowedAudio(urlStr: String, outFile: File) {
        val conn = openValidatedConnection(urlStr, "GET").apply {
            readTimeout = 45_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("No se pudo descargar audio (HTTP $code)")
            }
            var total = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_DOWNLOAD_BYTES) {
                            throw IllegalStateException("Archivo de audio demasiado grande (límite 35 MB).")
                        }
                        output.write(buf, 0, n)
                    }
                }
            }
            if (total < 128L) {
                outFile.delete()
                throw IllegalStateException("El audio descargado está vacío.")
            }
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchJson(urlStr: String, timeoutMs: Int): JSONObject {
        val conn = openValidatedConnection(urlStr, "GET").apply { readTimeout = timeoutMs }
        return try {
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun openValidatedConnection(urlStr: String, method: String): HttpURLConnection {
        val parsed = URL(urlStr)
        if (!parsed.protocol.equals("https", ignoreCase = true)) {
            throw SecurityException("Solo se permiten conexiones HTTPS.")
        }
        val host = parsed.host.lowercase(Locale.ROOT)
        if (host !in ALLOWED_HOSTS && !host.endsWith(".hf.space")) {
            throw SecurityException("Host no permitido para Audio HF: $host")
        }
        return (parsed.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Enoc-Android/34.0")
        }
    }

    private fun readBody(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream ?: return ""
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText().take(256_000) }
    }

    private fun inferStemLabel(urlStr: String, idx: Int, defaults: List<String>): String {
        val low = urlStr.lowercase(Locale.ROOT)
        return when {
            "vocal" in low || "voice" in low -> "Voz"
            "drum" in low -> "Batería"
            "bass" in low -> "Bajo"
            "other" in low || "instr" in low || "accomp" in low -> "Otros"
            "dereverb" in low -> "Sin reverberación"
            else -> defaults.getOrElse(idx) { "Pista ${idx + 1}" }
        }
    }

    private fun isAudioFilename(raw: String): Boolean {
        val low = raw.substringBefore('?').lowercase(Locale.ROOT)
        return low.endsWith(".wav") || low.endsWith(".mp3") || low.endsWith(".flac") ||
            low.endsWith(".ogg") || low.endsWith(".m4a")
    }

    private fun guessAudioExt(urlStr: String, fallback: String): String {
        val clean = urlStr.substringBefore('?').lowercase(Locale.ROOT)
        return listOf("wav", "mp3", "flac", "ogg", "m4a").firstOrNull { clean.endsWith(".$it") } ?: fallback
    }

    private fun mimeTypeForExt(ext: String): String {
        return when (ext.lowercase(Locale.ROOT)) {
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            "m4a", "mp4" -> "audio/mp4"
            else -> "audio/wav"
        }
    }
}
