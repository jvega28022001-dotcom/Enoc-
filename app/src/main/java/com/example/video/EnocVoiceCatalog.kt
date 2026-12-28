package com.example.video

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.FileProvider
import com.example.core.NetworkMonitor
import com.example.data.MODEL_GEMINI_TTS_31
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val VOICE_TAG = "EnocVoiceCatalog"

enum class VoiceGender(val shortBadge: String, val labelEs: String) {
    MALE("M", "Masculina"),
    FEMALE("F", "Femenina"),
}

data class EnocVoiceProfile(
    val id: String,
    val displayName: String,
    val gender: VoiceGender,
    val toneLabelEs: String,
    val offlinePitch: Float,
    val offlineRate: Float,
)

/**
 * Curated 14-voice pack (7 Male + 7 Female) powered by Enoc's zero-key Firebase AI Logic
 * `gemini-3.1-flash-tts-preview` model (24 kHz PCM mono), with automatic pitch/rate-profiled
 * 100% local Android TextToSpeech fallback when offline or over quota.
 */
@OptIn(PublicPreviewAPI::class)
object EnocVoiceCatalog {

    val voices: List<EnocVoiceProfile> = listOf(
        // 7 Male voices
        EnocVoiceProfile("Charon", "Charon", VoiceGender.MALE, "Calma · Informativa", 0.90f, 0.96f),
        EnocVoiceProfile("Puck", "Puck", VoiceGender.MALE, "Alegre · Dinámica", 1.06f, 1.08f),
        EnocVoiceProfile("Fenrir", "Fenrir", VoiceGender.MALE, "Enérgica · Épica", 0.85f, 1.05f),
        EnocVoiceProfile("Orus", "Orus", VoiceGender.MALE, "Firme · Ejecutiva", 0.88f, 0.98f),
        EnocVoiceProfile("Algenib", "Algenib", VoiceGender.MALE, "Grave · Profunda", 0.78f, 0.92f),
        EnocVoiceProfile("Rasalgethi", "Rasalgethi", VoiceGender.MALE, "Documental · Clara", 0.92f, 0.95f),
        EnocVoiceProfile("Umbriel", "Umbriel", VoiceGender.MALE, "Relajada · Cercana", 0.95f, 0.93f),
        // 7 Female voices
        EnocVoiceProfile("Kore", "Kore", VoiceGender.FEMALE, "Firme · Clara", 1.12f, 1.00f),
        EnocVoiceProfile("Aoede", "Aoede", VoiceGender.FEMALE, "Natural · Fresca", 1.18f, 1.02f),
        EnocVoiceProfile("Zephyr", "Zephyr", VoiceGender.FEMALE, "Brillante · Ágil", 1.24f, 1.08f),
        EnocVoiceProfile("Leda", "Leda", VoiceGender.FEMALE, "Joven · Viva", 1.28f, 1.05f),
        EnocVoiceProfile("Despina", "Despina", VoiceGender.FEMALE, "Suave · Cálida", 1.14f, 0.95f),
        EnocVoiceProfile("Callirrhoe", "Callirrhoe", VoiceGender.FEMALE, "Amable · Fluida", 1.16f, 0.98f),
        EnocVoiceProfile("Gacrux", "Gacrux", VoiceGender.FEMALE, "Narradora · Madura", 1.02f, 0.92f),
    )

    fun findById(id: String): EnocVoiceProfile =
        voices.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: voices.first()

