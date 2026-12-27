package com.example.video

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.sin

private const val TAG = "StickmanVideoExporter"
private const val VIDEO_FPS = 24
private const val AUDIO_SAMPLE_RATE = 22050
private const val AUDIO_BITRATE = 64_000

/**
 * Pure-Android H.264 MP4 exporter (MediaCodec + MediaMuxer + Canvas InputSurface).
 * Zero FFmpeg, zero external libraries, zero storage permissions on Android 10+.
 */
object StickmanVideoExporter {

    private fun outputDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "enoc_artifacts")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slug(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(36)
        .ifBlank { "enoc_video" }

    /**
     * Renders either the 20-second preview clip or the full approved Stickman project into a real `.mp4`.
     */
    suspend fun exportToMp4(
        context: Context,
        project: StickmanProject,
        previewOnly20s: Boolean,
        onProgress: (Float, String) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val tempVideo = File(context.cacheDir, "enoc_vid_tmp_${UUID.randomUUID()}.mp4")
        val tempAudio = File(context.cacheDir, "enoc_aud_tmp_${UUID.randomUUID()}.m4a")
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val suffix = if (previewOnly20s) "preview20s" else project.style.code.lowercase(Locale.ROOT)
            val fileName = "${slug(project.title)}_${suffix}_$stamp.mp4"
            val finalFile = File(outputDir(context), fileName)

            val maxDurationSec = if (previewOnly20s) 20f else project.totalDurationSec
            val scenesToRender = clipScenesToDuration(project.scenes, maxDurationSec)
            val totalDuration = scenesToRender.sumOf { it.durationSec.toDouble() }.toFloat().coerceAtLeast(1f)

            // 1. Optional native audio synthesis (TTS voiceover + procedural SFX cues)
            val pcmMono: ShortArray? = if (project.includeVoiceover || project.includeSfx) {
                onProgress(0.05f, if (project.includeVoiceover) "Preparando voz TTS y SFX…" else "Generando SFX…")
                buildAudioTrackPcm(context, scenesToRender, totalDuration, project.includeVoiceover, project.includeSfx)
            } else {
                null
            }

            // 2. Encode video frames via MediaCodec + InputSurface
            val width = project.aspectRatio.widthPx
            val height = project.aspectRatio.heightPx
            onProgress(0.16f, "Codificando video H.264 (${width}×${height})…")
            encodeVideoTrack(
                outputFile = tempVideo,
                width = width,
                height = height,
                style = project.style,
                scenes = scenesToRender,
                totalDurationSec = totalDuration,
                onFrameProgress = { frac ->
                    val scaled = 0.16f + frac * 0.68f
                    onProgress(scaled, "Renderizando fotogramas (${(frac * 100).toInt()}%)…")
                },
            )

            // 3. Encode AAC audio & remux with zero deadlock risk
            val hasAudio = pcmMono != null && pcmMono.isNotEmpty()
            if (hasAudio) {
                onProgress(0.88f, "Mezclando audio AAC y subtítulos…")
                val audioOk = runCatching {
                    encodeAacTrack(tempAudio, pcmMono!!, AUDIO_SAMPLE_RATE)
                    true
                }.getOrElse {
                    Log.w(TAG, "Audio encoding skipped: ${it.localizedMessage}")
                    false
                }
                if (audioOk && tempAudio.exists() && tempAudio.length() > 200L) {
                    remuxVideoAndAudio(tempVideo, tempAudio, finalFile)
                } else {
                    tempVideo.copyTo(finalFile, overwrite = true)
                }
            } else {
                tempVideo.copyTo(finalFile, overwrite = true)
            }

            onProgress(1f, "Video MP4 listo")
            Result.success(finalFile)
        } catch (e: Exception) {
            Log.e(TAG, "MP4 export failed", e)
            Result.failure(IllegalStateException("No se pudo exportar el MP4: ${e.localizedMessage ?: "error de códec"}"))
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
        }
    }

    private fun clipScenesToDuration(scenes: List<StickmanScene>, maxSec: Float): List<StickmanScene> {
        val out = mutableListOf<StickmanScene>()
        var acc = 0f
        for (scene in scenes) {
            if (acc >= maxSec) break
            val remaining = (maxSec - acc).coerceAtLeast(1.5f)
            val dur = scene.durationSec.coerceAtMost(remaining)
            out += scene.copy(index = out.size, durationSec = dur)
            acc += dur
        }
        return if (out.isNotEmpty()) out else scenes.take(1)
    }

    private fun encodeVideoTrack(
        outputFile: File,
        width: Int,
        height: Int,
        style: StickmanStyle,
        scenes: List<StickmanScene>,
        totalDurationSec: Float,
        onFrameProgress: (Float) -> Unit,
    ) {
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (width * height * 2.2f).toInt().coerceIn(900_000, 3_600_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val codec = MediaCodec.createEncoderByType(mime)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val totalFrames = (totalDurationSec * VIDEO_FPS).toInt().coerceAtLeast(24)

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) codec.signalEndOfInputStream()
            var tries = 0
            while (true) {
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        if (++tries > 40) break
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!muxerStarted) { "Formato de video duplicado" }
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val encoded = codec.getOutputBuffer(outIdx)
                        if (encoded != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (muxerStarted) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        try {
            var frameCursor = 0
            var elapsedSec = 0f
            for (scene in scenes) {
                val sceneFrames = (scene.durationSec * VIDEO_FPS).toInt().coerceAtLeast(12)
                for (f in 0 until sceneFrames) {
                    val localProgress = f.toFloat() / (sceneFrames - 1).coerceAtLeast(1).toFloat()
                    val globalTime = elapsedSec + (f.toFloat() / VIDEO_FPS)

                    val canvas: Canvas = inputSurface.lockCanvas(null)
                    try {
                        StickmanRenderer.renderFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            style = style,
                            scene = scene,
                            localProgress = localProgress,
                            globalTimeSec = globalTime,
                            sceneCount = scenes.size,
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    drainEncoder(endOfStream = false)
                    frameCursor++
                    if (frameCursor % 4 == 0 || frameCursor == totalFrames) {
                        onFrameProgress((frameCursor.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f))
                    }
                }
                elapsedSec += scene.durationSec
            }
            drainEncoder(endOfStream = true)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { inputSurface.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    /**
     * Builds a mono PCM track combining offline Android TextToSpeech per scene + subtle procedural SFX.
     * Gracefully degrades to SFX-only if TTS engine is unavailable.
     */
    private suspend fun buildAudioTrackPcm(
        context: Context,
        scenes: List<StickmanScene>,
        totalDurationSec: Float,
        includeVoice: Boolean,
        includeSfx: Boolean,
    ): ShortArray? {
        val totalSamples = (totalDurationSec * AUDIO_SAMPLE_RATE).toInt().coerceAtLeast(AUDIO_SAMPLE_RATE)
        val mix = FloatArray(totalSamples)
        var anySignal = false

        var tts: TextToSpeech? = null
        val ttsReady = if (includeVoice) {
            withTimeoutOrNull(4_500L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    var instance: TextToSpeech? = null
                    instance = TextToSpeech(context.applicationContext) { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            instance?.language = Locale("es", "ES")
                            tts = instance
                            if (cont.isActive) cont.resume(true)
                        } else {
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                    cont.invokeOnCancellation { runCatching { instance?.shutdown() } }
                }
            } ?: false
        } else {
            false
        }

        try {
            var cursorSec = 0f
            for (scene in scenes) {
                val startIdx = (cursorSec * AUDIO_SAMPLE_RATE).toInt().coerceIn(0, totalSamples - 1)

                // Procedural SFX cue at scene start
                if (includeSfx && scene.sfxCue != "none") {
                    mixSfx(mix, startIdx, scene.sfxCue)
                    anySignal = true
                }

                // Offline TTS speech per scene
                if (ttsReady && tts != null && scene.narration.isNotBlank()) {
                    val wavFile = File(context.cacheDir, "enoc_tts_${UUID.randomUUID()}.wav")
                    val synthOk = synthesizeTtsToFile(tts!!, scene.narration.take(360), wavFile)
                    if (synthOk && wavFile.exists() && wavFile.length() > 100L) {
                        val decoded = readWavAsMonoFloats(wavFile, AUDIO_SAMPLE_RATE)
                        val maxLen = (scene.durationSec * AUDIO_SAMPLE_RATE).toInt()
                        val copyLen = minOf(decoded.size, maxLen, totalSamples - startIdx)
                        for (i in 0 until copyLen) {
                            mix[startIdx + i] += decoded[i] * 0.92f
                        }
                        if (copyLen > 0) anySignal = true
                    }
                    runCatching { wavFile.delete() }
                }
                cursorSec += scene.durationSec
            }
        } finally {
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
        }

        if (!anySignal) return null
        return ShortArray(mix.size) { i ->
            (mix[i].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private suspend fun synthesizeTtsToFile(tts: TextToSpeech, text: String, outFile: File): Boolean {
        val uttId = "enoc_${UUID.randomUUID()}"
        return withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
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

    private fun mixSfx(buffer: FloatArray, startIdx: Int, cue: String) {
        val len = when (cue) {
            "whoosh" -> (0.28f * AUDIO_SAMPLE_RATE).toInt()
            "ding" -> (0.35f * AUDIO_SAMPLE_RATE).toInt()
            else -> (0.14f * AUDIO_SAMPLE_RATE).toInt()
        }
        for (i in 0 until len) {
            val idx = startIdx + i
            if (idx >= buffer.size) break
            val t = i.toFloat() / AUDIO_SAMPLE_RATE
            val env = (1f - i.toFloat() / len.toFloat()).let { it * it }
            val sample = when (cue) {
                "ding" -> sin(2.0 * PI * 880.0 * t).toFloat() * 0.22f * env
                "whoosh" -> sin(2.0 * PI * (180.0 + 480.0 * (i.toFloat() / len)) * t).toFloat() * 0.14f * env
                else -> sin(2.0 * PI * (520.0 - 240.0 * (i.toFloat() / len)) * t).toFloat() * 0.20f * env
            }
            buffer[idx] += sample
        }
    }

    private fun readWavAsMonoFloats(wavFile: File, targetRate: Int): FloatArray {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return FloatArray(0)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = bb.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = bb.getInt(24).coerceAtLeast(8000)
        // Scan for "data" chunk safely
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
        if (dataSize <= 0) return FloatArray(0)
        val totalFrames = dataSize / (2 * channels)
        if (totalFrames <= 0) return FloatArray(0)

        val mono = FloatArray(totalFrames)
        var pos = dataOffset
        for (f in 0 until totalFrames) {
            var sum = 0f
            for (c in 0 until channels) {
                if (pos + 2 <= bytes.size) {
                    sum += bb.getShort(pos) / 32768f
                }
                pos += 2
            }
            mono[f] = sum / channels
        }
        if (sampleRate == targetRate) return mono
        // Simple linear resampling
        val outLen = ((mono.size.toLong() * targetRate) / sampleRate).toInt().coerceAtLeast(1)
        return FloatArray(outLen) { i ->
            val srcPos = (i.toDouble() * sampleRate) / targetRate
            val i0 = srcPos.toInt().coerceIn(0, mono.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, mono.lastIndex)
            val frac = (srcPos - i0).toFloat()
            mono[i0] * (1f - frac) + mono[i1] * frac
        }
    }

    private fun encodeAacTrack(outFile: File, pcmMono: ShortArray, sampleRate: Int) {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val codec = MediaCodec.createEncoderByType(mime)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val info = MediaCodec.BufferInfo()

        val rawBytes = ByteArray(pcmMono.size * 2)
        ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcmMono)

        var offset = 0
        var inputDone = false
        var outputDone = false
        var samplesSent = 0L

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = rawBytes.size - offset
                        if (remaining <= 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, (samplesSent * 1_000_000L) / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val toCopy = minOf(remaining, inBuf.capacity())
                            inBuf.put(rawBytes, offset, toCopy)
                            val ptsUs = (samplesSent * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(inIdx, 0, toCopy, ptsUs, 0)
                            offset += toCopy
                            samplesSent += (toCopy / 2)
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun remuxVideoAndAudio(videoFile: File, audioFile: File, outputFile: File) {
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val vExt = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
        val aExt = MediaExtractor().apply { setDataSource(audioFile.absolutePath) }
        try {
            val vTrackSrc = (0 until vExt.trackCount).firstOrNull {
                vExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: throw IllegalStateException("Pista de video ausente")
            val aTrackSrc = (0 until aExt.trackCount).firstOrNull {
                aExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }

            vExt.selectTrack(vTrackSrc)
            val vTrackDst = muxer.addTrack(vExt.getTrackFormat(vTrackSrc))
            val aTrackDst = if (aTrackSrc != null) {
                aExt.selectTrack(aTrackSrc)
                muxer.addTrack(aExt.getTrackFormat(aTrackSrc))
            } else -1

            muxer.start()
            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val size = vExt.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = vExt.sampleTime
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(vTrackDst, buf, info)
                vExt.advance()
            }

            if (aTrackDst >= 0) {
                while (true) {
                    val size = aExt.readSampleData(buf, 0)
                    if (size < 0) break
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = aExt.sampleTime
                    info.flags = 0
                    muxer.writeSampleData(aTrackDst, buf, info)
                    aExt.advance()
                }
            }
            muxer.stop()
        } finally {
            runCatching { vExt.release() }
            runCatching { aExt.release() }
            runCatching { muxer.release() }
        }
    }

    /**
     * Saves the rendered `.mp4` straight into the phone Gallery (`Movies/Enoc`)
     * on Android 10+ with ZERO runtime permissions!
     * Returns the saved `content://` URI string, or null on Android 7–9 (caller uses SAF CreateDocument).
     */
    suspend fun saveVideoToGallery(context: Context, mp4File: File, displayTitle: String): Result<String?> =
        withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    return@withContext Result.success(null)
                }
                val resolver = context.contentResolver
                val cleanName = "${slug(displayTitle)}_${System.currentTimeMillis() / 1000}.mp4"
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, cleanName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Enoc")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("No se pudo crear entrada en Galería (Movies/Enoc).")
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(mp4File).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("No se pudo escribir el video en Galería.")

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Result.success(itemUri.toString())
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Fallback copy helper for SAF `CreateDocument("video/mp4")` on Android 7–9 or custom folder choice.
     */
    suspend fun copyFileToUri(context: Context, source: File, destination: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(destination)?.use { out ->
                    FileInputStream(source).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("No se pudo abrir el destino seleccionado.")
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Builds a Hybrid Production Bundle `.zip` containing:
     *  - storyboard.json (compatible with Flow B cloud/FFmpeg rendering)
     *  - guion.txt
     *  - subtitulos.srt (real timed subtitles)
     *  - prompts_flujo_a.md (scene-by-scene prompts for external AI video generators)
     *  - README_PRODUCCION.md
     */
    suspend fun exportHybridBundleZip(context: Context, project: StickmanProject): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val zipFile = File(outputDir(context), "${slug(project.title)}_hibrido_$stamp.zip")
                val json = JSONObject().apply {
                    put("title", project.title)
                    put("styleCode", project.style.code)
                    put("styleName", project.style.labelEs)
                    put("aspectRatio", project.aspectRatio.labelEs)
                    put("width", project.aspectRatio.widthPx)
                    put("height", project.aspectRatio.heightPx)
                    put("totalDurationSec", project.totalDurationSec.toDouble())
                    put("scenes", JSONArray().apply {
                        project.scenes.forEach { s ->
                            put(JSONObject().apply {
                                put("index", s.index)
                                put("durationSec", s.durationSec.toDouble())
                                put("headline", s.headline)
                                put("narration", s.narration)
                                put("caption", s.caption)
                                put("pose", s.pose.name)
                                put("prop", s.prop.name)
                                put("cameraMove", s.cameraMove.name)
                                put("sfxCue", s.sfxCue)
                                put("externalPrompt", s.externalPrompt)
                            })
                        }
                    })
                }

                val srt = buildSrtSubtitles(project.scenes)
                val fullScript = project.scenes.joinToString("\n\n") {
                    "[Escena ${it.index + 1} · ${it.durationSec}s · ${it.headline}]\n${it.narration}"
                }
                val promptsMd = buildString {
                    appendLine("# Prompts Flujo A — ${project.title}")
                    appendLine("Relación: ${project.aspectRatio.labelEs} · Estilo base: ${project.style.code} ${project.style.labelEs}")
                    appendLine()
                    project.scenes.forEach { s ->
                        appendLine("## Escena ${s.index + 1} (${s.durationSec}s) — ${s.headline}")
                        appendLine("- **Prompt visual:** ${s.externalPrompt.ifBlank { "Minimalist animated stickman figure (${s.pose.labelEs}) beside a ${s.prop.labelEs} icon, style ${project.style.labelEs}, clean composition, smooth camera ${s.cameraMove.labelEs}" }}")
                        appendLine("- **Voz en off:** ${s.narration}")
                        appendLine("- **SFX:** ${s.sfxCue}")
                        appendLine()
                    }
                }
                val readme = buildString {
                    appendLine("# Paquete Híbrido — Enoc Stickman Video Director")
                    appendLine("- **Título:** ${project.title}")
                    appendLine("- **Estilo:** ${project.style.code} · ${project.style.labelEs}")
                    appendLine("- **Formato:** ${project.aspectRatio.labelEs} (${project.aspectRatio.widthPx}×${project.aspectRatio.heightPx})")
                    appendLine("- **Duración total:** ${"%.1f".format(Locale.US, project.totalDurationSec)} s")
                    appendLine()
                    appendLine("Archivos incluidos:")
                    appendLine("- `storyboard.json`: plan estructurado para render local/nube (FFmpeg/Python/Remotion).")
                    appendLine("- `guion.txt`: narración completa por escena.")
                    appendLine("- `subtitulos.srt`: subtítulos sincronizados.")
                    appendLine("- `prompts_flujo_a.md`: prompts listos para modelos externos de video.")
                }

                ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                    fun putText(name: String, content: String) {
                        zos.putNextEntry(ZipEntry(name))
                        zos.write(content.toByteArray(StandardCharsets.UTF_8))
                        zos.closeEntry()
                    }
                    putText("README_PRODUCCION.md", readme)
                    putText("storyboard.json", json.toString(2))
                    putText("guion.txt", fullScript)
                    putText("subtitulos.srt", srt)
                    putText("prompts_flujo_a.md", promptsMd)
                }
                Result.success(zipFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun buildSrtSubtitles(scenes: List<StickmanScene>): String {
        var cursor = 0f
        fun fmt(sec: Float): String {
            val msTotal = (sec * 1000).toLong().coerceAtLeast(0L)
            val h = msTotal / 3_600_000L
            val m = (msTotal % 3_600_000L) / 60_000L
            val s = (msTotal % 60_000L) / 1000L
            val ms = msTotal % 1000L
            return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
        }
        return buildString {
            scenes.forEachIndexed { idx, scene ->
                val start = cursor
                val end = cursor + scene.durationSec
                appendLine(idx + 1)
                appendLine("${fmt(start)} --> ${fmt(end)}")
                appendLine(scene.caption.ifBlank { scene.narration })
                appendLine()
                cursor = end
            }
        }
    }

    fun openVideoExternally(context: Context, file: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareVideo(context: Context, file: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir video de Enoc"))
            true
        }.getOrDefault(false)
    }
}
