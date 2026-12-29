package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * On-demand Open Weights Catalog & Storage Manager for `LiteRT-LM` (Gemma / Qwen3)
 * and `sherpa-onnx` (Whisper / Piper ES) — keeps the APK tiny while giving Enoc
 * real local device RAM/storage readiness checks and safe download/delete management.
 *
 * Weights are stored under `filesDir/enoc_open_models/` (outside the APK bundle)
 * and verified with HTTPS-only streaming downloads.
 */
enum class OfflineModelKind(val labelEs: String) {
    LLM_LITERT("LLM Offline · LiteRT-LM"),
    STT_ONNX("Voz→Texto · sherpa-onnx"),
    TTS_ONNX("Texto→Voz · sherpa-onnx"),
}

data class OfflineModelSpec(
    val id: String,
    val name: String,
    val kind: OfflineModelKind,
    val license: String,
    val approxSizeMb: Int,
    val minRamGb: Int,
    val fileName: String,
    val downloadUrl: String,
    val summaryEs: String,
)

data class OfflineModelHubState(
    val deviceRamGb: Float = 0f,
    val freeStorageGb: Float = 0f,
    val downloadedIds: Set<String> = emptySet(),
    val downloadingId: String? = null,
    val downloadProgress: Float = 0f,
    val statusMessage: String? = null,
)

class OfflineModelManager(private val context: Context) {

    private val modelsDir: File
        get() = File(context.applicationContext.filesDir, "enoc_open_models").apply {
            if (!exists()) mkdirs()
        }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val catalog: List<OfflineModelSpec> = listOf(
        OfflineModelSpec(
            id = "qwen3_06b_litert",
            name = "Qwen3 0.6B (INT4)",
            kind = OfflineModelKind.LLM_LITERT,
            license = "Apache-2.0",
            approxSizeMb = 420,
            minRamGb = 4,
            fileName = "qwen3_06b_int4.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_multi-prefill-seq_q8_ekv1280.task",
            summaryEs = "Ultra ligero para chat básico y razonamiento corto sin conexión (teléfonos modestos).",
        ),
        OfflineModelSpec(
            id = "gemma_e2b_litert",
            name = "Gemma 3n E2B (LiteRT)",
            kind = OfflineModelKind.LLM_LITERT,
            license = "Gemma Terms",
            approxSizeMb = 2580,
            minRamGb = 8,
            fileName = "gemma_e2b.litertlm",
            downloadUrl = "https://huggingface.co/google/gemma-3n-E2B-it-litert-preview",
            summaryEs = "Modelo multimodal de bolsillo (texto + imagen + audio); requiere cuenta HF/aceptar términos.",
        ),
        OfflineModelSpec(
            id = "whisper_tiny_onnx",
            name = "Whisper Tiny Multilingüe",
            kind = OfflineModelKind.STT_ONNX,
            license = "MIT",
            approxSizeMb = 75,
            minRamGb = 2,
            fileName = "whisper_tiny_onnx.tar.bz2",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2",
            summaryEs = "Transcripción local en español e inglés sin nube (modelo sherpa-onnx / Whisper).",
        ),
        OfflineModelSpec(
            id = "kokoro_multi_onnx",
            name = "Kokoro-82M Multilingüe / ES",
            kind = OfflineModelKind.TTS_ONNX,
            license = "Apache-2.0",
            approxSizeMb = 128,
            minRamGb = 3,
            fileName = "kokoro_multi_lang_v1_0.tar.bz2",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-multi-lang-v1_0.tar.bz2",
            summaryEs = "Voz neuronal natural de referencia offline en español e inglés vía sherpa-onnx.",
        ),
        OfflineModelSpec(
            id = "piper_es_mx_onnx",
            name = "Piper Voz Español MX (ONNX)",
            kind = OfflineModelKind.TTS_ONNX,
            license = "MIT",
            approxSizeMb = 63,
            minRamGb = 2,
            fileName = "vits_piper_es_mx_ald.tar.bz2",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-es_MX-ald-medium.tar.bz2",
            summaryEs = "Voz rápida latinoamericana (es_MX) servida desde releases activos de k2-fsa/sherpa-onnx.",
        ),
        OfflineModelSpec(
            id = "piper_es_onnx",
            name = "Piper Voz Español ES (ONNX)",
            kind = OfflineModelKind.TTS_ONNX,
            license = "MIT",
            approxSizeMb = 63,
            minRamGb = 2,
            fileName = "vits_piper_es_sharvard.tar.bz2",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-es_ES-sharvard-medium.tar.bz2",
            summaryEs = "Voz ultraligera castellana (es_ES) vía k2-fsa/sherpa-onnx (repo original rhasspy/piper archivado).",
        ),
    )

