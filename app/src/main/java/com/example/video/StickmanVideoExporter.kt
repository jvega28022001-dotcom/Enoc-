package com.example.video

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val TAG = "StickmanVideoExporter"
private const val AUDIO_BITRATE = 64_000

/**
 * Pure-Android H.264 MP4 exporter (MediaCodec + MediaMuxer + Canvas InputSurface).
 * Supports durations up to 7 min (420 s) cleanly by scaling FPS/sample-rate,
 * integrates Enoc's 14-voice pack (Gemini 3.1 Flash TTS + offline Android TTS fallback),
 * composites user-uploaded or Nano Banana 2.1 AI backgrounds with Ken Burns motion,
 * and mixes optional background music with automatic voice ducking.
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
     * Loads and downsamples a scene background bitmap safely to avoid OOM.
     */
    fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var inSample = 1
            while (bounds.outWidth / inSample > reqWidth * 2 || bounds.outHeight / inSample > reqHeight * 2) {
                inSample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    /**
     * Renders either the 20-second preview clip or the full approved project (up to 7 min) into `.mp4`.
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

            val maxDurationSec = if (previewOnly20s) 20f else project.totalDurationSec.coerceAtMost(420f)
            val scenesToRender = clipScenesToDuration(project.scenes, maxDurationSec)
            val totalDuration = scenesToRender.sumOf { it.durationSec.toDouble() }.toFloat().coerceAtLeast(1f)

            val videoFps = if (totalDuration > 90f) 15 else 24
            val sampleRate = if (totalDuration > 120f) 16_000 else 22_050

            // 1. Optional audio track (voice pack + SFX + background music with voice ducking)
            val hasMusic = project.backgroundMusicPath.isNotBlank() && File(project.backgroundMusicPath).exists()
            val pcmMono: ShortArray? = if (project.includeVoiceover || project.includeSfx || hasMusic) {
                val voice = EnocVoiceCatalog.findById(project.selectedVoiceId)
                onProgress(
                    0.04f,
                    if (project.includeVoiceover) "Sintetizando voz (${voice.displayName}) y mezcla…" else "Generando pista de audio…"
                )
                buildAudioTrackPcm(
                    context = context,
                    scenes = scenesToRender,
                    totalDurationSec = totalDuration,
                    sampleRate = sampleRate,
                    includeVoice = project.includeVoiceover,
                    includeSfx = project.includeSfx,
                    voice = voice,
                    musicPath = if (hasMusic) project.backgroundMusicPath else "",
                    musicVolume = project.backgroundMusicVolume,
                )
            } else {
                null
            }

            // 2. Encode video frames via MediaCodec + InputSurface
            val width = project.aspectRatio.widthPx
            val height = project.aspectRatio.heightPx
            onProgress(0.18f, "Codificando H.264 (${width}×${height} · ${videoFps} fps)…")
            encodeVideoTrack(
                outputFile = tempVideo,
                width = width,
                height = height,
                videoFps = videoFps,
                style = project.style,
                motionPersonality = project.motionPersonality,
                includeStickman = project.includeStickman,
                scenes = scenesToRender,
                totalDurationSec = totalDuration,
                onFrameProgress = { frac ->
                    val scaled = 0.18f + frac * 0.68f
                    onProgress(scaled, "Renderizando fotogramas (${(frac * 100).toInt()}%)…")
                },
            )

            // 3. Encode AAC audio in streaming chunks & remux separately (zero deadlock risk)
            if (pcmMono != null && pcmMono.isNotEmpty()) {
                onProgress(0.88f, "Mezclando audio AAC y subtítulos…")
                val audioOk = runCatching {
                    val encoder = StreamingAacEncoder(tempAudio, sampleRate, AUDIO_BITRATE)
                    try {
                        encoder.start()
                        val chunk = sampleRate // 1 s chunk
                        var off = 0
                        while (off < pcmMono.size) {
                            val len = minOf(chunk, pcmMono.size - off)
                            encoder.writePcm(pcmMono, off, len)
                            off += len
                        }
                        encoder.finish()
                    } finally {
                        encoder.releaseSafe()
                    }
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
        videoFps: Int,
        style: StickmanStyle,
        motionPersonality: MotionPersonality,
        includeStickman: Boolean,
        scenes: List<StickmanScene>,
        totalDurationSec: Float,
        onFrameProgress: (Float) -> Unit,
    ) {
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val bitrate = if (totalDurationSec > 120f) {
            (width * height * 1.45f).toInt().coerceIn(750_000, 2_200_000)
        } else {
            (width * height * 2.1f).toInt().coerceIn(900_000, 3_400_000)
        }
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, videoFps)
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

        val totalFrames = (totalDurationSec * videoFps).toInt().coerceAtLeast(videoFps)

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
                val bgBmp = decodeSampledBitmap(scene.backgroundImagePath, width, height)
                try {
                    val sceneFrames = (scene.durationSec * videoFps).toInt().coerceAtLeast(10)
                    for (f in 0 until sceneFrames) {
                        val localProgress = f.toFloat() / (sceneFrames - 1).coerceAtLeast(1).toFloat()
                        val globalTime = elapsedSec + (f.toFloat() / videoFps)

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
                                bgBitmap = bgBmp,
                                motionPersonality = motionPersonality,
                                includeStickman = includeStickman,
                            )
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }

                        drainEncoder(endOfStream = false)
                        frameCursor++
                        if (frameCursor % 5 == 0 || frameCursor == totalFrames) {
                            onFrameProgress((frameCursor.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                } finally {
                    runCatching { bgBmp?.recycle() }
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
     * Memory-safe ShortArray mono mixer (7 min @ 16 kHz = ~13.4 MB instead of 37 MB FloatArray).
     * Combines Enoc's 14-voice pack + procedural SFX + optional background music with voice ducking.
     */
    private suspend fun buildAudioTrackPcm(
        context: Context,
        scenes: List<StickmanScene>,
        totalDurationSec: Float,
        sampleRate: Int,
        includeVoice: Boolean,
        includeSfx: Boolean,
        voice: EnocVoiceProfile,
        musicPath: String,
        musicVolume: Float,
    ): ShortArray? {
        val totalSamples = (totalDurationSec * sampleRate).toInt().coerceAtLeast(sampleRate)
        val mix = ShortArray(totalSamples)
        var anySignal = false

        val localTtsFallback = if (includeVoice) EnocVoiceCatalog.initAndroidTts(context) else null
        val speechActive = BooleanArray(totalSamples)

        try {
            var cursorSec = 0f
            for (scene in scenes) {
                val startIdx = (cursorSec * sampleRate).toInt().coerceIn(0, totalSamples - 1)

                if (includeSfx && scene.sfxCue != "none") {
                    mixSfx(mix, startIdx, scene.sfxCue, sampleRate)
                    anySignal = true
                }

                if (includeVoice && scene.narration.isNotBlank()) {
                    val synth = EnocVoiceCatalog.synthesizeSpeechPcm(
                        context = context,
                        voice = voice,
                        text = scene.narration.take(620),
                        targetSampleRate = sampleRate,
                        allowCloud = true,
                        existingAndroidTts = localTtsFallback,
                    )
                    if (synth != null) {
                        val pcm = synth.first
                        val maxLen = (scene.durationSec * sampleRate).toInt()
                        val copyLen = minOf(pcm.size, maxLen, totalSamples - startIdx)
                        for (i in 0 until copyLen) {
                            val idx = startIdx + i
                            val v = (mix[idx].toInt() + (pcm[i].toInt() * 0.94f).toInt())
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            mix[idx] = v.toShort()
                            if (abs(pcm[i].toInt()) > 400) {
                                speechActive[idx] = true
                            }
                        }
                        if (copyLen > 0) anySignal = true
                    }
                }
                cursorSec += scene.durationSec
            }
        } finally {
            runCatching { localTtsFallback?.stop() }
            runCatching { localTtsFallback?.shutdown() }
        }

        // Mix optional background music with automatic ducking under speech
        if (musicPath.isNotBlank()) {
            val musicPcm = decodeAudioFileToMonoShorts(musicPath, sampleRate, maxSamples = totalSamples)
            if (musicPcm != null && musicPcm.isNotEmpty()) {
                val normalGain = musicVolume.coerceIn(0.05f, 0.50f)
                val duckedGain = (normalGain * 0.45f).coerceAtLeast(0.05f)
                for (i in 0 until totalSamples) {
                    val mSample = musicPcm[i % musicPcm.size].toInt()
                    val gain = if (speechActive[i]) duckedGain else normalGain
                    val sum = (mix[i].toInt() + (mSample * gain).toInt())
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    mix[i] = sum.toShort()
                }
                anySignal = true
            }
        }

        return if (anySignal) mix else null
    }

    private fun mixSfx(buffer: ShortArray, startIdx: Int, cue: String, sampleRate: Int) {
        val len = when (cue) {
            "whoosh" -> (0.28f * sampleRate).toInt()
            "ding" -> (0.35f * sampleRate).toInt()
            else -> (0.14f * sampleRate).toInt()
        }
        for (i in 0 until len) {
            val idx = startIdx + i
            if (idx >= buffer.size) break
            val t = i.toFloat() / sampleRate
            val env = (1f - i.toFloat() / len.toFloat()).let { it * it }
            val sample = when (cue) {
                "ding" -> sin(2.0 * PI * 880.0 * t).toFloat() * 0.22f * env
                "whoosh" -> sin(2.0 * PI * (180.0 + 480.0 * (i.toFloat() / len)) * t).toFloat() * 0.14f * env
                else -> sin(2.0 * PI * (520.0 - 240.0 * (i.toFloat() / len)) * t).toFloat() * 0.20f * env
            }
            val added = (buffer[idx].toInt() + (sample * Short.MAX_VALUE).toInt())
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[idx] = added.toShort()
        }
    }

    /**
     * Decodes a local `.m4a` / `.aac` / `.mp3` music file to mono PCM shorts capped at [maxSamples].
     */
    private fun decodeAudioFileToMonoShorts(path: String, targetRate: Int, maxSamples: Int): ShortArray? {
        val file = File(path)
        if (!file.exists()) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val audioTrackIdx = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            extractor.selectTrack(audioTrackIdx)
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val ratio = targetRate.toDouble() / srcRate.toDouble()
            val out = ShortArray(minOf(maxSamples, targetRate * 120)) // Decode up to 2 min then loop cleanly
            var outCursor = 0
            var inputDone = false
            var outputDone = false
            val info = MediaCodec.BufferInfo()
            var fracAcc = 0.0

            while (!outputDone && outCursor < out.size) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frames = sb.remaining() / channels
                        var f = 0
                        while (f < frames && outCursor < out.size) {
                            var sum = 0
                            for (c in 0 until channels) sum += sb.get().toInt()
                            val mono = (sum / channels).toShort()
                            fracAcc += ratio
                            while (fracAcc >= 1.0 && outCursor < out.size) {
                                out[outCursor++] = mono
                                fracAcc -= 1.0
                            }
                            f++
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            return if (outCursor > 0) out.copyOf(outCursor) else null
        } catch (e: Exception) {
            Log.w(TAG, "Music decode skipped: ${e.localizedMessage}")
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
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
     * Saves the rendered `.mp4` straight into `Movies/Enoc` on Android 10+ with ZERO runtime permissions!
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

    suspend fun exportHybridBundleZip(context: Context, project: StickmanProject): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val zipFile = File(outputDir(context), "${slug(project.title)}_hibrido_$stamp.zip")
                val json = JSONObject().apply {
                    put("title", project.title)
                    put("styleCode", project.style.code)
                    put("styleName", project.style.labelEs)
                    put("includeStickman", project.includeStickman)
                    put("voiceId", project.selectedVoiceId)
                    put("aspectRatio", project.aspectRatio.labelEs)
                    put("width", project.aspectRatio.widthPx)
                    put("height", project.aspectRatio.heightPx)
                    put("totalDurationSec", project.totalDurationSec.toDouble())
                    put("motionDesign", project.motionPersonality.toJsonObject())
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
                                put("hasBackgroundImage", s.backgroundImagePath.isNotBlank())
                            })
                        }
                    })
                }

                val srt = buildSrtSubtitles(project.scenes)
                val fullScript = project.scenes.joinToString("\n\n") {
                    "[Escena ${it.index + 1} · ${it.durationSec}s · ${it.headline}]\n${it.narration}"
                }
                val mp = project.motionPersonality
                val promptsMd = buildString {
                    appendLine("# Prompts Flujo A — ${project.title}")
                    appendLine("Relación: ${project.aspectRatio.labelEs} · Estilo: ${project.style.code} ${project.style.labelEs} · Voz: ${project.selectedVoiceId}")
                    appendLine("Motion Design: ${mp.labelEs} (${mp.emotionalIntentEs})")
                    appendLine("Curvas: entrada `${mp.enterCurveCss}` · salida `${mp.exitCurveCss}` · stagger `${mp.staggerMs}ms`")
                    appendLine("Principios activos: ${mp.disneyPrinciplesEs.joinToString(", ")}")
                    appendLine()
                    project.scenes.forEach { s ->
                        appendLine("## Escena ${s.index + 1} (${s.durationSec}s) — ${s.headline}")
                        appendLine("- **Prompt visual:** ${s.externalPrompt.ifBlank { project.style.stylePromptEn }}")
                        appendLine("- **Voz en off:** ${s.narration}")
                        appendLine("- **SFX:** ${s.sfxCue}")
                        appendLine()
                    }
                }
                val readme = buildString {
                    appendLine("# Paquete Híbrido — Enoc Video Studio")
                    appendLine("- **Título:** ${project.title}")
                    appendLine("- **Estilo:** ${project.style.code} · ${project.style.labelEs}")
                    appendLine("- **Personaje Stickman:** ${if (project.includeStickman) "Incluido" else "Desactivado (solo gráficos/texto)"}")
                    appendLine("- **Personalidad Motion Design:** ${mp.labelEs} (`${mp.enterCurveCss}`, stagger `${mp.staggerMs}ms`)")
                    appendLine("- **Voz:** ${project.selectedVoiceId}")
                    appendLine("- **Formato:** ${project.aspectRatio.labelEs} (${project.aspectRatio.widthPx}×${project.aspectRatio.heightPx})")
                    appendLine("- **Duración total:** ${"%.1f".format(Locale.US, project.totalDurationSec)} s")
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
                    putText("explainer_player.html", ExplainerHtmlExporter.buildHtmlDocument(project))
                    putText("proyecto.otio", StudioPipelineExporter.buildOpenTimelineIoJson(project))
                    putText("procedencia_licencias.md", StudioPipelineExporter.buildProvenanceMarkdown(project))
                    putText("procedencia_licencias.json", StudioPipelineExporter.buildProvenanceJson(project))
                    putText("hyperframes_manifest.json", StudioPipelineExporter.buildHyperFramesManifestJson(project))
                    putText("guion_ffmpeg_pc.txt", StudioPipelineExporter.buildFfmpegRecipeText(project))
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