    private fun outputDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "enoc_artifacts")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slug(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(36)
        .ifBlank { "enoc_audio" }

    private fun createGeminiModel(voiceId: String) = Firebase.ai.generativeModel(
        modelName = MODEL_GEMINI_TTS_31,
        generationConfig = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(voiceId))
        },
    )

    /**
     * Synthesizes a chunk of text to mono 16-bit PCM resampled to [targetSampleRate].
     * Tries Gemini 3.1 Flash TTS online first; degrades gracefully to offline Android TTS.
     */
    suspend fun synthesizeSpeechPcm(
        context: Context,
        voice: EnocVoiceProfile,
        text: String,
        targetSampleRate: Int,
        allowCloud: Boolean = true,
        existingAndroidTts: TextToSpeech? = null,
    ): Pair<ShortArray, String>? = withContext(Dispatchers.IO) {
        val clean = text.replace(Regex("[*_`#]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (clean.isBlank()) return@withContext null

        val isOnline = allowCloud && NetworkMonitor.currentStatus(context).isOnline
        if (isOnline) {
            val cloudPcm = trySynthesizeGeminiPcm(voice.id, clean.take(1_100))
            if (cloudPcm != null && cloudPcm.isNotEmpty()) {
                val resampled = resampleShorts(cloudPcm, 24_000, targetSampleRate)
                return@withContext resampled to "Gemini TTS (${voice.displayName})"
            }
        }

        // Offline Android TTS fallback with voice pitch/rate profile
        val localPcm = synthesizeAndroidTtsPcm(context, voice, clean.take(700), targetSampleRate, existingAndroidTts)
        if (localPcm != null && localPcm.isNotEmpty()) {
            return@withContext localPcm to "TTS Local (${voice.displayName})"
        }
        null
    }

    private suspend fun trySynthesizeGeminiPcm(voiceId: String, script: String): ShortArray? {
        return try {
            val model = createGeminiModel(voiceId)
            val audioPart = withTimeout(22_000L) {
                val resp = model.generateContent(script)
                resp.candidates.firstOrNull()?.content?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull { it.mimeType.startsWith("audio/") }
            }
            val rawBytes = audioPart?.inlineData ?: return null
            if (rawBytes.size < 100) return null
            val pcmBytes = if (rawBytes.size > 44 &&
                rawBytes[0] == 'R'.code.toByte() &&
                rawBytes[1] == 'I'.code.toByte() &&
                rawBytes[2] == 'F'.code.toByte() &&
                rawBytes[3] == 'F'.code.toByte()
            ) {
                rawBytes.copyOfRange(44, rawBytes.size)
            } else {
                rawBytes
            }
            val count = pcmBytes.size / 2
            val shorts = ShortArray(count)
            ByteBuffer.wrap(pcmBytes, 0, count * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
            shorts
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "Gemini TTS ($voiceId) unavailable: ${e.localizedMessage}")
            null
        }
    }

    suspend fun initAndroidTts(context: Context): TextToSpeech? = withTimeoutOrNull(4_500L) {
        suspendCancellableCoroutine { cont ->
            var instance: TextToSpeech? = null
            instance = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    instance?.language = Locale("es", "ES")
                    if (cont.isActive) cont.resume(instance)
                } else {
                    if (cont.isActive) cont.resume(null)
                }
            }
            cont.invokeOnCancellation { runCatching { instance?.shutdown() } }
        }
    }

    private suspend fun synthesizeAndroidTtsPcm(
        context: Context,
        voice: EnocVoiceProfile,
        text: String,
        targetSampleRate: Int,
        existingTts: TextToSpeech?,
    ): ShortArray? {
        val ownsTts = existingTts == null
        val tts = existingTts ?: initAndroidTts(context) ?: return null
        val wavFile = File(context.cacheDir, "enoc_vcat_${UUID.randomUUID()}.wav")
        return try {
            tts.setPitch(voice.offlinePitch)
            tts.setSpeechRate(voice.offlineRate)
            val ok = synthesizeTtsToFile(tts, text, wavFile)
            if (!ok || !wavFile.exists() || wavFile.length() <= 44L) return null
            readWavAsMonoShorts(wavFile, targetSampleRate)
        } finally {
            runCatching { wavFile.delete() }
            if (ownsTts) {
                runCatching { tts.stop() }
                runCatching { tts.shutdown() }
            }
        }
    }

    private suspend fun synthesizeTtsToFile(tts: TextToSpeech, text: String, outFile: File): Boolean {
        val uttId = "enoc_v_${UUID.randomUUID()}"
        return withTimeoutOrNull(14_000L) {
            suspendCancellableCoroutine { cont ->
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(true)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(false)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(false)
                    }
                })
                val res = tts.synthesizeToFile(text, null, outFile, uttId)
                if (res != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }

    /**
     * Quick 1-tap voice audition playback directly on AudioTrack.
     */
    suspend fun previewVoice(
        context: Context,
        voice: EnocVoiceProfile,
    ): Result<String> = withContext(Dispatchers.IO) {
        val sampleText = "Hola, soy ${voice.displayName}. Esta es mi voz para narrar tus proyectos en Enoc."
        val synth = synthesizeSpeechPcm(context, voice, sampleText, 24_000, allowCloud = true)
            ?: return@withContext Result.failure(IllegalStateException("Motor de voz no disponible en este dispositivo."))
        val (pcm, engineLabel) = synth
        val rawBytes = ByteArray(pcm.size * 2)
        ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)

        val minBuf = AudioTrack.getMinBufferSize(
            24_000,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf.coerceAtLeast(minOf(rawBytes.size, 65_536)))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        try {
            track.play()
            var offset = 0
            while (offset < rawBytes.size) {
                val len = minOf(8192, rawBytes.size - offset)
                val written = track.write(rawBytes, offset, len)
                if (written <= 0) break
                offset += written
            }
            track.stop()
            Result.success(engineLabel)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { track.release() }
        }
    }

    /**
     * Generates a standalone `.m4a` voice narration recording up to [maxDurationSec] (max 420 s / 7 min).
     * Splits long scripts cleanly into chunks so Gemini TTS and offline TTS stay reliable and fast.
     */
    suspend fun exportStandaloneVoiceM4a(
        context: Context,
        title: String,
        script: String,
        voice: EnocVoiceProfile,
        maxDurationSec: Int,
        onProgress: (Float, String) -> Unit,
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        val sampleRate = if (maxDurationSec > 120) 16_000 else 22_050
        val chunks = splitTextIntoChunks(script, maxChunkChars = 480)
        if (chunks.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Escribe un texto para grabar."))
        }

        val maxSamples = maxDurationSec.coerceIn(10, 420) * sampleRate
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(outputDir(context), "${slug(title)}_voz_${voice.displayName.lowercase(Locale.ROOT)}_$stamp.m4a")
        val pauseSamples = ShortArray((sampleRate * 0.28f).toInt())

        val encoder = StreamingAacEncoder(outFile, sampleRate, bitrate = 64_000)
        var engineUsed = ""
        var writtenSamples = 0
        val localTtsFallback = initAndroidTts(context)

        try {
            encoder.start()
            chunks.forEachIndexed { idx, chunk ->
                if (writtenSamples >= maxSamples) return@forEachIndexed
                onProgress(
                    0.08f + (idx.toFloat() / chunks.size.coerceAtLeast(1)) * 0.84f,
                    "Sintetizando bloque ${idx + 1}/${chunks.size} (${voice.displayName})…",
                )
                val synth = synthesizeSpeechPcm(
                    context = context,
                    voice = voice,
                    text = chunk,
                    targetSampleRate = sampleRate,
                    allowCloud = true,
                    existingAndroidTts = localTtsFallback,
                )
                if (synth != null) {
                    val (pcm, label) = synth
                    if (engineUsed.isBlank()) engineUsed = label
                    val remain = maxSamples - writtenSamples
                    val sliceLen = minOf(pcm.size, remain)
                    encoder.writePcm(pcm, 0, sliceLen)
                    writtenSamples += sliceLen
                    if (idx < chunks.lastIndex && writtenSamples + pauseSamples.size <= maxSamples) {
                        encoder.writePcm(pauseSamples, 0, pauseSamples.size)
                        writtenSamples += pauseSamples.size
                    }
                }
            }
            if (writtenSamples == 0) {
                runCatching { outFile.delete() }
                return@withContext Result.failure(IllegalStateException("No se pudo sintetizar audio. Verifica tu red o el motor TTS del teléfono."))
            }
            onProgress(0.96f, "Finalizando archivo .m4a…")
            encoder.finish()
            onProgress(1f, "Grabación lista")
            Result.success(outFile to engineUsed.ifBlank { voice.displayName })
        } catch (e: CancellationException) {
            runCatching { outFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            Result.failure(e)
        } finally {
            encoder.releaseSafe()
            runCatching { localTtsFallback?.stop() }
            runCatching { localTtsFallback?.shutdown() }
        }
    }

    private fun splitTextIntoChunks(text: String, maxChunkChars: Int): List<String> {
        val cleaned = text.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()
        val sentences = cleaned.split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        val buf = StringBuilder()
        for (s in sentences) {
            if (s.length > maxChunkChars) {
                if (buf.isNotEmpty()) {
                    result.add(buf.toString().trim())
                    buf.clear()
                }
                var idx = 0
                while (idx < s.length) {
                    val end = (idx + maxChunkChars).coerceAtMost(s.length)
                    result.add(s.substring(idx, end).trim())
                    idx = end
                }
            } else if (buf.length + s.length + 1 > maxChunkChars && buf.isNotEmpty()) {
                result.add(buf.toString().trim())
                buf.clear()
                buf.append(s)
            } else {
                if (buf.isNotEmpty()) buf.append(' ')
                buf.append(s)
            }
        }
        if (buf.isNotEmpty()) result.add(buf.toString().trim())
        return result
    }

    fun readWavAsMonoShorts(wavFile: File, targetRate: Int): ShortArray {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return ShortArray(0)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = bb.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = bb.getInt(24).coerceAtLeast(8000)
        var dataOffset = 12
        var dataSize = 0
        while (dataOffset + 8 <= bytes.size) {
            val id = String(bytes, dataOffset, 4, StandardCharsets.US_ASCII)
            val chunkSize = bb.getInt(dataOffset + 4).coerceAtLeast(0)
            if (id == "data") {
                dataOffset += 8
                dataSize = chunkSize.coerceAtMost(bytes.size - dataOffset)
                break
            }
            dataOffset += 8 + chunkSize
        }
        if (dataSize <= 0) return ShortArray(0)
        val totalFrames = dataSize / (2 * channels)
        if (totalFrames <= 0) return ShortArray(0)
        val mono = ShortArray(totalFrames)
        var pos = dataOffset
        for (f in 0 until totalFrames) {
            var sum = 0
            for (c in 0 until channels) {
                if (pos + 2 <= bytes.size) sum += bb.getShort(pos).toInt()
                pos += 2
            }
            mono[f] = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return resampleShorts(mono, sampleRate, targetRate)
    }

    fun resampleShorts(src: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (src.isEmpty() || srcRate == dstRate) return src
        val outLen = ((src.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = (i.toDouble() * srcRate) / dstRate
            val i0 = srcPos.toInt().coerceIn(0, src.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, src.lastIndex)
            val frac = (srcPos - i0).toFloat()
            val v = src[i0] * (1f - frac) + src[i1] * frac
            v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    /**
     * Saves an `.m4a` audio file straight into `Music/Enoc` on Android 10+ with ZERO runtime permissions!
     */
    suspend fun saveAudioToGallery(context: Context, audioFile: File, displayTitle: String): Result<String?> =
        withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    return@withContext Result.success(null)
                }
                val resolver = context.contentResolver
                val cleanName = "${slug(displayTitle)}_${System.currentTimeMillis() / 1000}.m4a"
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, cleanName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Enoc")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("No se pudo crear entrada en Música/Enoc.")
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(audioFile).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("No se pudo guardar el audio en Música.")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Result.success(itemUri.toString())
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun shareAudio(context: Context, file: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir audio de Enoc"))
            true
        }.getOrDefault(false)
    }
}

/**
 * Low-memory streaming AAC `.m4a` encoder shared by Voice Studio and Music Studio.
 * Feeds small PCM chunks directly into MediaCodec so even 7-minute (420 s) tracks stay light on RAM.
 */
class StreamingAacEncoder(
    private val outFile: File,
    private val sampleRate: Int,
    private val bitrate: Int = 64_000,
) {
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private val bufferInfo = MediaCodec.BufferInfo()
    private var samplesSent: Long = 0L

    fun start() {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        codec = MediaCodec.createEncoderByType(mime).also {
            it.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            it.start()
        }
        muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    fun writePcm(pcm: ShortArray, offsetSamples: Int = 0, lengthSamples: Int = pcm.size - offsetSamples) {
        val enc = codec ?: return
        val bytes = ByteArray(lengthSamples * 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, offsetSamples, lengthSamples)
        var offset = 0
        while (offset < bytes.size) {
            val inIdx = enc.dequeueInputBuffer(10_000L)
            if (inIdx >= 0) {
                val inBuf = enc.getInputBuffer(inIdx) ?: break
                inBuf.clear()
                val toCopy = minOf(bytes.size - offset, inBuf.capacity())
                inBuf.put(bytes, offset, toCopy)
                val ptsUs = (samplesSent * 1_000_000L) / sampleRate
                enc.queueInputBuffer(inIdx, 0, toCopy, ptsUs, 0)
                offset += toCopy
                samplesSent += (toCopy / 2)
            }
            drain(endOfStream = false)
        }
    }

    fun finish() {
        val enc = codec ?: return
        var queuedEos = false
        while (!queuedEos) {
            val inIdx = enc.dequeueInputBuffer(10_000L)
            if (inIdx >= 0) {
                val ptsUs = (samplesSent * 1_000_000L) / sampleRate
                enc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                queuedEos = true
            } else {
                drain(endOfStream = false)
            }
        }
        drain(endOfStream = true)
    }

    private fun drain(endOfStream: Boolean) {
        val enc = codec ?: return
        val mx = muxer ?: return
        var tries = 0
        while (true) {
            val outIdx = enc.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    if (++tries > 40) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = mx.addTrack(enc.outputFormat)
                        mx.start()
                        muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    val outBuf = enc.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted
                    ) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        mx.writeSampleData(trackIndex, outBuf, bufferInfo)
                    }
                    enc.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    fun releaseSafe() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        if (muxerStarted) runCatching { muxer?.stop() }
        runCatching { muxer?.release() }
        codec = null
        muxer = null
        muxerStarted = false
    }
}