    private val _state = MutableStateFlow(buildSnapshot())
    val state: StateFlow<OfflineModelHubState> = _state.asStateFlow()

    fun refreshSnapshot() {
        _state.value = buildSnapshot(
            downloadingId = _state.value.downloadingId,
            progress = _state.value.downloadProgress,
            message = _state.value.statusMessage,
        )
    }

    private fun buildSnapshot(
        downloadingId: String? = null,
        progress: Float = 0f,
        message: String? = null,
    ): OfflineModelHubState {
        val ramGb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            (info.totalMem / (1024.0 * 1024.0 * 1024.0)).toFloat()
        }.getOrDefault(0f)

        val freeGb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            (stat.availableBytes / (1024.0 * 1024.0 * 1024.0)).toFloat()
        }.getOrDefault(0f)

        val present = catalog.filter { File(modelsDir, it.fileName).let { f -> f.exists() && f.length() > 1024L } }
            .map { it.id }
            .toSet()

        return OfflineModelHubState(
            deviceRamGb = ramGb,
            freeStorageGb = freeGb,
            downloadedIds = present,
            downloadingId = downloadingId,
            downloadProgress = progress,
            statusMessage = message,
        )
    }

    suspend fun downloadModel(spec: OfflineModelSpec): Result<File> = withContext(Dispatchers.IO) {
        if (!spec.downloadUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Solo se permiten descargas HTTPS seguras."))
        }
        val neededGb = (spec.approxSizeMb / 1024f) + 0.5f
        val curFree = _state.value.freeStorageGb
        if (curFree > 0f && curFree < neededGb) {
            return@withContext Result.failure(IllegalStateException("Espacio insuficiente: necesitas al menos ${"%.1f".format(neededGb)} GB libres."))
        }
        if (spec.id == "gemma_e2b_litert") {
            val msg = "Gemma requiere aceptar licencia en Hugging Face y cargar el archivo manualmente."
            _state.value = _state.value.copy(statusMessage = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        _state.value = buildSnapshot(downloadingId = spec.id, progress = 0.02f, message = "Descargando ${spec.name}…")
        val target = File(modelsDir, spec.fileName)
        val tmp = File(modelsDir, "${spec.fileName}.part")
        try {
            val req = Request.Builder().url(spec.downloadUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} al descargar ${spec.name}")
                }
                val body = resp.body ?: throw IllegalStateException("Respuesta vacía")
                val total = body.contentLength()
                var readTotal = 0L
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            output.write(buf, 0, r)
                            readTotal += r
                            if (total > 0L) {
                                _state.value = _state.value.copy(
                                    downloadProgress = (readTotal.toFloat() / total).coerceIn(0f, 1f)
                                )
                            }
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            tmp.renameTo(target)
            _state.value = buildSnapshot(message = "${spec.name} guardado en almacenamiento local.")
            Result.success(target)
        } catch (e: Exception) {
            tmp.delete()
            val msg = e.localizedMessage ?: "Error descargando modelo"
            _state.value = buildSnapshot(message = msg)
            Result.failure(e)
        }
    }

    fun deleteModel(spec: OfflineModelSpec) {
        runCatching { File(modelsDir, spec.fileName).delete() }
        _state.value = buildSnapshot(message = "${spec.name} eliminado para liberar espacio.")
    }
}
